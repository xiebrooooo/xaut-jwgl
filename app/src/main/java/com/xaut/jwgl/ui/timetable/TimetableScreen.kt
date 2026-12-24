package com.xaut.jwgl.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xaut.jwgl.data.Course
import com.xaut.jwgl.ui.components.CourseDetailContent
import com.xaut.jwgl.ui.components.courseTone
import com.xaut.jwgl.ui.components.weekdayName
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

/** 一天最多 13 节，每节固定高度，课程块按节次纵向定位，跨节的课自然连成一块。 */
private const val MAX_PERIOD = 13
private val PERIOD_HEIGHT = 56.dp
private val TIME_COL_WIDTH = 34.dp

/**
 * 每天列宽 96dp：7 天共约 672dp，放不下整屏，横向滑动查看整周。
 * 列够宽后课名可以横排换行完整显示，不再是一列竖排字加省略号。
 */
private val DAY_COL_WIDTH = 96.dp
private const val MIN_WEEKS = 20

/** 节次对应的上课时间，与教务系统一致。 */
private val PERIOD_START = listOf(
    "08:00", "08:55", "10:10", "11:05", "12:10", "13:05",
    "14:10", "15:05", "16:10", "17:05", "19:00", "19:55", "20:50",
)

/** 周课表：固定时间列 + 可横向滑动的 7 天课表（每天 96dp 宽）。 */
@Composable
fun TimetableScreen(
    courses: List<Course>,
    currentWeek: Int,
    onBack: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    // 周数按课表实际最大周次动态扩展（至少 20 周），不再写死 20 周
    val totalWeeks = remember(courses) {
        maxOf(MIN_WEEKS, courses.flatMap { it.weeks }.maxOrNull() ?: 0)
    }
    var selectedWeek by remember(totalWeeks) {
        mutableIntStateOf(currentWeek.takeIf { it in 1..totalWeeks } ?: 1)
    }
    var detail by remember { mutableStateOf<Course?>(null) }
    var showDetail by remember { mutableStateOf(false) }

    val weekCourses = remember(courses, selectedWeek) { courses.filter { selectedWeek in it.weeks } }
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    Column(Modifier.fillMaxSize().background(scheme.surface)) {
        SmallTopAppBar(
            title = "周课表",
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Back, defaultSize = 24.dp),
                        contentDescription = "返回",
                        modifier = Modifier.size(24.dp),
                        tint = scheme.onSurface,
                    )
                }
            },
        )

        // 周次切换 + 滑动提示
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "第 $selectedWeek 周",
                style = MiuixTheme.textStyles.title4,
                color = scheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "左右滑动看整周",
                style = MiuixTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariantSummary,
            )
            IconButton(
                onClick = { if (selectedWeek > 1) selectedWeek-- },
                enabled = selectedWeek > 1,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward, defaultSize = 22.dp),
                    contentDescription = "上一周",
                    modifier = Modifier.size(22.dp),
                    tint = if (selectedWeek > 1) scheme.onSurface else scheme.disabledOnSurface,
                )
            }
            IconButton(
                onClick = { if (selectedWeek < totalWeeks) selectedWeek++ },
                enabled = selectedWeek < totalWeeks,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward, defaultSize = 22.dp),
                    contentDescription = "下一周",
                    modifier = Modifier.size(22.dp),
                    tint = if (selectedWeek < totalWeeks) scheme.onSurface else scheme.disabledOnSurface,
                )
            }
        }

        if (weekCourses.isEmpty()) {
            Text(
                "第 $selectedWeek 周没有课",
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }

        // 固定表头：星期行不随纵向滚动，横向与下方网格共享同一个 scrollState
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(TIME_COL_WIDTH))
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScroll)
                    .height(32.dp)
            ) {
                for (weekday in 1..7) {
                    DayHeaderCell(
                        weekday = weekday,
                        modifier = Modifier.width(DAY_COL_WIDTH).fillMaxHeight(),
                    )
                }
            }
        }

        // 滚动主体：左侧时间列固定，右侧 7 天只做纵向滚动（横向与表头同步）
        Row(
            Modifier
                .fillMaxSize()
                .verticalScroll(verticalScroll)
                .navigationBarsPadding()
        ) {
            // 固定时间列（随课表上下滚动）
            Column(Modifier.width(TIME_COL_WIDTH)) {
                for (p in 1..MAX_PERIOD) {
                    Box(
                        Modifier.fillMaxWidth().height(PERIOD_HEIGHT),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Text(
                            "$p",
                            style = MiuixTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Text(
                            PERIOD_START.getOrNull(p - 1).orEmpty(),
                            style = MiuixTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariantActions,
                            modifier = Modifier.padding(top = 20.dp),
                        )
                    }
                }
            }

            // 横向滚动的 7 天
            Row(
                Modifier
                    .height(PERIOD_HEIGHT * MAX_PERIOD)
                    .horizontalScroll(horizontalScroll)
            ) {
                for (weekday in 1..7) {
                    val dayCourses = weekCourses.filter { it.slot.weekday == weekday }
                    DayColumn(
                        weekday = weekday,
                        courses = dayCourses,
                        modifier = Modifier.width(DAY_COL_WIDTH).fillMaxHeight(),
                    ) {
                        detail = it
                        showDetail = true
                    }
                }
            }
        }
    }

    OverlayBottomSheet(
        show = showDetail,
        title = "课程详情",
        onDismissRequest = { showDetail = false },
    ) {
        detail?.let { CourseDetailContent(it) }
    }
}

