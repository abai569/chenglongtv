package app.orchard.tv.system

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.orchard.tv.R
import app.orchard.tv.guard.GuardSetup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 应用管家：电视上拉不起 ADB 授权窗时，用它把弹窗勾出来（TCL 上实测有效）。
 *
 * 包放在 GitHub Release，这里下到**公共 Download 目录**：万一系统安装器拉不起来，
 * 用户还能自己去「文件管理」或「媒体中心」里找到这个 apk 手动装。
 * 国内直连 GitHub 常不通，所以带一个代理兜底；都失败时由界面提示去粉丝群网盘。
 */
object AppManagerPack {
    private const val TAG = "AppManagerPack"
    private const val NAME = "AppManager-1.9.3.apk"
    private const val MIME = "application/vnd.android.package-archive"
    private const val STALL_MS = 15_000L
    private const val STALL_BYTES = 32L * 1024

    /** 一个代理 + 直连兜底：代理列多了，失败路径只会越等越久。 */
    private val URLS = listOf(
        "https://gh-proxy.org/https://github.com/abai569/chenglongtv/releases/download/appmanager-1.9.3/$NAME",
        "https://github.com/abai569/chenglongtv/releases/download/appmanager-1.9.3/$NAME",
    )

    /** 0..100 下载进度；-1 表示没在跑。 */
    var progress by mutableStateOf(-1)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** 当前走的是哪个下载源（gh-proxy / GitHub 直连 / 中国移动云盘），守护页边下边显示。 */
    var channel by mutableStateOf("")
        private set
    val busy: Boolean get() = progress >= 0

    /** 扫码下载挂上它，把进度同步给云盘下载页；完成后清掉。 */
    var progressListener: ((Int) -> Unit)? = null

