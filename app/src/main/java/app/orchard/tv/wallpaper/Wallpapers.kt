package app.orchard.tv.wallpaper

import android.content.Context
import android.os.Build
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import app.orchard.tv.BuildConfig
import app.orchard.tv.guard.GuardSetup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

enum class WallpaperKind { Daily, Bundled, Builtin, Video, Photo, Auto, Live }

data class Wallpaper(
    val id: String,
    val kind: WallpaperKind,
    val title: String,
    /** Where the picture was taken, or who took it; shown in the screensaver. */
    val caption: String? = null,
)

/** System: none of Aerial's; the TV's own screensaver starts as the firmware has it (SystemScreensaver). */
enum class ScreensaverMode(val key: String) {
    Aerial("aerial"), Photos("photos"), FlipClock("flip"), Videos("videos"), Black("black");

    companion object {
        fun of(key: String?): ScreensaverMode = when (key) {
            // 老设置里的 "clock"（原来的大时钟）和 "system"（电视自带）：都归到翻页时钟。
            "clock", "system" -> FlipClock
            else -> entries.firstOrNull { it.key == key } ?: Aerial
        }
    }
}

/**
 * Everything behind the home screen: which wallpaper is chosen, where pictures come from, and what
 * the screensaver shows. Sources:
 *
 * - Built-in: Aerial's own Mac-style pictures, drawn on the TV ([Gradients]).
 * - Daily: Bing's photo of the day (cn.bing.com, reachable from China without a proxy). The last
 *   eight are kept; "daily:latest" always follows the newest.
 * - Photos: pictures uploaded from a phone through the setup page ([PhoneServer]). "photos:rotate"
 *   shows a different one of them each day (issue #27).
 * - Auto: the previous behaviour, light taken from the focused app's artwork.
 * - Live: Apple's aerial films, moving once Home has sat still a while (ui/home/LiveWallpaper.kt).
 *   Its picture is the frame the film last stopped on, so the glass and the grid match it.
 *
 * State is Compose snapshot state, written on the main thread only.
 */
object Wallpapers {
    private const val TAG = "AerialWallpaper"
    const val LATEST_DAILY = "daily:latest"

    /** Prefs key: dates (yyyyMMdd) of the daily photos the owner kept. */
    private const val FAVOURITES = "daily_favorites"
    private const val DAILY_RETRY_MS = 30 * 60 * 1000L
    const val AUTO = "auto"
    const val ROTATE_PHOTOS = "photos:rotate"
    const val LIVE = "aerial:live"
    private const val FOLLOW = "follow"
    private const val DEFAULT_FALLBACK = "grad:aurora"

    /** The built-ins Personalize offers, one or two of each family; the rest stay for whoever chose them. */
    val FEATURED_BUILTINS = setOf("grad:sea_clear")

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val io = Mutex()
    private val prefs by lazy { app.getSharedPreferences("wallpaper", Context.MODE_PRIVATE) }
    private val dailyDir by lazy { File(app.filesDir, "daily").apply { mkdirs() } }
    private val photoDir by lazy { File(app.filesDir, "photos").apply { mkdirs() } }
    private val liveFrame by lazy { File(app.filesDir, "live-frame.jpg") }
    private val bakedDir by lazy { File(app.filesDir, "backdrop").apply { mkdirs() } }
    private val thumbs = HashMap<String, Bitmap>()

    var items by mutableStateOf<List<Wallpaper>>(emptyList()); private set
    var selectedId by mutableStateOf(LATEST_DAILY); private set
    /** The screensaver the owner chose; null while it follows the wallpaper ([screensaver]). */
    private var chosenScreensaver by mutableStateOf<ScreensaverMode?>(ScreensaverMode.Aerial)

    /**
     * The screensaver in effect. Until one is chosen it follows the wallpaper: aerial films with the
     * aerial wallpaper (and in "Follow App", which has no picture), photos with a picture, starting
     * from that picture.
     */
    val screensaver: ScreensaverMode
        get() = chosenScreensaver ?: if (selectedId == LIVE || selectedId == AUTO) ScreensaverMode.Aerial else ScreensaverMode.Photos

    /** No screensaver chosen: it follows the wallpaper. */
    val screensaverFollows: Boolean get() = chosenScreensaver == null

