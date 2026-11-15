package app.orchard.tv.wallpaper

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.system.DiagLog
import java.io.File

/**
 * Files sent from a phone through the setup page (the 文件 tab). The phone picks or drops them and
 * the TV hands them straight to the installer (APK) or the player (video, picture) — nothing is
 * written to a public folder, so no storage permission is involved on any Android version.
 *
 * They wait in the app's own files/inbox until the next transfers clean it out (see MAX_KEPT): that
 * folder is private to Aerial, and only exists so the installer has something to read.
 */
object Transfers {
    /** One file at a time; the phone page refuses larger ones before sending. */
    const val MAX_BYTES = 200L * 1024 * 1024

    /** Keep this much free, so a transfer cannot fill the TV. */
    private const val KEEP_FREE_BYTES = 16L * 1024 * 1024

    /** How many transfers stay on disk; the installer only needs the newest one. */
    private const val MAX_KEPT = 5

    /** Where the files wait, inside the app's own storage (declared in res/xml/update_files.xml). */
    private const val INBOX = "inbox"

    private val MEDIA = setOf("mp4", "mkv", "mov", "avi", "ts", "webm", "m4v", "mp3", "flac", "wav", "m4a", "jpg", "jpeg", "png", "webp")

    /** A file kept on the TV. */
    data class Item(val name: String, val size: Long, val time: Long, val uri: Uri?, val file: File?)

    fun isApk(name: String) = name.endsWith(".apk", ignoreCase = true)

    fun isMedia(name: String) = name.substringAfterLast('.', "").lowercase() in MEDIA

    private fun inbox(context: Context): File = File(context.filesDir, INBOX).apply { mkdirs() }

    private fun storageFree(context: Context): Long =
        runCatching { StatFs(context.filesDir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)

    /** The files kept now, newest first. Call off the main thread. */
    fun all(context: Context): List<Item> =
        inbox(context).listFiles().orEmpty().filter { it.isFile }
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
        if (size <= 0 || size > MAX_BYTES || storageFree(context) < size + KEEP_FREE_BYTES) return null
        val dir = inbox(context)
        // Drop the older ones first: the inbox is a hand-off point, not a library.
        dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }
            .drop(MAX_KEPT - 1).forEach { it.delete() }
        val safe = safeName(all(context).map { it.name }.toSet(), name)
        val target = File(dir, safe)
        return runCatching {
            upload.copyTo(target, overwrite = true)
            Item(safe, size, target.lastModified(), null, target)
        }.onFailure { DiagLog.i("transfer to inbox failed: ${it.javaClass.simpleName}") }.getOrNull()
    }

    @Synchronized
    fun delete(context: Context, item: Item): Boolean {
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
        val file = item.file ?: return false
        val uri = runCatching { FileProvider.getUriForFile(context, "${context.packageName}.files", file) }
            .getOrElse { Uri.fromFile(file) }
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

    // ACTION_VIEW returns before the installer reads the APK. Keep its temporary copy for a day;
    // clean expired copies at server start, on another upload, and while this process stays alive.
    private const val INSTALL_TEMP_MS = 24L * 60 * 60 * 1000

    fun cleanInstallTemps(context: Context) {
        val cutoff = System.currentTimeMillis() - INSTALL_TEMP_MS
        File(context.cacheDir, "upload").listFiles().orEmpty().forEach { entry ->
            if (entry.lastModified() < cutoff) runCatching { entry.deleteRecursively() }
        }
    }

    /** Opens the system installer; true means launched, not that the user installed the APK. */
    fun installUpload(context: Context, upload: File, name: String): Boolean {
        require(isApk(name) && upload.isFile && upload.length() in 1..MAX_BYTES) { "invalid APK upload" }
        cleanInstallTemps(context)
        val root = File(context.cacheDir, "upload").apply { check(isDirectory || mkdirs()) }
        // Each request owns a directory: an identically named upload cannot replace an APK
        // that an installer is still reading. NanoHTTPD deletes its own temp file after response.
        val dir = File(root, java.util.UUID.randomUUID().toString()).apply { check(mkdir()) }
        val copy = File(dir, safeName(emptySet(), name))
        try {
            upload.copyTo(copy)
            check(copy.length() == upload.length()) { "incomplete APK copy" }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .apply { clipData = android.content.ClipData.newRawUri("APK", uri) }
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            GuardSetup.noteInstallerOpened(context)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                { runCatching { dir.deleteRecursively() } }, INSTALL_TEMP_MS,
            )
            DiagLog.trace("transfer: installer opened, bytes=${copy.length()}")
            return true
        } catch (e: Exception) {
            dir.deleteRecursively()
            DiagLog.trace("transfer: installer failed: ${e.javaClass.simpleName}: ${e.message}")
            throw e
        }
    }
}
