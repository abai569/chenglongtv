package app.orchard.tv.system

import android.content.Context
import androidx.core.content.edit
import app.orchard.tv.settings.AerialSettings

/**
 * 开机动画：开机（或待机唤醒）后先让壁纸单独播放几秒，再淡入桌面图标与时钟。
 *
 * 只在「这一次开机」或「这一次唤醒」播一次，不重复：判据沿用 [BootOpen] 那套——真开机看
 * kernel 的 boot_id，待机唤醒看最近一次熄屏的时刻，两者都随这次事件变，播过就记下来。
 */
object BootIntro {

    private const val PREFS = "system"
    private const val KEY_DONE = "boot_intro_done"
    private const val KEY_SCREEN_OFF_ELAPSED = "screen_off_elapsed"

    /** 这一次该不该播：开关打开、触发模式对得上、且这一次还没播过。 */
    fun due(context: Context): Boolean {
        if (!AerialSettings.bootAnimation) {
            DiagLog.i("boot intro: skipped, setting disabled")
            return false
        }
        val token = token(context)
        if (token == null) {
            DiagLog.i("boot intro: skipped, no trigger token for ${AerialSettings.bootAnimationTrigger}")
            return false
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val done = prefs.getString(KEY_DONE, null)
        val due = done != token
        val state = if (due) "due" else "skipped, already played"
        DiagLog.i("boot intro: $state; trigger=${AerialSettings.bootAnimationTrigger}; token=$token")
        return due
    }

    /** 播完（或被跳过）记一笔，这一次不再播。 */
    fun markPlayed(context: Context) {
        val token = token(context) ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_DONE, token) }
    }

    /**
     * 这一次事件的标识：真开机用 boot_id，待机唤醒用最近一次熄屏的时刻。
     * 读不到就返回 null——宁可不播，也不要在每次启动时重播。
     */
    private fun token(context: Context): String? = when (AerialSettings.bootAnimationTrigger) {
        "wake" -> {
            val off = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_SCREEN_OFF_ELAPSED, 0L)
            // 熄屏时刻被 apply 清过（0）说明不是从待机回来，宁可退到这次开机算一次
            if (off > 0L) "wake:$off" else BootOpen.BOOT_ID?.let { "boot:$it" }
        }
        else -> BootOpen.BOOT_ID?.let { "boot:$it" }
    }
}
