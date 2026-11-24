package app.orchard.manager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 无障碍服务管理：列出电视上的无障碍服务，单开单关，回读是否真绑定。
 *
 * 只碰两个键：
 *  - secure `enabled_accessibility_services`（冒号分隔的组件列表）
 *  - secure `accessibility_enabled`（总开关）
 *
 * 硬规矩（AGENTS.md 也写了）：写列表必须 merge，**不许把别人的服务冲掉**；
 * 关某一项只从列表里摘掉这一项，**禁止**用 accessibility_enabled=0 当「关闭」，
 * 那会把整台电视的无障碍一起关掉。
 */
internal object AccessibilityTools {

    /** 服务在电视上的实际状态。光看 settings 列表不够，要看系统有没有 bind。 */
    internal enum class State(val label: String) {
        OFF("已关闭"),
        ENABLED_UNBOUND("已开启，未绑定"),
        RUNNING("运行中"),
    }

    internal data class Item(
        /** 写回 settings 用的原始组件串（`pkg/.Svc` 或 `pkg/pkg.Svc` 原样保留）。 */
        val component: String,
        val packageName: String,
        /** 服务显示名（dumpsys 里的 label；读不到就用组件末段）——列表主标题就用它。 */
        val label: String,
        val state: State,
        /** 系统原始 Service[...] 行，只在「详情」里给，不进主标题。 */
        val summary: String? = null,
        /**
         * dumpsys 里服务自己声明的说明（`description=`）。
         * 有些固件不打印这个字段，那就为 null，卡片上不再画那两行。
         */
        val description: String? = null,
    )

    /**
     * settings 的列表值可能是 `null`、空串、带前导冒号，也可能元素重复。
     * 这里统一洗成干净的组件列表，顺序保持原样。
     */
    internal fun splitList(raw: String): List<String> =
        raw.trim()
            .removePrefix("null")
            .split(':')
            .map { it.trim() }
            .filter { it.isNotBlank() && it.contains('/') }
            .distinct()

    /** `app.orchard.tv/app.orchard.tv.guard.HomeGuardService` → `app.orchard.tv`。 */
    internal fun packageOf(component: String): String =
        component.substringBefore('/').trim().ifBlank { component.trim() }

    /** 组件比较：`pkg/.Svc` 与 `pkg/pkg.Svc` 视为同一个。 */
    internal fun sameComponent(a: String, b: String): Boolean {
        val pa = packageOf(a)
        if (pa != packageOf(b)) return false
        return shortName(a) == shortName(b)
    }

    /** 组件短类名（`…guard.HomeGuardService` → `HomeGuardService`），只做诊断信息。 */
    internal fun shortClassName(component: String): String =
        component.substringAfter('/', "").substringAfterLast('.').ifBlank { packageOf(component) }

    private fun shortName(component: String): String {
        val pkg = packageOf(component)
        val cls = component.substringAfter('/', "").trim()
        return if (cls.startsWith(pkg + ".")) cls.removePrefix(pkg + ".") else cls
    }

    /**
     * 从 `dumpsys accessibility` 里取两样东西：
     *  - 每个包的服务名 label（`Service[label=…, …, packageName=pkg, app=ProcessRecord{…}]`）
     *  - 真正 bind 上的包（同一行里有 `app=ProcessRecord`）
     *
     * 注意：label 里可能带逗号，所以字段按 `packageName=` 切，不能按逗号 split。
     */
    internal data class DumpInfo(
        val labels: Map<String, String>,
        /** 按组件（`pkg/短类名`）存的服务名：同一个包挂多个服务时不会互相顶掉。 */
        val labelsByService: Map<String, String> = emptyMap(),
        val boundPackages: Set<String>,
        /** 每个包的原始 Service[...] 行，收进「详情」当诊断信息用。 */
        val rawLines: Map<String, String> = emptyMap(),
        /** 每个包的 `description=`（服务自己写的说明），读不到就不放进来。 */
        val descriptions: Map<String, String> = emptyMap(),
    )

