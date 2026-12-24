package com.xaut.jwgl.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 应用内更新包下载器。
 *
 * - 32 线程 HTTP Range 分段下载（每线程一个 HTTP/1.1 连接，避免国内访问 GitHub 单连接限速）
 * - 自动探测 GitHub 直连与多个国内 GitHub 加速镜像前缀，优先选支持分段且响应快的源
 * - 下载完成后用 GitHub Release API 给出的 SHA-256 校验 APK 完整性
 */
class UpdateDownloader {

    private val threads = THREAD_COUNT

    private val client: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .dispatcher(Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = threads
        })
        .connectionPool(ConnectionPool(threads, 5, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val probeClient: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        // 探测阶段最多 3.5 秒，慢源会被截断，不再拖住下载开始
        .callTimeout(3500, TimeUnit.MILLISECONDS)
        .build()

    private data class Probe(val total: Long, val supportsRange: Boolean, val elapsedMs: Long)

    suspend fun download(
        update: UpdateInfo,
        dest: File,
        onProgress: (Float) -> Unit,
        resume: Map<Int, Long> = emptyMap(),
        onPartProgress: ((Int, Long) -> Unit)? = null,
    ): File = withContext(Dispatchers.IO) {
        val candidates = buildCandidates(update)
        if (candidates.isEmpty()) throw JwglException("下载地址为空")

        // 并行探测直连和各镜像：先拿到第一个可用源，再多等 0.7 秒收集其它源做对比，按是否支持 Range 和快慢排序
        val probes = coroutineScope {
            val results = mutableListOf<Pair<String, Probe>>()
            val channel = Channel<Pair<String, Probe?>>(Channel.UNLIMITED)
            val jobs = candidates.map { url ->
                launch(Dispatchers.IO) {
                    channel.send(url to runCatching { probe(url, update.size) }.getOrNull())
                }
            }
            withTimeoutOrNull(3000) {
                // 等第一个可用源
                while (true) {
                    val item = channel.receive()
                    val probe = item.second ?: continue
                    results.add(item.first to probe)
                    break
                }
                // 给其它源 0.7 秒的对比窗口，选出最快的
                withTimeoutOrNull(700) {
                    while (true) {
                        val item = channel.receive()
                        val probe = item.second ?: continue
                        results.add(item.first to probe)
                    }
                }
            }
            jobs.forEach { it.cancel() }
            results
        }.filter { it.second != null }

        val ordered = probes
            .sortedWith(
                compareBy(
                    { if (it.second!!.supportsRange) 0 else 1 },
                    { it.second!!.elapsedMs },
                )
            )
            .map { it.first }
            .ifEmpty { candidates }

        var lastError: Throwable? = null
        var currentResume = resume
        for (url in ordered) {
            try {
                dest.parentFile?.mkdirs()

                val probe = probes.firstOrNull { it.first == url }?.second
                    ?: runCatching { probe(url, update.size) }.getOrNull()
                val total = probe?.total?.takeIf { it > 0 } ?: update.size
                val useRange = probe?.supportsRange == true && total > 256 * 1024
                if (useRange) {
                    // 断点续传：已有完整长度的临时文件 + 分片进度时才保留，否则从头下
                    val canResume = currentResume.isNotEmpty() && dest.exists() && dest.length() == total
                    if (!canResume) {
                        if (dest.exists()) dest.delete()
                        currentResume = emptyMap()
                    }
                    downloadRangeParts(url, total, dest, onProgress, currentResume, onPartProgress)
                } else {
                    if (dest.exists()) dest.delete()
                    currentResume = emptyMap()
                    downloadSingle(url, total, dest, onProgress)
                }
                verify(dest, update)
                onProgress(1f)
                return@withContext dest
            } catch (e: CancellationException) {
                if (dest.exists()) dest.delete()
                throw e
            } catch (e: Throwable) {
                lastError = e
                if (dest.exists()) dest.delete()
                currentResume = emptyMap()
            }
        }
        throw JwglException("下载失败：${lastError?.message ?: "没有可用的下载源"}")
    }

    private fun buildCandidates(update: UpdateInfo): List<String> {
        val direct = update.downloadUrl.trim()
        if (direct.isBlank()) return emptyList()
        // 只有拿到 GitHub 的 SHA-256 且是 github.com 的地址才尝试第三方镜像，靠校验保证完整性
        if (update.sha256.isBlank() || !direct.startsWith("https://github.com/")) {
            return listOf(direct)
        }
        val list = ArrayList<String>()
        list.add(direct)
        for (prefix in MIRROR_PREFIXES) {
            val url = prefix + direct
            if (!list.contains(url)) list.add(url)
        }
        return list
    }

    private fun probe(url: String, sizeHint: Long): Probe {
        val begin = System.nanoTime()
        val request = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-65535")
            .header("Accept-Encoding", "identity")
            .header("User-Agent", UA)
            .build()
        probeClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val contentRange = resp.header("Content-Range").orEmpty()
            var total = sizeHint
            if (contentRange.contains('/')) {
                contentRange.substringAfter('/').trim().toLongOrNull()?.let { if (it > 0) total = it }
            }
            if (total <= 0) total = resp.body?.contentLength() ?: -1L
            val supportsRange = resp.code == 206 && contentRange.startsWith("bytes ")
            if (supportsRange) {
                // 读 64KB 粗测吞吐，用来在国内镜像里挑较快的源
                resp.body?.byteStream()?.let { input ->
                    val buf = ByteArray(8192)
                    var left = 64 * 1024
                    while (left > 0) {
                        val n = input.read(buf, 0, minOf(buf.size, left))
                        if (n < 0) break
                        left -= n
                    }
                }
            }
            val elapsedMs = ((System.nanoTime() - begin) / 1_000_000).coerceAtLeast(1)
            return Probe(total, supportsRange, elapsedMs)
        }
    }

    private suspend fun downloadRangeParts(
        url: String,
        total: Long,
        dest: File,
        onProgress: (Float) -> Unit,
        resume: Map<Int, Long> = emptyMap(),
        onPartProgress: ((Int, Long) -> Unit)? = null,
    ) {
        RandomAccessFile(dest, "rw").use { it.setLength(total) }
        val partCount = minOf(threads.toLong(), (total + 262143) / 262144).toInt().coerceAtLeast(1)
        val partSize = (total + partCount - 1) / partCount

        val partProgress = LongArray(partCount) { index ->
            val start = index * partSize
            val len = minOf(total - start, partSize).coerceAtLeast(0L)
            (resume[index] ?: 0L).coerceIn(0L, len)
        }
        val lock = Any()
        var lastPercent = -1

        fun report(index: Int, written: Long) {
            synchronized(lock) {
                partProgress[index] = written
                val sum = partProgress.sum()
                val pct = ((sum * 100) / total).toInt().coerceIn(0, 100)
                if (pct != lastPercent) {
                    lastPercent = pct
                    onProgress((sum.toFloat() / total).coerceIn(0f, 1f))
                }
                onPartProgress?.invoke(index, written)
            }
        }

        val initialSum = partProgress.sum()
        if (initialSum > 0L) {
            onProgress((initialSum.toFloat() / total).coerceIn(0f, 1f))
        }

        coroutineScope {
            (0 until partCount).map { index ->
                val start = index * partSize
                val end = minOf(total - 1, start + partSize - 1)
                val initialWritten = partProgress[index]
                async(Dispatchers.IO) {
                    if (start + initialWritten > end) return@async
                    var attempt = 0
                    while (true) {
                        try {
                            report(index, initialWritten)
                            downloadRange(url, start + initialWritten, end, dest) { written ->
                                report(index, initialWritten + written)
                            }
                            return@async
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            if (++attempt >= 3) throw e
                        }
                    }
                }
            }.awaitAll()
        }
        onProgress(1f)
    }

    private suspend fun downloadRange(
        url: String,
        start: Long,
        end: Long,
        dest: File,
        onWritten: (Long) -> Unit,
    ) {
        val request = Request.Builder()
            .url(url)
            .header("Range", "bytes=$start-$end")
            .header("Accept-Encoding", "identity")
            .header("User-Agent", UA)
            .build()
        val response = await(client.newCall(request))
        response.use { resp ->
            if (resp.code != 206) throw IOException("分片下载失败（HTTP ${resp.code}）")
            val input = resp.body?.byteStream() ?: throw IOException("下载响应为空")
            val expected = end - start + 1
            RandomAccessFile(dest, "rw").use { raf ->
                raf.seek(start)
                val buf = ByteArray(64 * 1024)
                var written = 0L
                while (written < expected) {
                    currentCoroutineContext().ensureActive()
                    val toRead = minOf(buf.size.toLong(), expected - written).toInt()
                    val n = input.read(buf, 0, toRead)
                    if (n < 0) break
                    raf.write(buf, 0, n)
                    written += n
                    onWritten(written)
                }
                if (written < expected) throw IOException("分片下载不完整")
            }
        }
    }

    private suspend fun downloadSingle(
        url: String,
        total: Long,
        dest: File,
        onProgress: (Float) -> Unit,
    ) {
        val request = Request.Builder()
            .url(url)
            .header("Accept-Encoding", "identity")
            .header("User-Agent", UA)
            .build()
        val response = await(client.newCall(request))
        response.use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("下载响应为空")
            val size = body.contentLength().takeIf { it > 0 } ?: total
            var written = 0L
            var lastPercent = -1
            body.byteStream().use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        written += n
                        val pct = if (size > 0) ((written * 100) / size).toInt().coerceIn(0, 100) else -1
                        if (pct != lastPercent) {
                            lastPercent = pct
                            onProgress(if (size > 0) (written.toFloat() / size).coerceIn(0f, 1f) else 0f)
                        }
                    }
                }
            }
        }
    }

    private suspend fun await(call: Call): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { call.cancel() } }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resumeWith(Result.success(response))
                else runCatching { response.close() }
            }
        })
    }

    private fun verify(file: File, update: UpdateInfo) {
        if (!file.exists() || file.length() == 0L) throw JwglException("下载文件为空")
        if (update.size > 0 && file.length() != update.size) {
            throw JwglException("下载文件大小不对")
        }
        val expected = update.sha256.trim().lowercase()
        if (expected.isNotBlank()) {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            val actual = md.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expected, ignoreCase = true)) {
                throw JwglException("下载文件校验失败")
            }
        }
    }

    companion object {
        /** 下载时同时进行的线程数，界面文案只展示这个数量 */
        const val THREAD_COUNT = 32

        private const val UA = "XautJwgl-Updater"

        /**
         * 国内 GitHub 加速镜像前缀（仅在 GitHub API 返回了 SHA-256 时启用，下载后校验，损坏会自动换源）。
         * 探测阶段会并测速，不可用的会被跳过，直连始终在候选列表里。
         */
        private val MIRROR_PREFIXES = listOf(
            "https://gh-proxy.com/",
            "https://ghfast.top/",
            "https://ghproxy.net/",
        )
    }
}
