package app.orchard.tv.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.orchard.tv.system.DiagLog
import app.orchard.tv.wallpaper.Images
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/** One set of tile pictures, kept as a folder of `<package>.png` beside its `pack.json`. */
data class IconPack(
    val id: String,
    val name: String,
    val author: String,
    val version: Int,
    val count: Int,
    val dir: File,
)

/**
 * Tile pictures sold and shipped as a set: a zip of `<package>.png` with a `pack.json`, unpacked
 * into `files/tilepacks/<id>/` and drawn under [CustomIcons]' own per-app pictures.
 *
 * Only the finished pictures are ever sent to a TV, never the artwork behind them: a pack is what
 * the owner buys, and a copy of it is worth nothing as a master. A pack the owner picks for one app
 * still wins, so choosing a picture by hand is never undone by switching packs.
 *
 * See docs/ICON_PACKS.md for the format and the plan for selling them.
 */
object IconPacks {
    /** Bumped on every change, so Home rebuilds its tiles. */
    var version by mutableIntStateOf(0); private set

    /** The pack in use; null means every tile draws as the app intends. */
    var active by mutableStateOf<String?>(null); private set

    private const val PREFS = "icon_packs"
    private const val KEY_ACTIVE = "active"
    private const val MAX_ENTRIES = 200
    private const val MAX_BYTES = 32L * 1024 * 1024
    private const val MAX_SIDE = 1280

    private lateinit var root: File
    private lateinit var prefs: android.content.SharedPreferences

    fun init(context: Context) {
        if (::root.isInitialized) return
        root = File(context.filesDir, "tilepacks").apply { mkdirs() }
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        active = prefs.getString(KEY_ACTIVE, null)?.takeIf { File(root, it).isDirectory }
    }

    /** Every installed pack, by name. */
    fun all(): List<IconPack> {
        if (!::root.isInitialized) return emptyList()
        return root.listFiles().orEmpty().filter { it.isDirectory }.mapNotNull { packOf(it) }
            .sortedBy { it.name.lowercase() }
    }

    fun find(id: String): IconPack? = if (::root.isInitialized) packOf(File(root, id)) else null

    private fun packOf(dir: File): IconPack? {
        val meta = runCatching { JSONObject(File(dir, "pack.json").readText()) }.getOrNull() ?: return null
        val count = dir.listFiles().orEmpty().count { it.isFile && it.name.endsWith(".png", true) }
        return IconPack(
            id = dir.name,
            name = meta.optString("name").ifBlank { dir.name },
            author = meta.optString("author"),
            version = meta.optInt("version", 1),
            count = count,
            dir = dir,
        )
    }

    /**
     * The picture a pack has for [pkg], or null. Off the main thread.
     *
     * A pack may hold both shapes: `<package>.png` for a banner tile and `<package>.square.png`
     * for a square one. The one Home draws now wins; otherwise whichever the pack has.
     */
    fun image(pkg: String): Bitmap? {
        val id = active ?: return null
        if (!::root.isInitialized || !CustomIcons.isValidKey(pkg)) return null
        val dir = File(root, id)
        val square = File(dir, "$pkg.square.png")
        val banner = File(dir, "$pkg.png")
        val file = when {
            app.orchard.tv.settings.AerialSettings.squareIcons && square.isFile -> square
            banner.isFile -> banner
            square.isFile -> square
            else -> return null
        }
        return runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull()
    }

    /** Changes whenever the active pack or its files do: part of a tile's cache key. */
    fun stamp(pkg: String): Long {
        val id = active ?: return 0L
        if (!::root.isInitialized) return 0L
        val dir = File(root, id)
        val file = listOf(File(dir, "$pkg.png"), File(dir, "$pkg.square.png")).firstOrNull { it.isFile } ?: return 0L
        // The style and the folder name hash in, so two packs cannot share a cache entry by mtime.
        return file.lastModified() + id.hashCode() + (if (false) 0x1_0000 else 0)
    }

    /** Uses [id] from now on; null or blank draws every tile as its app intends. */
    fun choose(context: Context, id: String?) {
        init(context)
        active = id?.takeIf { it.isNotBlank() && File(root, it).isDirectory }
        prefs.edit().putString(KEY_ACTIVE, active).apply()
        CustomIcons.changed()
        DiagLog.i("icon pack: ${active ?: "none"}")
    }

    fun remove(context: Context, id: String): Boolean {
        init(context)
        val dir = File(root, id).takeIf { it.isDirectory } ?: return false
        if (active == id) choose(context, null)
        val gone = dir.deleteRecursively()
        if (gone) {
            CustomIcons.changed()
            DiagLog.i("icon pack removed: $id")
        }
        return gone
    }

