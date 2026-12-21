# 西理教务

西安理工大学教务系统客户端（非官方），基于 **Kotlin + Jetpack Compose + Miuix** 实现。
登录教务系统后查看课表、成绩和考试安排，支持本地缓存与 GitHub 检查更新。

## 功能

- **登录**：学号 + 密码登录教务系统；密码框可切换明文/密文；登录成功后加密记住账号密码，下次打开自动登录。
- **首页**：一天课程卡片列表（开始–截止时间、节次、教室、教师、周次），星期 Tab 切换，右上角进入周课表；课程卡一屏可看完 4 门课。
- **周课表**：用 SharedTransitionLayout + sharedBounds 从右上角入口按钮展开/收回，内容用 AnimatedVisibility 淡入淡出；按周查看，固定星期表头与左侧节次时间列；每天列加宽并支持左右滑动，课名横排换行完整显示。
- **成绩**：汇总卡片直接显示教务系统给出的平均成绩 / 平均绩点 / 所得学分；按学期分组。
- **考试**：默认显示近一次的考试倒计时，已结束的置灰沉底。
- **预测性返回**：支持安卓原生预测返回手势；周课表返回时页面随手势缩回入口按钮、预览底层首页，松手返回、滑回取消
- **底部导航**：悬浮玻璃胶囊；完全对齐 KernelSU：`HorizontalPager` + `beyondViewportPageCount = 3` 启动后预组合全部四个页面，点击 Tab 用 Miuix `springAnimateToPage` 逐帧滚动，从首页到「我的」会快速划过成绩、考试等中间页。
- **我的**：学期切换、开学日期滚轮选择（年/月/日，系统最强确认触感反馈）、打开时自动刷新开关、外观模式（跟随系统 / 浅色 / 深色）、检查更新、立即刷新、退出登录。

## 技术栈

- Kotlin 2.5.0 / Jetpack Compose（compose-bom 2026.12.00）
- Miuix 0.9.5-rc04：`miuix-ui`、`miuix-preference`、`miuix-icons-symbol`、`miuix-glass`
- AGP 9.5.3 / Gradle 9.6.0 / compileSdk 37（minor 2）/ minSdk 26 / targetSdk 36
- OkHttp 4.12 + Jsoup 1.17 解析教务系统页面
- SharedPreferences + `org.json` 本地缓存；`EncryptedSharedPreferences` 保存账号密码
- 底部导航使用 Miuix `GlassNavigationBar`（真实背景模糊，Android 13+；低版本退化为纯色）

## 构建

环境要求：

- JDK 21（`JAVA_HOME` 指向 JDK 21）
- Android SDK：platform 37、build-tools 37.0.0
- Gradle 9.6.0（项目不使用 wrapper，直接调用 `gradle`）

```bash
gradle assembleDebug
```

生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

首次构建需联网下载 Miuix 依赖，之后可加 `--offline`。

## 项目结构

```
app/src/main/java/com/xaut/jwgl/
├── MainActivity.kt            入口、根 Scaffold、玻璃导航、更新弹窗
├── data/
│   ├── JwglClient.kt          教务系统登录与请求
│   ├── JwglParser.kt          课表 / 成绩 / 考试页面解析
│   ├── JwglRepository.kt      数据仓库、缓存刷新
│   ├── JwglCache.kt           本地缓存与设置
│   ├── CredentialStore.kt     加密保存账号密码
│   ├── GitHubUpdater.kt       GitHub Releases 检查更新
│   └── Models.kt              数据模型
└── ui/
    ├── home/                  首页
    ├── timetable/             周课表
    ├── grades/                成绩
    ├── exams/                 考试
    ├── mine/                  我的
    ├── components/            公共组件与课程详情
    ├── theme/                 Miuix 主题
    ├── LoginScreen.kt         登录页
    └── MainViewModel.kt
```

## 关于检查更新

「我的 → 检查更新」会请求本仓库的 GitHub Releases 最新版本，与当前版本比较；有新版本时弹出更新说明。应用内直接下载 APK 并调起系统安装器（打开 App 时也会静默检查一次更新）。

为改善国内访问 GitHub 较慢的问题：

- **多线程分段下载**：把安装包分段并行拉取，下载过程中只显示当前同时进行的线程数与进度。
- **自动选源**：并行探测 GitHub 直连与国内 GitHub 加速镜像（`gh-proxy.com`、`ghfast.top`、`ghproxy.net`），拿到首个可用源后短暂对比其余源选优，慢源单独超时截断；失败自动换下一个源。
- **完整性校验**：使用 GitHub Release API 提供的 APK 大小和 SHA-256 校验下载结果，校验不通过自动换源重试。
- **后台下载**：下载在前台服务中执行，切到后台或划掉界面不会重置进度；通知栏显示进度并可取消，完成后点击通知回到 App 自动安装。
- **安装包位置与清理**：APK 保存在应用专属目录 `Android/data/com.xaut.jwgl/files/updates/xaut-jwgl-v<版本>.apk`（下载失败或取消会删除临时文件；下载成功后保留，下次更新时自动清理旧版本安装包）。

## 说明

- 本应用为个人学习项目，非西安理工大学官方应用。
- 账号密码仅保存在本机（Android Keystore 加密），不会上传到任何第三方服务器。
- 应用只访问学校教务系统与 GitHub Releases API。
