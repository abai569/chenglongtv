package app.orchard.manager

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 在线清单与下载：橙龙系列软件（输入法/橘果/答题 + 桌面三变体）和工具自身升级共用一个模块。
 *
 * 全部是「尽力而为」：拉清单失败返回空/null，由调用方回退内置；下载失败抛 AdbException 并带原因。
 */

/** 清单里的一个可下载文件。 */
internal data class OnlineFile(
    val fileName: String,
    val size: Long,
    val sha256: String,
    val urls: List<String>,
)

/** 清单里的一个可安装版本（桌面的 standard/guard/lite 各算一条）。 */
internal data class OnlinePackage(
    val key: String,
    val variant: String?,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val action: InstallAction,
    val abis: Set<String>,
    val file: OnlineFile,
) {
    val displayName: String
        get() = when (key.substringBefore(':')) {
            "desktop" -> when (variant) {
                "guard" -> "橙龙桌面守护版"
                "lite" -> "橙龙桌面 Lite"
                else -> "橙龙桌面"
            }
            "ime" -> "橙龙输入法"
            "juguo" -> "橘果TV"
            "appmanager" -> "应用管家"
            "datitv" -> "答题解锁"
            else -> packageName
        }
}

/** 工具自身升级信息。 */
internal data class ManagerUpdate(
    val versionCode: Long,
    val versionName: String,
    val notes: String,
    val file: OnlineFile,
)

internal object OnlineCatalog {
    // 四个源依次试：Gitee 会 302 跳到 raw.giteeusercontent.com，必须允许跟随跳转。
    // 两个代理按实测速度排：gh-proxy 与 gh.monlor 都在 3 MB/s 一档，GitHub 直连最后兜底。
    private val catalogUrls = listOf(
        "https://gitee.com/abai569/orchard-manager-updates/raw/master/catalog.json",
        "https://gh-proxy.org/https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/catalog.json",
        "https://gh.monlor.com/https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/catalog.json",
        "https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/catalog.json",
    )
    private val updateUrls = listOf(
        "https://gitee.com/abai569/orchard-manager-updates/raw/master/update.json",
        "https://gh-proxy.org/https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/update.json",
        "https://gh.monlor.com/https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/update.json",
        "https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/update.json",
    )

    /** 清单里的源顺序：gitee → gh-proxy → monlor → github 直连 → CHFS 兜底。 */
    private fun channelOf(url: String): String = when {
        url.contains("gitee.com") -> "Gitee"
        url.contains("gh-proxy.org") -> "gh-proxy 加速"
        url.contains("gh.monlor.com") -> "monlor 加速"
        url.contains("ghfast.top") -> "ghfast 加速"
        url.contains("githubusercontent.com") || url.contains("github.com") -> "GitHub 直连"
        url.contains("chfs") -> "网盘兜底"
        else -> "备用地址"
    }

