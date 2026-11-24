package app.orchard.manager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 手机端这一侧的守护桥：先用 `pm grant` 把 WRITE_SECURE_SETTINGS 给桌面，再用 `content call`
 * 让桌面自己把无障碍绑上（SelfBind），最后回读 `dumpsys accessibility` 确认真的绑上了。
 *
 * 为什么值得单独做这一套：TCL 那台 65V8-PRO 上，管理器把
 * `enabled_accessibility_services` 写对了、总开关也是 1，系统就是不 bind 第三方服务；
 * 只有让桌面在自己进程里把列表改写成「只留自己一项」再把开关拨一次，才有机会绑上。
 * 广播（app.orchard.tv.CONFIG）被固件拦掉时，`content call` 是第二条通道。
 */
internal object GuardBridge {
    private const val PERMISSION = "android.permission.WRITE_SECURE_SETTINGS"
    private const val AUTHORITY_SUFFIX = ".guard.bridge"

    private fun uriFor(pkg: String) = "content://$pkg$AUTHORITY_SUFFIX"

    /** adb 可以 grant 这条开发权限；成功的标志是 dumpsys package 里出现 granted=true。 */
    suspend fun grant(client: AdbClient, pkg: String, onLog: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        runCatching { client.shell("pm grant $pkg $PERMISSION", 20000) }
        val out = runCatching {
            client.shell("dumpsys package $pkg | grep -A1 '$PERMISSION'", 20000)
        }.getOrDefault("")
        val ok = out.contains("granted=true")
        onLog(if (ok) "✓ 已授予桌面 WRITE_SECURE_SETTINGS（守护能自己绑无障碍）" else "· 没授上 WRITE_SECURE_SETTINGS（这台固件不给 adb grant）")
        ok
    }

    /** 调 Provider 的一个 method，返回原始结果文本（拿不到就是空串）。 */
    suspend fun call(client: AdbClient, pkg: String, method: String, exclusive: Boolean = false): String =
        withContext(Dispatchers.IO) {
            val extra = if (exclusive) " --extra exclusive true" else ""
            val raw = runCatching {
                client.shell("content call --uri ${uriFor(pkg)} --method $method$extra", 20000)
            }.getOrDefault("")
            // 输出形如 Result: Bundle[{result=ok component=... in_list=true ...}]
            Regex("result=([^}\\]]*)").find(raw)?.groupValues?.get(1)?.trim() ?: ""
        }

    /**
     * 走一遍「grant → bind → 回读」。
     * exclusive=true 只在系统死活不绑第三方服务时才用：会把别人的无障碍服务一起关掉。
     */
    suspend fun forceBind(
        client: AdbClient,
        pkg: String,
        exclusive: Boolean,
        onLog: (String) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        grant(client, pkg, onLog)
        val result = call(client, pkg, if (exclusive) "bind" else "bind", exclusive)
        if (result.isBlank()) {
            onLog("· 桌面没回话（Provider 不可达），这条通道用不了")
            return@withContext false
        }
        if (result.startsWith("fail")) {
            onLog("✗ 桌面自己绑无障碍失败：${result.take(100)}")
            return@withContext false
        }
        // 回读：真正的判据是 dumpsys accessibility 里出现了我们包的 boundServices。
        val bound = withContext(Dispatchers.IO) {
            runCatching { client.shell("dumpsys accessibility", 20000) }.getOrDefault("")
        }
        val lowered = bound.lowercase()
        val ok = lowered.contains(pkg.lowercase()) && (lowered.contains("boundservices") || lowered.contains("bound services"))
        onLog(
            if (ok) "✓ 无障碍真的绑上了（dumpsys 里能看到 $pkg）"
            else "· 设置写进去了但系统还没绑（$result）——这台固件可能要重启后才会绑",
        )
        ok
    }

    /** 状态回读，给「电视诊断日志」和界面用。 */
    suspend fun status(client: AdbClient, pkg: String): String = call(client, pkg, "status")

    /** 让桌面把第二道（使用记录 + 前台服务）拉起来。 */
    suspend fun start(client: AdbClient, pkg: String): String = call(client, pkg, "start")
}
