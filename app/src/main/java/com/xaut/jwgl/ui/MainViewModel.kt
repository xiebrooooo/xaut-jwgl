package com.xaut.jwgl.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xaut.jwgl.App
import com.xaut.jwgl.data.Grade
import com.xaut.jwgl.data.GradeSummary
import com.xaut.jwgl.data.JwglException
import com.xaut.jwgl.data.SessionExpiredException
import com.xaut.jwgl.data.UpdateInfo
import com.xaut.jwgl.data.UpdateTaskStore
import com.xaut.jwgl.update.UpdateDownloadService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 界面当前处于哪个阶段。 */
enum class Screen { Login, Main }

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as App).repository

    val courses: StateFlow<List<com.xaut.jwgl.data.Course>> = repo.courses
    val grades: StateFlow<List<Grade>> = repo.grades
    val gradeSummary: StateFlow<GradeSummary?> = repo.gradeSummary
    val exams: StateFlow<List<com.xaut.jwgl.data.Exam>> = repo.exams
    val studentName: StateFlow<String> = repo.studentName
    val semester: StateFlow<String> = repo.semester
    val semesterOptions: StateFlow<List<String>> = repo.semesterOptions
    val lastSync: StateFlow<Long> = repo.lastSync
    val startDate: StateFlow<LocalDate?> = repo.startDate
    val autoRefreshOnOpen: StateFlow<Boolean> = repo.autoRefreshOnOpen
    val themeMode: StateFlow<Int> = repo.themeMode

    var screen by mutableStateOf(Screen.Login)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)

    /** 检查更新中 / 发现的新版本 */
    var checkingUpdate by mutableStateOf(false)
        private set
    var availableUpdate by mutableStateOf<UpdateInfo?>(null)
        private set

    /** 应用内下载进度（0..1）、是否下载中、下载完成待安装的 APK 路径 */
    val updateProgress = MutableStateFlow(0f)
    var updateDownloading by mutableStateOf(false)
        private set
    var pendingInstallPath by mutableStateOf<String?>(null)
        private set

    /** 预填上次登录的学号和密码（加密保存在本机），方便直接再登录。 */
    var prefilledAccount by mutableStateOf("")
        private set
    var prefilledPassword by mutableStateOf("")
        private set

    init {
        UpdateTaskStore.init(application)
        // 从后台服务/落盘状态恢复下载进度与待安装包（切后台、Activity 重建都不重置）
        updateDownloading = UpdateTaskStore.downloading.value
        updateProgress.value = UpdateTaskStore.progress.value
        pendingInstallPath = UpdateTaskStore.pendingInstallPath.value
        if (updateDownloading) availableUpdate = UpdateTaskStore.activeUpdate.value

        viewModelScope.launch {
            UpdateTaskStore.downloading.collect { downloading ->
                updateDownloading = downloading
                if (downloading) {
                    UpdateTaskStore.activeUpdate.value?.let { availableUpdate = it }
                }
            }
        }
        viewModelScope.launch {
            UpdateTaskStore.progress.collect { updateProgress.value = it }
        }
        viewModelScope.launch {
            UpdateTaskStore.pendingInstallPath.collect { pendingInstallPath = it }
        }
        viewModelScope.launch {
            UpdateTaskStore.events.collect { event ->
                when (event) {
                    is UpdateTaskStore.Event.Completed -> {
                        availableUpdate = null
                        message = "安装包已保存到 updates/${event.fileName}（应用专属目录）"
                    }
                    is UpdateTaskStore.Event.Failed -> {
                        message = "下载失败：${event.message}"
                    }
                    UpdateTaskStore.Event.Cancelled -> {
                        message = "已取消下载"
                    }
                }
            }
        }

        prefilledAccount = repo.savedAccount().orEmpty()
        prefilledPassword = repo.savedPassword().orEmpty()
        viewModelScope.launch {
            repo.loadCached()
            if (repo.hasSavedAccount()) {
                screen = Screen.Main
                // 按设置决定：打开时自动刷新，还是只用缓存、等手动点刷新
                if (repo.autoRefreshOnOpen.value) bootstrap() else loading = false
            }
        }
    }

    /** 启动时的刷新：带重新登录，失败时退回登录页。 */
    private fun bootstrap() {
        loading = true
        viewModelScope.launch {
            repo.bootstrap().fold(
                onSuccess = { loading = false; message = "已更新" },
                onFailure = { e ->
                    loading = false
                    if (e.isNeedRelogin() || repo.savedAccount() == null) {
                        repo.clearSession()
                        screen = Screen.Login
                        error = if (e is SessionExpiredException) "登录已过期，请重新登录" else friendly(e)
                    } else {
                        message = friendly(e)
                    }
                },
            )
        }
    }

    fun login(account: String, password: String) {
        loading = true
        error = null
        viewModelScope.launch {
            repo.login(account.trim(), password).fold(
                onSuccess = {
                    prefilledAccount = account.trim()
                    prefilledPassword = password
                    screen = Screen.Main
                    loading = false
                    refresh()
                },
                onFailure = { e ->
                    loading = false
                    error = friendly(e)
                },
            )
        }
    }

    fun refresh() {
        if (loading) return
        loading = true
        viewModelScope.launch {
            repo.refresh().fold(
                onSuccess = { loading = false; message = "已更新" },
                onFailure = { e ->
                    loading = false
                    if (e.isNeedRelogin()) {
                        // 会话过期：只清会话，保留记住的账号密码，登录页会预填
                        repo.clearSession()
                        screen = Screen.Login
                        error = if (e is SessionExpiredException) "登录已过期，请重新登录" else friendly(e)
                    } else {
                        message = friendly(e)
                    }
                },
            )
        }
    }

    fun setAutoRefreshOnOpen(enabled: Boolean) {
        repo.setAutoRefreshOnOpen(enabled)
    }

    fun setThemeMode(mode: Int) {
        repo.setThemeMode(mode)
    }

    /**
     * 从 GitHub Releases 检查更新。
     * @param silent 启动时自动检查：没有新版本或失败时都不弹提示，只在有新版时弹更新弹窗。
     */
    fun checkUpdate(currentVersion: String, silent: Boolean = false) {
        if (checkingUpdate || updateDownloading || availableUpdate != null) return
        checkingUpdate = true
        viewModelScope.launch {
            repo.checkForUpdate(currentVersion).fold(
                onSuccess = { info ->
                    checkingUpdate = false
                    if (info != null) {
                        updateProgress.value = 0f
                        availableUpdate = info
                    } else if (!silent) {
                        message = "已是最新版本 v$currentVersion"
                    }
                },
                onFailure = { e ->
                    checkingUpdate = false
                    if (!silent) {
                        message = when (e) {
                            is JwglException -> "检查更新失败：${e.message}"
                            is java.net.UnknownHostException, is java.net.ConnectException -> "连不上 GitHub，请检查网络"
                            is java.net.SocketTimeoutException -> "检查更新超时，请稍后重试"
                            else -> "检查更新失败：${e.javaClass.simpleName}"
                        }
                    }
                },
            )
        }
    }

    /** 应用内下载更新：交给前台服务执行，切到后台/划掉界面也能继续并保留进度。 */
    fun startUpdateDownload(update: UpdateInfo) {
        if (UpdateTaskStore.downloading.value || updateDownloading) return
        val app = getApplication<Application>()
        UpdateTaskStore.saveActive(app, update)
        availableUpdate = update
        updateDownloading = true
        updateProgress.value = 0f
        UpdateTaskStore.downloading.value = true
        UpdateTaskStore.progress.value = 0f
        runCatching { UpdateDownloadService.start(app) }.onFailure { e ->
            UpdateTaskStore.downloading.value = false
            updateDownloading = false
            UpdateTaskStore.clearActive(app)
            message = "下载失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun cancelUpdateDownload() {
        val app = getApplication<Application>()
        UpdateDownloadService.cancel(app)
    }

    fun dismissUpdate() {
        if (updateDownloading) return
        availableUpdate = null
    }

    fun consumePendingInstall() {
        UpdateTaskStore.consumePendingInstall(getApplication())
    }

    fun notifyInstallPermission() {
        message = "请允许安装未知应用，返回后会自动继续安装"
    }

    fun logout() {
        viewModelScope.launch {
            repo.logout()
            repo.clearLocal()
            // 退出 = 清除本机保存的学号密码，和确认对话框的文案保持一致
            prefilledAccount = ""
            prefilledPassword = ""
            error = null
            screen = Screen.Login
            loading = false
            message = null
        }
    }

    fun setStartDate(date: LocalDate) {
        viewModelScope.launch { repo.setStartDate(date) }
    }

    /** 切换要查看的学期（只影响课表和考试，成绩本来包含全部学期）。 */
    fun selectSemester(sem: String) {
        if (sem == repo.semester.value || loading) return
        loading = true
        viewModelScope.launch {
            repo.selectSemester(sem).fold(
                onSuccess = { loading = false; message = "已切换到 $sem" },
                onFailure = { e ->
                    loading = false
                    if (e.isNeedRelogin()) {
                        repo.clearSession()
                        screen = Screen.Login
                        error = if (e is SessionExpiredException) "登录已过期，请重新登录" else friendly(e)
                    } else {
                        message = friendly(e)
                    }
                },
            )
        }
    }

    /** 需要重新登录的情况：会话过期，或本机保存的学号密码已经不对。 */
    private fun Throwable.isNeedRelogin(): Boolean =
        this is SessionExpiredException ||
            (this is JwglException && (message?.contains("密码") == true || message?.contains("学号") == true))

    fun currentWeek(): Int = repo.currentWeek()

    fun dismissMessage() {
        message = null
    }

    fun dismissError() {
        error = null
    }

    /** 把异常翻译成给用户看的一句话。 */
    private fun friendly(e: Throwable): String = when (e) {
        is JwglException -> e.message ?: "操作失败"
        is java.net.UnknownHostException, is java.net.ConnectException -> "连不上教务系统，请检查网络或是否在校园网"
        is java.net.SocketTimeoutException -> "教务系统响应超时，请稍后重试"
        else -> "出错了：${e.javaClass.simpleName}"
    }
}
