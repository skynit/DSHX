import groovy.json.JsonSlurper
import java.io.File
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val updateUrl = providers.gradleProperty("dshxUpdateUrl").orElse("http://47.119.120.17/dshx/latest.json")
val buildCommit = providers.exec { commandLine("git", "rev-parse", "HEAD") }.standardOutput.asText.map { it.trim() }
val buildDirty = providers.exec { commandLine("git", "status", "--porcelain") }.standardOutput.asText.map { it.isNotBlank() }
val chatQuicDir = rootProject.layout.projectDirectory.dir("native/chatquic")
val chatQuicTools = layout.buildDirectory.dir("chatQuic/tools")
val chatQuicAar = layout.buildDirectory.file("chatQuic/chatquic.aar")
val goVersion = providers.exec { commandLine("go", "version") }.standardOutput.asText

android {
    ndkVersion = "28.2.13676358"
    namespace = "local.dshx.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "local.dshx.app"
        minSdk = 26
        targetSdk = 28
        testInstrumentationRunner = "local.dshx.app.ChatQuicInstrumentation"
        versionCode = providers.gradleProperty("dshxVersionCode").orElse("13").get().toInt()
        versionName = providers.gradleProperty("dshxVersionName").orElse("0.4.1").get()
        resValue("string", "update_url", updateUrl.get())
        val info = file("src/main/assets/core-info.json")
        val abi = providers.gradleProperty("dshxAbi").orNull
            ?: if (info.isFile) Regex("\"abi\"\\s*:\\s*\"([^\"]+)\"").find(info.readText())?.groupValues?.get(1) else null
        ndk { abiFilters += (abi ?: "arm64-v8a") }
        externalNativeBuild { cmake { arguments += listOf("-DANDROID_STL=c++_shared", "-DCMAKE_BUILD_TYPE=Release") } }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    signingConfigs.getByName("debug") {
        enableV1Signing = true
        enableV2Signing = true
        enableV3Signing = true
    }
    buildTypes.getByName("release") {
        signingConfig = signingConfigs.getByName("debug")
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    packaging { jniLibs { useLegacyPackaging = true } }
    androidResources { noCompress += listOf("zip", "xz") }
    lint { disable += "ExpiredTargetSdkVersion" }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
}

// 发布脚本读取 APK 内的构建记录，防止把未提交代码或别的构建登记为 GitHub 版本。
val releaseAssets = layout.buildDirectory.dir("generated/releaseAssets")
val prepareReleaseInfo by tasks.registering {
    inputs.property("commit", buildCommit)
    inputs.property("dirty", buildDirty)
    inputs.property("updateUrl", updateUrl)
    outputs.dir(releaseAssets)
    doLast {
        val address = updateUrl.get()
        check(address.matches(Regex("https?://[A-Za-z0-9.:/_-]+"))) { "更新清单地址无效。" }
        releaseAssets.get().file("build-info.json").asFile.apply {
            parentFile.mkdirs()
            writeText("""{"commit":"${buildCommit.get()}","dirty":${buildDirty.get()},"updateUrl":"$address"}""" + "\n")
        }
    }
}
android.sourceSets.getByName("main").assets.srcDir(releaseAssets)
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(prepareReleaseInfo) }

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

val buildChatQuicTools by tasks.registering(Exec::class) {
    workingDir(chatQuicDir)
    inputs.files(chatQuicDir.file("go.mod"), chatQuicDir.file("go.sum"))
    inputs.property("goVersion", goVersion)
    outputs.dir(chatQuicTools)
    environment("GOBIN", chatQuicTools.get().asFile.absolutePath)
    commandLine("go", "install", "golang.org/x/mobile/cmd/gobind", "golang.org/x/mobile/cmd/gomobile")
}