    internal fun parseDumpsys(text: String): DumpInfo {
        val labels = LinkedHashMap<String, String>()
        val labelsByService = LinkedHashMap<String, String>()
        val bound = LinkedHashSet<String>()
        val rawLines = LinkedHashMap<String, String>()
        val descriptions = LinkedHashMap<String, String>()
        for (line in text.lineSequence()) {
            if (!line.contains("packageName=")) continue
            val pkg = fieldAfter(line, "packageName=") ?: continue
            if (pkg.isBlank()) continue
            if (!labels.containsKey(pkg)) {
                val label = fieldAfter(line, "label=")
                if (!label.isNullOrBlank()) labels[pkg] = label
            }
            // 组件级：dumpsys 行里带的组件（有的固件打在 serviceInfo 上）优先按组件记，
            // 这样同一包的守护和通知监听不会共用一条名字。
            val svc = serviceKeyOf(line, pkg)
            if (svc != null && !labelsByService.containsKey(svc)) {
                val label = fieldAfter(line, "label=")
                if (!label.isNullOrBlank()) labelsByService[svc] = label
            }
            if (!descriptions.containsKey(pkg)) {
                val desc = fieldAfter(line, "description=")
                if (!desc.isNullOrBlank() && desc != "null") descriptions[pkg] = desc
            }
            // app=ProcessRecord{...} 才是真绑定；app=null 说明只登记没跑起来。
            if (fieldAfter(line, "app=")?.startsWith("ProcessRecord") == true) bound.add(pkg)
            if (!rawLines.containsKey(pkg)) rawLines[pkg] = line.trim().take(400)
        }
        return DumpInfo(labels, labelsByService, bound, rawLines, descriptions)
    }

    /**
     * 从 dumpsys 的一行里抠出它描述的服务组件，作成 `pkg/短类名` 的键。
     * 常见两种写法：`packageName=pkg, ... name=com.x.Y`、或 `pkg/com.x.Y` 直接出现在行里。
     */
    private fun serviceKeyOf(line: String, pkg: String): String? {
        // 注意不能直接 indexOf("name=")：那样会命中 "packageName="。要求前面是逗号或空白。
        val named = Regex("(?:^|[,\\s])name=([A-Za-z0-9_.$]+)").find(line)?.groupValues?.getOrNull(1)
        if (!named.isNullOrBlank() && named.contains('.')) return "$pkg/${shortName("$pkg/$named")}"
        val flat = Regex("${Regex.escape(pkg)}/([A-Za-z0-9_.$]+)").find(line)?.groupValues?.getOrNull(1)
        return if (flat.isNullOrBlank()) null else "$pkg/${shortName("$pkg/$flat")}"
    }

    /**
     * 服务显示名归一化：系统有时直接把组件全名当 label 返回（服务没写 android:label），
     * 这种不能当服务名显示，退成短类名；还不行就交给调用方的应用名兜底。
     */
    private fun normalizeServiceLabel(raw: String?, component: String, pkg: String): String? {
        val text = raw?.trim()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        if ('/' in text) return shortClassName(component)
        if (text == component) return shortClassName(component)
        if (text.startsWith("$pkg.") && text.count { it == '.' } >= 2) return shortClassName(component)
        return text
    }

    /**
     * 取 `key` 后面的值，一直到下一个 `, 单词=` 或行尾。
     * `label=橙龙桌面守护, feedbackType[...]` → `橙龙桌面守护`。
     */
    private fun fieldAfter(line: String, key: String): String? {
        val at = line.indexOf(key)
        if (at < 0) return null
        val rest = line.substring(at + key.length)
        val boundary = SEGMENT_BOUNDARY.find(rest)
        return (boundary?.range?.first?.let { rest.substring(0, it) } ?: rest).trim().trimEnd(',').trim()
    }

