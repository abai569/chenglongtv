package app.orchard.manager

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 声明了 HOME 的一个桌面：包名 + 入口 Activity + manifest 里的 priority。 */
internal data class HomeOption(
    val pkg: String,
    val activity: String,
    val priority: Int,
) {
    val component: String get() = "$pkg/$activity"
}

/**
 * 接管主页键。
 *
 * 正常机型：`cmd role add-role-holder android.app.role.HOME <包>` 一次就够。
 * 但有的固件（实测海信 VIDAA / MT9603 / Android 11）根本不走优先级解析——按 Home 时固件用 system 身份
 * 直接 `START {act=MAIN cat=[HOME] cmp=<自家桌面>}`，role 写对了也照样先闪原厂桌面。
 * 对这种机器唯一有效、且可逆的办法是 `pm disable-user --user 0 <原厂桌面>`，还原一条 `pm enable` 即可。
 */
internal object HomeTakeover {
    private const val PREFS = "home_takeover"
    private const val KEY_DISABLED = "disabled"
    private val PKG = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    /** 我们自己的桌面与主页替身：不算「原厂桌面」，也不该出现在候选里。 */
    private fun isOurs(pkg: String) = pkg.startsWith("app.orchard.") || pkg == "com.ts.launcher"

    /**
     * 列出现在声明 HOME 的桌面。用 `cmd package query-activities --brief` 拿「包名/Activity + priority」，
     * 老固件没有 cmd package 时退回 `pm query-activities`，再不行就用 AdbClient 里已解析好的组件列表。
     */
    suspend fun homeCandidates(client: AdbClient): List<HomeOption> = withContext(Dispatchers.IO) {
        val args = "-a android.intent.action.MAIN -c android.intent.category.HOME"
        val raw = runCatching { client.shell("cmd package query-activities --brief $args", 20000) }.getOrDefault("")
            .ifBlank { runCatching { client.shell("pm query-activities --brief $args", 20000) }.getOrDefault("") }
        val parsed = parseCandidates(raw)
        parsed.ifEmpty {
            runCatching { client.homeComponents() }.getOrDefault(emptyList()).map { comp ->
                HomeOption(comp.substringBefore('/'), comp.substringAfter('/'), 0)
            }
        }
    }

    /**
     * 解析 query-activities 输出，兼容两种排版：
     * ```
     * priority=50 filters=[...]
     *   com.jamdeo.tv.vod/com.ju.main.launcher.LauncherActivity
     * ```
     * 以及一行一个 `com.x.y/.MainActivity`（brief 模式只给组件）。
     */
    internal fun parseCandidates(raw: String): List<HomeOption> {
        val out = mutableListOf<HomeOption>()
        var priority = 0
        for (line in raw.lineSequence()) {
            val text = line.trim()
            if (text.isEmpty()) continue
            Regex("priority=(-?\\d+)").find(text)?.let { priority = it.groupValues[1].toIntOrNull() ?: 0 }
            // 「包名/Activity」或「包名/.Activity」
            val m = Regex("([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/([a-zA-Z0-9_.$]+)").find(text) ?: continue
            val pkg = m.groupValues[1]
            val act = m.groupValues[2]
            if (!pkg.matches(PKG)) continue
            val full = if (act.startsWith(".")) pkg + act else act
            if (out.none { it.component == "$pkg/$full" }) out += HomeOption(pkg, full, priority)
        }
        return out
    }

    /** 候选里除我们之外、最可能抢主页的那个（priority 高的优先，其次包名短的）。 */
    suspend fun vendorHome(client: AdbClient): HomeOption? = homeCandidates(client)
        .filterNot { isOurs(it.pkg) }
        .sortedWith(compareByDescending<HomeOption> { it.priority }.thenBy { it.pkg.length })
        .firstOrNull()

