package com.xaut.jwgl.data

/** 一节课在周课表里的位置：星期几（1-7）、起始节、结束节。 */
data class CourseSlot(
    val weekday: Int,
    val startPeriod: Int,
    val endPeriod: Int,
)

/** 一次完整的排课（一门课可能出现在多个格子，但共享同一组周次）。 */
data class Course(
    /**
     * 课程稳定 id，由「课程名|教师」生成（见 JwglParser.courseId）。
     * 不能用课表格子的 div id——那是格子 id，同一门课在不同格子会不同。
     */
    val id: String,
    val name: String,
    val teacher: String,
    val campus: String,
    val room: String,
    val weeks: List<Int>,
    val slot: CourseSlot,
    val className: String,
    val noticeNo: String,
    val semester: String,
)

data class Grade(
    val semester: String,
    val courseCode: String,
    val name: String,
    /** 原始成绩文本，可能是数字也可能是「优秀」「合格」等。 */
    val score: String,
    val credit: String,
    val gp: String,
    /** 考试 / 查阅等 */
    val method: String,
    val property: String,
    val category: String,
)

/**
 * 教务系统自己给出的成绩汇总，原样取用。
 *
 * 不在这里自己按「学分加权」重算：学校对等级制成绩、补考、不及格课程的统计口径
 * 和直觉不一样（实测自算平均 62.65，学校给出的是 73.61），自己算只会算错。
 */
data class GradeSummary(
    val courseCount: String,
    val totalCredit: String,
    val avgGpa: String,
    val avgScore: String,
)

data class Exam(
    val name: String,
    val teacher: String,
    val campus: String,
    val room: String,
    val seat: String,
    /** ISO 格式，解析自页面上的「2026-12-16 16:10-18:10」。 */
    val start: String,
    val end: String,
    val semester: String,
)
