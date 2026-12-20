package com.xaut.jwgl.data

import org.jsoup.Jsoup

/** 把教务系统的 HTML 解析成结构化数据。全部是纯函数，方便单测。 */
object JwglParser {

    /** 周课表里每个格子 div 的 id 形如 `{uuid}-{周几}-{第几大节}`。 */
    private val CELL_ID = Regex("""^([0-9A-Fa-f]{32})-(\d)-(\d+)$""")

    /** 「10-12(周)」这样的周次区间。 */
    private val WEEK_RANGE = Regex("""(\d+)\s*-\s*(\d+)\s*\(周\)""")

    /** 「8(周)」单个周次。 */
    private val WEEK_SINGLE = Regex("""(\d+)\s*\(周\)""")

    /** 「10-12(周)[01-02-03-04节]」里括号内的节次列表。 */
    private val PERIOD_LIST = Regex("""\[([0-9\-]+)节]""")

    /** 「2026-12-16 16:10-18:10」，分隔符可能是 - 或 ~。 */
    private val EXAM_TIME = Regex("""(\d{4}-\d{2}-\d{2})\s+(\d{2}:\d{2})\s*[-~]\s*(\d{2}:\d{2})""")

    /**
     * 解析学期理论课表页。
     *
     * 页面结构（2026-12 实测）：表格里每个格子下挂 3 个 div，id 为 `{格子id}-{周几}-{序号}`：
     * - `-1` class=kbcontent1，精简版（课程名 / 周次 / 教室）
     * - `-2` class=kbcontent，完整版，8 个 `<font>`：课程名、教师、周次节次、楼栋、教室、通知单编号、班级、备注
     * - `-4` class=kbcontent，空占位
     * 没课的格子这 3 个 div 里都没有 font，所以「kbcontent 且 font≥5」就等于一门课的一个时间段。
     *
     * 注意 id 里的 32 位串是「格子」的 id，不是课程的 id：同一前缀配不同周几是不同的课。
     * 因此 Course.id 不能用它，改用「课程名+教师」生成，保证同一门课跨格子 id 一致。
     */
    fun parseTimetable(html: String, semester: String): List<Course> {
        val doc = Jsoup.parse(html)
        val out = ArrayList<Course>()

        for (cell in doc.select("div.kbcontent")) {
            val id = cell.id()
            val m = CELL_ID.matchEntire(id) ?: continue
            val weekday = m.groupValues[2].toInt()

            // 过滤掉空格子和末尾的「群号：」「链接：」「备注：」这类悬浮信息，避免它们被当成班级等字段
            val fonts = cell.select("font").map { it.text().trim() }
                .filter { it.isNotEmpty() && !it.startsWith("群号") && !it.startsWith("链接") && !it.startsWith("备注") }
            if (fonts.size < 5) continue
            if (fonts[0].startsWith("群号")) continue

            val weekText = fonts[2]
            // 节次来自「10-12(周)[01-02-03-04节]」里的方括号，这是唯一可靠来源
            // （第六大节是 11-12-13 三个小节，按大节序号推会错）
            val periods = PERIOD_LIST.find(weekText)?.groupValues?.get(1)
            val nums = periods?.split('-')?.mapNotNull { it.toIntOrNull() } ?: emptyList()
            val startPeriod = nums.minOrNull() ?: continue
            val endPeriod = nums.maxOrNull() ?: startPeriod

            val name = fonts[0]
            val teacher = fonts[1]
            out.add(
                Course(
                    id = courseId(name, teacher),
                    name = name,
                    teacher = teacher,
                    campus = fonts[3].removePrefix("【").removeSuffix("】"),
                    room = fonts[4],
                    weeks = parseWeeks(weekText),
                    slot = CourseSlot(weekday, startPeriod, endPeriod),
                    className = fonts.getOrNull(6)?.removePrefix("班级：") ?: "",
                    noticeNo = fonts.getOrNull(5)?.removePrefix("通知单编号：") ?: "",
                    semester = semester,
                )
            )
        }
        // 页面会把同一门课在同一格子里渲染多遍（不同 div 前缀、内容完全相同），按
        // (课程, 教师, 周几, 节次, 周次) 去重；周次不同的（如工程训练周二 7-15 / 周六 11-14）必须保留。
        return out.distinctBy { listOf(it.id, it.slot.weekday, it.slot.startPeriod, it.slot.endPeriod, it.weeks) }
    }

    /** 课程稳定 id：同一门课在不同格子里 id 相同，用于跨格子统一取色。 */
    fun courseId(name: String, teacher: String): String = "$name|$teacher"

