package app.orchard.manager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 桌面里的「使用记录守护」（`UsageGuardService`）——不靠无障碍的第二道保险。
 *
 * 无障碍被固件回收之后，橙龙桌面会彻底回不来（小米 PatchWall、部分 TCL/海信、开了自动回收的盒子）。
 * 桌面里那个前台服务只读「谁刚到了前台」，看到别的桌面就把它自己拉回来，靠两样授权：
 *  1. 使用记录（`appops set <包名> GET_USAGE_STATS allow`）——不然它查不到前台是谁；
 *  2. 悬浮窗（`appops set <包名> SYSTEM_ALERT_WINDOW allow`）——Android 10+ 允许它从后台拉起自己；
 * 再加一项电池白名单，免得待机时被厂商省电策略杀掉。
 *
 * 这里的命令都会回读一遍再下结论：`am start-foreground-service` 报错不算成功，
 * 只有 `dumpsys activity services` 里真看到这个服务才算起来了。
 */
internal object UsageGuard {

    /** 桌面里的服务类名（命名空间是 app.orchard.tv，跟安装包是 app.orchard.tv 还是 app.chenglong.tv 无关）。 */
    private const val SERVICE_CLASS = "app.orchard.tv.guard.UsageGuardService"

    suspend fun setup(client: AdbClient, pkg: String): Boolean = withContext(Dispatchers.IO) {
        val stats = grant(client, pkg, "GET_USAGE_STATS")
        val overlay = grant(client, pkg, "SYSTEM_ALERT_WINDOW")
        client.log("· 使用记录守护授权：使用情况访问=${if (stats) "已允许" else "没允许"}，悬浮窗=${if (overlay) "已允许" else "没允许"}")
        runCatching { client.shell("cmd deviceidle whitelist +$pkg", AdbClient.PROBE_TIMEOUT_MS) }
        if (!stats) {
            client.log("· 使用记录没授权：这道保险查不到前台，先不起（可手动在电视设置里开「使用情况访问」）")
            return@withContext false
        }
        start(client, pkg) && running(client, pkg)
    }

    /** 只给权限不启动，用于「桌面已经在跑、只想补授权」的情况。 */
    suspend fun grantOnly(client: AdbClient, pkg: String): Boolean = withContext(Dispatchers.IO) {
        grant(client, pkg, "GET_USAGE_STATS") and grant(client, pkg, "SYSTEM_ALERT_WINDOW")
    }

    /** 停掉这道保险（用户不想要第二道时）。 */
    suspend fun stop(client: AdbClient, pkg: String): Boolean = withContext(Dispatchers.IO) {
        val out = runCatching {
            client.shell("am stopservice -n $pkg/$SERVICE_CLASS 2>&1", AdbClient.PROBE_TIMEOUT_MS).trim()
        }.getOrDefault("")
        client.log("· 使用记录守护已停：${out.ifBlank { "已发出停止命令" }}")
        !running(client, pkg)
    }

    /** 授权并回读：`appops get` 里出现 allow 才算数。 */
    private fun grant(client: AdbClient, pkg: String, op: String): Boolean {
        runCatching { client.shell("appops set $pkg $op allow", AdbClient.PROBE_TIMEOUT_MS) }
        // 老系统只认带 android: 前缀的写法，两条都发一次，谁生效谁生效。
        runCatching { client.shell("appops set $pkg android:${op.lowercase()} allow", AdbClient.PROBE_TIMEOUT_MS) }
        val state = runCatching { client.shell("appops get $pkg $op", AdbClient.PROBE_TIMEOUT_MS).trim() }.getOrDefault("")
        return state.contains("allow", ignoreCase = true) && !state.contains("ignore", ignoreCase = true)
    }

    /** 拉起前台服务：Android 8+ 用 start-foreground-service，老系统退回 startservice。 */
    private fun start(client: AdbClient, pkg: String): Boolean {
        val out = runCatching {
            client.shell("am start-foreground-service -n $pkg/$SERVICE_CLASS 2>&1", AdbClient.PROBE_TIMEOUT_MS).trim()
        }.getOrDefault("")
        if (out.contains("Error", ignoreCase = true) || out.contains("not found", ignoreCase = true) ||
            out.contains("Exception", ignoreCase = true) || out.isBlank()
        ) {
            val old = runCatching { client.shell("am startservice -n $pkg/$SERVICE_CLASS 2>&1", AdbClient.PROBE_TIMEOUT_MS).trim() }.getOrDefault("")
            client.log("· 前台服务起不来（${out.take(80).ifBlank { "无输出" }}），改走 startservice：${old.take(80).ifBlank { "无输出" }}")
        }
        return true
    }

    /** 回读：dumpsys 里看到服务条目才算真跑起来了，别看 am 的回话。 */
    private fun running(client: AdbClient, pkg: String): Boolean {
        val dump = runCatching { client.shell("dumpsys activity services $pkg", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("")
        val up = dump.contains("UsageGuardService")
        val alive = dump.contains("isForeground=true") || dump.contains("foreground=true")
        client.log(if (up) "✓ 使用记录守护已运行（前台服务在跑${if (alive) "" else "，但没标成前台，可能被系统降级"}）"
        else "· 使用记录守护没跑起来：无障碍被回收后桌面就没人管了，需要时可重试或改用主页替身")
        return up
    }
}
