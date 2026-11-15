package app.orchard.tv.system

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import app.orchard.tv.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * A log of its own for firmwares whose logcat shows nothing from apps (Skyworth 7T631_T60,
 * Android 13: black Home, remote did nothing, no app line in logcat). Every line also goes to
 * logcat. The last lines are kept in memory and printed by
 *   adb shell dumpsys activity app.orchard.tv/.MainActivity
 * and, in a diagnostic build (`./gradlew -Pdiag ...`) or after
 *   adb shell am broadcast -a app.orchard.tv.CONFIG -n app.orchard.tv/.guard.ConfigReceiver --ez diag true
 * also written to Android/data/app.orchard.tv/files/aerial-diag.log, which `adb pull` can fetch.
 */
object DiagLog {
    // The name the desktop's own tracing goes under. 橙龙桌面工具 greps logcat for
    // orchard|app.orchard|AndroidRuntime|FATAL, so a tag with "orchard" in it reaches the log a
    // owner sends us; "AerialDiag" (up to 1.4.5) was filtered out and the crash files came back
    // with nothing of ours in them (TCL Android 9, the SIGSEGV in DefaultDispatch, 1.4.4/1.4.5).
    private const val TAG = "orchard-diag"
    private const val KEEP = 600
    private const val FILE_LIMIT = 1 shl 20

    private val lines = ArrayDeque<String>()
    // Made on the first line written to the file, so a release build without diag has no thread.
    private val writer by lazy {
        Executors.newSingleThreadExecutor { Thread(it, "AerialDiag").apply { isDaemon = true } }
    }
    private val heartbeat by lazy {
        Executors.newSingleThreadScheduledExecutor { Thread(it, "AerialDiagBeat").apply { isDaemon = true } }
    }
    private const val HEARTBEAT_MS = 10_000L
    private const val REQUEST_STORAGE = 3311
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    @Volatile private var file: File? = null

    /**
     * Where the breadcrumbs of the last minute go, so that a crash too deep to leave a stack
     * (the fan's TCL, Android 9: SIGSEGV on a coroutine worker, 1.4.4 and 1.4.5) still leaves
     * the last step on disk. 橙龙桌面工具's 「读桌面崩溃日志」 cats /sdcard/orchard-crash.txt,
     * so the same lines are written there and in our own files dir, whichever is writable.
     */
    @Volatile private var traceApp: android.content.Context? = null
    private val traceStamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private const val TRACE_LIMIT = 48
    /** The name both the breadcrumbs and the crash stack land under; see [trace]. */
    const val CRASH_FILE = "orchard-crash.txt"
    @Volatile private var lastTraceAt = 0L