    /** 解析「10-12(周)[01-02节]」里的周次部分，返回升序周次列表。 */
    fun parseWeeks(text: String): List<Int> {
        val m = WEEK_RANGE.find(text)
        if (m != null) {
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            return if (a <= b) (a..b).toList() else emptyList()
        }
        return WEEK_SINGLE.findAll(text).map { it.groupValues[1].toInt() }.toList()
    }

    /**
     * 解析页面里的学年学期下拉，返回 (全部选项, 当前选中的)。
     *
     * 注意两个页面的排序不同：课表页正序且带 selected；考试页倒序且不一定带 selected。
     * 所以「当前学期」优先取 selected，没有就取第一个。
     */
    fun parseSemesterOptions(html: String): List<String> {
        val doc = Jsoup.parse(html)
        return doc.select("select[name=xnxq01id] option, select[name=xnxqid] option")
            .map { it.attr("value").trim() }
            .filter { it.matches(Regex("""\d{4}-\d{4}-\d""")) }
    }

    /** 当前选中的学期：优先 selected，没有则取第一个。 */
    fun parseSelectedSemester(html: String): String? {
        val doc = Jsoup.parse(html)
        val opts = doc.select("select[name=xnxq01id] option, select[name=xnxqid] option")
        opts.firstOrNull { it.hasAttr("selected") }?.let { return it.attr("value").trim() }
        return opts.firstOrNull()?.attr("value")?.trim()
    }

    /** 解析「我的考试」列表页。 */
    fun parseExams(html: String, semester: String): List<Exam> {
        val doc = Jsoup.parse(html)
        val out = ArrayList<Exam>()
        for (row in doc.select("table tr")) {
            val cells = row.select("td").map { it.text().trim() }
            if (cells.size < 10) continue

            // 列序：序号、校区、考试校区、考试场次、课程编号、课程名称、授课教师、考试时间、考场、座位号
            val time = EXAM_TIME.find(cells.getOrNull(7) ?: "") ?: continue
            val date = time.groupValues[1]
            out.add(
                Exam(
                    name = cells[5],
                    teacher = cells[6],
                    campus = cells[2].ifEmpty { cells[1] },
                    room = cells[8],
                    seat = cells[9],
                    start = "$date ${time.groupValues[2]}",
                    end = "$date ${time.groupValues[3]}",
                    semester = semester,
                )
            )
        }
        return out
    }

    /** 解析学生个人考试成绩页。 */
    fun parseGrades(html: String): List<Grade> {
        val doc = Jsoup.parse(html)
        val out = ArrayList<Grade>()
        for (row in doc.select("table tr")) {
            val cells = row.select("td").map { it.text().trim() }
            // 列序：序号、开课学期、课程编号、课程名称、成绩、成绩标识、学分、总学时、绩点、
            //       补重学期、考核方式、考试性质、课程性质、课程属性、通选课类别
            if (cells.size < 14) continue
            if (cells[1].length < 6) continue
            out.add(
                Grade(
                    semester = cells[1],
                    courseCode = cells[2],
                    name = cells[3],
                    score = cells[4],
                    credit = cells[6],
                    gp = cells[8],
                    method = cells[10],
                    property = cells[12],
                    category = cells[13],
                )
            )
        }
        return out
    }

    /**
     * 解析成绩页顶部的汇总：`所修门数:33 所得总学分:62.5 平均学分绩点:2.13 平均成绩:73.61`。
     * 这是教务系统算好的数字，直接取用；四项里缺任何一项都返回 null，界面退回「暂无」。
     */
    fun parseGradeSummary(html: String): GradeSummary? {
        val text = Jsoup.parse(html).text()
        fun pick(label: String): String? =
            Regex("""$label[:：]\s*([\d.]+)""").find(text)?.groupValues?.get(1)

        return GradeSummary(
            courseCount = pick("所修门数") ?: return null,
            totalCredit = pick("所得总学分") ?: return null,
            avgGpa = pick("平均学分绩点") ?: return null,
            avgScore = pick("平均成绩") ?: return null,
        )
    }

    /**
     * 从个人信息页解析学生姓名。
     *
     * 页面里的写法是 `<div class="myInfo-main-detail"><div><h4>姓名-学号</h4>`（2026-12 实测）。
     * 用学号做锚点：找以 `-学号` 结尾的 h4，取前面的部分，这样不依赖姓名具体是哪几个字。
     */
    fun parseStudentName(html: String, account: String): String {
        val doc = Jsoup.parse(html)
        for (h in doc.select("div.myInfo-main-detail h4")) {
            val t = h.text().trim()
            val suffix = "-$account"
            if (t.endsWith(suffix)) return t.removeSuffix(suffix).trim()
        }
        return ""
    }
}