    /** The home backdrop for the selection, shading baked in; null while loading or in Auto. */
    var backdrop by mutableStateOf<ImageBitmap?>(null); private set

    /**
     * Whether the wallpaper is light enough that Home's white type would vanish on it. Read wherever
     * a name or the clock is drawn over the picture, so a bright wallpaper gets dark type instead
     * of unreadable white (owner, 1.2.2).
     */
    var backdropLight by mutableStateOf(false); private set

    /**
     * The same picture frosted: blurred small and darkened. The glass under the top row samples it,
     * and the whole screen turns to it once focus goes down into the grid, as on tvOS.
     */
    var frosted by mutableStateOf<ImageBitmap?>(null); private set

    private var backdropJob: Job? = null
    private var started = false

    /** The UI's size in pixels. Pictures are decoded to it: 1080p on most TVs, 4K where the UI is. */
    var screenW = 1920; private set
    var screenH = 1080; private set

    fun init(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        context.resources.displayMetrics.let {
            screenW = maxOf(it.widthPixels, it.heightPixels)
            screenH = minOf(it.widthPixels, it.heightPixels)
        }
        selectedId = (prefs.getString("selected", LATEST_DAILY) ?: LATEST_DAILY)
            // A built-in wallpaper from before the Mac-style set: its nearest one now.
            .let { if (it.startsWith("grad:")) "grad:" + Gradients.currentKey(it.removePrefix("grad:")) else it }
        chosenScreensaver = when (val key = prefs.getString("screensaver", null)) {
            null -> firstScreensaver()
            // "wallpaper" was a fourth kind in test builds of 1.38, for what following now is.
            FOLLOW, "wallpaper" -> null
            else -> ScreensaverMode.of(key)
        }
        rebuildList()
        loadBaked()
        rebuildBackdrop()
        scope.launch { refreshDaily() }
        scope.launch(Dispatchers.IO) { clearStaleUploads() }
        // Installs from before 1.42 have a baked picture but no copy yet.
        scope.launch(Dispatchers.IO) { keepForLockedBoot() }
    }

    /**
     * Uploads pass through temp files in the cache folder (ours, CustomIcons', and NanoHTTPD's for
     * each part), deleted when the upload ends. One cut off midway, or the process dying, leaves
     * its file behind, and those piled up (#193). Only those, and only an hour old: the aerial
     * cache beside them keeps itself under 48 MB.
     */
    private fun clearStaleUploads() {
        val before = System.currentTimeMillis() - 60 * 60 * 1000L
        app.cacheDir.listFiles { f ->
            f.isFile && f.lastModified() < before &&
                (f.name.startsWith("upload") || f.name.startsWith("icon") || f.name.startsWith("NanoHTTPD-"))
        }?.forEach { val kb = it.length() / 1024; if (it.delete()) Log.i(TAG, "removed a stale upload, $kb KB") }
    }

    /** A video came or went from the phone page: the list Home and the pickers see follows. */
    fun refreshList() {
        rebuildList()
        if (selectedId.startsWith("video:") || items.none { it.id == selectedId }) rebuildBackdrop()
    }

    fun select(id: String) {
        selectedId = id
        prefs.edit { putString("selected", id) }
        rebuildBackdrop()
    }

