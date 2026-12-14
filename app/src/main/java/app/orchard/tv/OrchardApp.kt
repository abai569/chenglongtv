package app.orchard.tv

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 启动崩溃落盘：现场用户不会抓 logcat，点开闪退时把堆栈写到文件里，
 * 管理工具用 test14 的「读桌面崩溃日志」按钮 cat 出来就能发回。
 *
 * 写入位置（两个都写，谁能写算谁）：
 *   1. /sdcard/orchard-crash.txt
 *   2. /sdcard/Android/data/app.orchard.tv/files/orchard-crash.txt
 */
class OrchardApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // 面包屑要落盘（见 DiagLog.trace）：native 崩掉时不会走捕获，只能靠已经写下的最后一行
        app.orchard.tv.system.DiagLog.attach(this)
        installCrashLog(this)
        // 答题组件常启用 + 老开关迁移。放在 Application 里而不是只放在桌面 UI 启动路径上：
        // 家长网页（LocalAdminServer，同进程）可能先于桌面 Activity 起来，它写设置时会发
        // ACTION_ENSURE_RUNNING；组件若还停在 disabledComponents 里，那条 Intent 只会 "not found"。
        runCatching { app.orchard.tv.system.QuizLink.migrateLegacySwitch(this) }
    }

    /**
     * 内存吃紧时放掉那口池塘。
     *
     * 它是个 WebView + GL 上下文，占的内存不小（电视只有 1.85G）。平时闲置 5 分钟才自动释放，
     * 但真到系统要回收时等不起——正用着（inUse > 0）就不动，让它自己把页面回收掉。
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            runCatching { app.orchard.tv.wallpaper.Pond.releaseNow("onTrimMemory($level)") }
        }
    }

    private fun installCrashLog(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { writeCrash(context, thread, error) }
            // 交回原来的处理器：系统的「应用已停止」流程照旧
            previous?.uncaughtException(thread, error) ?: Process.killProcess(Process.myPid())
        }
    }

    private fun writeCrash(context: Context, thread: Thread, error: Throwable) {
        val text = buildString {
            appendLine("time:    " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            appendLine("version: " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")")
            appendLine("device:  " + Build.MANUFACTURER + " " + Build.MODEL + " / " + Build.DEVICE)
            appendLine("android: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")")
            appendLine("abi:     " + Build.SUPPORTED_ABIS.joinToString(","))
            appendLine("thread:  " + thread.name)
            appendLine()
            appendLine("--- stack ---")
            appendLine(Log.getStackTraceString(error))
        }
        // Our own external dir only: /sdcard needs WRITE_EXTERNAL_STORAGE, which this app does not
        // hold on Android 7+ (AndroidManifest caps it at SDK 28 and nothing asks at runtime), so
        // those writes failed and the tool read an empty file (TCL Android 9, 1.4.5).
        val targets = listOfNotNull(
            context.getExternalFilesDir(null)?.let { File(it, app.orchard.tv.system.DiagLog.CRASH_FILE) },
        )
        for (file in targets) {
            // 追加而不是覆盖：同一个文件里还有 DiagLog.trace 写下的最后几步
            runCatching { file.appendText("\n=== crash ===\n" + text) }
        }
    }
}
