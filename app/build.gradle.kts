import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.xaut.jwgl"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.xaut.jwgl"
        minSdk = 26
        targetSdk = 36
        versionCode = 19
        versionName = "2.8"
    }

    buildTypes {
        release {
            // 个人自用：release 构建复用 debug 签名，方便直接覆盖安装更新
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")

    // Miuix 0.9.5-rc04（04 模块同版本）
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-glass:0.9.5-rc04")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.17.2")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("junit:junit:4.13.2")
}
