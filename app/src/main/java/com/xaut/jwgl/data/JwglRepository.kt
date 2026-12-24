package com.xaut.jwgl.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 数据仓库：网络 → 解析 → 本地 JSON 缓存 → 暴露 StateFlow。
 *
 * 刷新策略（按约定）：只在打开时刷新。界面先读缓存，后台拉新数据后无缝替换。
 */
class JwglRepository(private val context: Context) {

    private val cache = JwglCache(context)
    private val store = CredentialStore(context)
    val client = JwglClient(store)
    private val updater = GitHubUpdater()
    private val updateDownloader = UpdateDownloader()
    private val refreshMutex = Mutex()

    // ---- 对外状态 ----

    private val _courses = MutableStateFlow<List<Course>>(emptyList())
    val courses: StateFlow<List<Course>> = _courses

    private val _grades = MutableStateFlow<List<Grade>>(emptyList())
    val grades: StateFlow<List<Grade>> = _grades

    /** 教务系统给出的成绩汇总；没取到时为 null。 */
    private val _gradeSummary = MutableStateFlow<GradeSummary?>(null)
    val gradeSummary: StateFlow<GradeSummary?> = _gradeSummary

    private val _exams = MutableStateFlow<List<Exam>>(emptyList())
    val exams: StateFlow<List<Exam>> = _exams

    private val _studentName = MutableStateFlow("")
    val studentName: StateFlow<String> = _studentName

    private val _semester = MutableStateFlow("")
    val semester: StateFlow<String> = _semester

    private val _semesterOptions = MutableStateFlow<List<String>>(emptyList())
    val semesterOptions: StateFlow<List<String>> = _semesterOptions

    private val _lastSync = MutableStateFlow(0L)
    val lastSync: StateFlow<Long> = _lastSync

    private val _startDate = MutableStateFlow<LocalDate?>(null)
    val startDate: StateFlow<LocalDate?> = _startDate

    /** 打开应用时是否自动刷新；false 时只在手动点「立即刷新」时联网。 */
    private val _autoRefreshOnOpen = MutableStateFlow(true)
    val autoRefreshOnOpen: StateFlow<Boolean> = _autoRefreshOnOpen

    /** 外观模式：0 跟随系统，1 浅色，2 深色。 */
    private val _themeMode = MutableStateFlow(0)
    val themeMode: StateFlow<Int> = _themeMode

    fun savedAccount(): String? = store.account()
    fun savedPassword(): String? = store.password()
    fun hasSavedAccount(): Boolean = store.hasAccount()

    /** 启动时加载本地缓存，界面可以先显示上次的数据。 */
    suspend fun loadCached() {
        _studentName.value = cache.studentName()
        _semester.value = cache.semester()
        _semesterOptions.value = cache.semesterOptions()
        _lastSync.value = cache.lastSync()
        _startDate.value = cache.startDate()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        _courses.value = cache.courses()
        _grades.value = cache.grades()
        _exams.value = cache.exams()
        _gradeSummary.value = cache.gradeSummary()
        _autoRefreshOnOpen.value = cache.autoRefreshOnOpen()
        _themeMode.value = cache.themeMode()
    }

    fun setAutoRefreshOnOpen(enabled: Boolean) {
        _autoRefreshOnOpen.value = enabled
        cache.putAutoRefreshOnOpen(enabled)
    }

    fun setThemeMode(mode: Int) {
        val m = mode.coerceIn(0, 2)
        _themeMode.value = m
        cache.putThemeMode(m)
    }

    /** 只清会话，不删本机保存的学号密码（会话过期时用，重新登录时还能自动填上）。 */
    fun clearSession() {
        client.logout()
    }

    // ---- 登录 ----

    suspend fun login(account: String, password: String): Result<Unit> = runCatching {
        val name = client.login(account, password)
        store.saveAccount(account, password)
        if (name.isNotBlank()) {
            _studentName.value = name
            cache.putStudentName(name)
        }
    }

    fun logout() {
        client.logout()
        store.clearAccount()
    }

    /** 清掉本地缓存（退出登录时用，避免下一个人看到数据）。 */
    suspend fun clearLocal() {
        cache.clear()
        _courses.value = emptyList()
        _grades.value = emptyList()
        _exams.value = emptyList()
        _startDate.value = null
        _semester.value = ""
        _semesterOptions.value = emptyList()
        _lastSync.value = 0L
        _studentName.value = ""
        _gradeSummary.value = null
    }

