package app.orchard.tv.wallpaper

import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ScreensaverVideo(val id: String, val name: String, val file: File)

/** A stored film, and whether it is being re-encoded down to the screen's size in the background. */
class Added(val video: ScreensaverVideo, val converting: Boolean)

/** The owner's local films. No videos are bundled with Aerial or fetched from a third-party host. */
object ScreensaverVideos {
    const val MAX_FILE_BYTES = 200L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 512L * 1024 * 1024
    private const val MAX_VIDEOS = 64
    private val idPattern = Regex("[a-f0-9]{32}")

    private fun directory(context: Context) = File(context.filesDir, "screensaver-videos").apply { mkdirs() }

    /** Call off the main thread, including when assembling the phone page's state. */
    @Synchronized
    fun all(context: Context): List<ScreensaverVideo> = directory(context).listFiles().orEmpty()
        .filter { it.isDirectory && idPattern.matches(it.name) }
        .mapNotNull { dir ->
            runCatching {
                val file = File(dir, "video.mp4").takeIf { it.isFile && it.length() > 0 } ?: return@runCatching null
                val name = JSONObject(File(dir, "info.json").readText()).getString("name")
                ScreensaverVideo(dir.name, name, file)
            }.getOrNull()
        }.sortedBy { it.id }

    /** The upload is already on disk and is taken over. Validate it first, and publish a complete directory. */
    @Synchronized
    fun add(context: Context, upload: File, name: String): Added? {
        val root = directory(context)
        // Only abandoned imports, never a film that has been published or one being copied now.
        root.listFiles()?.filter { it.name.startsWith("import-") && it.lastModified() < System.currentTimeMillis() - 3_600_000 }
            ?.forEach { it.deleteRecursively() }
        val size = upload.length()
        val films = all(context)
        if (size <= 0 || size > MAX_FILE_BYTES || films.size >= MAX_VIDEOS ||
            films.sumOf { it.file.length() } + size > MAX_TOTAL_BYTES || root.usableSpace < size + 16L * 1024 * 1024) return null
        val title = name.substringAfterLast('/').substringAfterLast('\\').take(120)
        if (title.substringAfterLast('.', "").lowercase() !in setOf("mp4", "mov")) return null
        val metadata = MediaMetadataRetriever()
        var width = 0
        var height = 0
        val valid = try {
            metadata.setDataSource(upload.absolutePath)
            width = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() in listOf(90, 270)) {
                val swap = width; width = height; height = swap
            }
            metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes" &&
                (metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) > 0
        } catch (_: Exception) { false } finally { runCatching { metadata.release() } }
        if (!valid) return null

        val id = UUID.randomUUID().toString().replace("-", "")
        val staging = File(root, "import-$id")
        val target = File(root, id)
        return try {
            check(staging.mkdir())
            // The upload is the phone server's temp file in the cache, on the same volume: moving it
            // saves writing up to 200 MB again on a TV's slow storage. Copy where it cannot move.
            val film = File(staging, "video.mp4")
            if (!upload.renameTo(film)) upload.copyTo(film)
            File(staging, "info.json").writeText(JSONObject().put("name", title).toString())
            check(staging.renameTo(target))
            val stored = ScreensaverVideo(id, title, File(target, "video.mp4"))
            Added(stored, shrink(context, stored, width, height))
        } catch (e: Exception) {
            Log.w("AerialVideos", "could not store a screensaver video", e)
            null
        } finally { staging.deleteRecursively() }
    }

    /**
     * Starts bringing a film down to the screen's size when it is bigger. A 2560×1440 wallpaper on a
     * 1080p, 2 GB box decodes 1.8× the pixels it can show, every frame, for as long as it is up —
     * the load that ends in a stalled display. Returns true when a re-encode was started.
     */
    private fun shrink(context: Context, video: ScreensaverVideo, width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        val metrics = context.resources.displayMetrics
        val maxWidth = metrics.widthPixels
        val maxHeight = metrics.heightPixels
        if (maxWidth <= 0 || maxHeight <= 0) return false
        if (!VideoTranscoder.needed(width, height, maxWidth, maxHeight)) return false
        val dir = video.file.parentFile ?: return false
        val slot = File(dir, "video.small.mp4")
        val keep = File(dir, "video.original.mp4")
        Thread {
            runCatching {
                if (!VideoTranscoder.toFit(video.file, slot, maxWidth, maxHeight)) return@runCatching
                // Swap in place only when the whole new film exists: a half file is not a wallpaper.
                if (!video.file.renameTo(keep)) return@runCatching
                if (slot.renameTo(video.file)) {
                    keep.delete()
                    val info = File(dir, "info.json")
                    runCatching {
                        info.writeText(JSONObject(info.readText()).put("shrunk", true).toString())
                    }
                } else {
                    keep.renameTo(video.file)
                }
            }.onFailure { Log.w("AerialVideos", "could not shrink a wallpaper film", it) }
            slot.delete()
        }.start()
        return true
    }

    @Synchronized
    fun delete(context: Context, id: String): Boolean {
        if (!idPattern.matches(id)) return false
        val dir = File(directory(context), id)
        return dir.isDirectory && dir.deleteRecursively()
    }
}
