package com.xaut.jwgl

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xaut.jwgl.data.UpdateDownloader
import com.xaut.jwgl.data.UpdateInfo
import com.xaut.jwgl.ui.LoginScreen
import com.xaut.jwgl.ui.MainViewModel
import com.xaut.jwgl.ui.Screen
import com.xaut.jwgl.ui.exams.ExamsScreen
import com.xaut.jwgl.ui.grades.GradesScreen
import com.xaut.jwgl.ui.home.HomeScreen
import com.xaut.jwgl.ui.mine.MineScreen
import com.xaut.jwgl.ui.theme.XautJwglTheme
import com.xaut.jwgl.ui.timetable.TimetableScreen
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.DigitalStatistics
import top.yukonga.miuix.kmp.icon.symbol.Profile
import top.yukonga.miuix.kmp.icon.symbol.Tasks
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassStyles
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/** 主页面四个 Tab，itemIndex 对应底部玻璃导航里的位置。 */
private enum class MainTab(val label: String, val itemIndex: Int) {
    Home("首页", 0),
    Grades("成绩", 1),
    Exams("考试", 2),
    Mine("我的", 3),
}

// 首页图标自绘一个房子：Miuix 的 HomeButton 在小尺寸下看起来像方框，换成明确的房子轮廓
private val IconHome: ImageVector = ImageVector.Builder(
    name = "Home",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    addPath(
        pathData = PathParser().parsePathString(
            "M12 2.8 L2.2 11.0 L3.6 12.6 L5.2 11.3 V20.5 H18.8 V11.3 L20.4 12.6 L21.8 11.0 Z " +
                "M9.6 20.5 V14.0 H14.4 V20.5 Z"
        ).toNodes(),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    )
}.build()
private val IconGrades: ImageVector by lazy { MiuixIcons.Symbol.DigitalStatistics.toImageVector() }
private val IconExams: ImageVector by lazy { MiuixIcons.Symbol.Tasks.toImageVector() }
private val IconMine: ImageVector by lazy { MiuixIcons.Symbol.Profile.toImageVector() }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val themeMode by vm.themeMode.collectAsState()
            val colorMode = when (themeMode) {
                1 -> ColorSchemeMode.Light
                2 -> ColorSchemeMode.Dark
                else -> ColorSchemeMode.System
            }
            XautJwglTheme(mode = colorMode) {
                when (vm.screen) {
                    Screen.Login -> LoginScreen(
                        prefilledAccount = vm.prefilledAccount,
                        prefilledPassword = vm.prefilledPassword,
                        loading = vm.loading,
                        error = vm.error,
                        onLogin = vm::login,
                    )
                    Screen.Main -> MainScaffold(vm)
                }
            }
        }
    }
}

