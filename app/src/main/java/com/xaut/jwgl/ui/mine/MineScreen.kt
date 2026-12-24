package com.xaut.jwgl.ui.mine

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 我的：账号、学期与开学日期、刷新、退出登录。 */
@Composable
fun MineScreen(
    account: String,
    name: String,
    semester: String,
    semesterOptions: List<String>,
    startDate: LocalDate?,
    currentWeek: Int,
    loading: Boolean,
    lastSync: Long,
    onRefresh: () -> Unit,
    onSetStartDate: (LocalDate) -> Unit,
    onSelectSemester: (String) -> Unit,
    autoRefreshOnOpen: Boolean,
    onAutoRefreshChange: (Boolean) -> Unit,
    themeMode: Int,
    onThemeModeChange: (Int) -> Unit,
    versionName: String,
    checkingUpdate: Boolean,
    onCheckUpdate: () -> Unit,
    onLogout: () -> Unit,
    pageBackdrop: Backdrop? = null,
) {
    val scheme = MiuixTheme.colorScheme
    // 滚轮每换一格给一次系统最强级别的触感反馈（跟随系统触感强度设置）
    val view = LocalView.current
    var showDateSheet by remember { mutableStateOf(false) }
    var showLogout by remember { mutableStateOf(false) }

    // 滚轮选择器状态：年 / 月 / 日。日期上限随年月变化。
    val initialDate = startDate ?: LocalDate.now()
    var pickYear by remember { mutableStateOf(initialDate.year) }
    var pickMonth by remember { mutableStateOf(initialDate.monthValue) }
    var pickDay by remember { mutableStateOf(initialDate.dayOfMonth) }
    val daysInMonth = remember(pickYear, pickMonth) { YearMonth.of(pickYear, pickMonth).lengthOfMonth() }
    val safeDay = pickDay.coerceIn(1, daysInMonth)

    // 直接用原始选项：选项为空时库内会禁用该行，避免用占位项触发 onSelectSemester。
    val selectedIndex = semesterOptions.indexOf(semester)

    val lastSyncText = remember(lastSync) {
        if (lastSync <= 0L) {
            "尚未同步"
        } else {
            DateTimeFormatter.ofPattern("M月d日 HH:mm")
                .format(Instant.ofEpochMilli(lastSync).atZone(ZoneId.systemDefault()))
        }
    }

    Column(Modifier.fillMaxSize().background(scheme.surface)) {
        SmallTopAppBar(title = "我的")

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 130.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 账号卡
            item(key = "profile") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                (name.ifBlank { account }).take(1).ifBlank { "西" },
                                style = MiuixTheme.textStyles.title4,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                name.ifBlank { "未获取到姓名" },
                                style = MiuixTheme.textStyles.headline1,
                                color = scheme.onSurface,
                            )
                            Text(
                                "学号 $account",
                                style = MiuixTheme.textStyles.body2,
                                color = scheme.onSurfaceVariantSummary,
                            )
                        }
                        if (currentWeek > 0) {
                            Text(
                                "第 $currentWeek 周",
                                style = MiuixTheme.textStyles.subtitle,
                                color = scheme.primary,
                            )
                        }
                    }
                }
            }

            // 学期与开学日期
            item(key = "term") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    Column {
                        GlassDropdownPreference(
                            backdrop = pageBackdrop,
                            items = semesterOptions,
                            selectedIndex = selectedIndex,
                            title = "当前学期",
                            summary = "切换查看的学期",
                            onSelectedIndexChange = { index ->
                                semesterOptions.getOrNull(index)?.let(onSelectSemester)
                            },
                        )
                        GlassDropdownPreference(
                            backdrop = pageBackdrop,
                            items = listOf("跟随系统", "浅色", "深色"),
                            selectedIndex = themeMode.coerceIn(0, 2),
                            title = "外观模式",
                            summary = "深色模式 / 浅色模式 / 跟随系统",
                            onSelectedIndexChange = onThemeModeChange,
                        )
                        ArrowPreference(
                            title = "开学日期",
                            summary = startDate?.format(DateTimeFormatter.ofPattern("yyyy年M月d日"))
                                ?: "未设置（影响当前周次）",
                            onClick = {
                                val init = startDate ?: LocalDate.now()
                                pickYear = init.year
                                pickMonth = init.monthValue
                                pickDay = init.dayOfMonth
                                showDateSheet = true
                            },
                        )
                        BasicComponent(
                            title = "当前周次",
                            summary = if (currentWeek > 0) "第 $currentWeek 周" else "设置开学日期后自动计算",
                        )
                    }
                }
            }

            // 数据来源与刷新
            item(key = "source") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    Column {
                        BasicComponent(title = "数据来源", summary = "西安理工大学教务系统")
                        BasicComponent(title = "上次同步", summary = lastSyncText)
                        SwitchPreference(
                            checked = autoRefreshOnOpen,
                            onCheckedChange = onAutoRefreshChange,
                            title = "打开时自动刷新",
                            summary = if (autoRefreshOnOpen) {
                                "每次打开应用自动刷新课表、成绩、考试"
                            } else {
                                "已关闭：只在点击「立即刷新」时联网"
                            },
                        )
                        ArrowPreference(
                            title = "检查更新",
                            summary = if (checkingUpdate) {
                                "正在从 GitHub 检查…"
                            } else {
                                "当前版本 v$versionName · 从 GitHub 获取最新版"
                            },
                            enabled = !checkingUpdate,
                            onClick = onCheckUpdate,
                        )
                        ArrowPreference(
                            title = "立即刷新",
                            summary = if (loading) "正在刷新课表、成绩、考试…" else "重新拉取课表、成绩、考试",
                            enabled = !loading,
                            onClick = onRefresh,
                        )
                    }
                }
            }

            item(key = "logout") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    ArrowPreference(
                        title = "退出登录",
                        summary = "清除本机保存的账号密码和缓存",
                        onClick = { showLogout = true },
                    )
                }
            }

            item(key = "tail") { Spacer(Modifier.height(4.dp)) }
        }
    }

    OverlayBottomSheet(
        show = showDateSheet,
        title = "设置开学日期",
        onDismissRequest = { showDateSheet = false },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                "滚动选择开学第一周的周一",
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NumberPicker(
                    value = pickYear,
                    onValueChange = { year ->
                        performStrongHaptic(view)
                        pickYear = year
                        val maxDay = YearMonth.of(year, pickMonth).lengthOfMonth()
                        if (pickDay > maxDay) pickDay = maxDay
                    },
                    range = 2024..2032,
                    label = { "${it}年" },
                    visibleItemCount = 5,
                    textStyle = MiuixTheme.textStyles.title4,
                    modifier = Modifier.weight(1f),
                )
                NumberPicker(
                    value = pickMonth,
                    onValueChange = { month ->
                        performStrongHaptic(view)
                        pickMonth = month
                        val maxDay = YearMonth.of(pickYear, month).lengthOfMonth()
                        if (pickDay > maxDay) pickDay = maxDay
                    },
                    range = 1..12,
                    label = { "${it}月" },
                    visibleItemCount = 5,
                    textStyle = MiuixTheme.textStyles.title4,
                    modifier = Modifier.weight(1f),
                )
                NumberPicker(
                    value = safeDay,
                    onValueChange = { day ->
                        performStrongHaptic(view)
                        pickDay = day
                    },
                    range = 1..daysInMonth,
                    label = { "${it}日" },
                    visibleItemCount = 5,
                    textStyle = MiuixTheme.textStyles.title4,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { showDateSheet = false },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button, color = scheme.onSecondaryVariant)
                }
                Button(
                    onClick = {
                        onSetStartDate(LocalDate.of(pickYear, pickMonth, safeDay))
                        showDateSheet = false
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text("保存", style = MiuixTheme.textStyles.button, color = scheme.onPrimary)
                }
            }
        }
    }

    OverlayDialog(
        show = showLogout,
        title = "退出登录",
        summary = "会清除本机保存的学号密码和课表、成绩缓存。",
        onDismissRequest = { showLogout = false },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { showLogout = false },
                modifier = Modifier.weight(1f),
            ) {
                Text("取消", style = MiuixTheme.textStyles.button, color = scheme.onSecondaryVariant)
            }
            Button(
                onClick = {
                    showLogout = false
                    onLogout()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text("退出", style = MiuixTheme.textStyles.button, color = scheme.onPrimary)
            }
        }
    }
}

/** 系统最强确认触感（API 30+ CONFIRM），旧系统回退到长按触感；遵循系统触感反馈开关与强度。 */
private fun performStrongHaptic(view: View) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (!view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    } else {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}
