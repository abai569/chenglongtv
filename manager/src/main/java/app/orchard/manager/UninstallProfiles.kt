package app.orchard.manager

import android.content.Context
import org.json.JSONObject
import java.util.zip.GZIPInputStream

/**
 * 电视应用卸载的机型档案：来自社区实测机型库（CleanYourTV，MIT）的中文增强版。
 * 内置 uninstall-profiles.json.gz：
 *   {"v":4, "protected":{包名:等级}, "profiles":[{id, m:{b:[品牌],d:[设备],a:[SDK]}, p:[[包名,中文名,等级]], h:原厂桌面}]}
 * 等级：0=建议删、1=锁定、2=保护。
 *
 * 只做本地查表 + 和电视已装包求交集，不实时读应用标签，所以扫得快。
 */
internal data class UninstallApp(
    val packageName: String,
    val label: String,
    val level: Int,   // 0 建议删 / 1 锁定 / 2 保护
)

internal data class UninstallMatch(
    val profileId: String,
    val apps: List<UninstallApp>,
)

internal object UninstallProfiles {
    private data class Entry(
        val id: String,
        val brands: List<String>,
        val devices: List<String>,
        val android: List<String>,
        val apps: List<UninstallApp>,
    )

    @Volatile
    private var cache: Pair<Int, List<Entry>>? = null
    @Volatile
    private var protectedCache: Map<String, Int> = emptyMap()

    private fun profiles(context: Context): List<Entry> {
        cache?.let { return it.second }
        val text = readText(context)
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
        protectedCache = buildMap {
            val p = root.optJSONObject("protected") ?: return@buildMap
            p.keys().forEach { key -> put(key, p.optInt(key)) }
        }
        val list = buildList {
            val arr = root.optJSONArray("profiles") ?: return@buildList
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val m = obj.optJSONObject("m") ?: continue
                val apps = buildList {
                    val p = obj.optJSONArray("p") ?: continue
                    for (j in 0 until p.length()) {
                        val row = p.optJSONArray(j) ?: continue
                        val pkg = row.optString(0).trim()
                        if (pkg.isEmpty()) continue
                        add(UninstallApp(pkg, row.optString(1).trim(), row.optInt(2)))
                    }
                }
                if (apps.isEmpty()) continue
                add(
                    Entry(
                        id = obj.optString("id"),
                        brands = m.optJSONArray("b")?.strList().orEmpty(),
                        devices = m.optJSONArray("d")?.strList().orEmpty(),
                        android = m.optJSONArray("a")?.strList().orEmpty(),
                        apps = apps,
                    )
                )
            }
        }
        cache = text.hashCode() to list
        return list
    }

    fun protectedLevel(packageName: String): Int = protectedCache[packageName] ?: -1

    /**
     * 按品牌/设备/Android 版本挑最贴合的档案，再和电视上已装包求交集。
     * 评分：品牌命中 2、设备串命中 3、SDK 命中 1，交集数作为最后的加权。
     */
    fun match(context: Context, brand: String?, model: String?, sdk: Int?, installed: Set<String>): UninstallMatch? {
        val entries = profiles(context)
        if (entries.isEmpty()) return null
        val b = brand.orEmpty().lowercase()
        val d = model.orEmpty().lowercase()
        val a = sdk?.toString().orEmpty()
        val scored = entries.map { entry ->
            var score = 0
            if (b.isNotBlank() && entry.brands.any { b.contains(it.lowercase()) || it.lowercase().contains(b) }) score += 2
            if (d.isNotBlank() && entry.devices.any { it.lowercase().contains(d) || d.contains(it.lowercase()) }) score += 3
            if (a.isNotBlank() && entry.android.any { it == a }) score += 1
            val hits = entry.apps.count { it.packageName in installed }
            score to (entry to hits)
        }.filter { it.second.second > 0 }.sortedWith(compareByDescending<Pair<Int, Pair<Entry, Int>>> { it.first }.thenByDescending { it.second.second })
        val best = scored.firstOrNull() ?: return null
        val entry = best.second.first
        val apps = entry.apps.filter { it.packageName in installed }
            .sortedWith(compareBy({ it.level }, { it.label }))
        return UninstallMatch(entry.id, apps)
    }

    private fun org.json.JSONArray.strList(): List<String> = buildList {
        for (i in 0 until length()) add(optString(i))
    }

    private fun readText(context: Context): String {
        val gz = context.assets.open("uninstall-profiles.json.gz").use { it.readBytes() }
        return GZIPInputStream(gz.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