    /** 把 HOME 角色给谁家：先 role，再 set-home-activity，最后回读 role / 默认桌面组件确认。 */
    suspend fun setDefaultHome(client: AdbClient, pkg: String): Boolean = withContext(Dispatchers.IO) {
        val activity = homeCandidates(client).firstOrNull { it.pkg == pkg }?.activity
            ?: runCatching { client.homeComponents().firstOrNull { it.startsWith("$pkg/") }?.substringAfter('/') }.getOrNull()

        // 一次完整的「设 HOME + 回读」，失败返回 false。
        suspend fun attempt(): Boolean {
            runCatching { client.shell("cmd role add-role-holder android.app.role.HOME $pkg", 20000) }
            if (activity != null) runCatching { client.shell("cmd package set-home-activity $pkg/$activity", 20000) }
            val role = runCatching { client.shell("dumpsys role | grep -A2 android.app.role.HOME", 20000) }.getOrDefault("")
            if (role.contains(pkg)) return true
            return runCatching { client.currentHomeComponent().startsWith("$pkg/") }.getOrDefault(false)
        }

        if (attempt()) return@withContext true

        // 第二招：首选表被上次的老值/厂商预置钉住时，set-home-activity 会被静默忽略。
        // pm clear-defaults --user 0 清掉「默认应用」那一整组偏好（不删数据、不卸载），再试一次。
        runCatching { client.shell("pm clear-defaults --user 0", 20000) }
        delay(600)
        if (attempt()) return@withContext true

        // 清首选表本身就可能已经把 Home 交回来了，最后再回读一次组件。
        runCatching { client.currentHomeComponent().startsWith("$pkg/") }.getOrDefault(false)
    }

    /**
     * 实测一次：按 Home，然后每 300ms 读前台窗口，取这段时间里最后落在的包。
     * 有的机器按下去先闪原厂桌面，所以看「最后一次」而不是「第一次」。
     */
    suspend fun verifyHome(client: AdbClient, expectPkg: String, waitMs: Long = 2500): Boolean = withContext(Dispatchers.IO) {
        runCatching { client.shell("input keyevent KEYCODE_HOME") }
        var last = ""
        val deadline = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < deadline) {
            delay(300)
            val raw = runCatching { client.shell("dumpsys window | grep -m1 mCurrentFocus", 15000) }.getOrDefault("")
            packageOfComponent(raw)?.let { last = it }
        }
        last == expectPkg
    }

    /** 从 `mCurrentFocus=Window{... app.orchard.tv/app.orchard.tv.MainActivity}` 里取包名。 */
    internal fun packageOfComponent(raw: String): String? =
        Regex("([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/").find(raw)?.groupValues?.get(1)

    /** 把原厂桌面停用（可还原）。返回一句人话结果。 */
    suspend fun disableVendorHome(client: AdbClient, pkg: String): String = withContext(Dispatchers.IO) {
        val out = runCatching { client.shell("pm disable-user --user 0 $pkg", 20000) }.getOrDefault("").trim()
        val disabled = runCatching { client.disabledPackages() }.getOrDefault(emptyList()).contains(pkg)
        if (disabled) "已停用 $pkg（随时可还原）" else "没停用成功：${out.ifBlank { "电视没回话" }}"
    }

    /** 还原一个原厂桌面。 */
    suspend fun enableVendorHome(client: AdbClient, pkg: String): String = withContext(Dispatchers.IO) {
        val out = runCatching { client.shell("pm enable $pkg", 20000) }.getOrDefault("").trim()
        val stillDisabled = runCatching { client.disabledPackages() }.getOrDefault(emptyList()).contains(pkg)
        if (!stillDisabled) "已启用 $pkg" else "没启用成功：${out.ifBlank { "电视没回话" }}"
    }

    /** 记住我们停用过哪些包，供「还原原厂桌面」用。 */
    fun rememberDisabled(context: Context, pkg: String) {
        val old = disabledRecord(context)
        if (pkg in old) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_DISABLED, (old + pkg).joinToString(",")).apply()
    }

    fun forgetDisabled(context: Context, pkgs: Collection<String>) {
        val left = disabledRecord(context).filterNot { it in pkgs }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_DISABLED, left.joinToString(",")).apply()
    }

    fun disabledRecord(context: Context): List<String> = context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_DISABLED, "")
        .orEmpty()
        .split(',')
        .map { it.trim() }
        .filter { it.matches(PKG) }

    /** 没有记录时：从「已停用的包」里挑看起来像桌面的（launcher / home / jamdeo / vod / cyberui 之类）。 */
    suspend fun suspiciousDisabledHomes(client: AdbClient): List<String> = withContext(Dispatchers.IO) {
        val keys = listOf("launcher", "home", "jamdeo", "cyberui", "desktop", "tvhome", "ju.main")
        runCatching { client.disabledPackages() }.getOrDefault(emptyList())
            .filter { pkg -> !isOurs(pkg) && keys.any { pkg.contains(it, ignoreCase = true) } }
    }
}