@Composable
private fun MainScaffold(vm: MainViewModel) {
    val scheme = MiuixTheme.colorScheme
    val appContext = LocalContext.current
    val versionName = remember(appContext) {
        runCatching {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    val updateProgress by vm.updateProgress.collectAsState()
    // 下载更新时申请通知权限，便于后台下载时在通知栏显示进度
    var pendingUpdateStart by remember { mutableStateOf<UpdateInfo?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        pendingUpdateStart?.let { vm.startUpdateDownload(it) }
        pendingUpdateStart = null
    }
    val startUpdateWithPermission: (UpdateInfo) -> Unit = { update ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingUpdateStart = update
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.startUpdateDownload(update)
        }
    }

    // 打开 App 进入主界面时静默检查一次 GitHub 更新（有新版本才弹窗）
    LaunchedEffect(Unit) { vm.checkUpdate(versionName, silent = true) }

    // 下载完成后调起系统安装器；没有安装权限时先打开授权页，授权返回后自动继续
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val path = vm.pendingInstallPath
                if (path != null && canInstallPackages(appContext)) {
                    if (installApk(appContext, path)) vm.consumePendingInstall()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(vm.pendingInstallPath) {
        val path = vm.pendingInstallPath ?: return@LaunchedEffect
        // 只有前台才自动调起安装器；后台下载完成时由通知提示，回到 App 后再安装
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        if (installApk(appContext, path)) {
            vm.consumePendingInstall()
        } else {
            vm.notifyInstallPermission()
        }
    }

    var tab by remember { mutableStateOf(MainTab.Home) }
    var showTimetable by remember { mutableStateOf(false) }
    // 首页右上角「周课表」入口在根布局里的位置，用作容器变换的起点
    var timetableAnchor by remember { mutableStateOf(Rect.Zero) }

    // 底栏 Tab 的返回栈 + 预测性返回手势进度 + 周课表容器变换进度（0=缩在按钮里，1=全屏）
    val tabStack = remember { mutableStateListOf<MainTab>() }
    val backProgress = remember { Animatable(0f) }
    val drawerProgress = remember { Animatable(0f) }
    val backScope = rememberCoroutineScope()
    var previewTab by remember { mutableStateOf(MainTab.Home) }
    // 完全按 KernelSU：HorizontalPager + beyondViewportPageCount 预组合全部 4 页，
    // 切页用 Miuix 的 springAnimateToPage（逐帧滚动经过中间页，不是瞬间跳页）
    val pagerState = rememberPagerState(
        initialPage = tab.itemIndex,
        pageCount = { MainTab.values().size },
    )
    val pagerFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = PagerNavigationSpringSpec,
    )
    LaunchedEffect(tab) {
        val target = tab.itemIndex
        if (pagerState.currentPage != target || pagerState.currentPageOffsetFraction != 0f) {
            pagerState.springAnimateToPage(target)
        }
    }

    val openTimetable: () -> Unit = {
        if (!showTimetable) {
            showTimetable = true
            backScope.launch {
                drawerProgress.snapTo(0f)
                drawerProgress.animateTo(1f, tween(400, easing = FastOutSlowInEasing))
            }
        }
    }
    val closeTimetable: () -> Unit = {
        if (showTimetable) {
            backScope.launch {
                drawerProgress.animateTo(0f, tween(260, easing = FastOutLinearInEasing))
                showTimetable = false
            }
        }
    }

    // 记录内容区时先铺页面底色，保证玻璃采样到的是不透明内容
    val backdrop = rememberLayerBackdrop(backgroundColor = scheme.surface)

    val courses by vm.courses.collectAsState()
    val grades by vm.grades.collectAsState()
    val summary by vm.gradeSummary.collectAsState()
    val exams by vm.exams.collectAsState()
    val name by vm.studentName.collectAsState()
    val semester by vm.semester.collectAsState()
    val semesterOptions by vm.semesterOptions.collectAsState()
    val startDate by vm.startDate.collectAsState()
    val autoRefreshOnOpen by vm.autoRefreshOnOpen.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val lastSync by vm.lastSync.collectAsState()
    val message = vm.message
    val loading = vm.loading

    val navItems = remember {
        listOf(
            GlassNavigationItem(icon = IconHome, label = "首页", contentDescription = "首页"),
            GlassNavigationItem(icon = IconGrades, label = "成绩", contentDescription = "成绩"),
            GlassNavigationItem(icon = IconExams, label = "考试", contentDescription = "考试"),
            GlassNavigationItem(icon = IconMine, label = "我的", contentDescription = "我的"),
        )
    }

    // 渲染指定 Tab 页面（当前页面和预测性返回预览都复用它）
    val renderScreen: @Composable (MainTab, Boolean) -> Unit = { renderTab, isActivePage ->
        when (renderTab) {
            MainTab.Home -> HomeScreen(
                courses = courses,
                studentName = name,
                account = vm.prefilledAccount,
                semester = semester,
                currentWeek = vm.currentWeek(),
                loading = loading,
                onRefresh = vm::refresh,
                onOpenTimetable = openTimetable,
                onTimetableAnchor = { timetableAnchor = it },
            )
            MainTab.Grades -> GradesScreen(
                grades = grades,
                summary = summary,
                loading = loading,
                onRefresh = vm::refresh,
                pageBackdrop = backdrop,
                active = isActivePage,
            )
            MainTab.Exams -> ExamsScreen(
                exams = exams,
                loading = loading,
                onRefresh = vm::refresh,
            )
            MainTab.Mine -> MineScreen(
                account = vm.prefilledAccount,
                name = name,
                semester = semester,
                semesterOptions = semesterOptions,
                startDate = startDate,
                currentWeek = vm.currentWeek(),
                loading = loading,
                lastSync = lastSync,
                onRefresh = vm::refresh,
                onSetStartDate = vm::setStartDate,
                onSelectSemester = vm::selectSemester,
                autoRefreshOnOpen = autoRefreshOnOpen,
                onAutoRefreshChange = vm::setAutoRefreshOnOpen,
                themeMode = themeMode,
                onThemeModeChange = vm::setThemeMode,
                versionName = versionName,
                checkingUpdate = vm.checkingUpdate,
                onCheckUpdate = { vm.checkUpdate(versionName) },
                onLogout = vm::logout,
                pageBackdrop = backdrop,
            )
        }
    }

    // 自定义主题 Toast：跟随 Miuix 深浅色，悬浮在底部导航上方
    var toastText by remember { mutableStateOf("") }
    var toastVisible by remember { mutableStateOf(false) }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        toastText = text
        toastVisible = true
        vm.dismissMessage()
    }
    LaunchedEffect(toastVisible, toastText) {
        if (toastVisible) {
            delay(2000)
            toastVisible = false
        }
    }

    // 预测性返回：周课表按手势缩回右上角按钮露出首页；Tab 切换缩放淡出露出上一页
    val hasBackTarget = showTimetable || tabStack.isNotEmpty() || tab != MainTab.Home
    PredictiveBackHandler(enabled = hasBackTarget) { progress ->
        if (showTimetable) {
            try {
                // 手势进度 0→1 对应课表从全屏缩回按钮，底层露出首页
                progress.collect { event ->
                    drawerProgress.snapTo((1f - event.progress).coerceIn(0f, 1f))
                }
                drawerProgress.animateTo(0f, tween(260, easing = FastOutLinearInEasing))
                showTimetable = false
            } catch (e: CancellationException) {
                backScope.launch {
                    drawerProgress.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
                }
                throw e
            }
        } else {
            val targetTab = if (tabStack.isNotEmpty()) tabStack.last() else MainTab.Home
            previewTab = targetTab
            try {
                progress.collect { event ->
                    backProgress.snapTo(event.progress.coerceIn(0f, 1f))
                }
                backProgress.snapTo(0f)
                if (tabStack.isNotEmpty()) {
                    tab = tabStack.removeAt(tabStack.lastIndex)
                } else {
                    tab = MainTab.Home
                }
            } catch (e: CancellationException) {
                backScope.launch { backProgress.animateTo(0f, tween(160)) }
                throw e
            }
        }
    }

    Scaffold(
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(Modifier.fillMaxSize().background(scheme.surface)) {
            val p = backProgress.value
            val drawer = drawerProgress.value

            // 预测性返回：底层预览目标 Tab（不参与 backdrop 录制）
            if (!showTimetable && p > 0.001f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val inner = 0.94f + 0.06f * p
                            scaleX = inner
                            scaleY = inner
                            alpha = p.coerceIn(0f, 1f)
                        }
                ) {
                    renderScreen(previewTab, false)
                }
            }

            // 当前页面 + 玻璃导航 + 加载条：Tab 预测性返回时跟着手势缩放、右移、淡出
            // 注意：平时不加 graphicsLayer，避免整屏内容多一层离屏合成导致滑动/玻璃着色器掉帧
            val predictiveActive = !showTimetable && p > 0.001f
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (predictiveActive) {
                            Modifier.graphicsLayer {
                                val scale = 1f - 0.06f * p
                                scaleX = scale
                                scaleY = scale
                                translationX = size.width * 0.16f * p
                                alpha = 1f - 0.18f * p
                                shape = RoundedCornerShape(16.dp)
                                clip = true
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                // 只记录页面内容，不包含导航栏自己（导航要采样它，包含自己会形成渲染循环）
                // 四个页面一次全部预组合，切换时 Pager 滚动经过中间页
                Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = MainTab.values().size - 1,
                        overscrollEffect = null,
                        userScrollEnabled = false,
                        flingBehavior = pagerFlingBehavior,
                    ) { pageIndex ->
                        Box(Modifier.fillMaxSize()) {
                            val pageTab = MainTab.values()[pageIndex]
                            renderScreen(pageTab, !showTimetable && pageTab == tab)
                        }
                    }
                }

                GlassNavigationBar(
                    items = navItems,
                    selectedIndex = tab.itemIndex,
                    onSelect = { index ->
                        val newTab = when (index) {
                            0 -> MainTab.Home
                            1 -> MainTab.Grades
                            2 -> MainTab.Exams
                            else -> MainTab.Mine
                        }
                        if (newTab != tab) {
                            if (tabStack.size >= 16) tabStack.removeAt(0)
                            tabStack.add(tab)
                            tab = newTab
                        }
                    },
                    backdrop = backdrop,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp),
                    // 更通透的玻璃材质；背景模糊用默认 20dp，滑动时减少每帧着色器开销
                    style = GlassStyles.BionicMediumRegular,
                    material = GlassMaterials.puredThinGlass(
                        isDark = scheme.background.luminance() < 0.5f,
                    ),
                    selectedColor = scheme.onSurface,
                    indicatorColor = scheme.primary.copy(alpha = 0.12f),
                )

                if (loading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(3.dp)
                            .align(Alignment.TopCenter),
                    )
                }
            }

            // 周课表容器变换：从右上角「周课表」椭球按钮的位置和圆角出发，逐渐放大到全屏
            if (showTimetable || drawer > 0.001f) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val boxW = maxWidth
                    val boxH = maxHeight
                    val screenW = with(density) { boxW.toPx() }
                    val screenH = with(density) { boxH.toPx() }
                    val hasAnchor = timetableAnchor.width > 0f && timetableAnchor.height > 0f
                    val startX = if (hasAnchor) timetableAnchor.left.coerceIn(0f, screenW) else screenW * 0.65f
                    val startY = if (hasAnchor) timetableAnchor.top.coerceIn(0f, screenH) else with(density) { 80.dp.toPx() }
                    val startW = if (hasAnchor) timetableAnchor.width.coerceIn(1f, screenW) else with(density) { 96.dp.toPx() }
                    val startH = if (hasAnchor) timetableAnchor.height.coerceIn(1f, screenH) else with(density) { 40.dp.toPx() }

                    val x = lerp(startX, 0f, drawer)
                    val y = lerp(startY, 0f, drawer)
                    val w = lerp(startW, screenW, drawer)
                    val h = lerp(startH, screenH, drawer)
                    val radius = lerp(startH / 2f, 0f, drawer)
                    // 新内容晚于容器启动（约 90ms 后）再淡入，避免文字先于框出现
                    val contentAlpha = ((drawer - 0.22f) / 0.45f).coerceIn(0f, 1f)

                    Box(
                        Modifier
                            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                            .size(
                                width = with(density) { w.toDp() },
                                height = with(density) { h.toDp() },
                            )
                            .clip(RoundedCornerShape(with(density) { radius.toDp() }))
                            .background(scheme.surfaceContainer)
                    ) {
                        // 内容保持全屏坐标系，只被外层容器裁剪，不随容器拉伸变形
                        Box(
                            Modifier
                                .requiredSize(boxW, boxH)
                                .offset { IntOffset((-x).roundToInt(), (-y).roundToInt()) }
                                .graphicsLayer { alpha = contentAlpha }
                        ) {
                            TimetableScreen(
                                courses = courses,
                                currentWeek = vm.currentWeek(),
                                onBack = { closeTimetable() },
                            )
                        }
                    }
                }
            }

            // 发现 GitHub 新版本 / 应用内下载进度弹窗
            vm.availableUpdate?.let { update ->
                val downloading = vm.updateDownloading
                OverlayDialog(
                    show = true,
                    title = if (downloading) "正在下载更新 v${update.version}" else "发现新版本 v${update.version}",
                    summary = if (downloading) {
                        if (updateProgress <= 0f) {
                            "正在准备下载…"
                        } else {
                            val percent = (updateProgress * 100).toInt().coerceIn(0, 100)
                            "${UpdateDownloader.THREAD_COUNT} 个线程同时下载 · $percent%"
                        }
                    } else {
                        buildString {
                            append("当前版本 v$versionName")
                            if (update.notes.isNotBlank()) append("\n\n").append(update.notes)
                            append("\n\n应用内下载并安装，完成后自动调起系统安装器")
                        }
                    },
                    onDismissRequest = { if (!downloading) vm.dismissUpdate() },
                ) {
                    if (downloading) {
                        Column(Modifier.fillMaxWidth()) {
                            LinearProgressIndicator(
                                progress = { updateProgress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = vm::cancelUpdateDownload,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("取消下载", style = MiuixTheme.textStyles.button, color = scheme.onSecondaryVariant)
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = vm::dismissUpdate,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("稍后", style = MiuixTheme.textStyles.button, color = scheme.onSecondaryVariant)
                            }
                            Button(
                                onClick = { startUpdateWithPermission(update) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                Text("立即更新", style = MiuixTheme.textStyles.button, color = scheme.onPrimary)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = toastVisible,
                enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, bottom = 86.dp),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainer)
                        .border(1.dp, scheme.dividerLine, RoundedCornerShape(50))
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(
                        toastText,
                        style = MiuixTheme.textStyles.body2,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}

private fun canInstallPackages(context: Context): Boolean =
    runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

/** 尝试调起系统安装器；没有「安装未知应用」权限时打开授权页并返回 false。 */
private fun installApk(context: Context, path: String): Boolean {
    val file = File(path)
    if (!file.exists()) return false
    if (!canInstallPackages(context)) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
        return false
    }
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