    /**
     * Called once from [app.orchard.tv.OrchardApp]: from then on breadcrumbs reach the disk.
     * A heartbeat line every 10 s keeps the file from ever being empty, so "the tool read
     * nothing" can only mean a permission problem, never "nothing was written yet".
     */
    fun attach(context: android.content.Context) {
        traceApp = context.applicationContext
        heartbeat.scheduleWithFixedDelay({
            if (System.currentTimeMillis() - lastTraceAt > HEARTBEAT_MS) writeLine("alive, no breadcrumb for 10s")
        }, HEARTBEAT_MS, HEARTBEAT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    /**
     * Android 7~9: the tool's 「读桌面崩溃日志」 cats /sdcard/orchard-crash.txt, and an app can
     * only write there with WRITE_EXTERNAL_STORAGE.  This asks once; on Android 10+ the same path
     * is refused by scoped storage, so only our own external dir is used there.
     */
    fun askStorage(activity: android.app.Activity) {
        if (Build.VERSION.SDK_INT !in 23..28) return
        val fine = androidx.core.content.ContextCompat.checkSelfPermission(
            activity, android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (fine) return
        runCatching {
            androidx.core.app.ActivityCompat.requestPermissions(
                activity,
                arrayOf(
                    android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ),
                REQUEST_STORAGE,
            )
        }
    }

    /** A breadcrumb: logcat as usual, and the last [TRACE_LIMIT] lines kept on disk. */
    fun trace(message: String) {
        i(message)
        writeLine("${traceStamp.format(Date())} $message")
    }

    private fun writeLine(line: String) {
        val app = traceApp ?: return
        lastTraceAt = System.currentTimeMillis()
        writer.execute {
            runCatching {
                for (f in targets(app)) {
                    // A file that was created 0600 by an older build is unreadable to the tool:
                    // rewrite it readable every time rather than only when it is new.
                    val kept = if (f.exists()) f.readLines().takeLast(TRACE_LIMIT - 1) else emptyList()
                    f.writeText((kept + line).joinToString("\n") + "\n")
                    f.setReadable(true, false)
                }
            }
        }
    }

    /**
     * Every place a breadcrumb is kept. /sdcard/orchard-crash.txt is what 橙龙桌面工具 reads
     * first; it needs WRITE_EXTERNAL_STORAGE above Android 6 and is silently skipped without it.
     * The copy in our own external dir always works, but adb shell cannot read another app's
     * private external dir (TCL Android 9: avc denied getattr, cat swallowed the error).
     */
    private fun targets(app: android.content.Context): List<File> = buildList {
        if (Build.VERSION.SDK_INT <= 28) {
            add(File("/sdcard", CRASH_FILE))
            add(File("/storage/emulated/0", CRASH_FILE))
        } else {
            app.getExternalFilesDir(null)?.let { add(File(it, CRASH_FILE)) }
        }
        app.getExternalFilesDir(null)?.let { add(File(it, CRASH_FILE)) }
    }.distinct().filter { f ->
        f.parentFile?.let { it.isDirectory && it.canWrite() } == true || f.exists()
    }

    /** Whether lines go to the file as well; set from ConfigReceiver, on in a diagnostic build. */
    fun enabled(context: Context): Boolean = BuildConfig.DIAG || prefs(context).getBoolean("diag", false)

    fun setEnabled(context: Context, on: Boolean) {
        setOption(context, "diag", on)
        if (on) init(context) else file = null
    }

    /**
     * Experiments for a black Home, set over ADB (ConfigReceiver) and read when Home starts:
     * mode_switch lets Home change the display's refresh rate (off in a diagnostic build, the only
     * Android 12+ display change Aerial makes); soft_layer draws Home in software, past the GPU.
     */
    fun modeSwitch(context: Context): Boolean = prefs(context).getBoolean("mode_switch", !BuildConfig.DIAG)
    fun softLayer(context: Context): Boolean = prefs(context).getBoolean("soft_layer", false)

    /**
     * An experiment for issue #654 (Redmi X50, MiTV-NSOP0, Novatek): the apps fading into the
     * screensaver each in a buffer of their own rather than with their alpha laid on every drawing.
     * Their frame and shadow are cut to the tile while they fade.
     */
    fun saverFadeOffscreen(context: Context): Boolean = prefs(context).getBoolean("saver_fade_offscreen", false)
    fun setOption(context: Context, key: String, on: Boolean) = prefs(context).edit().putBoolean(key, on).apply()
    private fun prefs(context: Context) = context.getSharedPreferences("system", Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (file != null || !enabled(context)) return
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        file = File(dir, "aerial-diag.log")
        i("log file ${file?.absolutePath}")
    }

    fun i(message: String) {
        Log.i(TAG, message)
        // SimpleDateFormat is not thread-safe; lines come from the main thread and the player's.
        val line = synchronized(lines) {
            "${stamp.format(Date())} +${SystemClock.uptimeMillis()} $message".also {
                lines.addLast(it)
                while (lines.size > KEEP) lines.removeFirst()
            }
        }
        val f = file ?: return
        writer.execute {
            runCatching {
                if (f.length() > FILE_LIMIT) f.renameTo(File(f.parentFile, "aerial-diag.old.log"))
                val fresh = !f.exists()
                f.appendText(line + "\n")
                // Created 0600 on Xiaomi MiTV-MFTR0 (Android 14), which adb pull could not read.
                if (fresh) f.setReadable(true, false)
            }
        }
    }

    fun e(message: String, error: Throwable) = i("$message: ${Log.getStackTraceString(error)}")

    /** Logs whatever kills the process before it goes. */
    fun catchCrashes() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Crashes) return
        Thread.setDefaultUncaughtExceptionHandler(Crashes(previous))
    }

    private class Crashes(val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            val f = file
            val line = "${synchronized(lines) { stamp.format(Date()) }} crash on ${t.name}: ${Log.getStackTraceString(e)}"
            Log.e(TAG, line)
            if (f != null) runCatching { f.appendText(line + "\n") }
            previous?.uncaughtException(t, e)
        }
    }

    fun device(): String =
        "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}, ${Build.HARDWARE}, ${Build.BOARD}), " +
            "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ${Build.FINGERPRINT}, " +
            "Aerial ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    /** The last [n] lines, oldest first. */
    fun recent(n: Int): List<String> = synchronized(lines) { lines.toList().takeLast(n) }

    fun dump(writer: PrintWriter) {
        writer.println("Aerial log (${device()}):")
        synchronized(lines) { lines.forEach { writer.println("  $it") } }
    }
}
