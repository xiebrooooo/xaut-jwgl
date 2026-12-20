package com.xaut.jwgl.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * 应用主题：Miuix，颜色/字号全部取 MiuixTheme（结构色 surface/surfaceContainer，强调色 primary）。
 * 外观模式由「我的」页设置：跟随系统 / 浅色 / 深色；不使用 Monet 动态取色。
 */
@Composable
fun XautJwglTheme(
    mode: ColorSchemeMode = ColorSchemeMode.System,
    content: @Composable () -> Unit,
) {
    val controller = remember(mode) { ThemeController(colorSchemeMode = mode) }
    MiuixTheme(controller = controller, content = content)
}
