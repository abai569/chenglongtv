package app.orchard.tv.system

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Frees the memory other apps keep in the background.
 *
 * Android's own Recent-tasks screen has a "clear all" button, and most boxes have a one-tap cleaner
 * of their own. Some firmware drops the Recent-tasks screen altogether (the CM311-1A build on an
 * M401A box reports `mRecentsComponent=null`), so Home offers the same one-tap action itself.
 *
 * Ending a process is done in two different ways, because the two kinds of app need opposite
 * treatment (measured on a 54-package box, 2026-11-15):
 *
 * 1. Third-party apps: `kill -9` on the pids one `ps` already listed — 15 ms a process, ten in
 *    152 ms, all in one `su`. `am force-stop` was 870 ms each and is only kept as the fallback for
 *    a box where `ps` cannot be read. The trade is that `kill -9` does not mark a package stopped,
 *    so the app may come back on its own later; finishing in about a second is worth that.
 * 2. System packages: `killBackgroundProcesses` only, a few milliseconds each. Force-stopping them
 *    breaks the set itself — `com.android.bluetooth` drops the remote's HID link, Settings stops
 *    opening, and the package installer's flow dies — while the system restarts them anyway.
 *
 * The old path force-stopped all ~50 packages one by one, which took about 43 seconds and made
 * the overlay sit there long enough to be reported as a hang. Splitting it in two brought that to
 * 8.7 s; skipping the packages that have no process at all brought it under a second when the box
 * is idle — `su -c ps` lists every process in 157 ms, and force-stopping an app that is not
 * running frees nothing, it only costs its 870 ms.
 *
 * `ps` is only a filter. When it cannot be read (no su, or a `ps` that prints nothing usable) the
 * cleanup falls back to the previous behaviour — every third-party app force-stopped — so a box
 * where the filter fails still cleans, it just takes the old few seconds.
 *
 * Numbers reported here are measured, not guessed: free memory is read from `/proc/meminfo` before
 * and after, and what the owner is told is the difference. No "N apps ended" count is reported —
 * `getRunningAppProcesses` only ever returns the caller's own processes on API 22+, so such a count
 * would be a constant zero.
 *
 * A few packages are left alone on purpose: Home itself, the system UI, the keyboard (every enabled
 * input method, not just the current one, since a TV remote often switches between two), and
 * Bluetooth — stopping it takes the remote and any A2DP speaker down with it.
 */
object Cleanup {
    /**
     * What a cleanup actually did: the memory it gave back, as measured.
     *
     * [restricted] is true on Android 14 and later without root: the platform no longer lets an
     * ordinary app end another app's processes (`killBackgroundProcesses` becomes a request the
     * system may ignore), so a zero here does not mean "nothing to clean" — the UI says so instead
     * of pretending it worked.
     */
    data class Result(val freedMb: Int, val restricted: Boolean = false)

    private val WHITESPACE = Regex("\\s+")

    /** A ceiling so one odd `ps` cannot turn into a kill of the whole box. */
    private const val MAX_PIDS = 40

