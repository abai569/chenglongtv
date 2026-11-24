package app.orchard.manager

import android.content.Context
import org.json.JSONObject
import java.util.zip.GZIPInputStream

internal data class CleanupPackage(
    val packageName: String,
    val note: String,
    /** 机型库里对这个包「删了会怎样」的说明；空串表示库里没记录。 */
    val consequence: String = "",
) {
    /** 连名字说明都没有：这种必须由人自己确认，不能当成默认项。 */
    val unidentified: Boolean get() = note.isBlank() && consequence.isBlank()
}

/**
 * 内置「删了会怎样」：上游机型库（CleanYourTV）只给了「这是什么」，
 * 常见包停用后的后果在这儿补上，界面上直接显示给人看。
 */
internal object CleanupEffects {
    private val effects = mapOf(
        "com.google.android.gms" to "Google 基础服务，停了很多应用会打不开、投屏和账号都用不了",
        "com.android.vending" to "Play 商店，停了装不了应用、也收不到应用更新",
        "com.google.android.apps.mediashell" to "Chromecast 接收端，停了手机投屏到电视就没法用",
        "com.google.android.gms.tv" to "电视版 Google 服务，停了账号登录和推荐会失效",
        "com.android.chrome" to "浏览器，停了就打不开网页",
        "com.google.android.webview" to "网页组件，停了部分应用会闪退或白屏",
        "com.android.webview" to "网页组件，停了部分应用会闪退或白屏",
        "com.google.android.leanbacklauncher" to "原厂桌面，停了会黑屏",
        "com.google.android.tvlauncher" to "原厂桌面，停了会黑屏",
        "com.google.android.youtube.tv" to "YouTube，停了只剩图标点不开",
        "com.google.android.tts" to "语音朗读，停了语音搜索没声音",
        "com.android.bluetooth" to "蓝牙，停了遥控器配对和蓝牙音箱都用不了",
        "com.google.android.tv.remote.service" to "手机遥控服务，停了手机遥控连不上电视",
        "com.android.vending.updater" to "商店自动更新，停了应用不会自己更新（影响不大）",
        "com.google.android.partnersetup" to "Google 合作方配置，停了基本没影响",
        "com.google.android.feedback" to "反馈上报，停了没影响",
        "com.android.tv.settings" to "系统设置，停了改不了电视设置",
    )

    fun of(packageName: String): String = effects[packageName].orEmpty()
}
internal data class DeviceMatch(val tv: String, val intersection: Int, val coverage: Double, val candidates: List<CleanupPackage>)

internal object DeviceProfiles {
    private data class Entry(val id: String, val tv: String, val packages: List<CleanupPackage>)

    private val protectedExact = setOf(
        "android", "com.android.systemui", "com.android.settings",
        "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.tcl.cyberui", "com.tcl.tv", "com.tcl.settings", "com.tcl.systemserver",
    )
    private val protectedMarkers = listOf("launcher", "home", "inputmethod", "ime", "keyboard", "telephony", "phone", "dialer", "media", "bluetooth", "wifi", "wlan", "webview", "chrome", "browser")
    private val genericAliases = setOf("smarttv", "androidtv", "googletv", "unknown", "tv", "china")

