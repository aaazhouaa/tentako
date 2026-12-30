import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val keystorePropertiesFile = file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) FileInputStream(keystorePropertiesFile).use { load(it) }
}

android {
    namespace = "io.github.professorengineergit.tentako"
    // 本机 arm64 容器里只有 NDK 29.0.14206865 带 linux-aarch64 工具链，默认的 28.2 只有 x86_64，strip 任务跑不起来
    ndkVersion = "29.0.14206865"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.professorengineergit.tentako"
        minSdk = 24
        targetSdk = 36
        versionCode = 40
        versionName = "1.12.0"
        buildConfigField("String", "GITHUB_CLIENT_ID", "\"${providers.gradleProperty("tentako.githubClientId").getOrElse("")}\"")
        // 只打包 64 位
        ndk { abiFilters += "arm64-v8a" }
    }

    flavorDimensions += "store"
    productFlavors {
        // fdroid stays free of proprietary libs; Play-only stuff goes in the play flavor
        create("fdroid") { dimension = "store"; buildConfigField("boolean", "SELF_UPDATE", "false") }
        create("play") { dimension = "store"; buildConfigField("boolean", "SELF_UPDATE", "false") }
        // the apk on github releases: same as fdroid, plus it can update itself
        create("github") { dimension = "store"; buildConfigField("boolean", "SELF_UPDATE", "true") }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 本地没有正式签名配置时用 debug 签名兜底，保证产出的包能安装；正式发版仍由 CI 用密钥构建
            signingConfig = if (keystorePropertiesFile.exists()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        // how Offline Translator is asked
        aidl = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // IssueFormsTest reads our own form, without this a cached result hides changes to it
                it.inputs.dir(rootProject.file(".github/ISSUE_TEMPLATE"))
                    .withPropertyName("issueForms").withPathSensitivity(PathSensitivity.RELATIVE)
                // screenshots -> app/build/outputs/roborazzi. Slow, only with
                // ./gradlew :app:testFdroidDebugUnitTest -Pscreenshots
                it.systemProperty("roborazzi.test.record", "true")
                it.systemProperty("tentako.screenshots", providers.gradleProperty("screenshots").isPresent.toString())
                it.maxHeapSize = "3g"
                it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
    }
    dependenciesInfo {
        // keep the Google-encrypted dependency blob out of APKs (F-Droid)
        includeInApk = false
        includeInBundle = false
    }
}

// 本地构建 release 只出 github 版；CI 里按 flavor 的 assembleXxxRelease 任务照旧
afterEvaluate {
    tasks.named("assembleRelease") { setDependsOn(listOf("assembleGithubRelease")) }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.runtime)
    implementation(libs.browser)
    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.coil.svg)
    // animated GIFs in READMEs, Coil picks it up on its own
    implementation(libs.coil.gif)
    implementation(libs.biometric)
    implementation(libs.markdown.m3)
    implementation(libs.markdown.coil)
    implementation(libs.compose.icons.core)
    // LaTeX without a WebView
    implementation(libs.jlatexmath)
    implementation(libs.serialization.json)
    implementation(libs.work.runtime)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.robolectric)
    testImplementation(libs.work.testing)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test)
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.ui.test.manifest)
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
}