    /** `, xxx=` 形式的下一字段边界。 */
    private val SEGMENT_BOUNDARY = Regex(",\\s*[A-Za-z_]+=")

    /**
     * 枚举电视上的无障碍服务：
     *  - settings 列表里的（已开启）+ dumpsys 里出现的（含已安装但关着的，部分固件会列）
     *  - 状态分：运行中 / 已开启未绑定 / 已关闭
     */
    internal suspend fun list(client: AdbClient): List<Item> = withContext(Dispatchers.IO) {
        val enabledRaw = runCatching {
            client.shell("settings get secure enabled_accessibility_services").trim()
        }.getOrDefault("")
        val enabled = splitList(enabledRaw)
        val dump = runCatching { client.shell("dumpsys accessibility") }.getOrDefault("")
        val info = parseDumpsys(dump)

        val components = LinkedHashSet<String>()
        components.addAll(enabled)
        // dumpsys 里只给了包名，没有组件名时补一个「包名/包名」占位，仅用于展示与状态判断。
        for (pkg in info.labels.keys) {
            if (enabled.none { packageOf(it) == pkg }) components.add(pkg)
        }
        // 第三源：已安装的无障碍服务全集。关掉的服务既不在 settings、也不在 dumpsys 里，
        // 只靠前两个来源它就会从列表里消失，再也没法重新开启。
        for (comp in installedServices(client)) {
            if (enabled.none { sameComponent(it, comp) }) components.add(comp)
        }

        components.map { comp ->
            val pkg = packageOf(comp)
            val isEnabled = enabled.any { sameComponent(it, comp) }
            val state = when {
                !isEnabled -> State.OFF
                pkg in info.boundPackages -> State.RUNNING
                else -> State.ENABLED_UNBOUND
            }
            val serviceKey = "$pkg/${shortName(comp)}"
            val rawLabel = info.labelsByService[serviceKey] ?: info.labels[pkg]
            val label = normalizeServiceLabel(rawLabel, comp, pkg)
                ?: shortClassName(comp).takeIf { it != pkg }
                ?: pkg
            Item(
                component = comp,
                packageName = pkg,
                label = label,
                state = state,
                summary = info.rawLines[pkg],
                description = info.descriptions[pkg],
            )
        // 只按名字排：卡片位置不随开关状态变，遥控器焦点停在原处不会跳走。
        }.sortedWith(compareBy({ it.label }, { it.packageName }))
    }

