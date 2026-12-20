package com.xaut.jwgl.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** GitHub Releases 上的最新版本信息。 */
data class UpdateInfo(
    /** 去掉前缀 v 的版本号，例如 1.2。 */
    val version: String,
    /** 原始 tag，例如 v1.2。 */
    val tag: String,
    /** Release 说明。 */
    val notes: String,
    /** APK 资产下载地址；没有 APK 资产时退到 Release 页面。 */
    val downloadUrl: String,
    val htmlUrl: String,
    /** APK 大小（字节），未知为 0。 */
    val size: Long = 0L,
    /** APK 的 SHA-256（GitHub API 的 digest 字段去掉 sha256: 前缀），未知为空。 */
    val sha256: String = "",
)

/** 从公开 GitHub 仓库的 Releases 检查更新（不需要 token）。 */
class GitHubUpdater {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /** 获取最新 Release；仓库还没有 Release 时返回 null。 */
    suspend fun fetchLatest(): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$OWNER/$REPO/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "XautJwgl-Updater")
                .build()
            client.newCall(request).execute().use { resp ->
                if (resp.code == 404) return@runCatching null
                if (!resp.isSuccessful) throw JwglException("GitHub 返回 HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val obj = JSONObject(body)
                val tag = obj.optString("tag_name").trim()
                val version = tag.removePrefix("v").removePrefix("V")
                if (version.isBlank()) throw JwglException("发布信息缺少版本号")

                var apkUrl = ""
                var apkSize = 0L
                var sha256 = ""
                val assets = obj.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            if (apkUrl.isNotBlank()) {
                                apkSize = asset.optLong("size", 0L)
                                sha256 = asset.optString("digest").removePrefix("sha256:").trim().lowercase()
                                break
                            }
                        }
                    }
                }
                val htmlUrl = obj.optString("html_url")
                UpdateInfo(
                    version = version,
                    tag = tag,
                    notes = obj.optString("body").trim(),
                    downloadUrl = apkUrl.ifBlank { htmlUrl },
                    htmlUrl = htmlUrl,
                    size = apkSize,
                    sha256 = sha256,
                )
            }
        }
    }

    companion object {
        const val OWNER = "xiebrooooo"
        const val REPO = "xaut-jwgl"
        const val RELEASES_URL = "https://github.com/$OWNER/$REPO/releases"
    }
}

/** 比较版本号：isNewerVersion("1.2", "1.1") 为 true；忽略 -xxx 后缀。 */
fun isNewerVersion(latest: String, current: String): Boolean {
    fun parts(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V").substringBefore("-")
            .split(".").map { it.toIntOrNull() ?: 0 }

    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}
