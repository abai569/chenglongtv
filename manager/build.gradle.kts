import java.io.File
import java.io.FileOutputStream
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.orchard.manager"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.orchard.manager"
        minSdk = 21
        targetSdk = 34
        versionCode = 149
        versionName = "1.3.9"
    }

    buildTypes {
        release {
            // 开 R8：dex 从 20MB 压到几 MB，功能不变。规则见 manager/proguard-rules.pro
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.11.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
}

// ---------------------------------------------------------------------------
// label-helper 构建管线（阶段 0）：把 helper/java 编译成 dex 塞进 assets，
// 产出 manager/src/main/assets/label-helper.jar（内含 classes.dex），
// 之后在电视上用 app_process 跑。每次 build 前自动重建。
// ---------------------------------------------------------------------------

/** 找 Android SDK：local.properties 的 sdk.dir 优先，其次 ANDROID_HOME / ANDROID_SDK_ROOT。 */
fun helperSdkDir(): File {
    val local = rootProject.file("local.properties")
    if (local.exists()) {
        val props = Properties()
        local.inputStream().use { props.load(it) }
        props.getProperty("sdk.dir")?.let {
            val f = file(it)
            if (f.exists()) return f
        }
    }
    listOf("ANDROID_HOME", "ANDROID_SDK_ROOT").forEach { key ->
        System.getenv(key)?.let {
            val f = file(it)
            if (f.exists()) return f
        }
    }
    throw GradleException("找不到 Android SDK：请在根目录 local.properties 写 sdk.dir，或设置 ANDROID_HOME / ANDROID_SDK_ROOT")
}

/** 找 android.jar（优先 compileSdk 36，往下兼容）。 */
fun helperAndroidJar(): File {
    val sdk = helperSdkDir()
    val versions = listOf("36", "35", "34", "33", "32", "31", "30", "29", "28")
    for (v in versions) {
        val jar = File(sdk, "platforms/android-$v/android.jar")
        if (jar.exists()) return jar
    }
    throw GradleException("找不到 android.jar：请在 SDK 里装一个 platforms/android-*（如 android-36）")
}

/** 找 d8：优先最新 build-tools 的 lib/d8.jar。找不到就明确报错，不静默跳过。 */
fun helperD8(): File {
    val sdk = helperSdkDir()
    val btDir = File(sdk, "build-tools")
    val versions = btDir.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.name } ?: emptyList()
    for (bt in versions) {
        val jar = File(bt, "lib/d8.jar")
        if (jar.exists()) return jar
    }
    throw GradleException("找不到 d8：请安装 Android SDK build-tools（28+，需含 lib/d8.jar）")
}

/** 找 JDK 工具（javac / java）：用当前 Gradle JVM 的 bin 目录。 */
fun helperJavaExe(tool: String): String {
    val home = System.getProperty("java.home")
    val base = File(home, "bin/$tool")
    val candidates = listOf(File("$base.exe"), base, File("$base.bat"))
    for (c in candidates) if (c.exists()) return c.absolutePath
    throw GradleException("找不到 $tool：当前 Gradle JVM（$home）不是完整 JDK")
}

val helperJavaDir = file("helper/java")
val helperClassesDir = layout.buildDirectory.dir("helper/classes")
val helperDexDir = layout.buildDirectory.dir("helper/dex")

val compileLabelHelper = tasks.register<Exec>("compileLabelHelper") {
    inputs.dir(helperJavaDir)
    outputs.dir(helperClassesDir)
    val classesDir = helperClassesDir.get().asFile
    doFirst { classesDir.mkdirs() }
    commandLine(
        buildList {
            add(helperJavaExe("javac"))
            addAll(listOf("-encoding", "UTF-8", "-source", "8", "-target", "8"))
            addAll(listOf("-classpath", helperAndroidJar().absolutePath, "-d", classesDir.absolutePath))
            addAll(fileTree(helperJavaDir) { include("**/*.java") }.files.map { it.absolutePath })
        }
    )
}

val dexLabelHelper = tasks.register("dexLabelHelper") {
    dependsOn(compileLabelHelper)
    inputs.dir(helperClassesDir)
    outputs.file(file("src/main/assets/label-helper.jar"))
    val classesDir = helperClassesDir.get().asFile
    val dexDir = helperDexDir.get().asFile
    val androidJar = helperAndroidJar()
    val d8 = helperD8()
    val java = helperJavaExe("java")
    val jarFile = file("src/main/assets/label-helper.jar")
    doLast {
        dexDir.deleteRecursively()
        dexDir.mkdirs()
        val classFiles = classesDir.walkTopDown().filter { it.isFile && it.extension == "class" }.toList()
        if (classFiles.isEmpty()) throw GradleException("label-helper 没有编译出 .class 文件（javac 那步可能失败）")
        val cmd = mutableListOf(
            java, "-cp", d8.absolutePath, "com.android.tools.r8.D8",
            "--lib", androidJar.absolutePath,
            "--min-api", "21",
            "--output", dexDir.absolutePath,
        )
        cmd.addAll(classFiles.map { it.absolutePath })
        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        val code = proc.waitFor()
        if (code != 0) throw GradleException("label-helper d8 失败：\n$out")
        val dexFile = File(dexDir, "classes.dex")
        if (!dexFile.exists()) throw GradleException("d8 没产出 classes.dex")
        jarFile.parentFile.mkdirs()
        ZipOutputStream(FileOutputStream(jarFile)).use { zip ->
            zip.putNextEntry(ZipEntry("classes.dex"))
            dexFile.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        println("label-helper.jar 已生成：${jarFile.absolutePath}（${jarFile.length()} bytes）")
    }
}

tasks.named("preBuild") {
    dependsOn(dexLabelHelper)
}
