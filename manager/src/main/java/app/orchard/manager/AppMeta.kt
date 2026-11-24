package app.orchard.manager

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import java.io.File

/**
 * 电视上那些 App 的「应用名 + 图标」。
 *
 * 为什么不能直接问本机 PackageManager：manager 跑在手机上，电视上的 App 本机根本没装，
 * `getApplicationInfo(包名)` 一定抛 NameNotFoundException。
 * 所以走两条路：
 *  1. 手机本地有那个包的 APK（内置包或下载缓存 `filesDir/apks`）→ 用
 *     `PackageManager.getPackageArchiveInfo` 解析归档，取 `getApplicationLabel` 与 `loadIcon`，这是真名字真图标；
 *  2. 本地没有 APK（电视上第三方无障碍服务）→ 返回 null，由界面回退到内置名称表或包名，
 *     不假装知道图标。
 *
 * 解析结果按 APK 路径缓存：一个包只解一次，重复进页面不重复扫盘。
 */
internal object AppMeta {

    internal data class Meta(
        /** 应用显示名，例如「橙龙桌面」。 */
        val label: String,
        /** 应用图标，小尺寸已经缩放好；解析不到就是 null。 */
        val icon: Bitmap?,
    )

    private val cache = HashMap<String, Meta?>()

    /** 内置名称表：我们自己的包不用解 APK 也知道叫什么。 */
    private val knownNames = mapOf(
        "app.orchard.tv" to "橙龙桌面",
        "app.chenglong.tv" to "橙龙桌面",
        "app.chenglong.tv.lite" to "橙龙桌面 Lite",
        "app.orchard.tv.lite" to "橙龙桌面 Lite",
        "app.orchard.manager" to "橙龙桌面工具",
    )

    /**
     * 取某个电视包的应用名/图标。本地摸不到 APK 返回 null，不抛异常。
     * 只在 IO 线程调用。
     */
    internal fun load(context: Context, packageName: String): Meta? {
        val key = packageName
        if (cache.containsKey(key)) return cache[key]

        val meta = runCatching { loadFromArchive(context, packageName) }.getOrNull()
            ?: runCatching { loadInstalled(context, packageName) }.getOrNull()
        cache[key] = meta
        return meta
    }

    /** 界面回退用的应用名：内置表 → 应用识别资料库（在线/缓存/内置表）。都没有返回 null，界面回退包名。 */
    internal fun knownLabel(packageName: String): String? =
        knownNames[packageName] ?: AppLibrary.nameOf(packageName)

    /** 从手机本地的 APK 文件解析（下载缓存目录里可能有同一个包）。 */
    private fun loadFromArchive(context: Context, packageName: String): Meta? {
        for (file in candidateApks(context)) {
            fromApk(context, packageName, file)?.let { return it }
        }
        return null
    }

    /**
     * 解析指定的一个 APK 文件：应用名取 APK 自己的 `android:label`（电视上装的就是它），
     * 图标取 `loadIcon`。包名对不上或解析失败返回 null。
     * 从电视拉回来的 base.apk 也走这条，所以电视端的真实应用名/图标都能对上。
     */
    internal fun fromApk(context: Context, packageName: String, file: File): Meta? {
        if (!file.isFile || file.length() <= 0L) return null
        val pm = context.packageManager
        val info = runCatching {
            pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_ACTIVITIES)
        }.getOrNull() ?: return null
        if (info.packageName != packageName) return null
        val app = info.applicationInfo ?: return null
        // 不给 sourceDir，loadIcon 只会拿到系统默认图标。
        app.sourceDir = file.absolutePath
        app.publicSourceDir = file.absolutePath
        val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrNull()
            ?: knownNames[packageName] ?: return null
        val icon = runCatching { app.loadIcon(pm).toBitmap(ICON_PX) }.getOrNull()
        return Meta(label, icon)
    }

    /** 远端解析出来的结果写进缓存，界面重绘时不用再拉一次。 */
    internal fun remember(packageName: String, meta: Meta?) {
        cache[packageName] = meta
    }

    /** 本机装着同名包时直接取（调试装过桌面时走这条）。 */
    private fun loadInstalled(context: Context, packageName: String): Meta? {
        val pm = context.packageManager
        val app = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull() ?: return null
        val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrNull() ?: return null
        val icon = runCatching { app.loadIcon(pm).toBitmap(ICON_PX) }.getOrNull()
        return Meta(label, icon)
    }

    /** 本地可能存着这些包的 APK：下载缓存目录 + 安装器临时目录。 */
    private fun candidateApks(context: Context): List<File> {
        val dirs = listOfNotNull(
            runCatching { OnlineCatalog.apkCacheDir(context) }.getOrNull(),
            context.cacheDir,
        )
        return dirs.flatMap { dir ->
            runCatching {
                dir.listFiles { f -> f.isFile && f.name.endsWith(".apk", ignoreCase = true) }?.toList().orEmpty()
            }.getOrDefault(emptyList())
        }
    }

    private const val ICON_PX = 144

    private fun Drawable.toBitmap(sizePx: Int): Bitmap {
        val baked = (this as? BitmapDrawable)?.bitmap
        if (baked != null) {
            return if (baked.width == sizePx && baked.height == sizePx) baked
            else Bitmap.createScaledBitmap(baked, sizePx, sizePx, true)
        }
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        setBounds(0, 0, sizePx, sizePx)
        draw(canvas)
        return out
    }
}