    /**
     * A new install's screensaver follows the wallpaper. One that was already in use when that came
     * (1.38) keeps what it showed, aerial films, until the owner chooses. Kept either way, so it
     * does not change with a later update.
     */
    private fun firstScreensaver(): ScreensaverMode? {
        val fresh = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime }
        }.getOrDefault(false)
        prefs.edit { putString("screensaver", if (fresh) FOLLOW else ScreensaverMode.Aerial.key) }
        return if (fresh) null else ScreensaverMode.Aerial
    }

    /** The wallpaper's picture, when the photo screensaver starts from it: a picture wallpaper, not the aerial one. */
    fun screensaverPicture(): Wallpaper? =
        if (screensaver != ScreensaverMode.Photos || selectedId == LIVE || selectedId == AUTO) null else resolve()

    fun chooseScreensaver(mode: ScreensaverMode) {
        chosenScreensaver = mode
        prefs.edit { putString("screensaver", mode.key) }
        GuardSetup.screensaverModeChanged(app)
    }

    /** The concrete wallpaper the selection points at today. */
    fun resolve(id: String = selectedId): Wallpaper? = when (id) {
        LATEST_DAILY -> items.firstOrNull { it.kind == WallpaperKind.Daily }
        ROTATE_PHOTOS -> {
            // The owner's own pictures, and the daily photos kept as favourites: both turn daily.
            val pool = items.filter { it.kind == WallpaperKind.Photo } +
                items.filter { it.kind == WallpaperKind.Daily && isFavourite(it.id) }
            if (pool.isEmpty()) resolve(LATEST_DAILY)
            else pool.sortedBy { it.id }.let { it[Math.floorMod(today(), it.size)] }
        }
        else -> items.firstOrNull { it.id == id }
    }

    private fun today(): Long = java.time.LocalDate.now().toEpochDay()

    /** The day the rotating photo was last picked for; a new day picks the next one. */
    private var rotatedOn = 0L

    /** Moves "My Photos, rotating" on to today's photo; Aerial calls it whenever Home comes back. */
    fun rotateIfDue() {
        if (!started || selectedId != ROTATE_PHOTOS || rotatedOn == today()) return
        rebuildBackdrop()
    }

    // ---- pictures ----

    private fun fileFor(w: Wallpaper): File? = when (w.kind) {
        WallpaperKind.Daily -> File(dailyDir, w.id.removePrefix("daily:") + ".jpg")
        WallpaperKind.Photo -> File(photoDir, w.id.removePrefix("photo:") + ".jpg")
        else -> null
    }

    /** The owner's own video behind [id] ("video:<uuid>"), for the list and the player. */
    fun videoOf(id: String): ScreensaverVideo? =
        id.removePrefix("video:").takeIf { id.startsWith("video:") }
            ?.let { vid -> ScreensaverVideos.all(app).firstOrNull { it.id == vid } }

    /** [id]'s video, or null for anything else: Home plays it instead of the aerial film. */
    fun videoWallpaper(id: String): ScreensaverVideo? = if (id.startsWith("video:")) videoOf(id) else null

    /** The first frame of a video, at [w]×[h]: its picture when the video is not moving. */
    private fun videoFrame(video: ScreensaverVideo, w: Int, h: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(video.file.absolutePath)
            val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            frame?.let { Images.cover(it, w, h) }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * A picture that ships in the APK (assets/wallpapers): the owner's own brand picture, so it looks
     * the same on every TV without a download.
     */
    private fun bundledPicture(wp: Wallpaper, w: Int, h: Int): Bitmap? = runCatching {
        app.assets.open("wallpapers/" + wp.id.removePrefix("bundled:") + ".jpg").use { input ->
            val bytes = input.readBytes()
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
            Images.cover(bmp, w, h)
        }
    }.getOrNull()

    /** Full picture at [w]×[h] without shading, for the photo screensaver. Call off the main thread. */
    fun picture(wp: Wallpaper, w: Int, h: Int): Bitmap? = when (wp.kind) {
        WallpaperKind.Bundled -> bundledPicture(wp, w, h)
        WallpaperKind.Video -> videoOf(wp.id)?.let { videoFrame(it, w, h) }
        WallpaperKind.Builtin -> Gradients.byKey(wp.id.removePrefix("grad:"))?.let { Gradients.render(it, w, h) }
        WallpaperKind.Daily, WallpaperKind.Photo -> fileFor(wp)?.takeIf { it.exists() }?.let { Images.decodeCover(it, w, h) }
        WallpaperKind.Auto -> null
        // Until a film has stopped on a frame, the first built-in stands in.
        WallpaperKind.Live -> liveFrame.takeIf { it.exists() }?.let { Images.decodeCover(it, w, h) }
            ?: Gradients.render(Gradients.presets.first(), w, h)
    }

    /** A 16:9 thumbnail for pickers and the phone page. Call off the main thread. */
    fun thumbnail(id: String): Bitmap? {
        synchronized(thumbs) { thumbs[id] }?.let { return it }
        val wp = (if (id == LATEST_DAILY || id == ROTATE_PHOTOS) resolve(id) else items.firstOrNull { it.id == id }) ?: return null
        val b = if (wp.kind == WallpaperKind.Auto) Gradients.render(Gradients.autoThumb, 384, 216) else picture(wp, 384, 216)
        if (b != null) synchronized(thumbs) { thumbs[id] = b }
        return b
    }

    private fun rebuildBackdrop() {
        backdropJob?.cancel()
        val id = selectedId
        backdropJob = scope.launch {
            if (id == AUTO) {
                backdrop = null
            backdropLight = false
                frosted = null
                return@launch
            }
            rotatedOn = today()
            val wp = resolve(id) ?: resolve(DEFAULT_FALLBACK)
            val key = wp?.let(::bakedKey)
            if (key != null && key == bakedKey && backdrop != null) return@launch
            val (bmp, frost) = withContext(Dispatchers.Default) {
                val picture = wp?.let { picture(it, screenW, screenH) }
                // Frosted from the picture before the home shading: the glass sits low on the
                // screen, where the shading is darkest, and would read as a grey slab.
                val frost = picture?.let(Images::frost)
                picture?.let(Images::shadeForHome) to frost
            }
            backdrop = bmp?.asImageBitmap()
            frosted = frost?.asImageBitmap()
            backdropLight = bmp?.let(Images::isLight) == true
            if (key != null && bmp != null && frost != null) saveBaked(key, bmp, frost)
        }
    }

    // ---- the baked backdrop, kept for the next start ----

    /**
     * What the backdrop on disk was baked from; null when there is none. Baking takes a cold start
     * about two seconds on Xiaomi MiTV-MFTR0 (decoding, or drawing a built-in picture pixel by pixel,
     * then shading and frosting), and Home showed black, then the focused app's light, meanwhile
     * (issues #277, #294). Reading the baked pair back takes tens of milliseconds.
     */
    private var bakedKey: String? = null

    /** Changes with the picture behind [wp], the screen size, and Aerial's version (the baking may change). */
    private fun bakedKey(wp: Wallpaper): String {
        val stamp = when (wp.kind) {
            WallpaperKind.Daily, WallpaperKind.Photo -> fileFor(wp)?.lastModified() ?: 0L
            WallpaperKind.Video -> videoOf(wp.id)?.file?.lastModified() ?: 0L
            WallpaperKind.Live -> liveFrame.lastModified()
            else -> 0L
        }
        return "${wp.id}|$stamp|${screenW}x$screenH|${BuildConfig.VERSION_CODE}"
    }

    /**
     * Puts the last baked backdrop up at once, on the main thread, so Home's first frame has it. Even
     * one that is out of date (a new day's photo): it is the picture Home last showed, and the fresh
     * one crossfades in once baked. Not in "Follow App", which has no backdrop.
     */
    /**
     * The small copy of the last picture Home showed, for the window background of a cold start.
     * Decoding 3840×2160 took long enough that Home showed black until the film's first frame; this
     * is a 960-wide JPEG and decodes in tens of milliseconds. Null until [saveBaked] has run once.
     */
    fun fastStill(): ImageBitmap? = synchronized(stills) {
        stills[0] ?: runCatching {
            val file = File(bakedDir, "still.jpg").takeIf { it.exists() }
                ?: videoCoverFile.takeIf { it.exists() }
                ?: return null
            val bmp = BitmapFactory.decodeFile(file.path) ?: return null
            bmp.asImageBitmap().also { stills[0] = it }
        }.getOrNull()
    }

    private val stills = arrayOfNulls<ImageBitmap>(1)

    // ---- the film's own last frame, kept as the cover over its surface ----

    private val videoCoverFile by lazy { File(app.filesDir, "video-cover.jpg") }
    private val videoCovers = arrayOfNulls<ImageBitmap>(1)

    /**
     * The last frame the film really showed, for the window background and for standing in over the
     * film's own view while its surface is new. Captured while playing (see VideoWallpaper), so it
     * exists from the first play on — the baked backdrop needs a whole bake and was often missing on
     * a first visit, which is where Home showed black.
     */
    fun videoCover(): ImageBitmap? = synchronized(videoCovers) {
        videoCovers[0] ?: runCatching {
            val file = videoCoverFile.takeIf { it.exists() } ?: return null
            val bmp = BitmapFactory.decodeFile(file.path) ?: return null
            bmp.asImageBitmap().also { videoCovers[0] = it }
        }.getOrNull()
    }

    /**
     * Keeps [source] as the cover, shrunk to 960 px. The caller keeps ownership of [source].
     *
     * The shrunk picture stays in memory as well: the first return must be covered even when the
     * write has not landed yet, which is exactly the case on a box's first visit.
     */
    suspend fun saveVideoCover(source: Bitmap) {
        val edge = 960
        val scale = minOf(1f, edge / maxOf(source.width, source.height).toFloat())
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        val small = runCatching {
            if (scale < 1f) Bitmap.createScaledBitmap(source, w, h, true) else source.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull() ?: return
        synchronized(videoCovers) { videoCovers[0] = small.asImageBitmap() }
        withContext(Dispatchers.IO) {
            runCatching {
                videoCoverFile.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            }.onFailure { Log.w(TAG, "could not keep the film's cover", it) }
        }
    }

    private fun loadBaked() {
        if (selectedId == AUTO) return
        runCatching {
            val key = File(bakedDir, "key").takeIf { it.exists() }?.readText() ?: return
            // 冷启动时先用缩小版顶上（几十毫秒），整屏 4K 图放后台读，读完再换上。
            // 之前在主线程直接解 3840×2160 的 jpg，按 Home 会黑 0.5~1.2 秒。
            val small = File(bakedDir, "still.jpg").takeIf { it.exists() }
                ?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
            if (small != null) {
                backdrop = small.asImageBitmap()
                backdropLight = Images.isLight(small)
                bakedKey = key
                scope.launch {
                    val full = withContext(Dispatchers.IO) {
                        runCatching {
                            val home = BitmapFactory.decodeFile(File(bakedDir, "home.jpg").path) ?: return@runCatching null
                            val frost = BitmapFactory.decodeFile(File(bakedDir, "frost.png").path) ?: return@runCatching null
                            if (home.width != screenW || home.height != screenH) null else home to frost
                        }.getOrNull()
                    } ?: return@launch
                    backdrop = full.first.asImageBitmap()
                    frosted = full.second.asImageBitmap()
                    backdropLight = Images.isLight(full.first)
                }
                return@runCatching
            }
            val home = BitmapFactory.decodeFile(File(bakedDir, "home.jpg").path) ?: return@runCatching
            val frost = BitmapFactory.decodeFile(File(bakedDir, "frost.png").path) ?: return@runCatching
            if (home.width != screenW || home.height != screenH) return@runCatching
            backdrop = home.asImageBitmap()
            frosted = frost.asImageBitmap()
            backdropLight = Images.isLight(home)
            bakedKey = key
        }.onFailure { Log.w(TAG, "could not read the baked backdrop", it) }
    }

    private suspend fun saveBaked(key: String, home: Bitmap, frost: Bitmap) {
        bakedKey = key
        withContext(Dispatchers.IO) {
            runCatching {
                // The key last, so a write cut short is never taken for a good one.
                File(bakedDir, "key").delete()
                File(bakedDir, "home.jpg").outputStream().use { home.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                File(bakedDir, "frost.png").outputStream().use { frost.compress(Bitmap.CompressFormat.PNG, 100, it) }
                // 缩小版：冷启动时先解它顶上，几十毫秒就出来。
                runCatching {
                    val w = home.width.coerceAtMost(960)
                    val h = (home.height * (w.toFloat() / home.width)).toInt().coerceAtLeast(1)
                    val small = if (w == home.width) home else Bitmap.createScaledBitmap(home, w, h, true)
                    File(bakedDir, "still.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                    if (small !== home) small.recycle()
                }
                File(bakedDir, "key").writeText(key)
            }.onFailure { Log.w(TAG, "could not keep the baked backdrop", it) }
            keepForLockedBoot()
        }
    }

    /**
     * Before the user is unlocked at power-on, Home can read only device-protected storage, so the
     * baked picture is copied there and MainActivity shows it until the rest can be read. Only
     * that picture: settings, the parental PIN, photos and icons stay in credential storage. Not
     * in "Follow App", which has no picture of its own.
     */
    fun lockedBootBackdrop(context: Context): File? =
        if (Build.VERSION.SDK_INT >= 24) File(context.createDeviceProtectedStorageContext().filesDir, "boot-backdrop.jpg") else null

    private fun keepForLockedBoot() {
        val copy = lockedBootBackdrop(app) ?: return
        runCatching {
            val home = File(bakedDir, "home.jpg")
            if (selectedId == AUTO || !home.exists()) { copy.delete(); return }
            if (copy.exists() && copy.lastModified() >= home.lastModified()) return
            val part = File(copy.parentFile, copy.name + ".part")
            home.copyTo(part, overwrite = true)
            check(part.renameTo(copy))
        }.onFailure { Log.w(TAG, "could not keep the backdrop for a locked boot", it) }
    }

    /**
     * The frame a moving wallpaper film stopped on becomes the wallpaper's picture: shaded, frosted
     * and kept for the next start. Returns once Home has it. [frame] is screen-sized and is used up.
     * It was [atMs] into [film], where the film picks up when it next moves ([liveSpot]).
     */
    suspend fun useLiveFrame(frame: Bitmap, film: String, atMs: Long) {
        if (selectedId != LIVE) return
        backdropJob?.cancel()
        prefs.edit { putString("live_film", film).putLong("live_at", atMs) }
        val (bmp, frost) = withContext(Dispatchers.Default) {
            runCatching { liveFrame.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                .onFailure { Log.w(TAG, "could not keep the film's frame", it) }
            // Frosted before shading, which draws on the frame itself.
            val frost = Images.frost(frame)
            Images.shadeForHome(frame) to frost
        }
        synchronized(thumbs) { thumbs.remove(LIVE) }
        backdrop = bmp.asImageBitmap()
        frosted = frost.asImageBitmap()
        backdropLight = Images.isLight(bmp)
        resolve(LIVE)?.let { saveBaked(bakedKey(it), bmp, frost) }
    }

    /**
     * The film and moment the wallpaper's picture was taken from, so the film starts again on the
     * picture on screen rather than cutting to another place. Null until one has stopped on a frame.
     */
    fun liveSpot(): Pair<String, Long>? {
        val film = prefs.getString("live_film", null)?.takeIf { it.isNotEmpty() } ?: return null
        return film to prefs.getLong("live_at", 0L)
    }

    /**
     * The glass for a moving wallpaper film that has just stopped, from a small frame near it: the
     * plate can stand over the paused film at once, before the exact frame is decoded for
     * [useLiveFrame]. [frame] is used up.
     */
    suspend fun useLiveFrost(frame: Bitmap) {
        if (selectedId != LIVE) return
        backdropJob?.cancel()
        frosted = withContext(Dispatchers.Default) { Images.frost(frame) }.asImageBitmap()
    }

    /** Puts back the glass from before [useLiveFrost] when the exact frame could not be had. */
    fun restoreFrost(before: ImageBitmap?) {
        if (selectedId == LIVE && before != null) frosted = before
    }

    private fun rebuildList() {
        val listed = readDailyIndex()
        // Favourites first among the past days: they were kept on purpose.
        val kept = readFavourites().filter { f -> listed.none { it.first == f.first } }
        val daily = (kept + listed).map { Wallpaper("daily:${it.first}", WallpaperKind.Daily, it.second, it.third) }
        val zh = Locale.getDefault().language == "zh"
        // The owner's own picture, right after the daily photo and before the drawn ones.
        val bundled = listOf(
            Wallpaper("bundled:wangzi-chenglong", WallpaperKind.Bundled, if (zh) "望子 · 橙龙" else "Wangzi · Orange Dragon"),
        )

        val builtins = Gradients.presets.map { Wallpaper("grad:${it.key}", WallpaperKind.Builtin, if (zh) it.nameZh else it.nameEn) }
        // The owner's own films, from the phone page's videos, after the drawn wallpapers.
        val videos = ScreensaverVideos.all(app).map {
            Wallpaper("video:${it.id}", WallpaperKind.Video, it.name, if (zh) "视频壁纸" else "Video wallpaper")
        }

        val photos = (photoDir.listFiles { f -> f.extension == "jpg" } ?: emptyArray())
            .sortedByDescending { it.lastModified() }
            .map { Wallpaper("photo:${it.nameWithoutExtension}", WallpaperKind.Photo, if (zh) "我的图片" else "My Photo") }
        val auto = Wallpaper(AUTO, WallpaperKind.Auto, if (zh) "跟随 App" else "Follow App")
        val live = Wallpaper(LIVE, WallpaperKind.Live, if (zh) "航拍" else "Aerial")
        items = listOf(live) + daily + bundled + builtins + videos + photos + auto
    }

    // ---- daily photos ----

    // ---- favourites of the daily photo ----

    /**
     * The daily photos the owner kept. Bing lists eight and every older file is deleted, so a
     * favourite has to be remembered on its own: the date keeps the file alive and this little
     * index keeps what the photo was called once Bing no longer lists it.
     */
    private val favouriteFile by lazy { File(dailyDir, "favorites.json") }

    /**
     * Bumped on every keep/drop. A card's heart is read from the preferences, which are not a
     * Compose state: without this the sheet kept the heart it was composed with, and a long press
     * changed the file while the picture stayed as it was.
     */
    var favouriteVersion by mutableIntStateOf(0); private set

    fun favouriteDates(): Set<String> = prefs.getStringSet(FAVOURITES, emptySet()).orEmpty()

    fun isFavourite(id: String): Boolean {
        favouriteVersion // 订阅：收藏变化时让卡片重组
        return id.startsWith("daily:") && id != LATEST_DAILY && favouriteDates().contains(id.removePrefix("daily:"))
    }

    private fun readFavourites(): List<Triple<String, String, String>> = runCatching {
        val arr = JSONArray(favouriteFile.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Triple(o.getString("date"), o.getString("title"), o.optString("caption"))
        }.filter { File(dailyDir, it.first + ".jpg").exists() }
    }.getOrDefault(emptyList())

    /** Keeps or drops one daily photo; a kept one survives Bing's eight-photo window. */
    fun toggleFavourite(wp: Wallpaper) {
        if (wp.kind != WallpaperKind.Daily || wp.id == LATEST_DAILY) return
        val date = wp.id.removePrefix("daily:")
        val dates = favouriteDates().toMutableSet()
        val now = ArrayList(readFavourites())
        if (dates.contains(date)) {
            dates.remove(date)
            now.removeAll { it.first == date }
        } else {
            dates.add(date)
            if (now.none { it.first == date }) now.add(Triple(date, wp.title, wp.caption.orEmpty()))
        }
        prefs.edit { putStringSet(FAVOURITES, dates) }
        runCatching {
            val arr = JSONArray()
            now.forEach { arr.put(JSONObject().put("date", it.first).put("title", it.second).put("caption", it.third)) }
            favouriteFile.writeText(arr.toString())
        }
        favouriteVersion++
        rebuildList()
        synchronized(thumbs) { thumbs.remove(wp.id) }
    }

    private fun readDailyIndex(): List<Triple<String, String, String>> = runCatching {
        val arr = JSONArray(File(dailyDir, "index.json").readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Triple(o.getString("date"), o.getString("title"), o.getString("caption"))
        }.filter { File(dailyDir, it.first + ".jpg").exists() }
    }.getOrDefault(emptyList())

    private var lastDailyRefresh = 0L
    private var dailyFailed = false

    /**
     * Bing publishes one photo a day, at midnight in China; checking a few times a day is plenty,
     * plus once the day has turned (the date-change broadcast, or the first look after it), retried
     * every half hour until the new photo is out: a TV left on Home overnight kept yesterday's
     * photo for up to six hours (issue #286). A check that failed, usually because the TV was on
     * before its network was, is retried as soon as the network connects ([networkCameUp]), or
     * else a few minutes later (issue #129).
     */
    fun refreshDailyIfStale(networkCameUp: Boolean = false) {
        if (!started) return
        val since = System.currentTimeMillis() - lastDailyRefresh
        val due = since >= 6 * 60 * 60 * 1000L ||
            (dailyFailed && (networkCameUp || since >= 10 * 60 * 1000L)) ||
            (!hasTodaysDaily() && since >= DAILY_RETRY_MS)
        if (due) scope.launch { refreshDaily() }
    }

    /** Bing's dates are China's, as yyyyMMdd. */
    private fun hasTodaysDaily(): Boolean {
        val today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"))
            .format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
        return readDailyIndex().any { it.first >= today }
    }

    private var dailyRetry: Job? = null

    /** Looks again in half an hour while today's photo is not out; Home may stay up all night. */
    private fun retryDailyLater() {
        dailyRetry?.cancel()
        if (hasTodaysDaily()) return
        dailyRetry = scope.launch {
            kotlinx.coroutines.delay(DAILY_RETRY_MS)
            refreshDailyIfStale()
        }
    }

    suspend fun refreshDaily() = io.withLock {
        lastDailyRefresh = System.currentTimeMillis()
        val added = withContext(Dispatchers.IO) {
            runCatching {
                // The market sets the language of the captions; Bing has no Russian or Ukrainian ones
                // (it answers those markets in English), so everything but Chinese asks for English.
                val market = if (Locale.getDefault().language == "zh") "zh-CN" else "en-US"
                // Each market has its own photo for a given date, and the files are named by date.
                val marketFile = File(dailyDir, "market")
                // No file: kept before markets were told apart, which was always zh-CN.
                val before = marketFile.takeIf { it.exists() }?.readText() ?: "zh-CN"
                val json = JSONObject(get("https://cn.bing.com/HPImageArchive.aspx?format=js&idx=0&n=8&mkt=$market").decodeToString())
                // Only once the new market's list is here: offline, the photos on hand stay.
                if (before != market) {
                    val kept = favouriteDates().map { "$it.jpg" }.toSet()
                    dailyDir.listFiles { f -> f.extension == "jpg" && f.name !in kept }?.forEach { it.delete() }
                }
                if (before != market || !marketFile.exists()) marketFile.writeText(market)
                val images = json.getJSONArray("images")
                val index = JSONArray()
                for (i in 0 until images.length()) {
                    val img = images.getJSONObject(i)
                    val date = img.getString("startdate")
                    val file = File(dailyDir, "$date.jpg")
                    if (!file.exists()) {
                        // url is the 1920×1080 picture; a UI drawn above 1080p gets the UHD one.
                        val path = if (screenW > 1920) img.getString("urlbase") + "_UHD.jpg" else img.getString("url")
                        val bytes = get("https://cn.bing.com" + path)
                        file.writeBytes(bytes)
                    }
                    val copyright = img.optString("copyright")
                    val title = img.optString("title").ifBlank { copyright.substringBefore(" (").ifBlank { date } }
                    index.put(JSONObject().put("date", date).put("title", title).put("caption", copyright))
                }
                File(dailyDir, "index.json").writeText(index.toString())
                // Keep only what Bing still lists.
                val keep = (0 until index.length()).map { index.getJSONObject(it).getString("date") + ".jpg" }.toSet() +
                    favouriteDates().map { "$it.jpg" }
                dailyDir.listFiles { f -> f.extension == "jpg" && f.name !in keep }?.forEach { it.delete() }
                true
            }.onFailure { Log.w(TAG, "daily photos unavailable", it) }.isSuccess.also { dailyFailed = !it }
        }
        retryDailyLater()
        if (added) {
            synchronized(thumbs) { thumbs.remove(LATEST_DAILY) }
            rebuildList()
            if (selectedId.startsWith("daily:")) rebuildBackdrop()
        }
    }

    private fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        return c.inputStream.use { it.readBytes() }.also { c.disconnect() }
    }

    // ---- uploads ----

    /** Stores an uploaded picture, downscaled to at most 2560 px wide, and returns its id. */
    suspend fun addPhoto(input: InputStream): String? = io.withLock {
        val id = withContext(Dispatchers.IO) {
            val tmp = File.createTempFile("upload", ".bin", app.cacheDir)
            try {
                tmp.outputStream().use { input.copyTo(it) }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.path, bounds)
                if (bounds.outWidth <= 0) return@withContext null
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 2560) sample *= 2
                val bmp = BitmapFactory.decodeFile(tmp.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@withContext null
                val name = System.currentTimeMillis().toString(36)
                File(photoDir, "$name.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                bmp.recycle()
                "photo:$name"
            } finally {
                tmp.delete()
            }
        }
        if (id != null) {
            synchronized(thumbs) { thumbs.remove(ROTATE_PHOTOS) }
            rebuildList()
            select(id)
        }
        id
    }

    fun deletePhoto(id: String) {
        // Only photos that are listed: the id comes from the phone page, and "photo:../daily/..."
        // would otherwise reach other files (#57).
        val photo = items.firstOrNull { it.id == id && it.kind == WallpaperKind.Photo } ?: return
        fileFor(photo)?.delete()
        synchronized(thumbs) { thumbs.remove(id); thumbs.remove(ROTATE_PHOTOS) }
        rebuildList()
        if (selectedId == id) select(LATEST_DAILY)
        else if (selectedId == ROTATE_PHOTOS) rebuildBackdrop()
    }
}
