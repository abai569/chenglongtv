package app.orchard.manager

import android.content.Context

/**
 * 「电视工具」页的数据与动作实现：控件精确点选、一键优化（可撤销）、命令中心、
 * 权限授予/撤销、批量执行、logcat 导出。
 *
 * 原则：
 *  - 每个动作只发一条明确的 shell 命令，命令原文都写进日志，出事能对着看；
 *  - 会改设备状态的动作必须记原值、给「还原」；
 *  - 危险命令一律拦在本地，不往电视上发。
 */
internal object Toolbox {

    // ── 控件精确点选：uiautomator dump → 解析 → input tap ──────────────

    /** 一个可点控件。 */
    internal data class UiNode(
        val text: String,
        val resourceId: String,
        val cls: String,
        val clickable: Boolean,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        val centerX: Int get() = (left + right) / 2
        val centerY: Int get() = (top + bottom) / 2
        val label: String
            get() {
                val name = text.ifBlank { resourceId.substringAfterLast('/').ifBlank { cls.substringAfterLast('.') } }
                return name.take(40)
            }
    }

    /** 拉一次控件树：uiautomator dump 到 /sdcard，再 cat 回来。 */
    fun dumpUi(client: AdbClient, log: (String) -> Unit): List<UiNode> {
        val paths = listOf("/sdcard/window_dump.xml", "/data/local/tmp/window_dump.xml")
        var xml = ""
        for (p in paths) {
            runCatching { client.shell("uiautomator dump $p 2>&1", AdbClient.INSTALL_TIMEOUT_MS).trim() }.getOrNull()?.let { out ->
                if (out.isNotBlank()) log("· uiautomator dump → $p：${out.take(120)}")
            }
            val got = runCatching { client.shell("cat $p 2>/dev/null", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("")
            if (got.contains("<hierarchy")) { xml = got; break }
        }
        if (xml.isBlank()) {
            log("✗ 拿不到控件树：这台电视可能关了「无障碍」或 uiautomator 被裁掉了")
            return emptyList()
        }
        val nodes = parseUiDump(xml)
        log("· 控件树解析到 ${nodes.size} 个可点控件")
        return nodes
    }

    /** 解析 uiautomator 的 XML：只留 clickable=true（或带 text 的）节点。 */
    fun parseUiDump(xml: String): List<UiNode> {
        val nodeRegex = Regex("<node\\b[^>]*>")
        val attrRegex = Regex("([a-zA-Z_:][a-zA-Z0-9_:]*)=\"([^\"]*)\"")
        val boundsRegex = Regex("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]")
        val result = mutableListOf<UiNode>()
        nodeRegex.findAll(xml).forEach { m ->
            val attrs = attrRegex.findAll(m.value).associate { it.groupValues[1] to it.groupValues[2] }
            val b = boundsRegex.find(attrs["bounds"].orEmpty()) ?: return@forEach
            val clickable = attrs["clickable"] == "true"
            val text = attrs["text"].orEmpty().trim()
            val id = attrs["resource-id"].orEmpty()
            val visible = attrs["visible-to-user"] != "false"
            if (!visible) return@forEach
            // 只列能点的，或者有文字的（有文字的点它通常也有效）
            if (!clickable && text.isBlank()) return@forEach
            result += UiNode(
                text = text,
                resourceId = id,
                cls = attrs["class"].orEmpty(),
                clickable = clickable,
                left = b.groupValues[1].toIntOrNull() ?: 0,
                top = b.groupValues[2].toIntOrNull() ?: 0,
                right = b.groupValues[3].toIntOrNull() ?: 0,
                bottom = b.groupValues[4].toIntOrNull() ?: 0,
            )
        }
        return result
    }

    /** 点控件中心。 */
    fun tapNode(client: AdbClient, node: UiNode, log: (String) -> Unit) {
        val out = runCatching { client.shell("input tap ${node.centerX} ${node.centerY} 2>&1", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("")
        log("· 点了「${node.label}」（${node.centerX},${node.centerY}）${if (out.isBlank()) "" else "：${out.take(60)}"}")
    }

    // ── 一键优化（每项都能还原）────────────────────────────────────

    internal data class OptimizeAction(
        val key: String,
        val title: String,
        val detail: String,
        /** 读原值（返回原文，空 = 没读到）。 */
        val read: String,
        /** 应用。 */
        val apply: String,
        /** 用读到的原值还原。 */
        val restore: (String) -> String,
        /** 一次性动作，没有「还原」这一步。 */
        val oneShot: Boolean = false,
    )

    /**
     * 断系统升级：系统优化弹窗（MainActivity 的 showSystemTune）里用这一项。
     * 动画/缓存/清后台那几项系统优化弹窗本来就有自己的一套，不在这里重复实现。
     */
    val otaAction: OptimizeAction = OptimizeAction(
        key = "ota",
        title = "断掉系统升级（停用厂商 OTA）",
        detail = "停用电视上已知的升级服务包，避免半夜偷偷升级把桌面换回去。还原：全部重新启用。",
        read = "pm list packages | grep -iE 'ota|update|upgrade'",
        apply = "for p in $(pm list packages | grep -iE 'ota|update|upgrade' | cut -d: -f2); do pm disable-user --user 0 \$p; done",
        restore = { old ->
            val pkgs = old.lineSequence().map { it.removePrefix("package:").trim() }.filter { it.isNotBlank() }.toList()
            if (pkgs.isEmpty()) "true" else pkgs.joinToString("; ") { "pm enable $it" }
        },
    )

    /** 应用一项：先读原值存起来，再发命令。返回给用户看的一行结论。 */
    fun applyOptimize(client: AdbClient, action: OptimizeAction): String {
        val old = if (action.read == "true") "" else runCatching { client.shell(action.read, AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        val out = runCatching { client.shell(action.apply, AdbClient.INSTALL_TIMEOUT_MS) }.getOrDefault("")
        OptimizeStore.save(client.appContext, action.key, old)
        val tail = out.trim().take(80)
        return "✓ ${action.title}${if (tail.isBlank()) "" else "（$tail）"}"
    }

    /** 还原一项：用存起来的原值。 */
    fun restoreOptimize(client: AdbClient, action: OptimizeAction): String {
        if (action.oneShot) return "· 「${action.title}」是一次性动作，不需要还原"
        val old = OptimizeStore.load(client.appContext, action.key)
        val cmd = action.restore(old)
        val parts = cmd.split("; ").filter { it.isNotBlank() }
        val outs = parts.map { runCatching { client.shell(it, AdbClient.INSTALL_TIMEOUT_MS) }.getOrDefault("").trim().take(60) }
        OptimizeStore.clear(client.appContext, action.key)
        val bad = outs.count { it.contains("Exception", true) || it.contains("Error", true) }
        return if (bad == 0) "✓ 已还原：${action.title}（原值 ${old.ifBlank { "未记录" }}）"
        else "✗ 还原「${action.title}」有 $bad 步报错：${outs.filter { it.isNotBlank() }.joinToString(" / ").take(120)}"
    }

    // ── 命令中心 ────────────────────────────────────────────────

    internal data class CmdPreset(val title: String, val command: String, val note: String = "")

    val presets: List<CmdPreset> = listOf(
        CmdPreset("型号与系统", "getprop ro.product.model; getprop ro.product.brand; getprop ro.build.version.release; getprop ro.build.version.sdk"),
        CmdPreset("分辨率与密度", "wm size; wm density"),
        CmdPreset("内存占用", "cat /proc/meminfo | head -8"),
        CmdPreset("存储空间", "df -h /data /sdcard 2>/dev/null"),
        CmdPreset("第三方应用列表", "pm list packages -3"),
        CmdPreset("已停用应用", "pm list packages -d"),
        CmdPreset("当前前台界面", "dumpsys activity activities | grep -m1 topResumedActivity"),
        CmdPreset("运行中进程（前 15）", "ps -A -o PID,RSS,NAME 2>/dev/null | head -16 || ps | head -16"),
        CmdPreset("CPU 信息", "cat /proc/cpuinfo | head -20"),
        CmdPreset("网络与 IP", "ip addr show wlan0 2>/dev/null || ifconfig wlan0 2>/dev/null"),
        CmdPreset("开机时间与负载", "uptime"),
        CmdPreset("屏幕休眠设置", "settings get system screen_off_timeout"),
    )

    /** 危险命令黑名单：命中就拦，不给二次确认的机会（这些误触代价太大）。 */
    val blockedPatterns: List<Pair<Regex, String>> = listOf(
        Regex("rm\\s+-rf\\s+/(\\s|$|[a-z]*\\s*)$") to "删根目录",
        Regex("\\bmkfs\\b") to "格式化分区",
        Regex("\\bdd\\s+if=") to "裸写块设备",
        Regex("\\bwipe\\b") to "擦除数据（recovery 的 wipe）",
        Regex("reboot\\s+(bootloader|recovery|fastboot)") to "重启进 fastboot/recovery",
        Regex("\\bfastboot\\b") to "fastboot 刷机",
        Regex("pm\\s+uninstall[^\\n]*\\bandroid\\b") to "卸载系统框架包",
        Regex("\\bformat\\s+/") to "格式化分区",
        Regex("setprop\\s+ro\\.") to "改只读系统属性（会开不了机）",
    )

    /** 命中黑名单返回原因，没问题返回 null。 */
    fun dangerousReason(command: String): String? {
        val c = command.trim()
        if (c.isEmpty()) return null
        return blockedPatterns.firstOrNull { it.first.containsMatchIn(c) }?.second
    }

    // ── 权限授予 / 撤销 ─────────────────────────────────────────

    internal data class PermItem(val permission: String, val title: String, val special: String? = null)

    val permissions: List<PermItem> = listOf(
        PermItem("android.permission.RECORD_AUDIO", "录音（语音遥控/语音输入）"),
        PermItem("android.permission.CAMERA", "相机"),
        PermItem("android.permission.READ_EXTERNAL_STORAGE", "读存储"),
        PermItem("android.permission.WRITE_EXTERNAL_STORAGE", "写存储"),
        PermItem("android.permission.ACCESS_FINE_LOCATION", "精确定位"),
        PermItem("android.permission.ACCESS_COARSE_LOCATION", "粗略定位"),
        PermItem("android.permission.READ_CONTACTS", "读联系人"),
        PermItem("android.permission.POST_NOTIFICATIONS", "发通知（Android 13+）"),
        PermItem("android.permission.READ_PHONE_STATE", "读电话状态"),
        PermItem("android.permission.SYSTEM_ALERT_WINDOW", "悬浮窗", special = "SYSTEM_ALERT_WINDOW"),
        PermItem("android.permission.WRITE_SETTINGS", "修改系统设置", special = "WRITE_SETTINGS"),
        PermItem("android.permission.PACKAGE_USAGE_STATS", "使用情况访问", special = "GET_USAGE_STATS"),
    )

    /** 授予：普通权限走 pm grant，特殊权限走 appops。 */
    fun grant(client: AdbClient, pkg: String, item: PermItem): String {
        val cmd = if (item.special != null) "appops set $pkg ${item.special} allow"
        else "pm grant $pkg ${item.permission}"
        val out = runCatching { client.shell(cmd, AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        return if (out.isBlank()) "✓ 已授予：${item.title}（$pkg）" else "· 授予 ${item.title}：${out.take(120)}"
    }

    fun revoke(client: AdbClient, pkg: String, item: PermItem): String {
        val cmd = if (item.special != null) "appops set $pkg ${item.special} deny"
        else "pm revoke $pkg ${item.permission}"
        val out = runCatching { client.shell(cmd, AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        return if (out.isBlank()) "✓ 已撤销：${item.title}（$pkg）" else "· 撤销 ${item.title}：${out.take(120)}"
    }

    // ── 自启 / 进程 / 监控 / logcat（先看已有的，别重复造轮子）──────

    /** 自启管理：只能读「已停用」和「有自启权限」的，改由市场/系统设置；这里给可停用清单。 */
    fun autostartCandidates(client: AdbClient): List<String> =
        runCatching { client.shell("pm list packages -3", AdbClient.PROBE_TIMEOUT_MS) }
            .getOrDefault("")
            .lineSequence().map { it.removePrefix("package:").trim() }.filter { it.isNotBlank() }.toList()

    fun disablePackage(client: AdbClient, pkg: String): String {
        val out = runCatching { client.shell("pm disable-user --user 0 $pkg 2>&1", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        return if (out.contains("new state", true) || out.isBlank()) "✓ 已停用 $pkg（还原：启用 $pkg）" else "✗ 停用 $pkg 失败：${out.take(120)}"
    }

    fun enablePackage(client: AdbClient, pkg: String): String {
        val out = runCatching { client.shell("pm enable $pkg 2>&1", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        return if (out.contains("new state", true) || out.isBlank()) "✓ 已启用 $pkg" else "✗ 启用 $pkg 失败：${out.take(120)}"
    }

    /** 进程列表：pid + 内存 + 名字。 */
    fun processes(client: AdbClient): List<Triple<Int, Long, String>> {
        val out = runCatching { client.shell("ps -A -o PID,RSS,NAME 2>/dev/null || ps", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("")
        return out.lineSequence().drop(1).mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 3) return@mapNotNull null
            val pid = parts[0].toIntOrNull() ?: return@mapNotNull null
            val rss = parts[1].toLongOrNull() ?: 0L
            val name = parts.last()
            Triple(pid, rss, name)
        }.sortedByDescending { it.second }.toList()
    }

    fun killProcess(client: AdbClient, pid: Int): String {
        val out = runCatching { client.shell("kill -9 $pid 2>&1", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        return if (out.isBlank()) "✓ 已结束进程 $pid（系统可能把它拉起来）" else "· 结束 $pid：${out.take(100)}"
    }

    /** 实时监控：采样一次，返回一行摘要。 */
    fun sample(client: AdbClient): String {
        val mem = runCatching { client.shell("cat /proc/meminfo | head -3", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("")
        val load = runCatching { client.shell("cat /proc/loadavg", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        val memTotal = Regex("MemTotal:\\s+(\\d+)").find(mem)?.groupValues?.get(1)?.toLongOrNull() ?: 0
        val memAvail = Regex("MemAvailable:\\s+(\\d+)").find(mem)?.groupValues?.get(1)?.toLongOrNull() ?: 0
        val usedMb = if (memTotal > 0) (memTotal - memAvail) / 1024 else 0
        val totalMb = memTotal / 1024
        return "内存 ${usedMb}MB / ${totalMb}MB · 负载 ${load.take(20).ifBlank { "读不到" }}"
    }

    /** logcat 导出：拉最近 N 行存到应用私有目录，返回文件路径。 */
    fun exportLogcat(context: Context, client: AdbClient, lines: Int = 2000): String {
        val out = runCatching { client.shell("logcat -d -t $lines 2>/dev/null", AdbClient.INSTALL_TIMEOUT_MS) }.getOrDefault("")
        if (out.isBlank()) return ""
        val dir = java.io.File(context.getExternalFilesDir(null) ?: context.filesDir, "diag").apply { mkdirs() }
        val file = java.io.File(dir, "logcat-${System.currentTimeMillis()}.txt")
        file.writeText(out)
        return file.absolutePath
    }

    // ── 批量执行：对多台已连过的设备跑同一件事 ───────────────────────

    /**
     * 依次连每台设备执行 action。addresses 是「IP:端口」，action 拿到连好的 client。
     * 单台失败不影响后面的，逐台报结果。
     */
    fun batch(
        context: Context,
        targets: List<Pair<String, Int>>,
        log: (String) -> Unit,
        action: (AdbClient) -> String,
    ): List<Pair<String, String>> {
        val results = mutableListOf<Pair<String, String>>()
        for ((host, port) in targets) {
            val address = "$host:$port"
            var client: AdbClient? = null
            try {
                log("· 连 $address …")
                client = AdbClient.open(context, host, port, onLog = {}, tls = false)
                val r = action(client)
                log("  ✓ $address：$r")
                results += address to r
            } catch (error: Exception) {
                val msg = error.message ?: error.javaClass.simpleName
                log("  ✗ $address：$msg")
                results += address to "失败：$msg"
            } finally {
                runCatching { client?.close() }
            }
        }
        return results
    }
}

/** 一键优化的原值存档（按设备无关，直接存本机）。 */
internal object OptimizeStore {
    private fun prefs(context: Context) = context.getSharedPreferences("optimize_originals", Context.MODE_PRIVATE)
    fun save(context: Context, key: String, value: String) = prefs(context).edit().putString(key, value).apply()
    fun load(context: Context, key: String): String = prefs(context).getString(key, "").orEmpty()
    fun clear(context: Context, key: String) = prefs(context).edit().remove(key).apply()
    fun saved(context: Context, key: String): Boolean = prefs(context).contains(key)
}
