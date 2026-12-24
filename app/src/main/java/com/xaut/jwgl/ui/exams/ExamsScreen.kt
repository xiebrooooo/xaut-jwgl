package com.xaut.jwgl.ui.exams

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xaut.jwgl.data.Exam
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

internal fun parseExamTime(s: String): LocalDateTime? = runCatching { LocalDateTime.parse(s, INPUT) }.getOrNull()

/**
 * 考试页：按时间排列。最近一场未考的高亮置顶，已考完的置灰沉底。
 */
@Composable
fun ExamsScreen(
    exams: List<Exam>,
    loading: Boolean,
    onRefresh: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val now = LocalDateTime.now()
    val sorted = exams.sortedBy { parseExamTime(it.start) ?: LocalDateTime.MAX }
    val upcoming = sorted.filter { (parseExamTime(it.end) ?: parseExamTime(it.start))?.isAfter(now) == true }
    val past = sorted.filterNot { it in upcoming }

    Column(Modifier.fillMaxSize().background(scheme.surface)) {
        SmallTopAppBar(title = "考试")

        PullToRefresh(
            isRefreshing = loading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新完成"),
        ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (upcoming.isEmpty()) {
                item(key = "empty") {
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
                        Text(
                            if (past.isEmpty()) "本学期暂无考试安排" else "本学期考试已全部结束",
                            style = MiuixTheme.textStyles.body1,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            items(
                count = upcoming.size,
                key = { i -> "u-$i-${upcoming[i].name}|${upcoming[i].start}" },
            ) { i ->
                ExamCard(upcoming[i], now = now, highlight = i == 0)
            }

            if (past.isNotEmpty()) {
                item(key = "past-header") {
                    Text(
                        "已结束",
                        style = MiuixTheme.textStyles.subtitle,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }
                items(
                    count = past.size,
                    key = { i -> "p-$i-${past[i].name}|${past[i].start}" },
                ) { i ->
                    Box(Modifier.alpha(0.5f)) {
                        ExamCard(past[i], now = now, highlight = false)
                    }
                }
            }

            item(key = "tail") { Spacer(Modifier.height(4.dp)) }
        }
        }
    }
}

@Composable
private fun ExamCard(e: Exam, now: LocalDateTime, highlight: Boolean) {
    val scheme = MiuixTheme.colorScheme
    val start = parseExamTime(e.start)
    val end = parseExamTime(e.end)

    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (highlight) scheme.primary else scheme.outline)
            )
            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    e.name,
                    style = MiuixTheme.textStyles.headline1,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        if (start != null) append(start.format(DateTimeFormatter.ofPattern("M月d日 EEEE")))
                        if (end != null && start != null) {
                            append("  ")
                            append(start.format(DateTimeFormatter.ofPattern("HH:mm")))
                            append("–")
                            append(end.format(DateTimeFormatter.ofPattern("HH:mm")))
                        }
                    },
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                )
                Text(
                    listOf(e.room, e.campus, listOf("教师", e.teacher).joinToString(" "))
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (e.seat.isNotBlank()) {
                    Text(
                        "座位号 ${e.seat}",
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }

            if (start != null && highlight) {
                Spacer(Modifier.width(8.dp))
                Text(
                    countdown(start, now),
                    style = MiuixTheme.textStyles.subtitle,
                    color = scheme.primary,
                )
            }
        }
    }
}

/** 「今天」「明天」「3 天后」；已开始则显示「进行中」。按日历日算，不按 24 小时算。 */
internal fun countdown(start: LocalDateTime, now: LocalDateTime): String {
    if (!start.isAfter(now)) return "进行中"
    val days = java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), start.toLocalDate())
    return when {
        days <= 0 -> "今天"
        days == 1L -> "明天"
        else -> "$days 天后"
    }
}