@Composable
private fun DayHeaderCell(weekday: Int, modifier: Modifier) {
    val scheme = MiuixTheme.colorScheme
    val isToday = weekday == LocalDate.now().dayOfWeek.value
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            weekdayName(weekday),
            style = MiuixTheme.textStyles.footnote1,
            color = if (isToday) scheme.primary else scheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
    }
}

/** 某一天的一列：今天用容器底色标出，课程块按节次定位。 */
@Composable
private fun DayColumn(
    weekday: Int,
    courses: List<Course>,
    modifier: Modifier,
    onClick: (Course) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val isToday = weekday == LocalDate.now().dayOfWeek.value
    Box(
        modifier
            .fillMaxHeight()
            .padding(horizontal = 2.dp)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(if (isToday) scheme.surfaceContainer else Color.Transparent)
        )
        for (c in courses) {
            val start = c.slot.startPeriod
            val span = c.slot.endPeriod - c.slot.startPeriod + 1
            CourseBlock(
                course = c,
                span = span,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = PERIOD_HEIGHT * (start - 1) + 1.dp)
                    .height(PERIOD_HEIGHT * span - 2.dp)
                    .padding(1.dp),
                onClick = onClick,
            )
        }
    }
}

/**
 * 单个课程块：柔和课程色底 + 主文字色，90dp 宽，课名横排自动换行。
 * 两节连排的块（约 110dp 高）能放 3 行课名 + 2 行教室，长课名也能读全。
 */
@Composable
private fun CourseBlock(
    course: Course,
    span: Int,
    modifier: Modifier,
    onClick: (Course) -> Unit,
) {
    val tone = courseTone(course.id)
    val nameLines = when {
        span >= 4 -> 8
        span >= 2 -> 3
        else -> 2
    }
    val roomLines = if (span >= 2) 2 else 1
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tone.container)
            .clickable { onClick(course) }
            .padding(horizontal = 5.dp, vertical = 4.dp),
    ) {
        Column {
            Text(
                course.name,
                style = MiuixTheme.textStyles.footnote1,
                color = tone.content,
                maxLines = nameLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (course.room.isNotBlank() && span >= 2) {
                Spacer(Modifier.height(2.dp))
                Text(
                    course.room,
                    style = MiuixTheme.textStyles.footnote2,
                    color = tone.content.copy(alpha = 0.78f),
                    maxLines = roomLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
