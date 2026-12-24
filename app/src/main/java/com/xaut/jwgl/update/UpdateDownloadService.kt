package com.xaut.jwgl.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.xaut.jwgl.MainActivity
import com.xaut.jwgl.R
import com.xaut.jwgl.data.UpdateDownloader
import com.xaut.jwgl.data.UpdateInfo
import com.xaut.jwgl.data.UpdateTaskStore
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 应用内更新下载前台服务。
 *
 * 下载放在前台服务里执行，切到后台、Activity 重建或划掉任务卡片都不会中断/重置进度；
 * 通知栏实时显示进度与「取消下载」；完成后写入待安装路径并提示点击安装。
 */
class UpdateDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var destFile: File? = null
    private var partsFile: File? = null
    private lateinit var downloader: UpdateDownloader
    private lateinit var notifications: NotificationManager
    private var lastPercent = -1
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        UpdateTaskStore.init(applicationContext)
        downloader = UpdateDownloader()
        notifications = getSystemService(NotificationManager::class.java)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                // 通知栏取消走 getForegroundService 启动时，需先满足前台服务通知要求
                if (!foregroundStarted) startForegroundCompat(buildFallbackNotification())
                cancelCurrent()
            }
            ACTION_START -> startDownload()
            else -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_REDELIVER_INTENT
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        val wasDownloading = UpdateTaskStore.downloading.value
        job?.cancel()
        job = null
        if (wasDownloading) {
            destFile?.delete()
            partsFile?.delete()
            UpdateTaskStore.downloading.value = false
            UpdateTaskStore.progress.value = 0f
            UpdateTaskStore.clearActive(applicationContext)
            UpdateTaskStore.emit(UpdateTaskStore.Event.Cancelled)
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun startDownload() {
        if (job?.isActive == true) return
        val update = UpdateTaskStore.activeUpdate.value
        if (update == null) {
            // 没有可下载的更新信息：满足 startForegroundService 的 5 秒要求后立即退出
            startForegroundCompat(buildFallbackNotification())
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val app = applicationContext
        val dir = app.getExternalFilesDir("updates") ?: File(app.filesDir, "updates")
        val dest = File(dir, "xaut-jwgl-v${update.version}.apk")
        val parts = File(dir, dest.name + ".parts")
        // 清理之前版本留下的安装包，只保留本次要下载的文件
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".apk") && f.name != dest.name) f.delete()
        }
        destFile = dest
        partsFile = parts
        // 进程被杀后重新拉起：读取分片进度从断点续传
        val resume = if (dest.exists() && parts.exists()) loadResume(parts) else emptyMap()
        if (resume.isEmpty() && parts.exists()) parts.delete()
        val partProgress = ConcurrentHashMap<Int, Long>().apply { putAll(resume) }
        var lastSaveAt = 0L
        lastPercent = -1
        UpdateTaskStore.downloading.value = true
        UpdateTaskStore.progress.value = 0f
        startForegroundCompat(buildProgressNotification(update, 0f))

        job = scope.launch(Dispatchers.IO) {
            try {
                val file = downloader.download(
                    update = update,
                    dest = dest,
                    onProgress = { p ->
                        UpdateTaskStore.progress.value = p
                        val pct = (p * 100).toInt().coerceIn(0, 100)
                        if (pct != lastPercent) {
                            lastPercent = pct
                            notifications.notify(NOTIF_ID, buildProgressNotification(update, p))
                        }
                    },
                    resume = resume,
                    onPartProgress = { index, written ->
                        partProgress[index] = written
                        val now = System.currentTimeMillis()
                        if (now - lastSaveAt >= 700L) {
                            lastSaveAt = now
                            saveResume(parts, partProgress)
                        }
                    },
                )
                withContext(Dispatchers.Main.immediate) { onSuccess(update, file) }
            } catch (e: CancellationException) {
                dest.delete()
                parts.delete()
                withContext(NonCancellable + Dispatchers.Main.immediate) { onCancelled() }
                throw e
            } catch (e: Throwable) {
                dest.delete()
                parts.delete()
                withContext(Dispatchers.Main.immediate) { onFailed(update, e) }
            }
        }
    }

    private fun cancelCurrent() {
        val activeJob = job
        if (activeJob != null) {
            activeJob.cancel()
            job = null
        } else {
            destFile?.delete()
            UpdateTaskStore.downloading.value = false
            UpdateTaskStore.progress.value = 0f
            UpdateTaskStore.clearActive(applicationContext)
            UpdateTaskStore.emit(UpdateTaskStore.Event.Cancelled)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun onSuccess(update: UpdateInfo, file: File) {
        partsFile?.delete()
        UpdateTaskStore.downloading.value = false
        UpdateTaskStore.progress.value = 1f
        UpdateTaskStore.setPendingInstall(applicationContext, file.absolutePath)
        UpdateTaskStore.clearActive(applicationContext)
        UpdateTaskStore.emit(UpdateTaskStore.Event.Completed(file.absolutePath, file.name))
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
        notifications.notify(COMPLETE_NOTIF_ID, buildCompleteNotification(update))
        job = null
        stopSelf()
    }

    private fun onFailed(update: UpdateInfo, e: Throwable) {
        partsFile?.delete()
        UpdateTaskStore.downloading.value = false
        UpdateTaskStore.progress.value = 0f
        UpdateTaskStore.clearActive(applicationContext)
        val reason = e.message ?: e.javaClass.simpleName
        UpdateTaskStore.emit(UpdateTaskStore.Event.Failed(reason))
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
        notifications.notify(COMPLETE_NOTIF_ID, buildFailedNotification(update, reason))
        job = null
        stopSelf()
    }

    private fun onCancelled() {
        partsFile?.delete()
        UpdateTaskStore.downloading.value = false
        UpdateTaskStore.progress.value = 0f
        UpdateTaskStore.clearActive(applicationContext)
        UpdateTaskStore.emit(UpdateTaskStore.Event.Cancelled)
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
        notifications.cancel(NOTIF_ID)
        job = null
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        foregroundStarted = true
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "应用更新",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "下载应用更新时的进度通知"
            setShowBadge(false)
        }
        notifications.createNotificationChannel(channel)
    }

    private fun buildProgressNotification(update: UpdateInfo, progress: Float): Notification {
        val pct = (progress * 100).toInt().coerceIn(0, 100)
        val text = if (progress <= 0f) {
            "正在准备下载…"
        } else {
            "${UpdateDownloader.THREAD_COUNT} 个线程同时下载 · $pct%"
        }
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_mono_white)
            .setContentTitle("正在下载更新 v${update.version}")
            .setContentText(text)
            .setProgress(100, pct, progress <= 0f)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        @Suppress("DEPRECATION")
        builder.addAction(0, "取消下载", cancelIntent())
        return builder.build()
    }

    private fun buildCompleteNotification(update: UpdateInfo): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_mono_white)
            .setContentTitle("更新 v${update.version} 下载完成")
            .setContentText("点击打开应用并安装更新")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent())
            .build()

    private fun buildFailedNotification(update: UpdateInfo, reason: String): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_mono_white)
            .setContentTitle("更新 v${update.version} 下载失败")
            .setContentText(reason)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()

    private fun buildFallbackNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_mono_white)
            .setContentTitle("应用更新")
            .setContentText("正在准备…")
            .setOngoing(true)
            .build()

    private fun openAppIntent(): PendingIntent {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(this, MainActivity::class.java)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelIntent(): PendingIntent = PendingIntent.getForegroundService(
        this,
        1,
        Intent(this, UpdateDownloadService::class.java).setAction(ACTION_CANCEL),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun loadResume(file: File): Map<Int, Long> = runCatching {
        val obj = JSONObject(file.readText())
        buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val index = key.toIntOrNull() ?: continue
                put(index, obj.optLong(key, 0L))
            }
        }
    }.getOrDefault(emptyMap())

    private fun saveResume(file: File, parts: Map<Int, Long>) {
        runCatching {
            val obj = JSONObject()
            for ((index, written) in parts) obj.put(index.toString(), written)
            file.writeText(obj.toString())
        }
    }

    companion object {
        private const val CHANNEL_ID = "update_download"
        private const val NOTIF_ID = 1001
        private const val COMPLETE_NOTIF_ID = 1002
        private const val ACTION_START = "com.xaut.jwgl.action.START_UPDATE"
        private const val ACTION_CANCEL = "com.xaut.jwgl.action.CANCEL_UPDATE"

        fun start(context: Context) {
            val intent = Intent(context, UpdateDownloadService::class.java).setAction(ACTION_START)
            context.startForegroundService(intent)
        }

        fun cancel(context: Context) {
            val intent = Intent(context, UpdateDownloadService::class.java).setAction(ACTION_CANCEL)
            runCatching { context.startForegroundService(intent) }
        }
    }
}
