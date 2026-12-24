package com.xaut.jwgl.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import java.io.File
import org.json.JSONObject

/**
 * 更新下载任务状态（进程内共享 + 关键状态落盘）。
 *
 * 下载由前台服务执行，界面退到后台或 Activity 重建时，进度和待安装路径不会丢；
 * 下载完成后 pendingInstallPath 会写入 SharedPreferences，重新打开 App 后自动继续安装。
 */
object UpdateTaskStore {

    private const val PREFS = "update_task"
    private const val KEY_PENDING = "pending_install_path"
    private const val KEY_ACTIVE = "active_update"

    sealed interface Event {
        data class Completed(val path: String, val fileName: String) : Event
        data class Failed(val message: String) : Event
        data object Cancelled : Event
    }

    val downloading = MutableStateFlow(false)
    val progress = MutableStateFlow(0f)
    val pendingInstallPath = MutableStateFlow<String?>(null)
    val activeUpdate = MutableStateFlow<UpdateInfo?>(null)

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 8)
    val events: SharedFlow<Event> = _events

    private var prefs: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p

        val pending = p.getString(KEY_PENDING, null)
        if (pending != null && File(pending).exists()) {
            pendingInstallPath.value = pending
        } else if (pending != null) {
            p.edit().remove(KEY_PENDING).apply()
        }

        val active = p.getString(KEY_ACTIVE, null)
        if (active != null) {
            runCatching { parseUpdate(JSONObject(active)) }.getOrNull()?.let { activeUpdate.value = it }
        }
        cleanupOldPackages(context)
    }

    /** 清理 updates 目录里旧版本安装包：只保留当前待安装 / 正在下载的文件，其余全部删除。 */
    private fun cleanupOldPackages(context: Context) {
        val app = context.applicationContext
        val dir = app.getExternalFilesDir("updates") ?: File(app.filesDir, "updates")
        val keep = mutableSetOf<String>()
        pendingInstallPath.value?.let { keep.add(File(it).name) }
        activeUpdate.value?.let {
            val name = "xaut-jwgl-v${it.version}.apk"
            keep.add(name)
            keep.add("$name.parts")
        }
        dir.listFiles()?.forEach { f ->
            if (f.isFile && (f.name.endsWith(".apk") || f.name.endsWith(".parts")) && f.name !in keep) {
                runCatching { f.delete() }
            }
        }
    }

    fun saveActive(context: Context, update: UpdateInfo) {
        init(context)
        activeUpdate.value = update
        prefs?.edit()?.putString(KEY_ACTIVE, updateToJson(update).toString())?.apply()
    }

    fun clearActive(context: Context) {
        init(context)
        activeUpdate.value = null
        prefs?.edit()?.remove(KEY_ACTIVE)?.apply()
    }

    fun setPendingInstall(context: Context, path: String) {
        init(context)
        pendingInstallPath.value = path
        prefs?.edit()?.putString(KEY_PENDING, path)?.apply()
    }

    fun consumePendingInstall(context: Context) {
        init(context)
        pendingInstallPath.value = null
        prefs?.edit()?.remove(KEY_PENDING)?.apply()
    }

    fun emit(event: Event) {
        _events.tryEmit(event)
    }

    private fun updateToJson(u: UpdateInfo): JSONObject = JSONObject().apply {
        put("version", u.version)
        put("tag", u.tag)
        put("notes", u.notes)
        put("downloadUrl", u.downloadUrl)
        put("htmlUrl", u.htmlUrl)
        put("size", u.size)
        put("sha256", u.sha256)
    }

    private fun parseUpdate(o: JSONObject): UpdateInfo = UpdateInfo(
        version = o.optString("version"),
        tag = o.optString("tag"),
        notes = o.optString("notes"),
        downloadUrl = o.optString("downloadUrl"),
        htmlUrl = o.optString("htmlUrl"),
        size = o.optLong("size", 0L),
        sha256 = o.optString("sha256"),
    )
}
