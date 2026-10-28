package app.orchard.tv.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.orchard.tv.wallpaper.Images
import java.io.File
import java.io.InputStream

/**
 * Pictures the owner chose for app tiles, sent from the phone page. Each is cropped to the tile's
 * 16:9 and kept by package name in files/icons; a tile with one draws it instead of the app's own
 * artwork (AppCatalog). Only the owner's own uploads live here, and removing one only ever deletes
 * that app's file.
 */
object CustomIcons {
    /**
     * 1280 wide: sharp on a 4K UI's 704 px tile, small enough to decode on every app reload. The
     * height follows the icon style Home draws: a banner tile is 16:9, a square one is 1:1.
     */
    private const val W = 1280
    private const val H = 720

    /** The picture size for the icon style in use, as a tile of that style is drawn. */
    private fun sizeFor(): Pair<Int, Int> =
        if (TileArtFactory.square) W to W else W to H

    /** Bumped on every change, so Home reloads its tiles. */
    var version by mutableIntStateOf(0); private set

    private lateinit var dir: File

    fun init(context: Context) {
        if (::dir.isInitialized) return
        dir = File(context.filesDir, "icons").apply { mkdirs() }
    }

    /** By package name; a pinned input's key holds slashes, so it goes by a hash of the key. */
    private fun fileFor(pkg: String) = if (isValidKey(pkg)) File(dir, "$pkg.png") else File(dir, "input-${hash(pkg)}.png")

    /** The picture kept for the other icon style, so switching styles does not crop it again. */
    private fun squareFileFor(pkg: String) = fileFor(pkg).let { File(it.parentFile, it.name.removeSuffix(".png") + ".square.png") }

    private fun hash(key: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    fun has(pkg: String): Boolean = ::dir.isInitialized && fileFor(pkg).exists()

    /** When the app's picture last changed; 0 without one. Part of the tile cache's key. */
    fun stamp(pkg: String): Long {
        val own = if (::dir.isInitialized) fileFor(pkg).lastModified() else 0L
        // A pack chosen or switched changes the picture too, and must redraw the tile.
        return own + IconPacks.stamp(pkg)
    }

    /**
     * The app's picture at the tile size of the style in use, or null. Off the main thread.
     *
     * Older versions kept a single 16:9 file: with the square style, that file is used as it is and
     * the tile crops it, rather than showing nothing.
     */
    fun load(pkg: String): Bitmap? {
        if (::dir.isInitialized) {
            val own = if (TileArtFactory.square && squareFileFor(pkg).exists()) squareFileFor(pkg) else fileFor(pkg)
            if (own.exists()) return BitmapFactory.decodeFile(own.path)
        }
        return IconPacks.image(pkg)
    }

    /**
     * Stores [input] as the app's picture. Off the main thread; false if it is not an image.
     *
     * Both styles are written from one upload: the one Home draws now, and the square or banner
     * version of the other, so switching the icon style later keeps the picture whole instead of
     * cropping the same source again (a square icon lost its sides as a banner, 1.1.7).
     */
    fun save(pkg: String, input: InputStream, cacheDir: File): Boolean {
        val tmp = File.createTempFile("icon", ".bin", cacheDir)
        return try {
            tmp.outputStream().use { input.copyTo(it) }
            val (w, h) = sizeFor()
            val bmp = Images.decodeCover(tmp, w, h) ?: return false
            fileFor(pkg).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            // The other style, for when the owner changes it.
            val other = if (TileArtFactory.square) W to H else W to W
            Images.decodeCover(tmp, other.first, other.second)?.let { b ->
                squareFileFor(pkg).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                b.recycle()
            }
            true
        } finally {
            tmp.delete()
        }
    }

    fun clear(pkg: String) {
        fileFor(pkg).delete()
        squareFileFor(pkg).delete()
    }

    /** Called on the main thread after a save or clear. */
    fun changed() {
        version++
    }

    /** A package name, kept as a plain file name. */
    fun isValidKey(pkg: String): Boolean = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$").matches(pkg)
}