    fun match(
        context: Context,
        installedPackages: Set<String>,
        homePackages: Set<String>,
        imePackages: Set<String>,
        aliases: List<String> = emptyList(),
        disabledPackages: Set<String> = emptySet(),
    ): DeviceMatch? {
        val profiles = read(context)
        if (profiles.isEmpty()) return null

        fun hits(profile: Entry) = profile.packages.count { it.packageName in installedPackages }

        // 一级：设备代号 / 商业型号直接撞档案（id 或 tv 里含该代号）
        val normalizedAliases = aliases.map(::normalize).filter { it.length >= 5 && it !in genericAliases }.distinct()
        val byAlias = normalizedAliases.asSequence()
            .flatMap { alias ->
                profiles.asSequence()
                    .filter { profile ->
                        val id = normalize(profile.id)
                        val tv = normalize(profile.tv)
                        id == alias || id.endsWith(alias) || id.startsWith(alias) || tv.contains(alias)
                    }
                    .map { profile -> profile to hits(profile) }
            }
            .filter { it.second >= 3 }
            .sortedWith(compareByDescending<Pair<Entry, Int>> { it.second })
            .firstOrNull()

        // 二级：已装包指纹兜底
        val byPackages = profiles.map { profile ->
            val profileSet = profile.packages.map { it.packageName }.toSet()
            val intersection = profileSet.intersect(installedPackages).size
            val denominator = minOf(profileSet.size, installedPackages.size).coerceAtLeast(1)
            Triple(profile, intersection, intersection.toDouble() / denominator)
        }.filter { it.second >= 8 && it.third >= .6 }
            .maxWithOrNull(compareBy<Triple<Entry, Int, Double>> { it.third }.thenBy { it.second })

        val best = byAlias?.let { Triple(it.first, it.second, it.second.toDouble() / it.first.packages.size.coerceAtLeast(1)) } ?: byPackages ?: return null

        val candidates = best.first.packages.filter { item ->
            item.packageName in installedPackages &&
                item.packageName !in disabledPackages &&
                !isProtected(item.packageName, homePackages, imePackages)
        }
        return DeviceMatch(best.first.tv, best.second, best.third, candidates)
    }

    private fun normalize(value: String): String = value.lowercase().filter { it.isLetterOrDigit() }

    private fun read(context: Context): List<Entry> = runCatching {
        val root = readProfilesText(context)
        val devices = JSONObject(root).optJSONArray("devices") ?: return emptyList()
        buildList {
            for (i in 0 until devices.length()) {
                val device = devices.optJSONObject(i) ?: continue
                val packages = device.optJSONArray("pkgs") ?: continue
                val items = buildList {
                    for (j in 0 until packages.length()) {
                        val pkg = packages.optJSONObject(j) ?: continue
                        val name = pkg.optString("p").trim()
                        if (name.isNotEmpty()) {
                            val fromDb = pkg.optString("c").trim()
                            add(
                                CleanupPackage(
                                    packageName = name,
                                    note = pkg.optString("n").trim(),
                                    consequence = fromDb.ifBlank { CleanupEffects.of(name) },
                                ),
                            )
                        }
                    }
                }
                if (items.isNotEmpty()) add(Entry(device.optString("id", device.optString("tv")), device.optString("tv", device.optString("id")), items))
            }
        }
    }.getOrDefault(emptyList())

    /**
     * 机型库改了 gzip 存放（683 KB → 112 KB，APK 里省 570 KB）。
     * 优先读 `device_profiles.json.gz`，解压拿到原文；万一哪天有人放回未压缩的 json，也照样能读。
     */
    private fun readProfilesText(context: Context): String {
        // 在线更新下来的机型库优先（ProfileSync 落在 filesDir），没有再退回 APK 里内置那份。
        val online = ProfileSync.installed(context)
        if (online != null) {
            runCatching { unzipText(online.readBytes()) }.getOrNull()?.let { return it }
        }
        val gz = runCatching { context.assets.open("device_profiles.json.gz").use { it.readBytes() } }.getOrNull()
        if (gz != null && gz.isNotEmpty()) {
            return unzipText(gz)
        }
        return context.assets.open("device_profiles.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun unzipText(bytes: ByteArray): String =
        GZIPInputStream(bytes.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun isProtected(packageName: String, homes: Set<String>, imePackages: Set<String>): Boolean {
        val lower = packageName.lowercase()
        return packageName in protectedExact || packageName.startsWith("app.orchard.") || packageName in homes || packageName in imePackages || protectedMarkers.any(lower::contains)
    }
}