    /** Packages never touched: the keyboard in use, the system UI, Bluetooth, and Home itself. */
    private fun keep(context: Context): Set<String> {
        val pm = context.packageManager
        val ime = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
        )?.substringBefore('/')
        val kept = mutableSetOf(
            context.packageName,
            "com.android.systemui",
            "android",
            // 停了它，遥控器的 HID 和音响的 A2DP 会一起断。
            "com.android.bluetooth",
        )
        ime?.let { kept += it }
        // Any enabled input method, not just the current one: a TV remote often switches between two.
        runCatching {
            pm.queryIntentServices(android.content.Intent("android.view.InputMethod"), 0)
                .forEach { kept += it.serviceInfo.packageName }
        }
        return kept
    }

    /**
     * Ends the background work it may, and reports what really changed. Runs off the main thread:
     * asking the package manager about a hundred apps, and waiting for `su am`, takes a while.
     */
    fun run(context: Context): Result {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return Result(0)
        val startedAt = SystemClock.elapsedRealtime()
        val kept = keep(context)
        val installed = runCatching {
            context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        }.getOrDefault(emptyList())

        // 两组分开处理：第三方要「停住」，系统包只「杀进程」。见类注释里的实测数字。
        val thirdParty = installed
            .filter { it.packageName !in kept && it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .map { it.packageName }
        val system = installed
            .filter { it.packageName !in kept && it.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
            .map { it.packageName }
        if (thirdParty.isEmpty() && system.isEmpty()) return Result(0)

        val freeBefore = freeMb()
        val rooted = rooted()
        // Android 14 起，普通应用杀不掉别人的进程：killBackgroundProcesses 只是「请求」，
        // 系统可以不理。没有 root 时如实告诉用户，不把 0 说成「没有可清理的」。
        val restricted = Build.VERSION.SDK_INT >= 34 && !rooted

        // 只处理真有进程的包：停一个没在跑的应用一个字节都省不出来。
        // 读不到 ps 时退回老办法（第三方成批 force-stop），别把清理变成什么都不做。
        val procs = runningProcesses()
        var killedPids = 0
        if (rooted && procs != null) {
            // 一次 ps 拿 pid，一条 su 里全 kill -9：耗时与应用装了多少无关。
            val pids = thirdParty.mapNotNull { pidOf(it, procs) }
            val batch = pids.take(MAX_PIDS)
            if (pids.size > batch.size) {
                DiagLog.i("cleanup: ${pids.size} third-party pids, only $MAX_PIDS killed this round")
            }
            if (batch.isNotEmpty()) killPids(batch)
            killedPids = batch.size
        } else if (rooted) {
            // ps 读不到：退回成批 force-stop，慢几秒，但确实清得动。
            forceStop(thirdParty)
        }
        // 系统包永不 stop、永不 kill -9：不设 stopped 态，系统可以立刻把它们拉回来，毫秒级返回。
        // 没有 su 时第三方也只能走这条路（尽力结束后台进程，不设 stopped 态）。
        val bg = if (rooted) system.filter { procs == null || pidOf(it, procs) != null } else system + thirdParty
        for (pkg in bg) runCatching { am.killBackgroundProcesses(pkg) }

        // 进程退出到内存统计更新之间有延迟，数字才不是 0。
        Thread.sleep(800)
        val freed = (freeMb() - freeBefore).coerceAtLeast(0)
        val psNote = if (procs == null) "ps unavailable" else "ps ${procs.size} procs"
        DiagLog.i(
            "cleanup: $psNote; killed $killedPids third-party pids, bg ${bg.size} system, " +
                "freed ${freed}mb in ${SystemClock.elapsedRealtime() - startedAt}ms, rooted=$rooted, restricted=$restricted",
        )
        return Result(freed, restricted)
    }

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

    /**
     * Every running process as name → pid, or null when they cannot be read.
     *
     * The box's own `ps` is used: toolbox on 7.1 (which rejects `-A -o`), toybox later. Both list
     * every process and put the name in the last column, `:remote`-style suffixes included, so the
     * only parsing needed is "second column is the pid, last column is the name". 157 ms on the
     * test box for 150 processes.
     */
    private fun runningProcesses(): Map<String, Int>? {
        val text = try {
            val p = ProcessBuilder("su", "-c", "ps").redirectErrorStream(true).start()
            val finished = awaitExit(p, 5)
            val out = p.inputStream.bufferedReader().readText()
            p.destroy()
            if (finished) out else null
        } catch (e: Exception) {
            DiagLog.i("cleanup: ps failed: ${e.message}")
            null
        } ?: return null
        val procs = HashMap<String, Int>()
        for (line in text.lineSequence()) {
            val parts = line.trim().split(WHITESPACE)
            if (parts.size < 3) continue
            val pid = parts[1].toIntOrNull() ?: continue
            val name = parts.last().substringBefore(':')
            if (name.contains('.')) procs.getOrPut(name) { pid }
        }
        return procs.takeIf { it.isNotEmpty() }
    }

    /**
     * The pid of [pkg], or null when it has no process.
     *
     * A name the kernel truncated to 15 characters still counts — `TASK_COMM_LEN` can cut
     * `com.chenglongys.tv` down to `com.chenglongys.` — so a long enough name that our package
     * starts with is taken as the same app.
     */
    private fun pidOf(pkg: String, procs: Map<String, Int>): Int? {
        procs[pkg]?.let { return it }
        return procs.entries.firstOrNull { (name, _) -> name.length >= 15 && pkg.startsWith(name) }?.value
    }

    /**
     * One `kill -9` for the whole list, in a single `su`: 15 ms a process, 152 ms for ten, so the
     * cost does not grow with what the box has installed the way `am force-stop` did (870 ms each).
     *
     * The trade is real: `kill -9` does not mark a package stopped, so the app may start itself
     * again a little later. That is the price of finishing in a second instead of two minutes.
     */
    private fun killPids(pids: List<Int>) {
        runCatching {
            val p = ProcessBuilder("su", "-c", "kill -9 ${pids.joinToString(" ")}")
                .redirectErrorStream(true)
                .start()
            awaitExit(p, 10)
            p.destroy()
        }
    }

    /** One `su` answers: checked once, since it cannot change while Home runs. */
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

    /**
     * Only for a box whose `ps` cannot be read: `am force-stop` marks the package stopped, which
     * `kill -9` does not, at 870 ms an app. Runs one `su` per ten apps rather than one per app.
     */
    private fun forceStop(packages: List<String>) {
        packages.chunked(10).forEach { batch ->
            val command = batch.joinToString("; ") { "am force-stop $it" }
            runCatching {
                val p = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
                awaitExit(p, 15)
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
