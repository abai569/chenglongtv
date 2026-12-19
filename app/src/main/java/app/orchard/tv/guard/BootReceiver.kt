package app.orchard.tv.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import app.orchard.tv.BuildConfig
import app.orchard.tv.MainActivity
import app.orchard.tv.system.DiagLog
import kotlin.concurrent.thread

/**
 * After a real reboot: restore Home Guard, and if the firmware still hands Home to its own
 * launcher, open Aerial. Starting an activity from a receiver needs the "display over other apps"
 * permission on Android 10+, which tools/install.sh grants.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Exported for the boot broadcasts only; anything else could use it to pull Aerial forward.
        val action = intent.action
        if (BuildConfig.FLAVOR != "guard") {
            DiagLog.i("boot: standard flavor ignores guard boot receiver")
            return
        }
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED && GuardSetup.isTclFirmware(context)) {
            DiagLog.i("boot: TCL firmware; deferring guard and desktop start to BOOT_COMPLETED")
            return
        }
        // Off the main thread: putting the guard back is settings, AccountManager and sync calls
        // into system_server, and the broadcast's timeout counts every one. XGIMI Z6X (Android 8)
        // sends LOCKED_BOOT_COMPLETED again when the screen locks, while the screensaver's film
        // decodes and the system answers slowly; the receiver ran out of time there and the TV
        // reported Aerial as not responding (issue #614).
        val pending = goAsync()
        val start = SystemClock.elapsedRealtime()
        thread(name = "AerialBoot") {
            try {
                onBoot(context, action)
            } finally {
                pending.finish()
                // In the diagnostics: how long the slow side of #614 takes on the TV at hand.
                DiagLog.i("${action.substringAfterLast('.')} handled in ${SystemClock.elapsedRealtime() - start} ms")
            }
        }
    }

    private fun onBoot(context: Context, action: String) {
        val unlocked = GuardSetup.isUserUnlocked(context)
        if (unlocked) {
            startUsageGuard(context)
            GuardSetup.ensureEnabled(context)
        }
        // Before the unlock too: MainActivity shows the picture the boot left behind and becomes
        // the real Home in that same window once the user is unlocked, so the TV goes straight to
        // Aerial instead of showing the firmware's launcher first (the fan's TCL, 2026-11-20).
        // The rescan and the settings below wait for the unlock: they read storage this user cannot
        // see yet.
        val locked = action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        if (!locked) GuardSetup.rescanIfMissing(context)
        // Also when Aerial is the default Home: some firmwares start their own launcher at boot
        // regardless (Skyworth/Coolita 8R145, issue #43).
        // A guard that is already running looks at what is in front before taking Home: by the time
        // this arrives, an HDMI-CEC source may already have switched the TV to its input. It still
        // has to look: on Xiaomi MiTV-MTEQ0 (Android 10) it is bound ~20 s before BOOT_COMPLETED,
        // never sees PatchWall's windows, and the take-over at bind time did not stick (issue #154).
        if (HomeGuardService.onBootCompleted()) return
        // JMGO S60 (Amlogic T968): Settings' "Startup Source" has the TV open that input itself at
        // power-on, seconds before BOOT_COMPLETED (2026-11-07: the input at 08:00:43, Aerial at
        // 08:00:51, the input then finished). Coming to the front here covered it. Home Guard leaves
        // the input's player alone, and Home still brings Aerial back on this TV.
        if (!locked && GuardSetup.startsOnSignalSource(context)) {
            DiagLog.i("boot: the TV starts on a signal source; leaving it")
            return
        }
        if (MainActivity.leftForAnApp) {
            DiagLog.i("boot: an app opened from Aerial is in front; leaving it")
            return
        }
        runCatching {
            context.startActivity(MainActivity.bringBackIntent(context))
            DiagLog.i("boot: Aerial brought forward" + if (locked) " before the unlock" else "")
        }.onFailure {
            DiagLog.i("boot: Aerial not brought forward: ${it.message ?: it.javaClass.simpleName}")
        }
    }

    /**
     * 第二道保险：开机就把使用记录守护拉起（只在「使用情况访问」已授权时才起，没授权它什么也做不了，
     * 系统还会每分钟骂一句后台启动）。用 startForegroundService 是 Android 8+ 的要求，
     * 服务自己 onCreate 里就 startForeground，不会踩 5 秒超时。
     */
    private fun startUsageGuard(context: Context) {
        if (!UsageGuardService.usageAccessGranted(context)) return
        runCatching {
            val intent = Intent(context, UsageGuardService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            DiagLog.i("boot: usage guard started")
        }.onFailure { DiagLog.i("boot: usage guard 起不来：${it.message ?: it.javaClass.simpleName}") }
    }
}
