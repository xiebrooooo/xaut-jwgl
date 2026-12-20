package com.xaut.jwgl.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 登录或同步过程中可预期的失败，带上给用户看的原因。 */
open class JwglException(message: String) : Exception(message)

/**
 * 教务系统客户端。
 *
 * 登录流程（2026-12 实测，强智「教学一体化服务平台」）：
 * 1. GET /Logon.do?method=logon&flag=sess  → 返回 `scode#sxh`，同时下发 cookie
 * 2. 按 sxh 每一位的数字 n，从 scode 头部取 n 个字符，交错插入到 `账号%%%密码` 的每个字符之后，得到 encoded
 * 3. POST /Logon.do?method=logon，body: userAccount、encoded（密码字段留空）
 * 4. 成功后 302 跳到 /jsxsd/framework/xsMain_10700.htmlx，之后所有学生功能都在 /jsxsd/ 下
 *
 * 这套流程不需要验证码。
 */
class JwglClient(store: CredentialStore) {

    private val cookieStore = PersistentCookieJar(store)
    private val client = OkHttpClient.Builder()
        .cookieJar(cookieStore)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            // 强智页面会按 UA 判断浏览器，给一个常规 Chrome 的 UA
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36")
                    .build()
            )
        }
        .build()

    /** 当前是否持有登录态。 */
    val isLoggedIn: Boolean get() = cookieStore.hasSession()

    /** 用学号和密码登录。成功返回学生姓名（可能为空，框架页不一定能解析到）。 */
    suspend fun login(account: String, password: String): String = withContext(Dispatchers.IO) {
        cookieStore.clear()

        // 第 1 步：取 sess。scode 和 sxh 必须与这次请求下发的 cookie 配套使用。
        val sessResp = execute(Request.Builder().url("$BASE/Logon.do?method=logon&flag=sess").build())
        val sess = sessResp.body?.string()?.trim().orEmpty()
        val parts = sess.split("#")
        if (parts.size != 2) {
            throw JwglException("教务系统返回了无法识别的登录凭证，请稍后重试")
        }
        val scode = parts[0]
        val sxh = parts[1]

        // 第 2 步：按 sxh 交错拼接
        val encoded = encode(account, password, scode, sxh)

        // 第 3 步：提交登录
        val form = FormBody.Builder()
            .add("userAccount", account)
            .add("encoded", encoded)
            .build()
        val loginResp = execute(Request.Builder().url("$BASE/Logon.do?method=logon").post(form).build())
        val body = loginResp.body?.string().orEmpty()

        // 登录成功是 302 且被自动跟随到 xsMain；失败会回到登录页并在页面里给出提示
        if (loginResp.request.url.encodedPath.contains("Logon.do") || body.contains("id=\"loginForm\"")) {
            val reason = when {
                body.contains("密码错误") || body.contains("用户名或密码") -> "学号或密码不正确"
                body.contains("验证码") -> "教务系统要求输入验证码，暂时无法自动登录"
                body.contains("不存在") -> "该学号在教务系统中不存在"
                else -> "登录失败，请检查学号和密码"
            }
            cookieStore.clear()
            throw JwglException(reason)
        }

        // 第 4 步：拿个人信息页取姓名，同时确认会话有效
        fetchStudentName(account)
    }

    /** 退出登录并清掉本地会话。 */
    fun logout() {
        cookieStore.clear()
    }

    /** 学生姓名，取自个人信息页的「姓名-学号」。取不到时返回空串。 */
    suspend fun fetchStudentName(account: String): String = withContext(Dispatchers.IO) {
        val html = fetch("$BASE/jsxsd/framework/xsdPerson_10700.htmlx")
        ensureLoggedIn(html)
        JwglParser.parseStudentName(html, account)
    }

    /** 课表。semester 形如 2026-2027-1；传 null 则取系统默认（当前学期）。 */
    suspend fun fetchTimetable(semester: String?): List<Course> = withContext(Dispatchers.IO) {
        val url = StringBuilder("$BASE/jsxsd/xskb/xskb_list.do")
        if (semester != null) url.append("?xnxq01id=").append(semester)
        val html = fetch(url.toString())
        ensureLoggedIn(html)
        JwglParser.parseTimetable(html, semester.orEmpty())
    }

    /** 考试安排。需要先 GET 查询页再 POST 学期，直接 GET 列表页拿不到当前学期数据。 */
    suspend fun fetchExams(semester: String): List<Exam> = withContext(Dispatchers.IO) {
        fetch("$BASE/jsxsd/xsks/xsksap_query")
        val form = FormBody.Builder().add("xnxqid", semester).build()
        val html = execute(Request.Builder().url("$BASE/jsxsd/xsks/xsksap_list").post(form).build())
            .body?.string().orEmpty()
        ensureLoggedIn(html)
        JwglParser.parseExams(html, semester)
    }

    /** 全部学期的成绩，以及教务系统自己给出的汇总数字。 */
    suspend fun fetchGrades(): Pair<List<Grade>, GradeSummary?> = withContext(Dispatchers.IO) {
        val html = fetch("$BASE/jsxsd/kscj/cjcx_list")
        ensureLoggedIn(html)
        JwglParser.parseGrades(html) to JwglParser.parseGradeSummary(html)
    }

    /** 查询页里的学年学期下拉。返回 (全部选项, 当前选中的学期)。 */
    suspend fun fetchSemesters(): Pair<List<String>, String?> = withContext(Dispatchers.IO) {
        val html = fetch("$BASE/jsxsd/xsks/xsksap_query")
        ensureLoggedIn(html)
        JwglParser.parseSemesterOptions(html) to JwglParser.parseSelectedSemester(html)
    }

    // ---- 内部 ----

    private fun fetch(url: String): String = execute(Request.Builder().url(url).build()).body?.string().orEmpty()

    private fun execute(request: Request): okhttp3.Response {
        val resp = client.newCall(request).execute()
        if (!resp.isSuccessful) {
            resp.close()
            throw JwglException("教务系统返回了异常状态（HTTP ${resp.code}）")
        }
        return resp
    }

    /** 页面一旦回到登录页，说明会话失效，需要重新登录。 */
    private fun ensureLoggedIn(html: String) {
        if (html.contains("id=\"loginForm\"") || html.contains("用户没有登录")) {
            cookieStore.clear()
            throw SessionExpiredException()
        }
    }

    companion object {
        const val BASE = "http://jwgl.xaut.edu.cn"

        /**
         * 复刻登录页的 loginajax() 逻辑：
         * ```
         * code = 账号 + "%%%" + 密码
         * for i in 0..19:  encoded += code[i] + scode[0..sxh[i]]; scode = scode[sxh[i]..]
         * for i in 20..:   encoded += 剩余 code
         * ```
         */
        fun encode(account: String, password: String, scode: String, sxh: String): String {
            val code = account + "%%%" + password
            val sb = StringBuilder()
            var rest = scode
            for (i in code.indices) {
                if (i < 20) {
                    val n = sxh[i].digitToIntOrNull() ?: 0
                    sb.append(code[i])
                    if (n in 0..rest.length) {
                        sb.append(rest, 0, n)
                        rest = rest.substring(n)
                    }
                } else {
                    sb.append(code, i, code.length)
                    break
                }
            }
            return sb.toString()
        }
    }
}

/** 会话失效，界面层据此跳回登录。 */
class SessionExpiredException : JwglException("登录已过期，请重新登录")

/**
 * 极简 cookie 管理：只认教务系统的会话 cookie，并通过 [CredentialStore] 跨进程存活。
 * 两个 cookie 都要带：bzb_njw 是会话凭证，X-LB 是负载均衡粘性路由，
 * 少了 X-LB 下一次请求可能落到另一台后端，会话就对不上。
 */
class PersistentCookieJar(private val store: CredentialStore) : CookieJar {
    private val map = LinkedHashMap<String, Cookie>()

    init {
        // 从上次保存的会话恢复
        for (c in store.loadSession()) map[c.name] = c
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (c in cookies) {
            if (c.value.isEmpty() || c.expiresAt < System.currentTimeMillis()) {
                map.remove(c.name)
            } else {
                map[c.name] = c
            }
        }
        store.saveSession(map.values.toList())
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        map.values.filter { it.matches(url) && it.expiresAt > System.currentTimeMillis() }

    @Synchronized
    fun hasSession(): Boolean = map["bzb_njw"]?.let { it.expiresAt > System.currentTimeMillis() } == true

    @Synchronized
    fun clear() {
        map.clear()
        store.clearSession()
    }
}
