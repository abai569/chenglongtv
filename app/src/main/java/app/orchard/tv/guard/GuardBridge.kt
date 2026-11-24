package app.orchard.tv.guard

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle

/**
 * 手机端（橙龙桌面工具）近距离配置守护的通道，照竞品 CleanYourTV 的 `content call` 做法。
 *
 * 为什么不全靠广播：有的固件把 `am broadcast` 拦了（隐式广播限制、或厂商改过 AMS），
 * 但 `content call` 走的是 Provider，一般还能用；两条路同时留着，管理器先试 Provider 再退广播。
 *
 * 只认 adb（uid 2000）和 root（uid 0）以及本应用自己，别的第三方应用调不了。
 * 用法（管理器里就是这么发的）：
 *   content call --uri content://app.chenglong.tv.guard.bridge --method status
 *   content call --uri content://app.chenglong.tv.guard.bridge --method bind --extra exclusive true
 */
class GuardBridge : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val bundle = Bundle()
        val ctx = context?.applicationContext
        if (ctx == null) {
            bundle.putString("result", "fail no-context")
            return bundle
        }
        if (!callerAllowed(ctx)) {
            bundle.putString("result", "fail denied（只允许 adb / root 调）")
            return bundle
        }
        bundle.putString(
            "result",
            when (method) {
                "status" -> status(ctx)
                "bind" -> SelfBind.forceBind(ctx, extras?.getBoolean("exclusive") ?: (arg == "exclusive"))
                "unbind" -> SelfBind.unbind(ctx)
                "start" -> startGuard(ctx)
                "recover" -> SelfBind.forceBind(ctx, extras?.getBoolean("exclusive") ?: false) + " | " + startGuard(ctx)
                else -> "fail 不认识的 method=$method（可用 status/bind/unbind/start/recover）"
            },
        )
        return bundle
    }

    private fun status(ctx: Context): String {
        val snap = SelfBind.snapshot(ctx)
        val perm = if (SelfBind.permissionOk(ctx)) "1" else "0"
        return "ok component=${SelfBind.componentOf(ctx)} in_list=${snap.inList} enabled=${snap.enabled} " +
            "count=${snap.count} write_perm=$perm keep_adb=${GuardSetup.keepAdb(ctx)} " +
            "guard=${GuardSetup.isEnabled(ctx)} filter_home=${GuardSetup.forceFilterHome(ctx)}"
    }

    private fun startGuard(ctx: Context): String {
        GuardSetup.ensureEnabled(ctx)
        val out = StringBuilder()
        val usage = runCatching {
            val intent = Intent().setClassName(ctx.packageName, UsageGuardService::class.java.name)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(intent) else ctx.startService(intent)
        }
        out.append(if (usage.isSuccess) "usage=started" else "usage=fail(${usage.exceptionOrNull()?.javaClass?.simpleName})")
        // 无障碍服务不能 startService（系统会拒），只能靠 forceBind 让 AccessibilityManagerService 去绑。
        out.append(" home=via-bind")
        return "ok $out"
    }

    /** 只认 shell（2000）、root（0）和自己。 */
    private fun callerAllowed(ctx: Context): Boolean {
        val uid = Binder.getCallingUid()
        return uid == 0 || uid == 2000 || uid == android.os.Process.myUid() ||
            runCatching {
                ctx.packageManager.getPackagesForUid(uid)?.contains(ctx.packageName) == true
            }.getOrDefault(false)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
