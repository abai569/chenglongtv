package app.orchard.tv.system

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.guard.HomeGuardService
import app.orchard.tv.guard.UsageGuardService

/** Read-only system probes; changes are made through the system's own settings UI. */
object HomeConfiguration {
    private const val PREFS = "home_configuration"
    private const val ORIGINAL = "original_home"

    /** 一项守护检查。[ok] 为 null 表示固件不支持（如非 TCL 的自启动 op），不算缺失。 */
    data class Check(val id: String, val ok: Boolean?)

    data class State(
        val home: String?,
        val guardEnabled: Boolean,
        val guardRunning: Boolean,
        val original: String?,
        val restoring: Boolean,
        /** 「重新检测守护状态」展开的逐项授权检查；id → ControlCenter 里映射成文案。 */
        val checks: List<Check> = emptyList(),
    )

    fun read(context: Context): State {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val home = context.packageManager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.let { ComponentName(it.packageName, it.name).flattenToString() }
            ?.takeUnless { it.contains("ResolverActivity") || it.contains("ChooserActivity") }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return State(
            home,
            GuardSetup.isEnabled(context),
            HomeGuardService.isRunning,
            prefs.getString(ORIGINAL, null),
            prefs.getBoolean("restoring", false),
            checks(context),
        )
    }

    /**
     * 逐项授权检查（2026-12-03）：全部应用内自查，不需要 ADB。
     *
     * 两个 flavor 都列（2026-12-05）：标准版同样有本机 ADB 通道（LocalGuardAdb），
     * 点「自动补齐守护授权」会走电视本机 ADB 一次把这些项开齐，列出来才是「缺了能修」。
     * 标准版照样需要它们：用量统计给 UsageGuardService 判断前台应用、通知监听让守护被强杀后
     * 复活、悬浮窗用于后台拉起、自启动用于开机自启、WRITE_SECURE_SETTINGS 用于把守护写回系统。
     *
     * 这里不列「无障碍」：页面上方那行「无障碍服务：已开启」就是同一个判定
     * （GuardSetup.isEnabled），重复列一遍只会让人以为有两件事。
     */
    private fun checks(context: Context): List<Check> = listOf(
        // checkSelfPermission 是 API 23 才有的；本项目 minSdk 21，21/22 上权限在安装时就给了，
        // 按「已授予」算（旧系统上这个权限本来也拿不到运行时检查）。
        Check("secure", secureGranted(context)),
        Check("listener", androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)),
        Check("usage", UsageGuardService.usageAccessGranted(context)),
        Check("overlay", overlayGranted(context)),
        // 自启动（APP_AUTO_START）不列：固件按包名存、反射按 uid 读，两边维度对不上，
        // TCL 上明明授权成功了却显示「不适用」。授权脚本仍会设这个 op，只是不再显示这一行。
    )

    /** 安全设置写入权限：23 以后查运行时授权，更早的系统一律按已授予算。 */
    private fun secureGranted(context: Context): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    /**
     * 悬浮窗权限：Settings.canDrawOverlays 是 API 23 才有的；21/22 上没有这个权限概念，
     * 返回 null —— 页面上显示「不适用」，不算缺失。
     */
    private fun overlayGranted(context: Context): Boolean? =
        if (android.os.Build.VERSION.SDK_INT >= 23) Settings.canDrawOverlays(context) else null

    /**
     * 厂商自启动 op（TCL：APP_AUTO_START，安卓 14 固件改名 AUTO_START）。op 名不在标准枚举里，
     * 只能反射 AppOpsManager.checkOpNoThrow(String,…)；固件不认识（MODE_ERRORED / 抛异常）就是
     * null —— 在非 TCL 设备上这项显示「不适用」，不算缺失。
     */
    private fun autoStartAllowed(context: Context): Boolean? = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val check = AppOpsManager::class.java.getMethod(
            "checkOpNoThrow", String::class.java, Int::class.javaPrimitiveType, String::class.java)
        val uid = context.applicationInfo.uid
        var seen = false
        var allowed = false
        for (op in listOf("APP_AUTO_START", "AUTO_START")) {
            val mode = runCatching { check.invoke(appOps, op, uid, context.packageName) as Int }.getOrNull()
                ?: continue
            // MODE_ERRORED：这个 op 名固件不认识，换下一个候选。
            if (mode == AppOpsManager.MODE_ERRORED) continue
            seen = true
            if (mode == AppOpsManager.MODE_ALLOWED) allowed = true
        }
        if (seen) allowed else null
    }.getOrNull()

    fun rememberOriginal(context: Context): State {
        val state = read(context)
        if (state.original == null && state.home != null && !state.home.startsWith(context.packageName + "/")) {
            // apply() 不是 commit()：原来同步落盘（fsync），在界面组合阶段做会卡一帧。
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ORIGINAL, state.home).apply()
        }
        return read(context)
    }

    fun begin(context: Context, restoring: Boolean) {
        rememberOriginal(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("restoring", restoring).apply()
        // 非「恢复原桌面」= 用户重新开启守护/配置：清掉「用户主动关闭」标志，
        // 否则 GuardSetup.ensureEnabled 会一直拦着，守护再也开不起来。
        if (!restoring) app.orchard.tv.guard.GuardSetup.setUserDisabledGuard(context, false)
    }
}
