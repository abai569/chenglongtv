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
        installCrashLog(this)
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
        val targets = listOfNotNull(
            runCatching { File("/sdcard/orchard-crash.txt") }.getOrNull(),
            context.getExternalFilesDir(null)?.let { File(it, "orchard-crash.txt") },
        )
        for (file in targets) {
            runCatching { file.writeText(text) }
        }
    }
}