    /**
     * 电视上**已安装**的无障碍服务组件（不管开没开）。
     *
     * 关掉的服务不会出现在 `settings` 列表里，这台固件的 `dumpsys accessibility` 也只打印已开启的，
     * 所以必须单独问系统「哪些服务声明了 android.accessibilityservice.AccessibilityService」。
     * 首选 `cmd package query-services --brief`（Android 10+ 一条命令拿全）；
     * 老固件没这个子命令，退回 `pm list packages -3` + `dumpsys package <包名>` 逐包找。
     */
    private suspend fun installedServices(client: AdbClient): List<String> = withContext(Dispatchers.IO) {
        val action = "android.accessibilityservice.AccessibilityService"
        val queried = runCatching {
            client.shell("cmd package query-services -a $action --brief")
        }.getOrDefault("")
        val direct = queried.lineSequence()
            .map { it.trim() }
            .filter { COMPONENT_LINE.matches(it) }
            .distinct()
            .toList()
        if (direct.isNotEmpty()) return@withContext direct

        // 老固件：没有 query-services，就逐个包看 dumpsys package。
        val packages = runCatching { client.shell("pm list packages -3") }
            .getOrDefault("")
            .lineSequence()
            .map { it.removePrefix("package:").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(60)
            .toList()
        val found = LinkedHashSet<String>()
        for (pkg in packages) {
            val dump = runCatching { client.shell("dumpsys package $pkg") }.getOrDefault("")
            var current: String? = null
            var hit = false
            for (line in dump.lineSequence()) {
                val head = SERVICE_HEADER.find(line)?.groupValues?.getOrNull(1)
                if (head != null) {
                    current = head
                    continue
                }
                if (line.contains(action) && current != null) {
                    found.add(current)
                    hit = true
                    current = null
                }
            }
            if (!hit && dump.contains(action)) {
                // 解析不出组件名时至少给个「包名/包名」占位，列表里能看见、能试着开。
                found.add(pkg)
            }
        }
        found.toList()
    }

    /** `com.foo/.BarService`、`com.foo/com.foo.BarService` 这种一行一个组件。 */
    private val COMPONENT_LINE = Regex("^[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+$")

    /** `dumpsys package` 里服务段的标题行：`com.foo/.BarService:`。 */
    private val SERVICE_HEADER = Regex("^\\s*([A-Za-z0-9_.]+/[A-Za-z0-9_.$]+):\\s*$")

    /**
     * 开启某一项：merge 进列表（不动别人）→ 总开关置 1 → 拨一次 0→1 触发系统重新 bind。
     * 返回 null 表示成功，否则是失败原因。
     */
    internal suspend fun enable(client: AdbClient, component: String): String? = withContext(Dispatchers.IO) {
        if (component.isBlank() || !component.contains('/')) return@withContext "组件名不对：$component"
        val raw = runCatching {
            client.shell("settings get secure enabled_accessibility_services").trim()
        }.getOrDefault("null")
        val list = splitList(raw).toMutableList()
        if (list.none { sameComponent(it, component) }) list.add(component)
        if (list.isEmpty()) return@withContext "列表拼出来是空的，没有写入"
        runCatching {
            client.shell("settings put secure enabled_accessibility_services '${list.joinToString(":")}'")
        }.getOrElse { return@withContext "写列表失败：${it.message ?: it.javaClass.simpleName}" }
        runCatching { client.shell("settings put secure accessibility_enabled 1") }
        // 只写列表不会触发绑定：必须把总开关拨一次 0→1，系统才会重新 bind（TCL 上尤其明显）。
        runCatching { client.shell("settings put secure accessibility_enabled 0") }
        Thread.sleep(600)
        runCatching { client.shell("settings put secure accessibility_enabled 1") }
        Thread.sleep(900)
        null
    }

    /**
     * 关闭某一项：只从列表里摘掉这一项，其余原样保留；列表空了就删键。
     * 不碰 accessibility_enabled —— 那会把整台电视的无障碍一起关掉。
     */
    internal suspend fun disable(client: AdbClient, component: String): String? = withContext(Dispatchers.IO) {
        if (component.isBlank() || !component.contains('/')) return@withContext "组件名不对：$component"
        val raw = runCatching {
            client.shell("settings get secure enabled_accessibility_services").trim()
        }.getOrDefault("null")
        val list = splitList(raw).filterNot { sameComponent(it, component) }
        runCatching {
            if (list.isEmpty()) client.shell("settings delete secure enabled_accessibility_services")
            else client.shell("settings put secure enabled_accessibility_services '${list.joinToString(":")}'")
        }.getOrElse { return@withContext "写列表失败：${it.message ?: it.javaClass.simpleName}" }
        null
    }

    /**
     * 回读某一项现在到底什么状态：在列表里 + dumpsys 里 app=ProcessRecord 才算运行中。
     * 汇报用，判定与 UI 列表同一套口径。
     */
    internal suspend fun stateOf(client: AdbClient, component: String): State = withContext(Dispatchers.IO) {
        val raw = runCatching {
            client.shell("settings get secure enabled_accessibility_services").trim()
        }.getOrDefault("")
        if (splitList(raw).none { sameComponent(it, component) }) return@withContext State.OFF
        val dump = runCatching { client.shell("dumpsys accessibility") }.getOrDefault("")
        val info = parseDumpsys(dump)
        if (packageOf(component) in info.boundPackages) State.RUNNING else State.ENABLED_UNBOUND
    }
}