val buildChatQuic by tasks.registering(Exec::class) {
    dependsOn(buildChatQuicTools)
    workingDir(chatQuicDir)
    inputs.files(fileTree(chatQuicDir) { include("*.go", "go.mod", "go.sum"); exclude("*_test.go") })
    inputs.dir(chatQuicTools)
    inputs.property("goVersion", goVersion)
    outputs.file(chatQuicAar)
    val tools = chatQuicTools.get().asFile
    val sdk = androidComponents.sdkComponents.sdkDirectory.get().asFile
    val ndk = sdk.resolve("ndk/${android.ndkVersion}")
    inputs.file(ndk.resolve("source.properties"))
    environment("ANDROID_HOME", sdk.absolutePath)
    environment("ANDROID_NDK_HOME", ndk.absolutePath)
    environment("PATH", tools.absolutePath + File.pathSeparator + System.getenv("PATH"))
    commandLine(tools.resolve("gomobile"), "bind", "-target=android/arm64,android/amd64",
        "-androidapi=26", "-trimpath", "-o", chatQuicAar.get().asFile, ".")
}

val chatQuicLibrary = files(chatQuicAar).builtBy(buildChatQuic)

dependencies {
    implementation(chatQuicLibrary)
    implementation("io.github.reandroid:ARSCLib:1.4.0")
    implementation("com.android.tools.build:apksig:8.5.2")
    implementation("org.tukaani:xz:1.10")
    implementation(files("libs/sherpa-onnx-1.13.2.aar"))
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("io.github.webrtc-sdk:android:150.7871.01")
    implementation("top.yukonga.miuix.kmp:miuix:0.8.8")
    implementation("com.composables:icons-lucide:1.1.0")
    implementation("androidx.activity:activity-compose:1.8.0")
    implementation("androidx.compose.ui:ui:1.10.5")
    implementation("androidx.compose.foundation:foundation:1.10.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("org.bouncycastle:bcpkix-jdk18on:1.79")
}

// 精简运行壳由同一份网页/存储/手机代码构建；手机导出无需下载 SDK 或调用服务器。
val microAssets = layout.buildDirectory.dir("generated/microAssets")
val prepareMicroApk by tasks.registering(Copy::class) {
    dependsOn(":micro:assembleRelease")
    from(project(":micro").layout.buildDirectory.file("outputs/apk/release/micro-release-unsigned.apk"))
    into(microAssets.map { it.dir("micro-apk") })
    rename { "runtime.apk" }
}
android.sourceSets.getByName("main").assets.srcDir(microAssets)
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(prepareMicroApk) }

val runtimeAbi = android.defaultConfig.ndk.abiFilters.single()
tasks.matching { it.name == "preBuild" }.configureEach {
    doFirst {
        val voiceRuntime = file("libs/sherpa-onnx-1.13.2.aar")
        check(voiceRuntime.isFile && file("src/main/assets/voice/models.json").isFile && file("src/main/assets/voice/vad/silero_vad.onnx").isFile) {
            "缺少本地语音依赖，请先执行 python3 tools/voice.py prepare"
        }
        val runtimeHash = MessageDigest.getInstance("SHA-256").digest(voiceRuntime.readBytes())
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        check(runtimeHash == "9b2a290b8c7f31bd0aba35abb4628e87fe8d0eb71796a98aa12f3acd089ceaed") { "语音运行库校验失败，请重新准备依赖。" }
        val assets = file("src/main/assets")
        val archive = assets.resolve("core.zip.xz")
        val manifestFile = assets.resolve("core.json")
        val infoFile = assets.resolve("core-info.json")
        val rebuild = "请重新执行 python3 tools/core.py build --abi $runtimeAbi"
        check(!assets.resolve("core.zip").exists() && listOf(archive, manifestFile, infoFile).all { it.isFile }) {
            "运行包资源缺失或仍包含旧版压缩包。$rebuild"
        }
        val manifest = JsonSlurper().parse(manifestFile) as Map<*, *>
        val info = JsonSlurper().parse(infoFile) as Map<*, *>
        check(manifest["abi"] == runtimeAbi && info["abi"] == runtimeAbi &&
            (manifest["archiveSize"] as? Number)?.toLong() == archive.length()) {
            "运行包架构或大小与清单不符。$rebuild"
        }
        val digest = MessageDigest.getInstance("SHA-256")
        DigestInputStream(archive.inputStream(), digest).use { it.transferTo(OutputStream.nullOutputStream()) }
        check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == manifest["sha256"]) {
            "运行包内容与清单不符。$rebuild"
        }
    }
}
