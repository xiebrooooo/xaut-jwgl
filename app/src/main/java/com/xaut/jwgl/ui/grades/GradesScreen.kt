package com.xaut.jwgl.ui.grades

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xaut.jwgl.data.Grade
import com.xaut.jwgl.data.GradeSummary
import com.xaut.jwgl.ui.components.semesterLabel
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 成绩是否是数字。教务系统里既有百分制也有「优秀/良好/及格/中」这类等级制。 */
internal fun numericScore(score: String): Double? = score.trim().toDoubleOrNull()

internal fun gradeBand(score: String): ScoreBand {
    val n = numericScore(score)
    if (n != null) {
        return when {
            n >= 90 -> ScoreBand.Excellent
            n >= 60 -> ScoreBand.Pass
            else -> ScoreBand.Fail
        }
    }
    return when (score.trim()) {
        "优秀", "优", "A" -> ScoreBand.Excellent
        "不及格", "不合格", "F" -> ScoreBand.Fail
        "" -> ScoreBand.Unknown
        else -> ScoreBand.Pass
    }
}

enum class ScoreBand { Excellent, Pass, Fail, Unknown }

/** 成绩页：顶部汇总 + 学期筛选 + 课程搜索 + 按学期分组。 */
@Composable
fun GradesScreen(
    grades: List<Grade>,
    summary: GradeSummary?,
    loading: Boolean,
    onRefresh: () -> Unit,
    pageBackdrop: Backdrop? = null,
    active: Boolean = true,
) {
    val scheme = MiuixTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var selectedSemester by remember { mutableStateOf("全部学期") }

    val semesters = remember(grades) {
        grades.map { it.semester }.filter { it.isNotBlank() }.distinct().sortedDescending()
    }
    val filterItems = remember(semesters) { listOf("全部学期") + semesters }
    val filterIndex = filterItems.indexOf(selectedSemester).let { if (it >= 0) it else 0 }

    val filtered = remember(grades, query, selectedSemester) {
        val q = query.trim()
        grades.filter { g ->
            (selectedSemester == "全部学期" || g.semester == selectedSemester) &&
                (q.isBlank() || g.name.contains(q, ignoreCase = true) || g.courseCode.contains(q, ignoreCase = true))
        }
    }
    val bySemester = remember(filtered) {
        filtered.groupBy { it.semester }.toSortedMap(compareByDescending { it })
    }
    // 筛选/搜索卡默认藏在顶部：轻轻下拉露出，到顶后继续下拉触发刷新
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = 1)
    // 每次从别的页面切回成绩页，都把搜索/筛选卡收回顶部，保持默认隐藏
    LaunchedEffect(active) {
        if (active) listState.scrollToItem(1)
    }

    Column(Modifier.fillMaxSize().background(scheme.surface)) {
        SmallTopAppBar(title = "成绩")

        PullToRefresh(
            isRefreshing = loading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新完成"),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 第 0 项：默认藏在上方，往下轻划露出；到顶后继续下拉触发 PullToRefresh 刷新
                item(key = "filters") {
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                        Column {
                            GlassDropdownPreference(
                                backdrop = pageBackdrop,
                                items = filterItems,
                                selectedIndex = filterIndex,
                                title = "筛选学期",
                                summary = "按学期查看成绩",
                                onSelectedIndexChange = { index ->
                                    selectedSemester = filterItems.getOrElse(index) { "全部学期" }
                                },
                            )
                            Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                TextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    label = "搜索课程名称或代码",
                                    useLabelAsPlaceholder = true,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                item(key = "summary") { SummaryCard(summary) }

                if (grades.isEmpty()) {
                    item(key = "empty") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
                            Text(
                                "还没有成绩数据",
                                style = MiuixTheme.textStyles.body1,
                                color = scheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                } else if (filtered.isEmpty()) {
                    item(key = "empty-filter") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
                            Text(
                                "没有符合条件的成绩",
                                style = MiuixTheme.textStyles.body1,
                                color = scheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }

                for ((sem, list) in bySemester) {
                    item(key = "h-$sem") {
                        Text(
                            semesterLabel(sem),
                            style = MiuixTheme.textStyles.subtitle,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    items(
                        count = list.size,
                        key = { idx -> "g-$sem-$idx-${list[idx].courseCode}" },
                    ) { idx ->
                        GradeCard(list[idx])
                    }
                }

                item(key = "tail") { Spacer(Modifier.height(4.dp)) }
            }
        }
    }
}

/**
 * 汇总卡：直接显示教务系统给出的数字（平均成绩 / 平均学分绩点 / 所得总学分）。
 * 不做任何自算——学校的统计口径和「学分加权平均」不同，自己算只会算错。
 */
@Composable
private fun SummaryCard(summary: GradeSummary?) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Stat("平均成绩", summary?.avgScore.orEmpty().ifBlank { "—" }, Modifier.weight(1f))
            Stat("平均绩点", summary?.avgGpa.orEmpty().ifBlank { "—" }, Modifier.weight(1f))
            Stat("所得学分", summary?.totalCredit.orEmpty().ifBlank { "—" }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MiuixTheme.textStyles.title2,
            color = scheme.onSurface,
        )
        Text(
            label,
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun GradeCard(g: Grade) {
    val scheme = MiuixTheme.colorScheme
    val bar = when (gradeBand(g.score)) {
        ScoreBand.Excellent -> scheme.primary
        ScoreBand.Pass -> scheme.onSurfaceVariantSummary
        ScoreBand.Fail -> scheme.error
        ScoreBand.Unknown -> scheme.outline
    }
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(4.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(bar)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    g.name,
                    style = MiuixTheme.textStyles.headline1,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(g.credit, "学分", g.property).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    g.score.ifBlank { "—" },
                    style = MiuixTheme.textStyles.title4,
                    color = scheme.onSurface,
                )
                if (g.gp.isNotBlank()) {
                    Text(
                        "${g.gp} 绩点",
                        style = MiuixTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}
