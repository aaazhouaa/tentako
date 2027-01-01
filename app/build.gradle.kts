import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// ─── Built-in translation engine (tinytranslate) ─────────────────────────────
// Cargo workspace: app/Cargo.toml; JNI crate: app/tinytranslate-jni.
// Produces app/target/aarch64-linux-android/release/libtentako_translate_jni.so
// which is copied into build/generated/jniLibs/arm64-v8a/ and packed into the APK.
val cargoTarget = "aarch64-linux-android"
val soName = "libtentako_translate_jni.so"
// copy destination keeps the ABI layout that sourceSets expects: <dir>/arm64-v8a/<so>
val jniOutDir = layout.buildDirectory.dir("generated/jniLibs/arm64-v8a")

val cargoBuildJni by tasks.registering(Exec::class) {
    description = "Compile tinytranslate JNI crate for $cargoTarget"
    val cargoHome = System.getenv("CARGO_HOME") ?: "${System.getenv("HOME")}/.cargo"
    val cargo = "$cargoHome/bin/cargo"
    // NDK dir: respect ANDROID_NDK_HOME, fall back to the SDK dir + ndkVersion used in this project
    val sdkDir = System.getenv("ANDROID_HOME") ?: "/root/android/sdk"
    val ndkVersion = "29.0.14206865"
    val ndkRoot = System.getenv("ANDROID_NDK_HOME") ?: "$sdkDir/ndk/$ndkVersion"
    val ndkBin = "$ndkRoot/toolchains/llvm/prebuilt/linux-aarch64/bin"
    environment(
        "CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER" to "$ndkBin/aarch64-linux-android24-clang",
        "CC_aarch64_linux_android" to "$ndkBin/aarch64-linux-android24-clang",
        "AR_aarch64_linux_android" to "$ndkBin/llvm-ar",
        "PATH" to "$cargoHome/bin:${System.getenv("PATH")}",
    )
    workingDir(projectDir)  // Cargo.toml is in app/
    commandLine(cargo, "build", "--release", "--target", cargoTarget, "-p", "tentako-translate-jni")
    inputs.dir("tinytranslate")
    inputs.dir("tinytranslate-jni")
    outputs.file(projectDir.resolve("target/$cargoTarget/release/$soName"))
}

val copyJniSo by tasks.registering(Copy::class) {
    description = "Copy the compiled .so into the jniLibs source set"
    dependsOn(cargoBuildJni)
    from(projectDir.resolve("target/$cargoTarget/release/$soName"))
    into(jniOutDir)
}
// ─────────────────────────────────────────────────────────────────────────────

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
        applicationId = "io.github.tentako"
        minSdk = 24
        targetSdk = 36
        versionCode = 49
        versionName = "1.13.2"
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
    sourceSets {
        named("main") {
            // cargo task output; layout is generated/jniLibs/arm64-v8a/<name>.so
            // srcDir must point to the parent of the ABI dirs so Gradle infers the ABI
            jniLibs.srcDir(layout.buildDirectory.dir("generated/jniLibs").get().asFile)
        }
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
    // built-in translation engine: cargo .so must exist before any variant is packaged
    tasks.named("preBuild") { dependsOn(copyJniSo) }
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
