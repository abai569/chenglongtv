package app.orchard.tv.system

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Frees the memory other apps keep in the background.
 *
 * Android's own Recent-tasks screen has a "clear all" button, and most boxes have a one-tap cleaner
 * of their own. Some firmware drops the Recent-tasks screen altogether (the CM311-1A build on an
 * M401A box reports `mRecentsComponent=null`), so Home offers the same one-tap action itself.
 *
 * [ActivityManager.killBackgroundProcesses] alone does almost nothing on a modern set — it only ends
 * what the system already considers killable, and keeps silent about whether it worked. So the
 * numbers reported here are measured, not guessed: the processes and free memory are read before
 * and after, and what the owner is told is the difference.
 *
 * Three ways of ending a process, strongest first:
 * 1. `su -c am force-stop` for every app, when the device is rooted (a flashed box usually is);
 * 2. `am kill-all`, which is refused on a user build but costs nothing to try;
 * 3. `killBackgroundProcesses`, the only one an ordinary app is guaranteed.
 *
 * A few are left alone on purpose — the keyboard and the system UI are needed the moment something
 * is typed or a panel is drawn, and ending them brings back the very stutter the cleanup was for.
 */
object Cleanup {
    /** What a cleanup actually did: apps ended, and the memory it gave back. */
    data class Result(val ended: Int, val freedMb: Int) {
        /** Nothing could be ended: the caller says so rather than reporting a fake count. */
        val idle: Boolean get() = ended <= 0
    }

    /** Packages never killed: the keyboard in use, the system UI, and Home itself. */
    private fun keep(context: Context): Set<String> {
        val pm = context.packageManager
        val ime = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
        )?.substringBefore('/')
        val kept = mutableSetOf(context.packageName, "com.android.systemui", "android")
        ime?.let { kept += it }
        // Any enabled input method, not just the current one: a TV remote often switches between two.
        runCatching {
            pm.queryIntentServices(android.content.Intent("android.view.InputMethod"), 0)
                .forEach { kept += it.serviceInfo.packageName }
        }
        return kept
    }

    /**
     * Ends every background process it may, and reports what really changed. Runs off the main
     * thread: asking the package manager about a hundred apps, and waiting for `am`, takes a while.
     */
    fun run(context: Context): Result {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return Result(0, 0)
        val kept = keep(context)
        val candidates = runCatching {
            context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                .map { it.packageName }
                .filterNot { it in kept }
        }.getOrDefault(emptyList())
        if (candidates.isEmpty()) return Result(0, 0)

        val procsBefore = backgroundProcesses(am, kept)
        val freeBefore = freeMb()

        // 橙龙定制：先用非 root 方式（不弹超级用户授权），顶不动再用 su。
        for (pkg in candidates) runCatching { am.killBackgroundProcesses(pkg) }
        runCatching {
            val p = ProcessBuilder("am", "kill-all").redirectErrorStream(true).start()
            awaitExit(p, 6)
            p.destroy()
        }
        val procsNonRoot = backgroundProcesses(am, kept)
        val freedNonRoot = (freeMb() - freeBefore).coerceAtLeast(0)
        if (procsNonRoot >= procsBefore && freedNonRoot <= 0 && rooted()) {
            // 非 root 什么都没清掉，才动用 su（这一步才会弹授权提示）
            forceStopAll(candidates)
        }

        // The system needs a moment to reap what was ended before the count means anything.
        Thread.sleep(1_200)
        val procsAfter = backgroundProcesses(am, kept)
        val freeAfter = freeMb()
        val ended = (procsBefore - procsAfter).coerceAtLeast(0)
        val freed = (freeAfter - freeBefore).coerceAtLeast(0)
        DiagLog.i("cleanup: $procsBefore → $procsAfter processes, ${freeBefore}MB → ${freeAfter}MB, rooted=${rooted()}")
        return Result(ended, freed)
    }

    /** Processes that are not Home's own, that the system keeps running besides the kept ones. */
    private fun backgroundProcesses(am: ActivityManager, kept: Set<String>): Int = runCatching {
        am.runningAppProcesses.orEmpty().count { info ->
            val pkg = info.processName.substringBefore(':')
            pkg !in kept && info.importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }
    }.getOrDefault(0)

    /**
     * Free memory in MB, read from `/proc/meminfo`.
     *
     * Not `ActivityManager.MemoryInfo.availMem`: the pages a cached process holds already count as
     * available, so ending one barely moves that number — measured 352 MB before and after on a
     * TCL set with a dozen apps killed. `MemFree` is what actually grows, it is readable by any
     * app, and it is the figure the other launchers put on screen ("released 328 MB").
     */
    private fun freeMb(): Int = runCatching {
        File("/proc/meminfo").useLines { lines ->
            lines.mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 2 && parts[0] == "MemFree:") parts[1].toLongOrNull() else null
            }.firstOrNull()
        }
    }.getOrNull()?.div(1024L)?.toInt() ?: 0

    /** Whether `su` answers: checked once, since it cannot change while Home runs. */
    @Volatile
    private var suChecked = false

    @Volatile
    private var suWorks = false

    private fun rooted(): Boolean {
        if (suChecked) return suWorks
        suChecked = true
        suWorks = runCatching {
            val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val ok = awaitExit(p, 3) && p.inputStream.bufferedReader().readText().contains("uid=0")
            p.destroy()
            ok
        }.getOrDefault(false)
        DiagLog.i("cleanup: su available=$suWorks")
        return suWorks
    }

    /** One `su` for the whole list: one process per app would take longer than the cleanup is worth. */
    private fun forceStopAll(packages: List<String>) {
        packages.chunked(40).forEach { batch ->
            val command = batch.joinToString("; ") { "am force-stop $it" }
            runCatching {
                val p = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
                awaitExit(p, 20)
                p.destroy()
            }
        }
    }
}

/**
 * 等进程退出，最多 [seconds] 秒。`Process.waitFor(timeout, unit)` 是 API 26+，
 * 5.x 上直接调会 NoSuchMethodError，所以老系统退化成「等它结束」。
 */
private fun awaitExit(p: Process, seconds: Long): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= 26) {
        p.waitFor(seconds, java.util.concurrent.TimeUnit.SECONDS)
    } else {
        p.waitFor()
        true
    }
}.getOrDefault(false)
