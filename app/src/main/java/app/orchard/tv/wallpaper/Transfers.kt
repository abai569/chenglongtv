package app.orchard.tv.wallpaper

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.system.DiagLog
import java.io.File

/**
 * Files sent from a phone through the setup page (the 文件 tab): the phone picks or drops them, and
 * an APK can go straight to the system installer.
 *
 * They land in the TV's own Download/橙龙桌面, where a file manager on the TV finds them. Android 10
 * and up writes them through MediaStore (nothing to ask the owner for); older versions, which is
 * what most boxes here run, write the directory straight and need the storage permission.
 */
object Transfers {
    /** One file at a time; the phone page refuses larger ones before sending. */
    const val MAX_BYTES = 200L * 1024 * 1024

    /** Keep this much free, so a transfer cannot fill the TV. */
    private const val KEEP_FREE_BYTES = 16L * 1024 * 1024

    /** Where the files go, inside the public Downloads folder. */
    const val FOLDER = "橙龙桌面"
    const val RELATIVE_PATH = "Download/橙龙桌面/"

    private val MEDIA = setOf("mp4", "mkv", "mov", "avi", "ts", "webm", "m4v", "mp3", "flac", "wav", "m4a", "jpg", "jpeg", "png", "webp")

    /** A file kept on the TV: a MediaStore entry on Android 10+, a file on the card before that. */
    data class Item(val name: String, val size: Long, val time: Long, val uri: Uri?, val file: File?)

    fun isApk(name: String) = name.endsWith(".apk", ignoreCase = true)

    fun isMedia(name: String) = name.substringAfterLast('.', "").lowercase() in MEDIA

    private fun mime(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    /** The public Downloads/Aerial folder on Android 9 and below. */
    private fun legacyDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER).apply { mkdirs() }

    private fun storageFree(): Long =
        runCatching { StatFs(Environment.getExternalStorageDirectory().path).availableBytes }.getOrDefault(Long.MAX_VALUE)

    /** The files kept now, newest first. Call off the main thread. */
    fun all(context: Context): List<Item> =
        if (Build.VERSION.SDK_INT >= 29) mediaStoreAll(context) else legacyAll()

    private fun mediaStoreAll(context: Context): List<Item> {
        // MediaStore.Downloads 是 API 29+；5.x 上读它的字段会 NoSuchFieldError，直接当没有文件。
        if (Build.VERSION.SDK_INT < 29) return emptyList()
        return runCatching {
        val resolver = context.contentResolver
        val projection = arrayOf(
            MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.SIZE, MediaStore.Downloads.DATE_ADDED,
        )
        val out = ArrayList<Item>()
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, projection,
            "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?", arrayOf("Download/$FOLDER%"),
            "${MediaStore.Downloads.DATE_ADDED} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1) ?: continue
                out.add(
                    Item(
                        name = name,
                        size = c.getLong(2),
                        time = c.getLong(3) * 1000L,
                        uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id),
                        file = null,
                    ),
                )
            }
        }
        out
        }.getOrDefault(emptyList())
    }

    private fun legacyAll(): List<Item> =
        legacyDir().listFiles().orEmpty().filter { it.isFile }
            .sortedByDescending { it.lastModified() }
            .map { Item(it.name, it.length(), it.lastModified(), null, it) }

    /** A name that cannot leave the folder, and is not taken yet. */
    private fun safeName(taken: Set<String>, name: String): String {
        val cleaned = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\p{Cntrl}]"), "").trim().take(120).ifEmpty { "file" }
        val base = cleaned.substringBeforeLast('.', cleaned)
        val ext = cleaned.substringAfterLast('.', "").let { if (it.isEmpty() || it == cleaned) "" else ".$it" }
        var candidate = base + ext
        var n = 1
        while (candidate in taken) candidate = "$base (${n++})$ext"
        return candidate
    }

    /** Takes [upload] over as [name]; null when it is too big, or the TV has no room left. */
    @Synchronized
    fun add(context: Context, upload: File, name: String): Item? {
        val size = upload.length()
        if (size <= 0 || size > MAX_BYTES || storageFree() < size + KEEP_FREE_BYTES) return null
        val safe = safeName(all(context).map { it.name }.toSet(), name)
        return if (Build.VERSION.SDK_INT >= 29) addToMediaStore(context, upload, safe, size) else addToLegacyDir(upload, safe, size)
    }

    // 只在 API 29+ 调用；加一层判断，让 lint 和读代码的人都看得见这个前提。
    @androidx.annotation.RequiresApi(29)
    private fun addToMediaStore(context: Context, upload: File, name: String, size: Long): Item? = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime(name))
            put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE_PATH)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            resolver.openOutputStream(uri)?.use { out -> upload.inputStream().use { it.copyTo(out) } } ?: error("no stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            Item(name, size, System.currentTimeMillis(), uri, null)
        } catch (e: Exception) {
            DiagLog.i("transfer to MediaStore failed: ${e.javaClass.simpleName}")
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }.getOrNull()

    private fun addToLegacyDir(upload: File, name: String, size: Long): Item? = runCatching {
        val target = File(legacyDir(), name)
        upload.copyTo(target, overwrite = false)
        Item(name, size, target.lastModified(), null, target)
    }.onFailure { DiagLog.i("transfer to Downloads failed: ${it.javaClass.simpleName}") }.getOrNull()

    @Synchronized
    fun delete(context: Context, item: Item): Boolean {
        item.uri?.let { return runCatching { context.contentResolver.delete(it, null, null) > 0 }.getOrDefault(false) }
        val file = item.file ?: return false
        return file.isFile && file.delete()
    }

    /** Finds the file by name; the phone page sends only the name. */
    fun find(context: Context, name: String): Item? = all(context).firstOrNull { it.name == name }

    /** Hands [item] to the system installer, asking the owner to allow it first where that is needed. */
    fun install(context: Context, item: Item): Boolean {
        if (!isApk(item.name)) return false
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settings); GuardSetup.noteInstallerOpened(context) }
                .onFailure { DiagLog.i("no unknown-apps page; trying the installer anyway") }
        }
        return view(context, item, "application/vnd.android.package-archive")
    }

    /** Opens a video or a picture with whatever the TV has for it. */
    fun open(context: Context, item: Item): Boolean {
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.name.substringAfterLast('.', "").lowercase())
            ?: if (isMedia(item.name)) "video/*" else "*/*"
        return view(context, item, type)
    }

    private fun view(context: Context, item: Item, type: String): Boolean {
        val uri = item.uri ?: item.file?.let {
            if (Build.VERSION.SDK_INT >= 24) FileProvider.getUriForFile(context, "${context.packageName}.files", it) else Uri.fromFile(it)
        } ?: return false
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            DiagLog.i("opened ${item.name} with $type")
            true
        } catch (e: ActivityNotFoundException) {
            DiagLog.i("nothing on the TV opens $type")
            false
        } catch (e: SecurityException) {
            DiagLog.i("the TV refused $type")
            false
        }
    }
}
