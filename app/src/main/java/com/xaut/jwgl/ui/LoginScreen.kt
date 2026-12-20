package com.xaut.jwgl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 登录页：Miuix 结构色（页面 surface、卡片 surfaceContainer），主按钮用 primary。
 */
@Composable
fun LoginScreen(
    prefilledAccount: String,
    prefilledPassword: String,
    loading: Boolean,
    error: String?,
    onLogin: (account: String, password: String) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    var account by remember(prefilledAccount) { mutableStateOf(TextFieldValue(prefilledAccount)) }
    var password by remember(prefilledPassword) { mutableStateOf(TextFieldValue(prefilledPassword)) }
    // 密码默认隐藏，点「显示」可明文查看，免得输错不知道输的啥
    var passwordVisible by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "西理教务",
            style = MiuixTheme.textStyles.title1,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "用教务系统学号登录，查看课表、成绩和考试安排",
            style = MiuixTheme.textStyles.body2,
            color = scheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(32.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(16.dp),
        ) {
            TextField(
                value = account,
                onValueChange = { account = it },
                label = "学号",
                useLabelAsPlaceholder = true,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            TextField(
                value = password,
                onValueChange = { password = it },
                label = "密码",
                useLabelAsPlaceholder = true,
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (account.text.isNotBlank() && password.text.isNotBlank()) onLogin(account.text, password.text)
                }),
                trailingIcon = {
                    // 小眼睛图标，灰色低调，点按切换明文 / 密文
                    IconButton(
                        onClick = { passwordVisible = !passwordVisible },
                        minWidth = 34.dp,
                        minHeight = 34.dp,
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(
                                if (passwordVisible) MiuixIcons.Symbol.Hide else MiuixIcons.Symbol.Show,
                                defaultSize = 20.dp,
                            ),
                            contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                            modifier = Modifier.size(20.dp),
                            tint = scheme.onSurfaceVariantSummary,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(16.dp))
        if (error != null) {
            Text(error, color = scheme.error, style = MiuixTheme.textStyles.body2)
            Spacer(Modifier.height(12.dp))
        }

        Button(
            onClick = { onLogin(account.text, password.text) },
            enabled = !loading && account.text.isNotBlank() && password.text.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    progress = { 0.35f },
                    size = 20.dp,
                    strokeWidth = 2.dp,
                )
            } else {
                Text(
                    "登录",
                    style = MiuixTheme.textStyles.button,
                    color = scheme.onPrimary,
                )
            }
        }
    }
}
