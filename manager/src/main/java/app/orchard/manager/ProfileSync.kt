package app.orchard.manager

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * 机型库（清理预装用）在线更新。
 *
 * 以前机型库只能跟版本走：APK 里打死的 492 台，上游加了新机型就得等我们发版。
 * 现在改成：启动时拉一次 `device_profiles.json.gz`（和 catalog.json 同一套三源），
 * 校验能解压、能解析、机型数够多才落地到 filesDir；DeviceProfiles 优先读这份，坏就读回内置。
 *
 * 不做「静默覆盖」：落地前先写临时文件，成功才 rename，解析失败直接把临时文件删掉。
 */
internal object ProfileSync {
    private const val FILE_NAME = "device_profiles.json.gz"
    private const val PREF = "profile_sync"
    private const val KEY_AT = "checked_at"
    private const val KEY_COUNT = "count"
    private const val KEY_SHA = "sha256"
    private const val MIN_DEVICES = 400
    private const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L

    private const val BASE_GITEE = "https://gitee.com/abai569/orchard-manager-updates/raw/master/"
    private const val BASE_GH = "https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/"
    private const val BASE_PROXY = "https://gh-proxy.org/https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/"

    private val urls = listOf(BASE_GITEE + FILE_NAME, BASE_PROXY + FILE_NAME, BASE_GH + FILE_NAME)

    /** 已更新的那份，没有就 null（读内置 assets）。 */
    fun installed(context: Context): File? =
        File(context.filesDir, FILE_NAME).takeIf { it.isFile && it.length() > 1024 }

    fun count(context: Context): Int =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt(KEY_COUNT, 0)

    fun updatedAt(context: Context): Long =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong(KEY_AT, 0L)

    fun shaShort(context: Context): String =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_SHA, "").orEmpty()

    /** 现在用的是在线那份还是内置那份，给界面/日志显示。 */
    fun sourceName(context: Context): String =
        if (installed(context) != null) "在线机型库（${count(context)} 台）" else "内置机型库"

    /**
     * 拉一次。force=false 时 24 小时内只查一次，避免每次开 App 都下 124 KB。
     * 返回 true 表示这次真的换了一份新的。
     */
    suspend fun refresh(
        context: Context,
        force: Boolean = false,
        onLog: (String) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_AT, 0L)
        if (!force && last > 0 && System.currentTimeMillis() - last < CHECK_INTERVAL_MS) return@withContext false

        var lastError = "没有可用地址"
        for ((index, url) in urls.withIndex()) {
            val bytes = try {
                OnlineCatalog.fetchBytes(url)
            } catch (e: Exception) {
                lastError = "第 ${index + 1} 个地址：${e.message ?: e.javaClass.simpleName}"
                continue
            }
            val devices = try {
                val text = GZIPInputStream(bytes.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
                JSONObject(text).optJSONArray("devices")?.length() ?: 0
            } catch (e: Exception) {
                lastError = "第 ${index + 1} 个地址内容坏了：${e.message ?: e.javaClass.simpleName}"
                continue
            }
            if (devices < MIN_DEVICES) {
                lastError = "第 ${index + 1} 个地址机型数只有 $devices 台，不像正式清单"
                continue
            }

            val target = File(context.filesDir, FILE_NAME)
            val temp = File(context.filesDir, "$FILE_NAME.part")
            val ok = runCatching {
                temp.writeBytes(bytes)
                if (target.exists()) target.delete()
                temp.renameTo(target)
            }.getOrDefault(false)
            if (!ok || !target.isFile) {
                lastError = "写不进 App 目录"
                runCatching { temp.delete() }
                continue
            }

            prefs.edit()
                .putLong(KEY_AT, System.currentTimeMillis())
                .putInt(KEY_COUNT, devices)
                .putString(KEY_SHA, sha256(bytes))
                .apply()
            onLog("✓ 机型库已更新：$devices 台（${sha256(bytes).take(8)}）")
            return@withContext true
        }

        prefs.edit().putLong(KEY_AT, System.currentTimeMillis()).apply()
        onLog("· 在线机型库没拉到（$lastError），继续用${sourceName(context)}")
        false
    }

    /** 有了在线那份以后想回退到内置：删文件 + 清记录。 */
    fun drop(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