    fun start(context: Context) {
        if (busy) return
        val app = context.applicationContext
        error = null
        // Android 8+ 没有「安装未知应用」权限时，先把设置页拉起来让用户允许。但小米/TCL 等
        // 固件可能根本没有这个设置页（Updates.kt、Transfers.kt 都有同样处理）：打不开就别拦着，
        // 继续下载、把包交给安装器，让它自己决定——否则 TCL 上表现为「按了没反应」。
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { app.startActivity(settings) }.isSuccess) {
                error = app.getString(R.string.guard_manager_permission)
                return
            }
            DiagLog.i("$TAG no unknown-sources page; downloading anyway")
        }
        progress = 0
        scope.launch {
            val why = runCatching { fetch(app) }.exceptionOrNull()?.let {
                DiagLog.i("$TAG failed: ${it.javaClass.simpleName}: ${it.message}")
                it.message ?: it.javaClass.simpleName
            }
            withContext(Dispatchers.Main) {
                progress = -1
                if (why != null) error = why
            }
        }
    }

    /**
     * 供云盘扫码下载复用：直链已经在手，下完照常装。进度通过 progressListener 回报。
     * 安装器拉不起来时抛出「去哪手动找包」的提示，由调用方显示。
     */
    suspend fun downloadFrom(context: Context, url: String, onProgress: (Int) -> Unit = {}) {
        channel = "中国移动云盘"
        try {
            val saved = save(context, url)
            if (!install(context, saved)) throw IOException(
                context.getString(
                    if (saved.public) R.string.guard_manager_manual else R.string.guard_manager_manual_private
                )
            )
        } finally {
            progressListener = null
        }
    }

    /**
     * 云盘下载失败时的备用通道：直接跑 GitHub/代理的下载安装链路，同步等结果。
     * 不走 start()，避开它的 busy 权限门；进度照旧经 progressListener 回报。
     */
    suspend fun downloadFromGitHub(context: Context, onProgress: (Int) -> Unit = {}) {
        progressListener = onProgress
        try {
            fetch(context)
        } finally {
            progressListener = null
        }
    }

    private suspend fun fetch(context: Context) {
        // 下载失败才换源重试；安装失败重试也没用，直接把它的话原样抛出去。
        var saved: Saved? = null
        var last: Exception? = null
        for (url in URLS) {
            channel = channelName(url)
            try {
                saved = save(context, url)
                break
            } catch (e: Exception) {
                last = e
            }
        }
        val pack = saved ?: throw IOException(
            context.getString(R.string.guard_manager_download_failed, last?.message ?: "?")
        )
        // 拉不起安装器时把文件位置说清楚，用户能自己去文件管理里装。
        // 老系统写不进公共 Download 时，包在应用目录里，文件管理是找不到的，得换个说法。
        if (!install(context, pack)) throw IOException(
            context.getString(
                if (pack.public) R.string.guard_manager_manual else R.string.guard_manager_manual_private
            )
        )
    }

    /** 给用户看的通道名：代理优先，直连垫底。 */
    private fun channelName(url: String): String = when {
        url.contains("gh-proxy") -> "gh-proxy 加速"
        url.startsWith("https://github.com/") -> "GitHub 直连"
        else -> "备用地址"
    }

    /** 下到公共 Download；老系统写不进去时退回应用目录（照样能装，只是文件管理里找不到）。 */
    private suspend fun save(context: Context, url: String): Saved {
        if (Build.VERSION.SDK_INT >= 29) return saveToMediaStore(context, url)
        saveToPublicFile(url)?.let { return it }
        return saveToPrivate(context, url)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun saveToMediaStore(context: Context, url: String): Saved {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        // 先删掉上一份，别堆成 "AppManager-1.9.3 (1).apk"。
        runCatching {
            resolver.delete(
                collection,
                "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                arrayOf(NAME, "${Environment.DIRECTORY_DOWNLOADS}/"),
            )
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Download 里建不了文件")
        val size = try {
            resolver.openOutputStream(uri)?.use { out -> pipe(url, out) }
                ?: throw IOException("Download 写不进去")
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        if (size <= 0) {
            runCatching { resolver.delete(uri, null, null) }
            throw IOException("下载内容为空")
        }
        runCatching {
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }
        return Saved(size, { resolver.openInputStream(uri) ?: throw IOException("读不回下载的文件") }, true)
    }

    @Suppress("DEPRECATION")
    private suspend fun saveToPublicFile(url: String): Saved? = try {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.isDirectory && !dir.mkdirs()) {
            null
        } else {
            val file = File(dir, NAME)
            val size = file.outputStream().use { out -> pipe(url, out) }
            if (size <= 0) null else Saved(size, { file.inputStream() }, true)
        }
    } catch (e: Exception) {
        DiagLog.i("$TAG public Download not writable: ${e.javaClass.simpleName}")
        null
    }

    private suspend fun saveToPrivate(context: Context, url: String): Saved {
        val dir = File(context.filesDir, "appmanager").apply { mkdirs() }
        val file = File(dir, NAME)
        val size = file.outputStream().use { out -> pipe(url, out) }
        if (size <= 0) throw IOException("下载内容为空")
        DiagLog.i("$TAG saved to app-private storage")
        return Saved(size, { file.inputStream() }, false)
    }

    /** 边下边报进度；按窗口数已收到的字节判卡死，单次 read 不超时也不算活着。 */
    private suspend fun pipe(url: String, out: OutputStream): Long {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.instanceFollowRedirects = true
        var windowAt = SystemClock.elapsedRealtime()
        var windowFrom = 0L
        try {
            if (c.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLength.toLong()
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    val now = SystemClock.elapsedRealtime()
                    if (now - windowAt >= STALL_MS) {
                        if (done - windowFrom < STALL_BYTES) throw IOException("网络卡住了")
                        windowAt = now
                        windowFrom = done
                    }
                    val percent = if (total > 0) (done * 100 / total).toInt() else 0
                    if (percent != shown) {
                        shown = percent
                        withContext(Dispatchers.Main) {
                            progress = percent
                            progressListener?.invoke(percent)
                        }
                    }
                }
            }
            if (total > 0 && done != total) throw IOException("只下到 $done/$total 字节")
            return done
        } finally {
            c.disconnect()
        }
    }

    /**
     * 下载完照应用传装（Transfers.installUpload）那样，先把包复制进应用自己的 cache/upload，
     * 拿到 FileProvider 可授权的 content Uri，再依次试系统安装器的 ACTION_VIEW、老式
     * INSTALL_PACKAGE，最后才用 PackageInstaller 会话兜底。TCL 的安装校验只放行经
     * com.android.packageinstaller 的安装，光靠会话可能装不上这个外来包。
     * 复制在 IO 线程做；公共 Download 里那份保留，安装器没拉起来时用户还能手动装。
     */
    private suspend fun install(context: Context, saved: Saved): Boolean {
        val root = File(context.cacheDir, "upload").apply { check(isDirectory || mkdirs()) }
        val dir = File(root, java.util.UUID.randomUUID().toString()).apply { check(mkdir()) }
        val copy = File(dir, NAME)
        try {
            saved.read().use { input -> copy.outputStream().use { out -> input.copyTo(out) } }
            check(copy.length() == saved.size) { "安装副本不完整" }
            return withContext(Dispatchers.Main) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
                if (launch(context, uri, Intent.ACTION_VIEW) ||
                    launch(context, uri, Intent.ACTION_INSTALL_PACKAGE)
                ) {
                    GuardSetup.noteInstallerOpened(context)
                    true
                } else {
                    ApkInstaller.install(context, copy)
                }
            }
        } finally {
            // ACTION_VIEW 返回时安装器还没读完 APK，不能立刻删。交给 Transfers 的每日清理。
        }
    }

    /** 先解析再启动：隐式 Intent 没人接会抛，日志里也看不到有用的原因。 */
    private fun launch(context: Context, uri: Uri, action: String): Boolean {
        val intent = Intent(action)
            .setDataAndType(uri, MIME)
            .apply { clipData = android.content.ClipData.newRawUri("APK", uri) }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) {
            DiagLog.i("$TAG no activity answers $action")
            return false
        }
        return runCatching { context.startActivity(intent); true }
            .onFailure { DiagLog.i("$TAG $action failed: ${it.javaClass.simpleName}: ${it.message}") }
            .getOrDefault(false)
    }

    private class Saved(val size: Long, val read: () -> InputStream, val public: Boolean)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
