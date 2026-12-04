package app.orchard.tv.guard

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import app.orchard.tv.MainActivity
import app.orchard.tv.system.DiagLog

/**
 * 第二道保险：不靠无障碍，用「使用记录 + 前台服务」把橙龙桌面拉回前台。
 *
 * 为什么要有它：有些固件（小米 PatchWall、部分 TCL/海信、以及开了「无障碍自动回收」的盒子）
 * 会把无障碍服务回收掉，HomeGuardService 一停，桌面就再也回不来了。这个服务只用两样东西：
 *  - PACKAGE_USAGE_STATS（使用记录，系统设置里给「使用情况访问」，或 `appops set … GET_USAGE_STATS allow`）
 *  - SYSTEM_ALERT_WINDOW（悬浮窗，额外好处是 Android 10+ 允许从后台启动 Activity）
 * 每 1.2 秒读一次「谁刚到了前台」，只要到前台的是别的桌面（不是我们自己的包），就把我们拉回。
 *
 * 不做的事：
 *  - 不读屏幕内容，不读其它应用的数据，只要「哪个包在前台」这一个事实；
 *  - 用户从橙龙桌面里主动点开原厂桌面（设置页那个入口）时不动手，见 [deliberateOpen]；
 *  - 屏幕灭着不动手，不替用户点亮。
 *
 * 由管理器用 `am start-foreground-service -n <包名>/app.orchard.tv.guard.UsageGuardService`
 * 拉起，开机由 BootReceiver 兜一层；不需要时 `am stopservice` 停掉即可。
 */
class UsageGuardService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var stockHomes: Set<String> = emptySet()
    private var lastActAt = 0L
    private var lastSelfFrontAt = 0L
    private var quietUntil = 0L
    private var started = false
    /** 连续几次没能前台化；用来决定还补不补拉。 */
    private var foregroundMisses = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        live = true
        startInForeground()
        stockHomes = otherHomes(this)
        DiagLog.i("usage-guard: started, other homes=$stockHomes")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 每来一次 startForegroundService()，AMS 都会把服务的 fgRequired 重新置 true，
        // 并给「当前不在前台态」的服务重新装上「N 秒内必须调 startForeground」的超时看门狗
        // （开机 60 秒内 20 秒，之后 10 秒）。看门狗到期会往主线程抛 RemoteServiceException，
        // 把整个 app.chenglong.tv 进程打崩（TCL TC8000 / Android 11，2026-12-01 22:57:49）。
        // onCreate 里那次调用发生在看门狗装上之前，对第二次及以后的 start 不作数，
        // 所以每次 onStartCommand 都要再前台化一次。开机广播、管理器「content call --method start」
        // 都会重复拉起这个服务，这条路径必须有。
        startInForeground()
        if (!started) {
            started = true
            handler.post { tick() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        live = false
        handler.removeCallbacksAndMessages(null)
        DiagLog.i("usage-guard: stopped")
        super.onDestroy()
    }

    private fun tick() {
        runCatching { check() }
        handler.postDelayed(::tick, INTERVAL_MS)
    }

    private fun check() {
        val power = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        if (!power.isInteractive) return
        if (!usageAccessGranted(this)) return
        val now = SystemClock.elapsedRealtime()
        if (now < quietUntil) return

        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val wall = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(wall - WINDOW_MS, wall) }.getOrNull() ?: return
        val picker = UsageFront.Picker()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            picker.add(event.eventType, event.packageName, event.className, event.timeStamp)
        }
        val front = picker.result() ?: return

        if (front.pkg == packageName) {
            lastSelfFrontAt = now
            return
        }
        if (front.pkg !in stockHomes) return
        // 我们刚在前台、随后原厂桌面就到前台：多半是用户自己从桌面里点开了它（设置页那个入口），别抢。
        if (lastSelfFrontAt > 0 && now - lastSelfFrontAt < 5_000) {
            quietUntil = now + 60_000
            DiagLog.i("usage-guard: ${front.pkg} 是我们刚切过去的（用户自己点的），60 秒内不抢")
            return
        }
        if (now - lastActAt < RETRY_GAP_MS) return
        lastActAt = now
        bringBack(front.pkg)
    }

    private fun bringBack(vendor: String) {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val ok = runCatching { startActivity(intent); true }.getOrDefault(false)
        DiagLog.i("usage-guard: $vendor 到了前台，把橙龙桌面拉回：${if (ok) "已发起" else "发起失败"}")
        if (!ok) {
            // 后台启动被拒（没给悬浮窗）：退一步让系统按 HOME 解析，能回来一半总比不回来强。
            runCatching {
                startActivity(
                    Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    private fun startInForeground() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "桌面守护", NotificationManager.IMPORTANCE_MIN).apply {
                description = "橙龙桌面用它确认自己还在前台"
                setShowBadge(false)
            }
            runCatching { manager.createNotificationChannel(channel) }
        }
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID)
        else @Suppress("DEPRECATION") Notification.Builder(this)
        val notification = builder
            .setContentTitle("橙龙桌面守护中")
            .setContentText("按 Home 回橙龙桌面")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notification, if (Build.VERSION.SDK_INT >= 34) FGS_SPECIAL_USE else 0)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }.onSuccess {
            foregroundMisses = 0
        }.onFailure {
            foregroundMisses++
            DiagLog.i("usage-guard: 前台服务起不来：${it.message ?: it.javaClass.simpleName}")
            // 真抛了异常，说明请求没送到 AMS，超时看门狗还挂着：隔两秒再压一次。
            // 补拉间隔必须小于 AMS 那 10 秒的看门狗，不然看门狗先到就把整个进程崩了。
            if (foregroundMisses <= FOREGROUND_MAX_MISSES) {
                handler.postDelayed({ startInForeground() }, FOREGROUND_RETRY_DELAY_MS)
            }
        }
    }

    companion object {

        /** Whether the third guard is alive: the diagnostics and the manager ask. */
        @Volatile private var live = false

        fun isRunning(): Boolean = live

        private const val CHANNEL_ID = "orchard-usage-guard"
        private const val NOTIF_ID = 0x0C01
        private const val INTERVAL_MS = 1_200L
        private const val WINDOW_MS = 6_000L
        private const val RETRY_GAP_MS = 3_000L
        /** 前台化失败后的补拉间隔；必须小于 AMS 那 10 秒的看门狗。 */
        private const val FOREGROUND_RETRY_DELAY_MS = 2_000L
        /** 最多补拉几次。 */
        private const val FOREGROUND_MAX_MISSES = 3
        /** ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE，常量比 compileSdk 老也不会报错。 */
        private const val FGS_SPECIAL_USE = 0x40000000

        /** 除我们自己以外的所有声明了 HOME 的包（原厂桌面、第三方桌面、主页替身都算）。 */
        fun otherHomes(context: Context): Set<String> {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val list = runCatching {
                context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrDefault(emptyList())
            return list.mapNotNull { it.activityInfo?.packageName }
                .filter { it != context.packageName }
                .toSet()
        }

        /** 使用记录授权没给的话，这个服务什么也做不了，先问清楚再决定跑不跑。 */
        fun usageAccessGranted(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { appOps.unsafeCheckOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), context.packageName) }.getOrNull()
            } else {
                @Suppress("DEPRECATION")
                runCatching { appOps.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), context.packageName) }.getOrNull()
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }
    }
}