    suspend fun setStartDate(date: LocalDate) {
        _startDate.value = date
        cache.putStartDate(date.toString())
    }

    /** 当前是第几周。没设开学日期或还没开学时返回 0。 */
    fun currentWeek(): Int {
        val start = _startDate.value ?: return 0
        val days = ChronoUnit.DAYS.between(start, LocalDate.now())
        return if (days < 0) 0 else (days / 7 + 1).toInt()
    }

    // ---- 刷新 ----

    suspend fun refresh(): Result<Unit> = runCatching {
        refreshMutex.withLock {
            withAutoRelogin { refreshOnce() }
        }
    }

    private suspend fun refreshOnce() {
        val (options, selected) = client.fetchSemesters()
        val sem = selected ?: options.firstOrNull() ?: throw JwglException("无法确定当前学期")
        _semester.value = sem
        _semesterOptions.value = options
        cache.putSemester(sem)
        cache.putSemesterOptions(options)

        val courses = client.fetchTimetable(sem)
        val (grades, summary) = client.fetchGrades()
        val exams = client.fetchExams(sem)

        // 姓名在冷启动路径上可能缺失；每次刷新都顺带取一次。
        if (_studentName.value.isBlank()) {
            val account = store.account()
            if (account != null) {
                val name = runCatching { client.fetchStudentName(account) }.getOrDefault("")
                if (name.isNotBlank()) {
                    _studentName.value = name
                    cache.putStudentName(name)
                }
            }
        }

        cache.putCourses(courses)
        cache.putGrades(grades)
        cache.putExams(exams)
        cache.putGradeSummary(summary)

        _courses.value = courses
        _grades.value = grades
        _exams.value = exams
        _gradeSummary.value = summary
        val now = System.currentTimeMillis()
        _lastSync.value = now
        cache.putLastSync(now)
    }

    /** 切换学期：只重新拉该学期的课表和考试，成绩本身包含全部学期。 */
    suspend fun selectSemester(sem: String): Result<Unit> = runCatching {
        refreshMutex.withLock {
            withAutoRelogin { selectSemesterOnce(sem) }
        }
    }

    private suspend fun selectSemesterOnce(sem: String) {
        val courses = client.fetchTimetable(sem)
        val exams = client.fetchExams(sem)
        _semester.value = sem
        _courses.value = courses
        _exams.value = exams
        cache.putSemester(sem)
        cache.putCourses(courses)
        cache.putExams(exams)
    }

    /**
     * 启动时的刷新：有保存的凭据但会话已失效时，先重新登录再刷新。
     * 会话还有效就不重新登录，直接刷新。
     */
    suspend fun bootstrap(): Result<Unit> = refresh()

    /** 检查 GitHub Releases 是否有比当前版本更新的发布；没有则返回 null。 */
    suspend fun checkForUpdate(currentVersion: String): Result<UpdateInfo?> =
        updater.fetchLatest().map { info ->
            info?.takeIf { isNewerVersion(it.version, currentVersion) }
        }

    /** 应用内下载更新 APK：32 线程分段 + 镜像选源 + SHA-256 校验。 */
    suspend fun downloadUpdate(
        update: UpdateInfo,
        dest: java.io.File,
        onProgress: (Float) -> Unit,
    ): Result<java.io.File> = runCatching {
        updateDownloader.download(update, dest, onProgress)
    }

    /** 会话失效时用本机保存的账号密码自动重新登录。 */
    private suspend fun ensureSession() {
        if (client.isLoggedIn) return
        val account = store.account() ?: throw JwglException("未登录")
        val password = store.password() ?: throw JwglException("未登录")
        client.login(account, password)
    }

    /**
     * 带一次自动重登的执行：cookie 还在但服务端会话已过期时，页面会回到登录页并抛
     * SessionExpiredException；此时直接用本机保存的账号密码重新登录并重试一次，
     * 不把用户踢回登录页。只有保存的凭据确实失效时才向上抛出。
     */
    private suspend fun <T> withAutoRelogin(block: suspend () -> T): T {
        ensureSession()
        return try {
            block()
        } catch (e: SessionExpiredException) {
            val account = store.account() ?: throw e
            val password = store.password() ?: throw e
            client.login(account, password)
            block()
        }
    }
}
