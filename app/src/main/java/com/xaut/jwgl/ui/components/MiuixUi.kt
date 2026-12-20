package com.xaut.jwgl.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 课程色（取自 MiuixTheme，低饱和的柔和底 + 主文字色），同一门课永远同一组。 */
data class CourseTone(val container: Color, val content: Color)

@Composable
fun courseTone(id: String): CourseTone {
    val scheme = MiuixTheme.colorScheme
    return when (Math.floorMod(id.hashCode(), 3)) {
        // 主题蓝压低透明度做淡底，不再用高饱和实色块
        0 -> CourseTone(scheme.primary.copy(alpha = 0.28f), scheme.onSurface)
        1 -> CourseTone(scheme.onSurface.copy(alpha = 0.09f), scheme.onSurface)
        else -> CourseTone(scheme.tertiaryContainer, scheme.onSurface)
    }
}

/** 大节（1/3/5/7/9/11）对应的上下课时间，与教务系统一致。 */
fun periodRangeText(startPeriod: Int, endPeriod: Int): String {
    val start = when (startPeriod) {
        1 -> "08:00"
        2 -> "08:55"
        3 -> "10:10"
        4 -> "11:05"
        5 -> "12:10"
        6 -> "13:05"
        7 -> "14:10"
        8 -> "15:05"
        9 -> "16:10"
        10 -> "17:05"
        11 -> "19:00"
        12 -> "19:55"
        13 -> "20:50"
        else -> ""
    }
    val end = when (endPeriod) {
        1 -> "08:45"
        2 -> "09:50"
        3 -> "10:55"
        4 -> "12:00"
        5 -> "12:55"
        6 -> "14:00"
        7 -> "14:55"
        8 -> "16:00"
        9 -> "16:55"
        10 -> "18:00"
        11 -> "19:45"
        12 -> "20:40"
        13 -> "21:50"
        else -> ""
    }
    if (start.isEmpty() && end.isEmpty()) return ""
    return "$start–$end"
}

fun weekdayName(weekday: Int): String =
    listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        .getOrElse(weekday - 1) { "" }

/** 2026-2027-1 → 2026-2027 学年第一学期 */
fun semesterLabel(id: String): String {
    val parts = id.split("-")
    if (parts.size != 3) return id
    val term = when (parts[2]) {
        "1" -> "第一学期"
        "2" -> "第二学期"
        "3" -> "第三学期"
        else -> "第${parts[2]}学期"
    }
    return "${parts[0]}-${parts[1]} $term"
}

/** 把周次列表压缩成「1–12 周」「13,14 周」这样的可读文本。 */
fun weeksText(weeks: List<Int>): String {
    if (weeks.isEmpty()) return ""
    val sorted = weeks.sorted()
    val parts = ArrayList<String>()
    var start = sorted.first()
    var prev = start
    for (w in sorted.drop(1)) {
        if (w == prev + 1) {
            prev = w
        } else {
            parts.add(if (start == prev) "$start" else "$start–$prev")
            start = w
            prev = w
        }
    }
    parts.add(if (start == prev) "$start" else "$start–$prev")
    return parts.joinToString(", ") + " 周"
}