    /** 下载缓存目录：App 私有外部目录（免权限、可复用、File API 直接读写）。 */
    fun cacheDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "cache").apply { mkdirs() }
    }

    /** 工具自身升级包放这，装完可以删。 */
    fun updateDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "updates").apply { mkdirs() }
    }

    /**
     * 在线安装包的缓存目录：filesDir/apks。
     * 放内部目录是为了「手机不插卡、外部存储被清」也能用；文件名带 sha 前 8 位，
     * 换版本自然产生新文件名，老版本清一次就能回收空间，也不会拿旧包去装新版本。
     */
    fun apkCacheDir(context: Context): File = File(context.filesDir, "apks").apply { mkdirs() }

    /** 在线安装包的缓存文件名：`<包名>-<sha前8位>.apk`。 */
    fun apkCacheName(packageName: String, sha256: String): String {
        val pkg = packageName.ifBlank { "apk" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "$pkg-${sha256.take(8).ifBlank { "nohash" }}.apk"
    }

    /** CHFS 兜底直链：catalog 的四个源全挂时用，别名规则 `clTV-<版本>[-G|-L].apk`。 */
    const val CHFS_BASE = "https://chfs.abai.eu.org"

    /**
     * 别名是 chfs 上给中文文件配的 ASCII 名（对应「橙龙TV-x.y.z.apk」），实测两种都能下，
     * 但 ASCII 名不用做 URL 编码，兜底这条路上少一个变量。
     * 老的 `clzm-<版本>-<S|G|L>.apk` 只到 2.0.3，2.0.4 起网盘不再留旧名兼容。
     */
    fun chfsDesktopUrl(versionName: String, variant: String?): String? {
        if (versionName.isBlank()) return null
        val version = versionName.removeSuffix("-guard").removeSuffix("-lite")
        return when (variant) {
            // Lite 没有 clTV- 别名，仍用老的 clzm-<版本>-l.apk（实测 200）。
            "lite" -> "$CHFS_BASE/clzm-$version-l.apk"
            "standard" -> "$CHFS_BASE/clTV-$version.apk"
            "guard" -> "$CHFS_BASE/clTV-$version-G.apk"
            else -> null
        }
    }

    /** 下载失败时给用户照着找的文件名：和 chfs 上实际存的中文名一致。 */
    fun chfsDesktopFileName(versionName: String, variant: String?): String? {
        if (versionName.isBlank()) return null
        val version = versionName.removeSuffix("-guard").removeSuffix("-lite")
        return when (variant) {
            "lite" -> "橙龙TV-Lite-$version.apk"
            "standard" -> "橙龙TV-$version.apk"
            "guard" -> "橙龙TV-$version-G.apk"
            else -> null
        }
    }

    /** 拉在线清单；三个源都失败返回空列表（不抛，调用方回退内置）。 */
    suspend fun loadCatalog(onLog: (String) -> Unit = {}): List<OnlinePackage> = withContext(Dispatchers.IO) {
        catalogUrls.forEachIndexed { index, url ->
            try {
                val text = httpGetText(url)
                val list = parseCatalog(text)
                if (list.isNotEmpty()) return@withContext list
                onLog("· 在线清单第 ${index + 1} 个源解析为空，换下一个")
            } catch (e: Exception) {
                onLog("· 在线清单第 ${index + 1} 个源拉不到：${e.message ?: e.javaClass.simpleName}")
            }
        }
        return@withContext emptyList()
    }

    /** 拉工具升级清单；失败返回 null（静默跳过）。 */
    suspend fun loadUpdate(): ManagerUpdate? = withContext(Dispatchers.IO) {
        updateUrls.forEach { url ->
            try {
                val text = httpGetText(url)
                return@withContext parseUpdate(text)
            } catch (_: Exception) {
            }
        }
        return@withContext null
    }

    /**
     * 下载并校验：缓存里已有同 sha256 的文件直接用；否则按 urls 顺序试。
     * 大小不对或 SHA-256 对不上就删文件换下一个地址，绝不把坏包交给安装流程。
     *
     * [cacheName] 是落盘文件名（桌面包按「包名-sha前8位.apk」存，换版本不会重复占空间）；
     * [extraUrls] 是清单外的兜底地址（CHFS 直链），四个正式源全挂以后再试。
     * 下载过程可取消：协程被 cancel 时立刻停下并清掉 .part，不留半截文件。
     */
    suspend fun download(
        file: OnlineFile,
        dir: File,
        onProgress: (Long, Long) -> Unit,
        cacheName: String? = null,
        extraUrls: List<String> = emptyList(),
        /** 每次换源下载前回调一次，给界面显示“当前走哪条通道”。 */
        onSource: (String) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val target = File(dir, cacheName ?: sanitizeName(file.fileName))
        // 清单没写 sha256 时降级为只按大小判断（并提示用户这是降级），不再因为哈希为空而全源失败。
        val expectSha = file.sha256.trim()
        if (target.exists() && (file.size <= 0 || target.length() == file.size) &&
            (expectSha.isEmpty() || sha256(target) == expectSha)) {
            onProgress(target.length(), target.length())
            return@withContext target
        }
        val part = File(dir, "${target.name}.part")
        var lastError = "所有下载地址都连不上"
        // 直连 GitHub 放最后兜底：国内多数时候连不上，放前面只会白等；
        // 顺序变成 gitee → gh-proxy → monlor → CHFS 网盘 → github 直连。
        val isDirectGithub = { u: String ->
            u.startsWith("https://github.com/") || u.startsWith("https://raw.githubusercontent.com/")
        }
        val urls = file.urls.filterNot(isDirectGithub) +
            extraUrls.filter { it.isNotBlank() && it !in file.urls } +
            file.urls.filter(isDirectGithub)
        try {
        urls.forEach { url ->
            // 通道名给用户看：Gitee / gh-proxy / monlor / 网盘兜底 / GitHub 直连。
            val sourceLabel = if (url in extraUrls) "网盘兜底" else channelOf(url)
            onSource(sourceLabel)
            try {
                currentCoroutineContext().ensureActive()
                part.delete()
                val conn = openConnection(url)
                val total = if (file.size > 0) file.size else conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        var lastTick = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            currentCoroutineContext().ensureActive()
                            out.write(buffer, 0, n)
                            downloaded += n
                            if (downloaded - lastTick >= 512 * 1024) {
                                lastTick = downloaded
                                onProgress(downloaded, total)
                            }
                        }
                        onProgress(downloaded, total)
                    }
                }
                runCatching { conn.disconnect() }
                if (file.size > 0 && part.length() != file.size) {
                    lastError = "$sourceLabel 下的大小不对（${part.length()} / ${file.size} 字节）"
                    part.delete()
                    return@forEach
                }
                if (expectSha.isEmpty()) {
                    if (file.size <= 0) lastError = "$sourceLabel 下的包没有校验值（清单缺 sha256 和 size），无法确认完整性"
                } else {
                    val got = sha256(part)
                    if (got != expectSha) {
                        lastError = "$sourceLabel 下的包校验对不上（可能是网络中间层改了内容）"
                        part.delete()
                        return@forEach
                    }
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                return@withContext target
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                part.delete()
                throw e
            } catch (e: Exception) {
                lastError = "${sourceLabel}下载失败：${e.message ?: e.javaClass.simpleName}"
                part.delete()
            }
        }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            part.delete()
            throw e
        }
        throw AdbException("下载没成功：$lastError")
    }

    /** 下一跳跳转都手动跟，兼容 301/302/303/307/308（有的实现不跟 308）。 */
    private fun openConnection(url: String): HttpURLConnection {
        var current = url
        repeat(6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "OrchardManager/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in intArrayOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (!location.isNullOrBlank()) {
                    current = if (location.startsWith("http", true)) location else URL(URL(current), location).toString()
                    return@repeat
                }
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw AdbException("HTTP $code（${current.take(80)}）")
            }
            return conn
        }
        throw AdbException("跳转太多次，可能是地址失效了")
    }

    /** 给同包其它模块（如应用识别资料库）复用的小文本拉取，走同一套超时/UA/跳转。 */
    internal fun fetchSmallText(url: String): String = httpGetText(url)

    /** 给机型库在线更新复用的小文件拉取（二进制，比如压缩后的 gz）。 */
    internal fun fetchBytes(url: String): ByteArray {
        val conn = openConnection(url)
        return try {
            conn.inputStream.use { it.readBytes() }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun httpGetText(url: String): String {
        val conn = openConnection(url)
        return try {
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun parseCatalog(text: String): List<OnlinePackage> {
        val root = JSONObject(text)
        val apps = root.optJSONArray("apps") ?: return emptyList()
        val out = mutableListOf<OnlinePackage>()
        for (i in 0 until apps.length()) {
            val app = apps.optJSONObject(i) ?: continue
            val key = app.optString("key")
            val variants = app.optJSONObject("variants")
            if (variants != null) {
                val names = variants.keys()
                while (names.hasNext()) {
                    val variant = names.next()
                    val v = variants.optJSONObject(variant) ?: continue
                    out += buildPackage(
                        key = "$key:$variant",
                        variant = variant,
                        packageName = v.optString("packageName").ifBlank { app.optString("packageName") },
                        versionName = v.optString("versionName").ifBlank { app.optString("versionName") },
                        versionCode = v.optLong("versionCode", app.optLong("versionCode", 0L)),
                        minSdk = v.optInt("minSdk", app.optInt("minSdk", 21)),
                        action = actionOf(app.optString("action")),
                        abis = abisOf(v.optJSONArray("abi") ?: app.optJSONArray("abi")),
                        file = fileOf(v),
                    )
                }
            } else {
                out += buildPackage(
                    key = key,
                    variant = null,
                    packageName = app.optString("packageName"),
                    versionName = app.optString("versionName"),
                    versionCode = app.optLong("versionCode", 0L),
                    minSdk = app.optInt("minSdk", 21),
                    action = actionOf(app.optString("action")),
                    abis = abisOf(app.optJSONArray("abi")),
                    file = fileOf(app),
                )
            }
        }
        return out.filter { it.packageName.isNotBlank() && it.file.urls.isNotEmpty() && it.file.sha256.isNotBlank() }
    }

    private fun parseUpdate(text: String): ManagerUpdate? {
        val root = JSONObject(text)
        val apk = root.optJSONObject("apk") ?: return null
        val file = fileOf(apk)
        if (file.urls.isEmpty() || file.sha256.isBlank()) return null
        return ManagerUpdate(
            versionCode = root.optLong("versionCode", 0L),
            versionName = root.optString("versionName"),
            notes = root.optString("notes"),
            file = file,
        )
    }

    private fun buildPackage(
        key: String,
        variant: String?,
        packageName: String,
        versionName: String,
        versionCode: Long,
        minSdk: Int,
        action: InstallAction,
        abis: Set<String>,
        file: OnlineFile,
    ) = OnlinePackage(key, variant, packageName.trim(), versionName.trim(), versionCode, minSdk, action, abis, file)

    private fun actionOf(raw: String): InstallAction = when (raw.uppercase()) {
        "ENABLE_IME" -> InstallAction.ENABLE_IME
        "GRANT_ALL" -> InstallAction.GRANT_ALL
        else -> InstallAction.NONE
    }

    private fun abisOf(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        val out = mutableSetOf<String>()
        for (i in 0 until array.length()) out += array.optString(i).trim()
        return out.filter { it.isNotBlank() }.toSet()
    }

    private fun fileOf(json: JSONObject): OnlineFile {
        val urls = mutableListOf<String>()
        json.optJSONArray("urls")?.let { array ->
            for (i in 0 until array.length()) {
                val u = array.optString(i).trim()
                if (u.startsWith("https://", true)) urls += u
            }
        }
        return OnlineFile(
            fileName = sanitizeName(json.optString("name")),
            size = json.optLong("size", 0L),
            sha256 = json.optString("sha256").trim().lowercase(),
            urls = urls.distinct(),
        )
    }

    /** 文件名只留安全字符，避免清单里带路径把文件写到别的目录。 */
    private fun sanitizeName(raw: String): String {
        val name = raw.trim().substringAfterLast('/').substringAfterLast('\\')
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (safe.isBlank() || safe == "." || safe == "..") "download.apk" else safe
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