    /**
     * Unpacks [input] as a pack and installs it, replacing one of the same id. Null when the zip is
     * not a pack: no `pack.json`, no pictures, or something that is not a zip at all.
     *
     * The archive is written to a staging folder first and moved in whole, so a broken upload never
     * leaves half a pack behind; `..` entries are dropped rather than followed.
     */
    fun add(context: Context, input: InputStream, cacheDir: File, fallbackId: String): IconPack? {
        init(context)
        val staging = File.createTempFile("pack", ".dir", cacheDir).let { tmp ->
            tmp.delete()
            File(tmp.path + ".unpacked").apply { mkdirs() }
        }
        var total = 0L
        var entries = 0
        var pictures = 0
        var bytes = ByteArray(8 * 1024)
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > MAX_ENTRIES) {
                        DiagLog.i("icon pack: too many entries")
                        return null
                    }
                    val name = entry.name.substringAfterLast('/').substringAfterLast('\\')
                    val base = name.removeSuffix(".png").removeSuffix(".square")
                    val keep = !entry.isDirectory && when {
                        name.equals("pack.json", true) -> true
                        name.endsWith(".png", true) && CustomIcons.isValidKey(base) -> true
                        else -> false
                    }
                    if (keep) {
                        val out = File(staging, name)
                        out.outputStream().use { sink ->
                            while (true) {
                                val read = zip.read(bytes)
                                if (read <= 0) break
                                total += read
                                if (total > MAX_BYTES) {
                                    DiagLog.i("icon pack: too large")
                                    return null
                                }
                                sink.write(bytes, 0, read)
                            }
                        }
                        if (name.endsWith(".png", true)) pictures++
                    }
                    zip.closeEntry()
                }
            }
            return installStaging(staging, fallbackId, pictures)
        } catch (e: Exception) {
            DiagLog.i("icon pack failed: ${e.javaClass.simpleName}")
            return null
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * A theme that brings its icons as loose pictures in `icons/` rather than a zip. The folder is
     * copied into staging with a `pack.json` written for it, then installed the same way an upload
     * is, so what the theme ships and what the owner uploads end up identical.
     */
    fun installFromFolder(context: Context, id: String, name: String, folder: File): IconPack? {
        init(context)
        val staging = File.createTempFile("pack", ".dir", context.cacheDir).let { tmp ->
            tmp.delete()
            File(tmp.path + ".unpacked").apply { mkdirs() }
        }
        try {
            var total = 0L
            var pictures = 0
            folder.listFiles().orEmpty().sortedBy { it.name }.forEach { f ->
                val base = f.name.removeSuffix(".png").removeSuffix(".square")
                if (!f.isFile || !f.name.endsWith(".png", true) || !CustomIcons.isValidKey(base)) return@forEach
                if (++pictures > MAX_ENTRIES) return null
                total += f.length()
                if (total > MAX_BYTES) {
                    DiagLog.i("icon pack: too large")
                    return null
                }
                f.copyTo(File(staging, f.name), overwrite = true)
            }
            if (pictures == 0) return null
            File(staging, "pack.json").writeText(
                JSONObject()
                    .put("id", slug(id).ifBlank { "pack" })
                    .put("name", name.ifBlank { id })
                    .put("version", 1)
                    .toString()
            )
            return installStaging(staging, id, pictures)
        } catch (e: Exception) {
            DiagLog.i("icon pack failed: ${e.javaClass.simpleName}")
            return null
        } finally {
            staging.deleteRecursively()
        }
    }

    /** The tail both ways in share: read `pack.json`, cut the pictures to tile size, move in whole. */
    private fun installStaging(staging: File, fallbackId: String, pictures: Int): IconPack? {
        val meta = runCatching { JSONObject(File(staging, "pack.json").readText()) }.getOrNull()
        if (meta == null || pictures == 0) {
            DiagLog.i("icon pack: rejected (meta=${meta != null}, pictures=$pictures)")
            return null
        }
        val raw = meta.optString("id").ifBlank { fallbackId }
        val id = slug(raw).ifBlank { slug(fallbackId) }.ifBlank { "pack" }
        // Pictures are cut to the size a tile draws at, as an owner's own picture is: a pack
        // that shipped a 4000 px poster is not stored at 4000 px on the TV.
        staging.listFiles().orEmpty().filter { it.name.endsWith(".png", true) }.forEach { png ->
            val fitted = Images.decodeCover(png, MAX_SIDE, MAX_SIDE * 9 / 16)
            if (fitted != null) png.outputStream().use { fitted.compress(Bitmap.CompressFormat.PNG, 100, it) }
            fitted?.recycle()
        }
        val target = File(root, id)
        target.deleteRecursively()
        if (!staging.renameTo(target)) {
            target.mkdirs()
            staging.listFiles().orEmpty().forEach { it.copyTo(File(target, it.name), overwrite = true) }
        }
        CustomIcons.changed()
        val pack = packOf(target)
        DiagLog.i("icon pack installed: $id, pictures=$pictures")
        return pack
    }

    /** A pack id that is safe as a folder name. */
    fun slug(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9-]+"), "-").trim('-').take(40)

    /** The thumbnail of a pack's picture, for the phone page. */
    fun thumbnail(id: String, pkg: String): Bitmap? {
        if (!::root.isInitialized || !CustomIcons.isValidKey(pkg)) return null
        val f = File(File(root, id), "$pkg.png").takeIf { it.isFile } ?: return null
        return runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()
    }
}
