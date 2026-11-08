package app.orchard.manager

import android.content.Context
import org.json.JSONObject

internal data class CleanupPackage(val packageName: String, val note: String)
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
        val root = context.assets.open("device_profiles.json").bufferedReader().use { it.readText() }
        val devices = JSONObject(root).optJSONArray("devices") ?: return emptyList()
        buildList {
            for (i in 0 until devices.length()) {
                val device = devices.optJSONObject(i) ?: continue
                val packages = device.optJSONArray("pkgs") ?: continue
                val items = buildList {
                    for (j in 0 until packages.length()) {
                        val pkg = packages.optJSONObject(j) ?: continue
                        val name = pkg.optString("p").trim()
                        if (name.isNotEmpty()) add(CleanupPackage(name, pkg.optString("n").trim()))
                    }
                }
                if (items.isNotEmpty()) add(Entry(device.optString("id", device.optString("tv")), device.optString("tv", device.optString("id")), items))
            }
        }
    }.getOrDefault(emptyList())

    private fun isProtected(packageName: String, homes: Set<String>, imePackages: Set<String>): Boolean {
        val lower = packageName.lowercase()
        return packageName in protectedExact || packageName.startsWith("app.orchard.") || packageName in homes || packageName in imePackages || protectedMarkers.any(lower::contains)
    }
}
