package app.orchard.manager

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 把电视上**已装应用**的 base.apk 拉回手机，只为了解析它的应用名和图标。
 *
 * 为什么需要：manager 跑在手机上，电视上的应用本机没装；只有手机自己下载过那个包（`filesDir/apks`），
 * 或者电视端把 APK 拉回来，才能拿到真实 `android:label` 和图标。桌面工具里列表上的服务，
 * 很多是「别人在电视上装好的」，手机这边根本没有文件。
 *
 * 边界（都是硬限制，不做成下载器）：
 *  - 只拉 `pm path` 给出的 base.apk，不加设备、不扫别的目录；
 *  - 单个文件上限 [MAX_BYTES]（30MB），超了直接放弃，不做流式落盘以外的处理；
 *  - 拉下来的文件放 `cacheDir/remote-apks`，系统清缓存就没了，不占用户存储长期空间；
 *  - 失败写一个 `.miss` 标记，[MISS_TTL_MS] 内不再重试，避免每次进页面都卡在拉包上；
 *  - 全流程失败只返回 null，绝不抛到界面上（列表照常显示首字色块）。
 */
internal object RemoteApk {

    private const val MAX_BYTES = 30 * 1024 * 1024
    private const val MISS_TTL_MS = 6 * 60 * 60 * 1000L
    private const val HIT_TTL_MS = 7 * 24 * 60 * 60 * 1000L

    private fun dir(context: Context): File = File(context.cacheDir, "remote-apks").apply { mkdirs() }

    private fun apkFile(context: Context, packageName: String): File =
        File(dir(context), "${packageName.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")

    private fun missFile(context: Context, packageName: String): File =
        File(dir(context), "${packageName.replace(Regex("[^A-Za-z0-9._-]"), "_")}.miss")

    /**
     * 拿到（或从电视拉取）某个包的 APK 文件；拿不到返回 null。
     * 只在 IO 线程调用。
     */
    internal suspend fun ensure(context: Context, client: AdbClient?, packageName: String): File? =
        withContext(Dispatchers.IO) {
            if (client == null || packageName.isBlank()) return@withContext null
            val apk = apkFile(context, packageName)
            val now = System.currentTimeMillis()
            if (apk.isFile && apk.length() > 0 && now - apk.lastModified() < HIT_TTL_MS) return@withContext apk

            val miss = missFile(context, packageName)
            if (miss.isFile && now - miss.lastModified() < MISS_TTL_MS) return@withContext null

            val remote = baseApkPath(client, packageName)
            if (remote == null) {
                miss.writeText("no path", Charsets.UTF_8)
                return@withContext null
            }
            val temp = File(dir(context), "${apk.name}.part")
            val ok = runCatching { client.pullFile(remote, temp, MAX_BYTES) > 0 }.getOrDefault(false)
            if (!ok || temp.length() <= 0 || temp.length() > MAX_BYTES) {
                runCatching { temp.delete() }
                miss.writeText("pull failed", Charsets.UTF_8)
                return@withContext null
            }
            runCatching { apk.delete() }
            if (temp.renameTo(apk)) {
                runCatching { miss.delete() }
                apk
            } else {
                runCatching { temp.delete() }
                null
            }
        }

    /** `pm path 包名` → `package:/data/app/…/base.apk` 里的路径。 */
    private fun baseApkPath(client: AdbClient, packageName: String): String? {
        val safe = packageName.replace(Regex("[^A-Za-z0-9._]"), "")
        if (safe.isBlank()) return null
        val output = runCatching { client.shell("pm path $safe") }.getOrDefault("")
        return output.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("package:") }
            ?.removePrefix("package:")
            ?.trim()
            ?.takeIf { it.endsWith(".apk") }
    }
}
