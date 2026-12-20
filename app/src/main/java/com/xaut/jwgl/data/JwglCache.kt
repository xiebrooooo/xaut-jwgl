package com.xaut.jwgl.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地缓存（JSON，SharedPreferences 存字符串）。
 *
 * 数据量很小（一学期十几条排课、几十条成绩、几条考试），没必要为它引入 Room/KSP。
 * 缓存不涉及凭据；凭据由 [CredentialStore] 单独加密保存。
 */
class JwglCache(context: Context) {

    private val prefs = context.getSharedPreferences("jwgl_cache", Context.MODE_PRIVATE)
    // 设置单独存，退出登录清缓存时不丢
    private val settings = context.getSharedPreferences("jwgl_settings", Context.MODE_PRIVATE)

    fun autoRefreshOnOpen(): Boolean = settings.getBoolean("auto_refresh_on_open", true)
    fun putAutoRefreshOnOpen(enabled: Boolean) = settings.edit().putBoolean("auto_refresh_on_open", enabled).apply()

    /** 外观模式：0 跟随系统，1 浅色，2 深色。 */
    fun themeMode(): Int = settings.getInt("theme_mode", 0)
    fun putThemeMode(mode: Int) = settings.edit().putInt("theme_mode", mode).apply()

    fun studentName(): String = prefs.getString("student_name", "").orEmpty()
    fun semester(): String = prefs.getString("semester", "").orEmpty()
    fun semesterOptions(): List<String> = prefs.getString("semester_options", "")
        .orEmpty().split(",").filter { it.isNotBlank() }
    fun lastSync(): Long = prefs.getLong("last_sync", 0L)
    fun startDate(): String? = prefs.getString("start_date", null)

    fun gradeSummary(): GradeSummary? {
        val raw = prefs.getString("grade_summary", null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            GradeSummary(
                courseCount = o.optString("courseCount"),
                totalCredit = o.optString("totalCredit"),
                avgGpa = o.optString("avgGpa"),
                avgScore = o.optString("avgScore"),
            )
        }.getOrNull()
    }

    fun courses(): List<Course> = runCatching {
        val arr = JSONArray(prefs.getString("courses", "[]"))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val weeksArr = o.optJSONArray("weeks")
            Course(
                id = o.optString("id"),
                name = o.optString("name"),
                teacher = o.optString("teacher"),
                campus = o.optString("campus"),
                room = o.optString("room"),
                weeks = buildList {
                    if (weeksArr != null) for (j in 0 until weeksArr.length()) add(weeksArr.getInt(j))
                },
                slot = CourseSlot(
                    weekday = o.optInt("weekday"),
                    startPeriod = o.optInt("startPeriod"),
                    endPeriod = o.optInt("endPeriod"),
                ),
                className = o.optString("className"),
                noticeNo = o.optString("noticeNo"),
                semester = o.optString("semester"),
            )
        }
    }.getOrDefault(emptyList())

    fun grades(): List<Grade> = runCatching {
        val arr = JSONArray(prefs.getString("grades", "[]"))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Grade(
                semester = o.optString("semester"),
                courseCode = o.optString("courseCode"),
                name = o.optString("name"),
                score = o.optString("score"),
                credit = o.optString("credit"),
                gp = o.optString("gp"),
                method = o.optString("method"),
                property = o.optString("property"),
                category = o.optString("category"),
            )
        }
    }.getOrDefault(emptyList())

    fun exams(): List<Exam> = runCatching {
        val arr = JSONArray(prefs.getString("exams", "[]"))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Exam(
                name = o.optString("name"),
                teacher = o.optString("teacher"),
                campus = o.optString("campus"),
                room = o.optString("room"),
                seat = o.optString("seat"),
                start = o.optString("start"),
                end = o.optString("end"),
                semester = o.optString("semester"),
            )
        }
    }.getOrDefault(emptyList())

    // ---- 写入 ----

    fun putStudentName(name: String) = prefs.edit().putString("student_name", name).apply()
    fun putSemester(sem: String) = prefs.edit().putString("semester", sem).apply()
    fun putSemesterOptions(options: List<String>) =
        prefs.edit().putString("semester_options", options.joinToString(",")).apply()
    fun putLastSync(t: Long) = prefs.edit().putLong("last_sync", t).apply()
    fun putStartDate(iso: String) = prefs.edit().putString("start_date", iso).apply()

    fun putGradeSummary(s: GradeSummary?) {
        val e = prefs.edit()
        if (s == null) e.remove("grade_summary") else e.putString(
            "grade_summary",
            JSONObject()
                .put("courseCount", s.courseCount)
                .put("totalCredit", s.totalCredit)
                .put("avgGpa", s.avgGpa)
                .put("avgScore", s.avgScore)
                .toString(),
        )
        e.apply()
    }

    fun putCourses(list: List<Course>) {
        val arr = JSONArray()
        for (c in list) {
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("teacher", c.teacher)
                    .put("campus", c.campus)
                    .put("room", c.room)
                    .put("weeks", JSONArray(c.weeks))
                    .put("weekday", c.slot.weekday)
                    .put("startPeriod", c.slot.startPeriod)
                    .put("endPeriod", c.slot.endPeriod)
                    .put("className", c.className)
                    .put("noticeNo", c.noticeNo)
                    .put("semester", c.semester)
            )
        }
        prefs.edit().putString("courses", arr.toString()).apply()
    }

    fun putGrades(list: List<Grade>) {
        val arr = JSONArray()
        for (g in list) {
            arr.put(
                JSONObject()
                    .put("semester", g.semester)
                    .put("courseCode", g.courseCode)
                    .put("name", g.name)
                    .put("score", g.score)
                    .put("credit", g.credit)
                    .put("gp", g.gp)
                    .put("method", g.method)
                    .put("property", g.property)
                    .put("category", g.category)
            )
        }
        prefs.edit().putString("grades", arr.toString()).apply()
    }

    fun putExams(list: List<Exam>) {
        val arr = JSONArray()
        for (e in list) {
            arr.put(
                JSONObject()
                    .put("name", e.name)
                    .put("teacher", e.teacher)
                    .put("campus", e.campus)
                    .put("room", e.room)
                    .put("seat", e.seat)
                    .put("start", e.start)
                    .put("end", e.end)
                    .put("semester", e.semester)
            )
        }
        prefs.edit().putString("exams", arr.toString()).apply()
    }

    fun clear() = prefs.edit().clear().apply()
}
