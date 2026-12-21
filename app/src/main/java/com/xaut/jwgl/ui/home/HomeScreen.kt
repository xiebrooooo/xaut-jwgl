package com.xaut.jwgl.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xaut.jwgl.data.Course
import com.xaut.jwgl.ui.components.CourseDetailContent
import com.xaut.jwgl.ui.components.courseTone
import com.xaut.jwgl.ui.components.periodRangeText
import com.xaut.jwgl.ui.components.semesterLabel
import com.xaut.jwgl.ui.components.weekdayName
import com.xaut.jwgl.ui.components.weeksText
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.BookCourseSchedule
import top.yukonga.miuix.kmp.icon.symbol.Location
import top.yukonga.miuix.kmp.icon.symbol.Schedule
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.time.LocalDate

private val DAY_TABS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/**
 * 首页（头条风格）：顶部头像 + 标题 + 右上角周课表入口，下面是星期 Tab、一行紧凑的周次信息和课程列表。
 * 课程卡做成紧凑单行，一天 4 节课在首屏能全部看到，不需要滚动。
 */
@Composable
fun HomeScreen(
    courses: List<Course>,
    studentName: String,
    account: String,
    semester: String,
    currentWeek: Int,
    onOpenTimetable: () -> Unit,
    showTimetable: Boolean,
    sharedTransitionScope: SharedTransitionScope,
) {
    val scheme = MiuixTheme.colorScheme
    val today = LocalDate.now().dayOfWeek.value
    var selectedWeekday by remember { mutableStateOf(today) }

    var detailCourse by remember { mutableStateOf<Course?>(null) }
    var showDetail by remember { mutableStateOf(false) }

    val weekCourses = remember(courses, currentWeek) {
        if (currentWeek > 0) courses.filter { currentWeek in it.weeks } else courses
    }
    val dayCourses = weekCourses.filter { it.slot.weekday == selectedWeekday }
    val filtered = dayCourses.sortedBy { it.slot.startPeriod }

    Column(Modifier.fillMaxSize().background(scheme.surface)) {
        // ---- 固定头部 ----
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 头像
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(scheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        (studentName.ifBlank { account }).take(1).ifBlank { "西" },
                        style = MiuixTheme.textStyles.subtitle,
                        color = scheme.onSurface,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "西理教务",
                    style = MiuixTheme.textStyles.title3,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                // 右上角小入口：周课表（SharedTransition 起点，同一个 key 连接展开后的整页）
                with(sharedTransitionScope) {
                    AnimatedVisibility(
                        visible = !showTimetable,
                        enter = EnterTransition.None,
                        exit = ExitTransition.None,
                    ) {
                        TimetableEntryPill(
                            modifier = Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(key = "timetable"),
                                animatedVisibilityScope = this@AnimatedVisibility,
                                boundsTransform = { _, _ ->
                                    tween(durationMillis = 420, easing = FastOutSlowInEasing)
                                },
                                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                                clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(28.dp)),
                            ),
                            onClick = onOpenTimetable,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            TabRow(
                tabs = DAY_TABS,
                selectedTabIndex = selectedWeekday - 1,
                onTabSelected = { selectedWeekday = it + 1 },
                modifier = Modifier.fillMaxWidth(),
                itemSpacing = 2.dp,
            )
            // 一行紧凑的学期 / 周次信息，替代原来的大横幅
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (semester.isBlank()) "" else semesterLabel(semester),
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (currentWeek > 0) "第 $currentWeek 周" else "未设置开学日期",
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (currentWeek > 0) scheme.primary else scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
        }

        // ---- 课程列表 ----
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "section") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (selectedWeekday == today) "今天的课程" else "${weekdayName(selectedWeekday)}的课程",
                        style = MiuixTheme.textStyles.headline1,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${filtered.size} 门",
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") { EmptyCard() }
            } else {
                items(
                    filtered,
                    key = { c ->
                        "${c.semester}|${c.id}|${c.slot.weekday}|${c.slot.startPeriod}|${c.slot.endPeriod}|${c.weeks.joinToString(",")}"
                    },
                ) { c ->
                    CourseCompactCard(course = c, onClick = {
                        detailCourse = c
                        showDetail = true
                    })
                }
            }
        }
    }

    OverlayBottomSheet(
        show = showDetail,
        title = "课程详情",
        onDismissRequest = { showDetail = false },
    ) {
        detailCourse?.let { CourseDetailContent(course = it) }
    }
}

/**
 * 课程卡：竖向信息流。上行是「时间胶囊 + 课程名 + 周次」，下行是「节次 + 地点 + 教师」；
 * 卡片用统一的 surfaceContainer 底色，课程色只出现在小时间胶囊上，不再把卡片切成左右两半。
 */
@Composable
private fun CourseCompactCard(course: Course, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val tone = courseTone(course.id)
    val range = periodRangeText(course.slot.startPeriod, course.slot.endPeriod)
    val timeText = range.ifBlank { "--:--" }
    val periods = "第${course.slot.startPeriod}–${course.slot.endPeriod}节"

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp),
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Column(Modifier.fillMaxWidth()) {
            // 上行：时间胶囊 + 课程名 + 周次
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(tone.container)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        timeText,
                        style = MiuixTheme.textStyles.footnote1,
                        color = tone.content,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    course.name,
                    style = MiuixTheme.textStyles.title4,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    weeksText(course.weeks).replace(" 周", "周"),
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }

            Spacer(Modifier.height(5.dp))

            // 下行：节次 + 地点 + 教师
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    periods,
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Location, defaultSize = 14.dp),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = scheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    course.room.ifBlank { "教室待定" },
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (course.teacher.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "· ${course.teacher}",
                        style = MiuixTheme.textStyles.body2,
                        color = scheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyCard() {
    val scheme = MiuixTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Schedule, defaultSize = 32.dp),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = scheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "这一天没有课",
                style = MiuixTheme.textStyles.body1,
                color = scheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "切换上方其他星期看看",
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 周课表入口胶囊；首页按钮和 GlassTransformPopup 展开/收起动画共用同一外观。 */
@Composable
fun TimetableEntryPill(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(scheme.surfaceContainer)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.BookCourseSchedule, defaultSize = 16.dp),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = scheme.onSurface,
        )
        Spacer(Modifier.width(3.dp))
        Text(
            "周课表",
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}
