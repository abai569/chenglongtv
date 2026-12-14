package app.orchard.tv.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import app.orchard.tv.ui.home.keyFrameDecodedInApp
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Library-only entries; the saved LIVE id and playback catalogue remain unchanged. */
internal object AerialLibrary {
    const val PREFIX = "aerial:"
    enum class PosterState { Loading, Ready, Failed }
    private val decoder = Mutex()
    private val urgent = AtomicInteger(0)
    // Halved 24→12: each 384×216 poster is ~332 KB of native heap; 12 still covers a screenful
    // of wallpaper cards, without keeping every decoded frame resident.
    private val posters = LruCache<String, Bitmap>(12)
    private val states = mutableStateMapOf<String, PosterState>()
    var posterVersion by androidx.compose.runtime.mutableIntStateOf(0); private set

    fun cachedPoster(id: String): Bitmap? {
        posterVersion
        return posters.get(id)
    }

    fun posterState(id: String): PosterState? = states[id]

    fun entries(context: Context): List<Wallpaper> = Aerials.all(context).map {
        Wallpaper(PREFIX + it.id, WallpaperKind.Live, it.label, it.category)
    }

    fun resolve(context: Context, id: String): Wallpaper? =
        if (!id.startsWith(PREFIX)) null else entries(context).firstOrNull { it.id == id }

    private fun file(context: Context, id: String): AtomicFile? {
        val film = id.removePrefix(PREFIX)
        if (!id.startsWith(PREFIX) || !film.matches(Regex("[A-Za-z0-9_-]+"))) return null
        return AtomicFile(File(context.cacheDir, "aerial-posters-v1/$film.jpg"))
    }

    private suspend fun state(id: String, value: PosterState?) = withContext(Dispatchers.Main.immediate) {
        if (value == null) states.remove(id) else states[id] = value
    }

    /** Priority skips queued cards, but never runs two FilmKeyFrame decoders at once. */
    suspend fun poster(context: Context, id: String, priority: Boolean = false): Bitmap? {
        posters.get(id)?.let { return it }
        if (priority) urgent.incrementAndGet()
        var locked = false
        try {
            while (true) {
                if (!priority && urgent.get() > 0) { delay(30); continue }
                decoder.lock()
                if (!priority && urgent.get() > 0) { decoder.unlock(); continue }
                locked = true
                break
            }
            posters.get(id)?.let { return it }
            state(id, PosterState.Loading)
            val saved = file(context, id)
            val disk = withContext(Dispatchers.IO) {
                runCatching { saved?.openRead()?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
            }
            val bitmap = disk ?: withTimeoutOrNull(18_000) {
                keyFrameDecodedInApp(context, id.removePrefix(PREFIX), 0L, 384, 216, quiet = true)?.bitmap
            }
            if (bitmap == null) {
                state(id, PosterState.Failed)
                return null
            }
            if (disk == null && saved != null) withContext(Dispatchers.IO) {
                var stream: java.io.FileOutputStream? = null
                try {
                    saved.baseFile.parentFile?.mkdirs()
                    val output = saved.startWrite()
                    stream = output
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output))
                    saved.finishWrite(output)
                } catch (_: Exception) {
                    stream?.let { saved.failWrite(it) }
                }
            }
            withContext(Dispatchers.Main.immediate) {
                posters.put(id, bitmap)
                posterVersion++
                states[id] = PosterState.Ready
            }
            return bitmap
        } catch (cancelled: CancellationException) {
            // The owning card or preview left; a later request can start again.
            throw cancelled
        } catch (_: Exception) {
            state(id, PosterState.Failed)
            return null
        } finally {
            if (locked) decoder.unlock()
            if (priority) urgent.decrementAndGet()
        }
    }
}
