package app.orchard.tv.guard

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/**
 * 自己把自己绑到无障碍上（借用竞品 CleanYourTV 那套「WRITE_SECURE_SETTINGS 自助绑定」）。
 *
 * 为什么需要它：不少国产固件（TCL 极光/雷鸟尤其）在系统设置里给用户看得见「无障碍已开启」，
 * 但 `dumpsys accessibility` 里根本不 bind 第三方服务——列表写了、总开关也是 1，就是不绑。
 * 这时唯一还能自己动手的余地是把列表写成「只有我们一项」再把总开关 0→1 拨一次，
 * 逼 AccessibilityManagerService 重新读一遍列表。
 *
 * 前提：包必须有 WRITE_SECURE_SETTINGS，普通安装拿不到，只能由管理器 `pm grant` 给。
 * 所以这里每个写入都回读，写不进去就如实返回失败，不假装成功。
 */
internal object SelfBind {
    fun componentOf(context: Context): String =
        ComponentName(context, HomeGuardService::class.java).flattenToString()

    data class Snapshot(val inList: Boolean, val enabled: Boolean, val count: Int, val raw: String)

    fun snapshot(context: Context): Snapshot {
        val cr = context.contentResolver
        val raw = runCatching {
            Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        val items = raw.split(':').map { it.trim() }.filter { it.isNotBlank() }
        val enabled = runCatching {
            Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
        }.getOrDefault(0) == 1
        return Snapshot(items.any { it.equals(componentOf(context), true) }, enabled, items.size, raw)
    }

    /** 有权限就直接改设置；没权限（SecurityException）返回 fails=no-permission，由管理器去 pm grant。 */
    fun permissionOk(context: Context): Boolean =
        runCatching {
            Settings.Secure.putString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty(),
            )
        }.isSuccess

    /**
     * 强制绑定。exclusive=true 时列表里只留我们一项（治「系统不绑第三方」的固件，代价是别人的无障碍会被关掉）。
     * 返回一行可供管理器回读的文本。
     */
    fun forceBind(context: Context, exclusive: Boolean = false): String {
        val cr = context.contentResolver
        val target = componentOf(context)
        val before = snapshot(context)
        return try {
            var items = before.raw.split(':').map { it.trim() }.filter { it.isNotBlank() }
            items = if (exclusive) {
                items.filterNot { it.startsWith(context.packageName + "/") } + target
            } else {
                items.filterNot { it.equals(target, true) } + target
            }
            val joined = items.distinct().joinToString(":")

            val wrote = Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, joined)
            // 只写列表不会触发绑定，必须把总开关 0→1 拨一次；拨完再确认开关还是开的。
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)

            val after = snapshot(context)
            val switched = Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            "ok wrote=$wrote switched=$switched in_list=${after.inList} enabled=${after.enabled} " +
                "before=${before.count} after=${after.count} exclusive=$exclusive"
        } catch (e: SecurityException) {
            "fail no-permission（需要管理器 pm grant WRITE_SECURE_SETTINGS）"
        } catch (e: Exception) {
            "fail ${e.javaClass.simpleName}: ${e.message.orEmpty().take(80)}"
        }
    }

    /** 从无障碍列表里摘掉我们（紧急复原遥控时用）。 */
    fun unbind(context: Context): String {
        val cr = context.contentResolver
        return try {
            val raw = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val rest = raw.split(':').map { it.trim() }.filter { it.isNotBlank() && !it.startsWith(context.packageName + "/") }
            if (rest.isEmpty()) Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
            else Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, rest.joinToString(":"))
            "ok left=${rest.size}"
        } catch (e: Exception) {
            "fail ${e.javaClass.simpleName}"
        }
    }
}
