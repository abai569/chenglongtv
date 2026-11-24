package app.orchard.tv.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.datitv.app.LockScreenActivity
import com.datitv.app.LockScreenService
import com.datitv.app.QuizBridge

/**
 * 答题解锁：答题的后台组件在桌面包里始终启用（不再挂在开关上），由 datitv 自己计时、自己锁屏。
 * 开关只表示「到点要不要锁」，不会停掉后台服务，也不会禁用组件；
 * 唯一真源是 datitv 那边的 AppSettings.isServiceEnabled，桌面这边只读它、写它。
 */
object QuizLink {
    private const val PREFS = "quiz_link"

    /** 老版本用这个键禁用两个组件；现在只用于迁移，读到就删掉。 */
    private const val KEY_ENABLED_LEGACY = "enabled"

    private fun components(context: Context) = listOf(
        ComponentName(context, LockScreenService::class.java),
        ComponentName(context, LockScreenActivity::class.java),
    )

    /** 开关 = datitv 的「守护是否生效」；桌面不再自己存一份。 */
    fun enabled(context: Context): Boolean =
        runCatching { QuizBridge.settings(context).isServiceEnabled }.getOrDefault(true)

    /**
     * 组件常启用。老版本把开关关掉时会 `setComponentEnabledSetting(... DISABLED)`，
     * 那两个组件一旦留在 disabledComponents 里，之后再发 ACTION_START / 闹钟到点
     * 系统只会回 "not found"（盒子 10.0.0.249 上就是这个现场）。这里无条件拉回启用。
     * 幂等：已经是启用状态就不写，避免每次启动都打一次 PackageManager。
     */
    fun ensureComponentsEnabled(context: Context) {
        val pm = context.packageManager
        for (component in components(context)) {
            runCatching {
                if (pm.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                    pm.setComponentEnabledSetting(
                        component,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                    DiagLog.i("quiz: 组件已恢复启用 ${component.className}")
                }
            }
        }
    }

    /**
     * 一次性迁移老开关：把 `quiz_link.enabled` 删掉，并恢复被它禁用的组件。
     * 在 Application.onCreate 里调，保证「网页先于桌面启动」的路径也覆盖到
     * （LocalAdminServer 就在这个进程里，它写设置时会发 ACTION_ENSURE_RUNNING）。
     */
    fun migrateLegacySwitch(context: Context) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.contains(KEY_ENABLED_LEGACY)) {
                val legacyOn = prefs.getBoolean(KEY_ENABLED_LEGACY, true)
                prefs.edit().remove(KEY_ENABLED_LEGACY).apply()
                val state = QuizBridge.settings(context)
                if (!legacyOn) {
                    state.isServiceEnabled = false
                    state.isLockPending = false
                    state.clearWatchDeadline()
                    DiagLog.i("quiz: disabled guardian state from the legacy-disabled guardian")
                } else if (state.watchDeadline <= 0L && state.isLockPending) {
                    state.isLockPending = false
                    DiagLog.i("quiz: cleared orphaned pending flag without a deadline")
                }
                DiagLog.i("quiz: 迁移旧开关 quiz_link.enabled=$legacyOn → 以 datitv 守护状态为准")
            }
            ensureComponentsEnabled(context)
        }
    }

    /**
     * 用户点开关：on = 守护生效、到点锁屏；off = 只停「到点锁屏」，服务与网页保持运行。
     * 组件永远不禁用。
     */
    fun setEnabled(context: Context, on: Boolean) {
        ensureComponentsEnabled(context)
        runCatching {
            val st = QuizBridge.settings(context)
            if (on) {
                st.isServiceEnabled = true
                if (st.watchDeadline <= 0L) st.grantMinutes(st.rewardMinutes)
            } else {
                st.isServiceEnabled = false
                st.clearWatchDeadline()
                st.isLockPending = false
            }
        }
        val svc = Intent(context, LockScreenService::class.java)
        if (on) {
            // 组件刚启用就发 ACTION_START：走显式 Intent + startForegroundService，
            // 否则部分固件直接回 "not found"（logcat 里那三条就是组件被禁用时发的）。
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, svc.setAction(LockScreenService.ACTION_START))
                } else {
                    context.startService(svc.setAction(LockScreenService.ACTION_START))
                }
            }
        } else {
            // 只暂停守护：ACTION_PAUSE_GUARDIAN 停计时/撤闹钟/收答题层，但服务留在跑，
            // 家长网页（AdminWebService）不跟着断。不要在这里 stopService。
            runCatching { context.startService(svc.setAction(LockScreenService.ACTION_PAUSE_GUARDIAN)) }
        }
        DiagLog.i("quiz: 答题守护 ${if (on) "开" else "关"}（组件始终启用，${if (on) "到点锁屏" else "仅停到点锁屏"}）")
    }

    /**
     * 启动/升级时把状态推给 datitv。三件事：
     * 1) 迁移老开关、拉回被禁用的组件；
     * 2) 用户自己关着（isServiceEnabled=false）就什么都不做，不强开；
     * 3) 开着时发 ACTION_ENSURE_RUNNING 而不是 ACTION_START —— ACTION_START 会
     *    grantMinutes(rewardMinutes) 重新起算，启动一次就把剩余时间重置掉。
     */
    fun syncGuard(context: Context) {
        runCatching {
            migrateLegacySwitch(context)
            val st = QuizBridge.settings(context)
            if (!st.isServiceEnabled) {
                DiagLog.i("quiz: 守护本来是关的，启动不同步、不强开")
                return@runCatching
            }
            if (st.watchDeadline <= 0L && !st.isLockPending) {
                st.grantMinutes(st.rewardMinutes)
                DiagLog.i("quiz: 初次同步无 deadline，按奖励时长初始化计时")
            }
            val svc = Intent(context, LockScreenService::class.java)
                .setAction(LockScreenService.ACTION_ENSURE_RUNNING)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, svc)
            } else {
                context.startService(svc)
            }
        }
    }

    /** 打开 datitv 的答题页。它见到「没到点」会自己关掉，所以先标一个待锁状态。 */
    fun answer(context: Context) {
        runCatching { QuizBridge.settings(context).isLockPending = true }
        runCatching {
            context.startActivity(
                QuizBridge.answerIntent(context, testMode = false)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            DiagLog.i("quiz: the answer page would not open: ${it.javaClass.simpleName}")
        }
    }

    /** 试答一次：不要求真的到点，答完也照常加时，家长用来确认题库和奖励都通。 */
    fun testAnswer(context: Context) {
        runCatching { context.startActivity(QuizBridge.answerIntent(context, testMode = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { DiagLog.i("quiz: the test answer page would not open: ${it.javaClass.simpleName}") }
    }

    /** 打开 datitv 家长页：每题奖励、题库、家长网页二维码、设备保护都在里面。 */
    fun settingsPage(context: Context) {
        runCatching { context.startActivity(QuizBridge.settingsIntent(context)) }
            .onFailure {
                DiagLog.i("quiz: the settings page would not open: ${it.javaClass.simpleName}")
            }
    }

    fun rewardMinutes(context: Context): Int =
        runCatching { QuizBridge.settings(context).rewardMinutes }.getOrDefault(5)

    fun setRewardMinutes(context: Context, minutes: Int) {
        runCatching { QuizBridge.settings(context).rewardMinutes = minutes.coerceIn(1, 120) }
    }

    fun questionCount(context: Context): Int =
        runCatching { QuizBridge.questionCount(context) }.getOrDefault(0)
}
