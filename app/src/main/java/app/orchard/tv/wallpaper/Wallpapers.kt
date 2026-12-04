package app.orchard.tv.wallpaper

import android.content.Context
import android.os.Build
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import app.orchard.tv.ui.components.UhdCanvas
import app.orchard.tv.BuildConfig
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.system.DiagLog
import app.orchard.tv.system.DeviceClass
import app.orchard.tv.ui.home.fileFramesJam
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
import kotlin.math.abs
import kotlin.math.roundToInt

enum class WallpaperKind { Daily, Builtin, Photo, Auto, Live, Video, Source, Theme, Pond, Catfish }

data class Wallpaper(
    val id: String,
    val kind: WallpaperKind,
    val title: String,
    /** Where the picture was taken, or who took it; shown in the screensaver. */
    val caption: String? = null,
)

/** System: none of Aerial's; the TV's own screensaver starts as the firmware has it (SystemScreensaver). */
enum class ScreensaverMode(val key: String) {
    Aerial("aerial"),
    /** 锦鲤池塘屏保：和桌面同一套 WebView 池塘，鱼继续游。 */
    Pond("pond"),
    /** 钓鱼屏保：小猫钓鱼的 GL 池塘，不管当前壁纸是什么都能开。 */
    Catfish("catfish"),
    Photos("photos"), Clock("clock"), Videos("videos"), System("system"),
    /** 黑屏屏保（橙龙定制）：什么都不画，最省电也最不打扰。 */
    Black("black");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Photos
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
 * - Video: the owner's own films, sent from the phone (ScreensaverVideos), moving the same way
 *   (ui/home/VideoWallpaper.kt), with the frame they stopped on as the picture (issues #410, #583).
 *   "videos:mine" plays all of them in turn; "video:<id>" just that one, on a loop (issue #762).
 * - Source: a TV input's picture behind Home, a set-top box on HDMI (ui/home/SourceWallpaper.kt,
 *   issue #267). Only inputs Android lists can be shown; its picture is a dark built-in one.
 *
 * State is Compose snapshot state, written on the main thread only.
 */
object Wallpapers {
    private const val TAG = "AerialWallpaper"
    const val LATEST_DAILY = "daily:latest"
    private const val DAILY_RETRY_MS = 30 * 60 * 1000L
    /** A video's poster (#1158): sharp enough for its card, small to keep (about 60 KB). */
    private const val POSTER_W = 960
    private const val POSTER_H = 540
    const val AUTO = "auto"

    /** 锦鲤池塘：一张动态壁纸（WebView 里的实时池塘），不是盖在别种壁纸上的附加层。 */
    const val POND = "pond"
    /** 小猫钓鱼：GenTV 原生 GL 池塘，和锦鲤池塘一样是独立壁纸形态。 */
    const val CATFISH = "catfish"
    const val ROTATE_PHOTOS = "photos:rotate"

    /** 收藏的每日壁纸日期集合（yyyyMMdd）。 */
    private const val FAVOURITES = "daily_favorites"
    const val LIVE = "aerial:live"
    const val VIDEOS = "videos:mine"
    const val VIDEO_PREFIX = "video:"
    /** 屏保选中的那一条：视频前缀（film:视频id）。 */
    const val SAVER_FILM = "film:"
    /** 屏保选中的那一条：照片前缀（wall:壁纸id）。 */
    const val SAVER_WALL = "wall:"
    /**
     * 屏保选中的那一条：明确选了「轮播」（整池依次播）。
     *
     * 跟「没选过」（null）分开：没选过时，视频屏保跟着桌面壁纸放的那一套走（老行为）；
     * 明确点了「轮播」就是整池都放。
     */
    const val SAVER_ROTATE = "rotate:"
    /** 主题自带的壁纸：id 形如 theme:山.jpg，文件在主题目录的 wallpapers/ 下。 */
    const val THEME_PREFIX = "theme:"
    /** 主题壁纸按时段轮换（主题里写了 rotationMinutes 就用它，默认 20 分钟一换）。 */
    const val THEME_ROTATE = "theme:rotate"
    /** 主题壁纸按早/晚/夜三组自动挑（主题里写了 moods 才有这一项），组内仍按 rotationMinutes 换。 */
    const val THEME_MOODS = "theme:moods"
    /** 主题壁纸认的图片后缀；主题作者给的图放在 wallpapers/ 里。 */
    private val THEME_PICTURES = setOf("jpg", "jpeg", "png", "webp")
    const val SOURCE_PREFIX = "source:"
    /** The picture under a TV input's, for the glass and while the input has nothing to show. */
    private const val SOURCE_PICTURE = "hills_night"
    private const val FOLLOW = "follow"
    private const val DEFAULT_FALLBACK = "grad:aurora"

    /** Let go this close to where the picture was taken: the film did not move on from it. */
    private const val SAME_SPOT_MS = 2_000L

    /** The built-ins Personalize offers, one or two of each family; the rest stay for whoever chose them. */
    val FEATURED_BUILTINS = setOf("grad:hills_dawn", "grad:hills_night", "grad:dunes_gold", "grad:sea_sunset", "grad:waves_blue", "grad:aurora")

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val io = Mutex()
    private val prefs by lazy { app.getSharedPreferences("wallpaper", Context.MODE_PRIVATE) }
    private val dailyDir by lazy { File(app.filesDir, "daily").apply { mkdirs() } }
    private val photoDir by lazy { File(app.filesDir, "photos").apply { mkdirs() } }
    private val liveFrame by lazy { File(app.filesDir, "live-frame.jpg") }
    private val videoFrame by lazy { File(app.filesDir, "video-frame.jpg") }

    /** TV inputs that can play behind Home, by TvInputInfo id and name; set as Home lists inputs. */
    private var sources: List<Pair<String, String>> = emptyList()
    private val bakedDir by lazy { File(app.filesDir, "backdrop").apply { mkdirs() } }
    private val thumbs = HashMap<String, Bitmap>()

    var items by mutableStateOf<List<Wallpaper>>(emptyList()); private set
    var selectedId by mutableStateOf(LATEST_DAILY); private set
    /** The screensaver the owner chose; null while it follows the wallpaper ([screensaver]). */
    private var chosenScreensaver by mutableStateOf<ScreensaverMode?>(ScreensaverMode.Aerial)

    /**
     * 屏保里选中的那一条素材：film:<视频id>、wall:<壁纸id> 或 rotate:（明确要整池轮播）；
     * null = 从没选过（老配置）。
     *
     * 池由 [screensaver] 定（Photos / Videos），这一条定池里播哪一个。
     *
     * 前缀不能跟壁纸自己的 id 混：照片壁纸的 id 本来就是 photo:xxx，视频壁纸是 video:xxx，
     * 所以这里另起 film: / wall: / rotate: 三个前缀，谁也不会撞。
     */
    var saverPick by mutableStateOf<String?>(null); private set

    /** 屏保选中的具体视频 id（不含前缀）；null = 没有选具体视频。 */
    fun saverVideoFilm(): String? = saverPick?.takeIf { it.startsWith(SAVER_FILM) }?.removePrefix(SAVER_FILM)

    /** 屏保选中的具体照片（壁纸 id，不含前缀）；null = 没有选具体照片。 */
    fun saverPhotoWallId(): String? = saverPick?.takeIf { it.startsWith(SAVER_WALL) }?.removePrefix(SAVER_WALL)

    /** 明确选了「轮播」（整池依次播）；null = 没选过，走老行为。 */
    fun saverRotates(): Boolean = saverPick == SAVER_ROTATE

    /**
     * 屏保库的焦点预览：临时让屏保放这一张，不落盘。
     *
     * 两个都为 null = 按当前配置放（弹窗刚打开、焦点没落到卡片上时就是真实屏保的样子）。
     * 壁纸库的 [preview] 不复用：那是「桌面壁纸换成这张」的预览，屏保库不该动桌面。
     */
    var saverPreviewWall by mutableStateOf<String?>(null); private set
    var saverPreviewFilm by mutableStateOf<String?>(null); private set

    /** 焦点停到照片卡传 [wallId]，停到视频卡传 [filmId]；离开卡片（回分类行、关弹窗）传两个 null。 */
    fun previewSaver(wallId: String?, filmId: String?) {
        saverPreviewWall = wallId
        saverPreviewFilm = filmId
    }

    /** 屏保的照片池：自己的照片，没有就用每日壁纸，再没有就用内置的（跟 PhotoSaver 放的一池是一个）。 */
    fun saverPhotoPool(): List<Wallpaper> =
        items.filter { it.kind == WallpaperKind.Photo }
            .ifEmpty { items.filter { it.kind == WallpaperKind.Daily } }
            .ifEmpty { items.filter { it.kind == WallpaperKind.Builtin } }

    /** 屏保的视频池：手机上传的全部视频。 */
    fun saverVideoPool(): List<ScreensaverVideo> = ScreensaverVideos.all(app)

    /**
     * 屏保素材列表上给一张照片起的名字。
     *
     * 自己的照片在壁纸库里都叫「我的照片」，在选择器里分不出是哪张：
     * 用文件名（photo:xxx 去前缀）当名字；每日壁纸本来就有名字。
     */
    fun saverPhotoName(wp: Wallpaper): String = when {
        wp.id.startsWith("photo:") -> wp.id.removePrefix("photo:")
        wp.caption?.isNotBlank() == true -> wp.caption
        else -> wp.title
    }

    /** 屏保里现在选中的那一条的名字（设置页显示）；没选具体那一条时返回 null。 */
    fun saverPickName(): String? {
        val pick = saverPick ?: return null
        if (pick.startsWith(SAVER_FILM)) {
            val id = pick.removePrefix(SAVER_FILM)
            return ScreensaverVideos.all(app).firstOrNull { it.id == id }?.name
        }
        if (pick.startsWith(SAVER_WALL)) {
            val id = pick.removePrefix(SAVER_WALL)
            return items.firstOrNull { it.id == id }?.let(::saverPhotoName)
        }
        return null
    }

    /**
     * The screensaver in effect. Until one is chosen it follows the wallpaper: the owner's videos
     * with the video wallpaper, the pond with the pond; everything else shows photos.
     */
    val screensaver: ScreensaverMode
        get() = chosenScreensaver ?: when {
            selectedId == POND || selectedId == CATFISH -> ScreensaverMode.Pond
            isVideo(selectedId) -> ScreensaverMode.Videos
            else -> ScreensaverMode.Photos
        }

    /** A wallpaper that moves behind Home (the owner's videos), with a frame as its picture. */
    fun moves(id: String = selectedId) = isVideo(id)

    /** The owner's videos, all in turn or one of them. */
    fun isVideo(id: String = selectedId) = id == VIDEOS || id.startsWith(VIDEO_PREFIX)

    /** The films [id] plays behind Home: all the owner's videos, or the one chosen. Call off the main thread. */
    fun videoFilms(id: String = selectedId): List<ScreensaverVideo> {
        val all = ScreensaverVideos.all(app)
        return if (id.startsWith(VIDEO_PREFIX)) all.filter { it.id == id.removePrefix(VIDEO_PREFIX) } else all
    }

    /** Whether the frame the videos last stopped on is one of [id]'s films. */
    private fun videoFrameIsOf(id: String): Boolean {
        if (!videoFrame.exists()) return false
        if (!id.startsWith(VIDEO_PREFIX)) return true
        return prefs.getString("video_film", null) == id.removePrefix(VIDEO_PREFIX)
    }

    /**
     * Plays as soon as Home shows it and keys do not stop it: the aerial wallpaper always; the
     * owner's videos when set to (issue #360).
     */
    val keepsMoving: Boolean get() = AerialSettings.wallpaperAlwaysMoves

    fun isSource(id: String = selectedId) = id.startsWith(SOURCE_PREFIX)

    /** The TV input whose picture is the wallpaper, or null. */
    val sourceInput: String? get() = selectedId.takeIf(::isSource)?.removePrefix(SOURCE_PREFIX)

    /** No screensaver chosen: it follows the wallpaper. */
    val screensaverFollows: Boolean get() = chosenScreensaver == null

    /** The home backdrop for the selection, shading baked in; null while loading or in Auto. */
    var backdrop by mutableStateOf<ImageBitmap?>(null); private set
    /** The last custom-video picture bridges the gap until the newly selected video is ready. */
    var videoTransitionBackdrop by mutableStateOf<ImageBitmap?>(null); private set
    /** Only the currently selected video's renderer may retire its transition bridge. */
    fun videoFirstFrame(selection: String) {
        if (selection == selectedId && isVideo(selection)) videoTransitionBackdrop = null
    }

    /** 未压暗的原图：网格态直接显示它（老版第二屏就是原图，不叠任何遮罩）。 */
    var plain by mutableStateOf<ImageBitmap?>(null); private set

    // ---- 壁纸库弹窗的预览：只看不选 ----

    /** 焦点落在壁纸库哪张卡上就预览哪张；null 表示没有预览，桌面用真正选中的那张。 */
    var previewId by mutableStateOf<String?>(null); private set
    private var previewPicture by mutableStateOf<ImageBitmap?>(null)
    private var previewFrosted by mutableStateOf<ImageBitmap?>(null)
    private var previewJob: Job? = null
    var previewNote by mutableStateOf<String?>(null); private set

    /**
     * 桌面这次该画哪张：有预览就画预览的，否则画真正选中的那张。预览不动 selectedId，
     * 也不写盘，关掉弹窗就回到原来的壁纸。
     */
    val shownBackdrop: ImageBitmap? get() = if (previewId != null) previewPicture ?: backdrop else backdrop
    val shownPlain: ImageBitmap? get() = if (previewId != null) previewPicture ?: plain else plain
    val shownFrosted: ImageBitmap? get() = if (previewId != null) previewFrosted ?: frosted else frosted

    /** 预览某张壁纸；传 null 收回预览。壁纸库的焦点一移就调它。 */
    fun preview(id: String?) {
        if (previewId == id && (previewJob?.isActive == true || previewPicture != null && previewNote == null)) return
        previewId = id
        previewJob?.cancel()
        previewNote = if (id == null) null else "正在加载预览…"
        if (id == null) {
            previewPicture = null
            previewFrosted = null
            return
        }
        previewJob = scope.launch {
            kotlinx.coroutines.delay(160)
            val wp = AerialLibrary.resolve(app, id) ?: resolve(id) ?: return@launch
            val pair = withContext(Dispatchers.Default) {
                val picture = if (id.startsWith(AerialLibrary.PREFIX)) {
                    var poster = AerialLibrary.poster(app, id, priority = true)
                    if (poster == null) {
                        kotlinx.coroutines.delay(300)
                        poster = AerialLibrary.poster(app, id, priority = true)
                    }
                    poster?.let { Images.cover(it, screenW, screenH) }
                } else runCatching { picture(wp, screenW, screenH) }.getOrNull()
                // 影片和动图不压暗（HomeBackground 自己处理），其余跟桌面同一套压暗。
                val shaded = if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video) picture
                else picture?.let(Images::shadeForHome)
                shaded to picture?.let(Images::frost)
            }
            if (previewId != id) return@launch
            previewPicture = pair.first?.asImageBitmap()
            previewFrosted = pair.second?.asImageBitmap()
            previewNote = if (pair.first == null) "预览加载失败，移回此项可重试" else null
        }
    }

    /**
     * The same picture frosted: blurred small. The glass under the top row, the grid and the
     * panels sample it.
     */
    var frosted by mutableStateOf<ImageBitmap?>(null); private set

    /**
     * Whether the moving wallpaper's frames cannot be had for its glass on this TV: PixelCopy reads
     * the film too slowly to use and its file is not read (TCL MT5879), or the file's frames stuck
     * since the TV started (LiveWallpaper). Then the top row's plate is the smoke alone over the
     * film and panels are one solid colour, rather than the frosted frame of minutes before.
     */
    var filmGlassless by mutableStateOf(false)


    /** Goes up when a moving wallpaper's picture changes, so its card in Personalize is made again. */
    var pictureVersion by mutableIntStateOf(0); private set

    private var backdropJob: Job? = null
    private var started = false

    /** The UI's size in pixels. Pictures are decoded to it: 1080p on most TVs, 4K where the UI is. */
    var screenW = 1920; private set
    var screenH = 1080; private set

    fun init(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        runCatching { backfillPosters(context) }
        // Home drawn at the panel's size (UhdCanvas) gets pictures of that size.
        val scale = UhdCanvas.scale(context)
        context.resources.displayMetrics.let {
            screenW = (maxOf(it.widthPixels, it.heightPixels) * scale).roundToInt()
            screenH = (minOf(it.widthPixels, it.heightPixels) * scale).roundToInt()
        }
        // 橙龙定制：航拍壁纸/航拍屏保已整体去掉，老配置里存着的迁移到别的选择。
        var chosen = (prefs.getString("selected", LATEST_DAILY) ?: LATEST_DAILY)
            // A built-in wallpaper from before the Mac-style set: its nearest one now.
            .let { if (it.startsWith("grad:")) "grad:" + Gradients.currentKey(it.removePrefix("grad:")) else it }
        if (chosen == LIVE) {
            chosen = LATEST_DAILY
            prefs.edit { putString("selected", chosen) }
        }
        selectedId = chosen
        chosenScreensaver = when (val key = prefs.getString("screensaver", null)) {
            null -> firstScreensaver()
            // "wallpaper" was a fourth kind in test builds of 1.38, for what following now is.
            FOLLOW, "wallpaper" -> null
            ScreensaverMode.Aerial.key -> ScreensaverMode.Photos
                .also { prefs.edit { putString("screensaver", it.key) } }
            else -> ScreensaverMode.of(key)
        }
        // 屏保里选中的那一条素材（老配置没有这一项：整池轮播，行为跟从前一样）。
        saverPick = prefs.getString("saver_pick", null)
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

    /** 后台给缺少 poster.jpg 的老视频补抽一帧（新上传的上传时就抽了）。 */
    fun backfillPosters(context: android.content.Context) {
        scope.launch(Dispatchers.IO) {
            DiagLog.trace("backfill posters: begin")
            videoFilms(VIDEOS).forEach { film ->
                val poster = posterOf(film)
                if (poster.exists()) return@forEach
                runCatching {
                    DiagLog.trace("backfill posters: retriever begin ${film.id.takeLast(12)}")
                    val mmr = android.media.MediaMetadataRetriever()
                    mmr.setDataSource(film.file.path)
                    val frame = mmr.getFrameAtTime(0)
                    mmr.release()
                    DiagLog.trace("backfill posters: retriever end")
                    if (frame != null) {
                        poster.outputStream().use { out -> frame.compress(Bitmap.CompressFormat.JPEG, 88, out) }
                        frame.recycle()
                        DiagLog.i("poster made for ${film.id}")
                    }
                }
            }
        }
    }

    /** A deliberate film choice wins over the departing player's last-position callback. */
    var requestedAerial by mutableStateOf<String?>(null); private set

    var aerialRequestVersion by mutableStateOf(0L); private set
    var aerialTransitionBackdrop by mutableStateOf<ImageBitmap?>(null); private set

    fun aerialBridge(version: Long, picture: ImageBitmap?) {
        if (version == aerialRequestVersion) aerialTransitionBackdrop = picture
    }

    fun selectAerial(id: String) {
        val film = Aerials.all(app).firstOrNull { it.id == id.removePrefix(AerialLibrary.PREFIX) } ?: return
        requestedAerial = film.id
        leaveLiveFilm(film.id, 0L)
        select(LIVE)
        aerialRequestVersion++
        DiagLog.i("aerial selection requested: ${film.id}, request=$aerialRequestVersion")
    }

    fun aerialStarted(id: String) {
        DiagLog.i("aerial first frame: $id, requested=$requestedAerial")
        if (requestedAerial == id) requestedAerial = null
    }

    /** 开池塘之前是哪张壁纸，关掉池塘要还回去。 */
    private var pondReturn by mutableStateOf(AUTO)

    val pondSelected: Boolean get() = selectedId == POND

    /** 小猫钓鱼开关：开=设成当前壁纸，关=恢复之前那张（跟锦鲤池塘一套逻辑）。 */
    val catfishSelected: Boolean get() = selectedId == CATFISH
    private var catfishReturn by mutableStateOf(AUTO)
    fun chooseCatfish(on: Boolean) {
        if (on) {
            if (selectedId != CATFISH) {
                catfishReturn = selectedId
                select(CATFISH)
            }
        } else if (selectedId == CATFISH) {
            select(catfishReturn.takeIf { it != CATFISH } ?: AUTO)
        }
    }

    /**
     * 池塘开关：打开就把它设成当前壁纸（底层别的动态壁纸随之停下），关掉就恢复原来那张。
     * 走 [select] 所以状态、prefs、预览图一条路，开关是立刻生效的。
     */
    fun choosePond(on: Boolean) {
        if (on) {
            if (selectedId != POND) {
                pondReturn = selectedId
                select(POND)
            }
        } else if (selectedId == POND) {
            select(pondReturn.takeIf { it != POND } ?: AUTO)
        }
    }

    fun select(id: String) {
        val previous = selectedId
        val previousPicture = videoTransitionBackdrop ?: backdrop
        selectedId = id
        // 池塘/钓鱼是方格布局的动态壁纸：换上时图标样式必须切成方格；换回普通壁纸
        // （照片/视频/每日精选）时还原进来之前的样子。进池塘前是什么，出池塘就回什么，
        // 记在 prefs 里（开关、壁纸卡片两条路都走 select，在这儿统一兜住）。
        val pondFamily = id == POND || id == CATFISH
        val wasPondFamily = previous == POND || previous == CATFISH
        if (pondFamily && !wasPondFamily) {
            prefs.edit { putString("square_icons_before_pond", AerialSettings.squareIcons.toString()) }
            AerialSettings.chooseSquareIcons(true)
        } else if (!pondFamily && wasPondFamily) {
            prefs.getString("square_icons_before_pond", null)?.toBooleanStrictOrNull()
                ?.let { AerialSettings.chooseSquareIcons(it) }
            prefs.edit { remove("square_icons_before_pond") }
        }
        videoTransitionBackdrop = if (isVideo(previous) && isVideo(id) && previous != id) previousPicture else null
        // Keep the last complete image until the next selection has decoded successfully.
        // Publishing null here exposes a black frame during every asynchronous selection.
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
        prefs.edit { putString("screensaver", if (fresh) FOLLOW else ScreensaverMode.Photos.key) }
        return if (fresh) null else ScreensaverMode.Photos
    }

    /**
     * The wallpaper's picture, when the photo screensaver starts from it: a picture wallpaper, not the aerial one.
     *
     * 选定了具体一张照片时不接壁纸那张：屏保只播选的那一张，从桌面壁纸接过来的是另一张。
     */
    fun screensaverPicture(): Wallpaper? =
        if (screensaver != ScreensaverMode.Photos || saverPhotoWallId() != null ||
            moves() || isSource() || selectedId == AUTO) null else resolve()

    fun chooseScreensaver(mode: ScreensaverMode) {
        chosenScreensaver = mode
        // 换池了，之前选的那一条不属于新池：清掉，回到整池轮播。
        // 「轮播」对两个池都成立（照片轮播、视频轮播），换过去不用清。
        val keeps = saverPick != null && when (mode) {
            ScreensaverMode.Videos -> saverPick!!.startsWith(SAVER_FILM) || saverPick == SAVER_ROTATE
            ScreensaverMode.Photos -> saverPick!!.startsWith(SAVER_WALL) || saverPick == SAVER_ROTATE
            else -> false
        }
        saverPick = if (keeps) saverPick else null
        prefs.edit {
            putString("screensaver", mode.key)
            if (saverPick == null) remove("saver_pick") else putString("saver_pick", saverPick!!)
        }
        GuardSetup.screensaverModeChanged(app)
    }

    /**
     * 屏保素材：mode 定池（Photos / Videos），pick 定池里播哪一条。
     *
     * pick 为 null = 整池轮播；[SAVER_ROTATE] = 明确选了「轮播」（跟 null 的老行为在
     * 「跟随桌面壁纸放的那一套」上不同：null 时视频屏保接着桌面壁纸的视频放，
     * 明确轮播就是整池都放）。老配置没有 saver_pick：行为跟从前一样，不用迁移。
     */
    fun chooseSaver(mode: ScreensaverMode, pick: String?) {
        chosenScreensaver = mode
        saverPick = pick
        prefs.edit {
            putString("screensaver", mode.key)
            if (pick == null) remove("saver_pick") else putString("saver_pick", pick)
        }
        GuardSetup.screensaverModeChanged(app)
    }

    /** The concrete wallpaper the selection points at today. */
    // ---- 每日壁纸收藏（橙龙定制） ----

    private fun favouritesFile() = File(dailyDir, "favorites.json")

    fun favouriteDates(): Set<String> = prefs.getStringSet(FAVOURITES, emptySet()).orEmpty()

    fun isFavourite(id: String): Boolean {
        favouriteVersion // 订阅：收藏变化时让卡片重组
        return if (id.startsWith("daily:") && id != LATEST_DAILY) favouriteDates().contains(id.removePrefix("daily:"))
        else prefs.getStringSet("library_favourites", emptySet()).orEmpty().contains(id)
    }

    /** Shared library entries and newest-first favourites for TV and phone. 航拍已整体去掉，不再列出；锦鲤池塘/小猫钓鱼有自己的设置入口，也不进库。 */
    fun libraryItems(): List<Wallpaper> =
        items.filterNot { it.id == POND || it.id == CATFISH || libraryHidden(it.id) }

    /** 小猫钓鱼和锦鲤池塘的入口已经改成「屏保」标题上方的两个按钮，壁纸横排不再重复列。 */
    fun quickItems(): List<Wallpaper> =
        favouriteItems().filterNot { it.id == POND || it.id == CATFISH || it.id == AUTO }.distinctBy { it.id } +
            listOfNotNull(items.firstOrNull { it.id == AUTO })

    fun favouriteItems(): List<Wallpaper> {
        favouriteVersion
        val order = favouriteOrder()
        return libraryItems().filter { isFavourite(it.id) }
            .sortedBy { order.indexOf(it.id).takeIf { rank -> rank >= 0 } ?: Int.MAX_VALUE }
    }

    private fun favouriteOrder(): List<String> = runCatching {
        val arr = JSONArray(prefs.getString("library_favourite_order", "[]"))
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())

    private fun recordFavourite(id: String, added: Boolean) {
        val order = favouriteOrder().filterNot { it == id }.toMutableList()
        if (added) order.add(0, id)
        prefs.edit { putString("library_favourite_order", JSONArray(order).toString()) }
    }

    /** 每次收藏/取消都 +1：卡片的心是从 prefs 读的，不是 Compose 状态。 */
    var favouriteVersion by mutableIntStateOf(0); private set

    private fun readFavourites(): List<Triple<String, String, String>> = runCatching {
        val arr = JSONArray(favouritesFile().readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Triple(o.getString("date"), o.getString("title"), o.optString("caption"))
        }.filter { File(dailyDir, it.first + ".jpg").exists() }
    }.getOrDefault(emptyList())

    /** 收藏或取消收藏一张每日壁纸；收藏的过了八天窗口也不会被删。 */
    fun toggleFavourite(wp: Wallpaper) {
        if (wp.kind != WallpaperKind.Daily || wp.id == LATEST_DAILY) {
            val ids = prefs.getStringSet("library_favourites", emptySet()).orEmpty().toMutableSet()
            if (!ids.add(wp.id)) ids.remove(wp.id)
            prefs.edit { putStringSet("library_favourites", ids) }
            recordFavourite(wp.id, wp.id in ids)
            favouriteVersion++
            return
        }
        val date = wp.id.removePrefix("daily:")
        val dates = favouriteDates().toMutableSet()
        val kept = readFavourites().toMutableList()
        if (!dates.add(date)) {
            dates.remove(date)
            kept.removeAll { it.first == date }
        } else if (kept.none { it.first == date }) {
            kept.add(Triple(date, wp.title, wp.caption.orEmpty()))
        }
        prefs.edit { putStringSet(FAVOURITES, dates) }
        recordFavourite(wp.id, date in dates)
        runCatching {
            val arr = JSONArray()
            kept.forEach { arr.put(JSONObject().put("date", it.first).put("title", it.second).put("caption", it.third)) }
            favouritesFile().writeText(arr.toString())
        }
        favouriteVersion++
        rebuildList()
        synchronized(thumbs) { thumbs.remove(wp.id) }
    }

    var libraryVersion by mutableIntStateOf(0); private set

    fun libraryHidden(id: String): Boolean {
        libraryVersion
        return prefs.getStringSet("library_hidden", emptySet()).orEmpty().contains(id)
    }

    /** Built-in resources remain on disk; removing them only removes their library entry. */
    fun hideFromLibrary(id: String) {
        val hidden = prefs.getStringSet("library_hidden", emptySet()).orEmpty().toMutableSet()
        hidden.add(id)
        prefs.edit { putStringSet("library_hidden", hidden) }
        if (selectedId == id) select(LATEST_DAILY)
        libraryVersion++
    }

    fun resolve(id: String = selectedId): Wallpaper? = when (id) {
        LATEST_DAILY -> items.firstOrNull { it.kind == WallpaperKind.Daily }
        ROTATE_PHOTOS -> {
            // 自己的图片和收藏的每日壁纸一起按天轮换。
            val pool = items.filter { it.kind == WallpaperKind.Photo } +
                items.filter { it.kind == WallpaperKind.Daily && isFavourite(it.id) }
            if (pool.isEmpty()) resolve(LATEST_DAILY)
            else pool.sortedBy { it.id }.let { it[Math.floorMod(today(), it.size)] }
        }
        // Inputs are listed after Home starts; until then the input is taken on trust.
        else -> items.firstOrNull { it.id == id }
            ?: if (isSource(id)) Wallpaper(id, WallpaperKind.Source, id.substringAfterLast('/')) else null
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

    fun downloadFile(w: Wallpaper): File? {
        val listed = libraryItems().firstOrNull { it.id == w.id && it.kind == w.kind } ?: return null
        return when (listed.kind) {
            WallpaperKind.Daily, WallpaperKind.Photo, WallpaperKind.Theme -> fileFor(listed)?.takeIf { it.isFile }
            else -> null
        }
    }

    /** 选中的壁纸若是 GIF，返回它的文件；HomeScreen 拿它播动图（静态壁纸照旧走 backdrop）。 */
    fun selectedGif(): File? {
        val id = selectedId
        if (!id.startsWith("photo:")) return null
        val wp = resolve(id) ?: return null
        return fileFor(wp)?.takeIf { it.exists() && it.extension.equals("gif", true) }
    }

    private fun fileFor(w: Wallpaper): File? = when (w.kind) {
        WallpaperKind.Daily -> File(dailyDir, w.id.removePrefix("daily:") + ".jpg")
        WallpaperKind.Photo -> {
            val name = w.id.removePrefix("photo:")
            val jpg = File(photoDir, "$name.jpg")
            if (jpg.exists()) jpg else File(photoDir, "$name.gif").takeIf { it.exists() } ?: jpg
        }
        WallpaperKind.Theme -> null
        else -> null
    }

    /** Decode a wallpaper at the requested size, bounded on low-memory TVs only. */
    private fun decodeWallpaper(file: File, w: Int, h: Int): Bitmap? {
        val (width, height) = DeviceClass.wallpaperSize(app, w, h)
        return Images.decodeCover(file, width, height)
    }

    /** Full picture at [w]×[h] without shading, for the photo screensaver. Call off the main thread. */
    fun picture(wp: Wallpaper, w: Int, h: Int): Bitmap? = when (wp.kind) {
        WallpaperKind.Builtin -> Gradients.byKey(wp.id.removePrefix("grad:"))?.let { Gradients.render(it, w, h) }
        WallpaperKind.Daily, WallpaperKind.Photo, WallpaperKind.Theme -> fileFor(wp)?.takeIf { it.exists() }?.let { decodeWallpaper(it, w, h) }
        WallpaperKind.Auto -> null
        // 池塘是 WebView / GL 里实时画的，没有静态图；卡片自己画缩略图。
        WallpaperKind.Pond, WallpaperKind.Catfish -> null
        // Until a film has stopped on a frame, the first built-in stands in.
        WallpaperKind.Live -> liveFrame.takeIf { it.exists() }?.let { decodeWallpaper(it, w, h) }
            ?: Gradients.render(Gradients.presets.first(), w, h)
        WallpaperKind.Video -> videoPicture(wp.id, w, h) ?: Gradients.render(Gradients.presets.first(), w, h)
        WallpaperKind.Source -> Gradients.byKey(SOURCE_PICTURE)?.let { Gradients.render(it, w, h) }
    }

    /** The frame one of [id]'s films last stopped on, else the first film's poster or opening frame. */
    private fun videoPicture(id: String, w: Int, h: Int): Bitmap? =
        videoFrame.takeIf { videoFrameIsOf(id) }?.let { decodeWallpaper(it, w, h) } ?: firstVideoFrame(id, w, h)

    /** A film's own picture for its card, kept beside it, so it goes when the film is deleted. */
    private fun posterOf(film: ScreensaverVideo) = File(film.file.parentFile, "poster.jpg")

    /** The poster kept for the owner's video [film], if one was; never read from the film itself. */
    fun videoPoster(film: String, w: Int, h: Int): Bitmap? =
        videoFilms(VIDEOS).firstOrNull { it.id == film }?.let(::posterOf)?.takeIf { it.exists() }?.let { decodeWallpaper(it, w, h) }

    private fun keepPoster(film: ScreensaverVideo, frame: Bitmap) {
        val poster = posterOf(film)
        if (poster.exists()) return
        val part = File(poster.path + ".part")
        runCatching {
            part.outputStream().use { Images.cover(frame, POSTER_W, POSTER_H).compress(Bitmap.CompressFormat.JPEG, 85, it) }
            check(part.renameTo(poster))
        }.onFailure { part.delete(); Log.w(TAG, "could not keep a video's poster", it) }
    }

    /**
     * The first film's poster, else its opening frame, kept as the poster once read. The read gave
     * nothing at times on TCL MT9655 (issue #1158, 4K films, perhaps while one played behind Home),
     * and the card then showed the first built-in picture until Aerial restarted. Not read where
     * the media server would jam on the file (TCL's extractor, TCL MT5879; issue #1188).
     */
    private fun firstVideoFrame(id: String, w: Int, h: Int): Bitmap? {
        val film = videoFilms(id).firstOrNull() ?: return null
        val poster = posterOf(film)
        // A saved poster is also the full-screen bridge on TVs where native frame extraction is disabled.
        if (poster.exists()) decodeWallpaper(poster, w, h)?.let { return it }
        if (filmGlassless || fileFramesJam(app)) return null
        DiagLog.trace("poster: retriever begin ${film.id.takeLast(12)}")
        val mmr = android.media.MediaMetadataRetriever()
        return try {
            mmr.setDataSource(film.file.path)
            val frame = mmr.getFrameAtTime(0) ?: return null.also { DiagLog.i("video poster: no frame of ${film.id}") }
            keepPoster(film, frame)
            DiagLog.trace("poster: got a frame ${film.id.takeLast(12)}")
            Images.cover(frame, w, h)
        } catch (e: Exception) {
            DiagLog.i("video poster: ${film.id} not read (${e.javaClass.simpleName})")
            null
        } finally { runCatching { mmr.release() } }
    }

    /** Drops the thumbnails (about 330 KB each); the picker makes them again when it opens. */
    fun trimMemory() = synchronized(thumbs) { thumbs.clear() }

    /** A 16:9 thumbnail for pickers and the phone page. Call off the main thread. */
    fun thumbnail(id: String): Bitmap? {
        synchronized(thumbs) { thumbs[id] }?.let { return it }
        // A frame kept meanwhile (useLiveFrame) makes this one old: shown, not kept.
        val version = pictureVersion
        val wp = (if (id == LATEST_DAILY || id == ROTATE_PHOTOS) resolve(id) else items.firstOrNull { it.id == id }) ?: return null
        val b = when (wp.kind) {
            WallpaperKind.Auto -> Gradients.render(Gradients.autoThumb, 384, 216)
            // Not kept while no frame of the film can be had: the next look tries again (issue #1158).
            WallpaperKind.Video -> videoPicture(id, 384, 216) ?: return Gradients.render(Gradients.presets.first(), 384, 216)
            else -> picture(wp, 384, 216)
        }
        if (b != null) synchronized(thumbs) { if (version == pictureVersion) thumbs[id] = b }
        return b
    }

    private fun rebuildBackdrop() {
        backdropJob?.cancel()
        val id = selectedId
        backdropJob = scope.launch {
            if (id == AUTO || id == POND) {
                backdrop = null
                plain = null
                frosted = null
                return@launch
            }
            rotatedOn = today()
            val wp = resolve(id) ?: resolve(DEFAULT_FALLBACK)
            val key = wp?.let(::bakedKey)
            if (key != null && key == bakedKey && backdrop != null) {
                // 命中缓存时也要有「未压暗原图」，网格态要用它
                if (plain == null) {
                    val p = withContext(Dispatchers.Default) { wp?.let { picture(it, screenW, screenH) } }
                    plain = p?.asImageBitmap()
                }
                return@launch
            }
            val (bmp, frost, original) = withContext(Dispatchers.Default) {
                val picture = wp?.let { picture(it, screenW, screenH) }
                // Frosted from the picture before the home shading: the glass sits low on the
                // screen, where the shading is darkest, and would read as a grey slab.
                val frost = picture?.let(Images::frost)
                // A film's picture is its frame as it was, as the film is not shaded (HomeBackground).
                val home = if (wp?.kind == WallpaperKind.Live || wp?.kind == WallpaperKind.Video) picture
                    else picture?.let(Images::shadeForHome)
                Triple(home, frost, picture)
            }
            if (id != selectedId || bmp == null) return@launch
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                backdrop = bmp.asImageBitmap()
                frosted = frost?.asImageBitmap()
                plain = original?.asImageBitmap()
            }
            // Keep the bridge until the replacement player's first frame, not merely poster decoding.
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
            WallpaperKind.Daily, WallpaperKind.Photo, WallpaperKind.Theme -> fileFor(wp)?.lastModified() ?: 0L
            WallpaperKind.Live -> liveFrame.lastModified()
            WallpaperKind.Video -> if (videoFrameIsOf(wp.id)) videoFrame.lastModified() else 0L
            else -> 0L
        }
        // "clear": a film's picture baked unshaded, not one kept from when it was shaded.
        val film = if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video) "|clear" else ""
        return "${wp.id}|$stamp|${screenW}x$screenH|${BuildConfig.VERSION_CODE}$film"
    }

    /**
     * Puts the last baked backdrop up at once, on the main thread, so Home's first frame has it. Even
     * one that is out of date (a new day's photo): it is the picture Home last showed, and the fresh
     * one crossfades in once baked. Not in "Follow App", which has no backdrop.
     */
    private fun loadBaked() {
        if (selectedId == AUTO) return
        runCatching {
            val key = File(bakedDir, "key").takeIf { it.exists() }?.readText() ?: return
            val home = BitmapFactory.decodeFile(File(bakedDir, "home.jpg").path) ?: return
            val frost = BitmapFactory.decodeFile(File(bakedDir, "frost.png").path) ?: return
            if (home.width != screenW || home.height != screenH) return
            backdrop = home.asImageBitmap()
            frosted = frost.asImageBitmap()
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
     * The frame a moving wallpaper film stopped on becomes the wallpaper's picture: frosted
     * and kept for the next start. Returns once Home has it. [frame] is screen-sized and is used up.
     * It was [atMs] into [film], where the film picks up when it next moves ([liveSpot]).
     */
    /**
     * [frame] shows as the picture at once, before [useLiveFrame] has kept and frosted it: the
     * aerial film let go into an app shows its last frame rather than black (LiveWallpaper).
     */
    fun showLiveFrame(frame: Bitmap) {
        if (!moves()) return
        backdropJob?.cancel()
        backdrop = frame.asImageBitmap()
    }

    /** A frame of the aerial film made ready to be the picture ([prepareLiveFrame]), its glass made. */
    class PreparedFrame(val frame: Bitmap, val frost: Bitmap)

    /** The slow part of a picture ahead of time, off the main thread: its glass (Images.frost). */
    suspend fun prepareLiveFrame(frame: Bitmap): PreparedFrame =
        withContext(Dispatchers.Default) { PreparedFrame(frame, Images.frost(frame)) }

    /**
     * [prepared] becomes the moving wallpaper's picture at once, as film [film] at [atMs]; its file
     * and the baked Home are written after, apart, so Home coming back on it does not wait for them
     * (the screensaver's pictures: LiveWallpaper.SaverFrames for the aerials, VideoSaverFrames for
     * the owner's videos). Not a film the wallpaper does not play (another video than the one chosen).
     */
    fun applyLiveFrame(prepared: PreparedFrame, film: String, atMs: Long): Boolean {
        val id = selectedId
        if (!moves()) return false
        val video = isVideo(id)
        if (id.startsWith(VIDEO_PREFIX) && film != id.removePrefix(VIDEO_PREFIX)) return false
        backdropJob?.cancel()
        if (video) videoLeftHere = null else leftHere = null
        val key = if (video) "video" else "live"
        prefs.edit { putString("${key}_film", film).putLong("${key}_at", atMs).remove("${key}_left_film").remove("${key}_left_at") }
        // The frame is both the film's own card and the card that plays them all in turn (useLiveFrame).
        synchronized(thumbs) { thumbs.remove(id); if (video) { thumbs.remove(VIDEOS); thumbs.remove(VIDEO_PREFIX + film) } }
        backdrop = prepared.frame.asImageBitmap()
        frosted = prepared.frost.asImageBitmap()
        pictureVersion++
        val target = if (video) videoFrame else liveFrame
        scope.launch(Dispatchers.IO) {
            val part = File(target.path + ".part")
            runCatching { part.outputStream().use { prepared.frame.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                .onFailure { Log.w(TAG, "could not keep the film's frame", it) }
            if (part.exists() && !part.renameTo(target)) part.delete()
            if (video) videoFilms(VIDEOS).firstOrNull { it.id == film }?.let { keepPoster(it, prepared.frame) }
            if (selectedId == id) resolve(id)?.let { saveBaked(bakedKey(it), prepared.frame, prepared.frost) }
        }
        return true
    }

    suspend fun useLiveFrame(frame: Bitmap, film: String, atMs: Long, wanted: () -> Boolean = { true }): Boolean {
        if (!moves()) return false
        val id = selectedId
        val key = if (isVideo(id)) "video" else "live"
        val target = if (isVideo(id)) videoFrame else liveFrame
        val part = File(target.path + ".part")
        // The slow part first, the spot, the file and the picture after, all at once: written
        // first, the spot had caught up while Home, back in between, still showed the old
        // picture (0.5-1.5 s on TCL MT5879). [wanted] no longer, nothing changes.
        val (bmp, frost) = withContext(Dispatchers.Default) {
            runCatching { part.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                .onFailure { Log.w(TAG, "could not keep the film's frame", it) }
            // Not shaded, as the film is not (HomeBackground).
            Images.frost(frame).let { frost -> frame to frost }
        }
        if (!wanted() || selectedId != id) {
            part.delete()
            return false
        }
        backdropJob?.cancel()
        if (part.exists() && !part.renameTo(target)) part.delete()
        if (isVideo(id)) videoLeftHere = null else leftHere = null
        prefs.edit { putString("${key}_film", film).putLong("${key}_at", atMs).remove("${key}_left_film").remove("${key}_left_at") }
        // The film's own card keeps a picture when another film is chosen.
        if (isVideo(id)) withContext(Dispatchers.IO) { videoFilms(VIDEOS).firstOrNull { it.id == film }?.let { keepPoster(it, frame) } }
        // The frame is both the film's own card and the card that plays them all in turn.
        synchronized(thumbs) { thumbs.remove(id); if (isVideo(id)) { thumbs.remove(VIDEOS); thumbs.remove(VIDEO_PREFIX + film) } }
        backdrop = bmp.asImageBitmap()
        frosted = frost.asImageBitmap()
        pictureVersion++
        resolve(id)?.let { saveBaked(bakedKey(it), bmp, frost) }
        return true
    }

    /**
     * Where the aerial film goes on from: where it was let go without a frame taken ([leftLiveSpot]),
     * else the moment the wallpaper's picture was taken from, so the film starts again on the
     * picture on screen rather than cutting to another place. Null until one has stopped on a frame.
     */
    fun liveSpot(): Pair<String, Long>? = leftLiveSpot() ?: livePictureSpot()

    /** The film and moment the wallpaper's picture was taken from. */
    fun livePictureSpot(): Pair<String, Long>? {
        val film = prefs.getString("live_film", null)?.takeIf { it.isNotEmpty() } ?: return null
        return film to prefs.getLong("live_at", 0L)
    }

    /**
     * Where the aerial film was let go with no frame taken, past the picture: Home went behind an
     * app, or a screensaver of aerials played on from the wallpaper's film. Without it the film
     * started again from the same picture every time, and the wallpaper never changed (Weibo
     * report, 2026-10-28). Null once the picture has caught up ([useLiveFrame]).
     */
    fun leftLiveSpot(): Pair<String, Long>? {
        leftHere?.let { return it }
        val film = prefs.getString("live_left_film", null)?.takeIf { it.isNotEmpty() } ?: return null
        return film to prefs.getLong("live_left_at", 0L)
    }

    /**
     * The newest left spot, ahead of prefs: the screensaver moves it on every second, so Home comes
     * back on its film and moment, and writes it to prefs only now and then ([leaveLiveFilm]).
     */
    @Volatile
    private var leftHere: Pair<String, Long>? = null

    /**
     * The aerial film was let go at [atMs] into [film] with no frame taken: it goes on from there.
     * Not [persist]ed: kept in memory only, for a screensaver that reports where it is every second.
     */
    /** Forgets where the film was let go: it goes on from the picture's own moment ([liveSpot]). */
    fun dropLeftLiveSpot() {
        leftHere = null
        prefs.edit { remove("live_left_film").remove("live_left_at") }
    }

    fun leaveLiveFilm(film: String, atMs: Long, persist: Boolean = true) {
        if (requestedAerial != null && (requestedAerial != film || atMs != 0L)) return
        // Kept whatever the wallpaper: a screensaver of aerials over another one leaves its film
        // here too, so the aerial wallpaper chosen later begins on it (AerialSet).
        if (!persist) { leftHere = film to atMs; return }
        val picture = livePictureSpot()
        // Let go where the picture is (stopped there, or never moved): nothing to catch up.
        if (picture != null && picture.first == film && abs(picture.second - atMs) < SAME_SPOT_MS) {
            leftHere = null
            prefs.edit { remove("live_left_film").remove("live_left_at") }
        } else {
            leftHere = film to atMs
            prefs.edit { putString("live_left_film", film).putLong("live_left_at", atMs) }
        }
    }

    /**
     * Where the owner's video wallpaper was let go (into an app, or a screensaver of its own), held
     * in memory until a frame of it, or a later one, is the picture: a screensaver of their videos
     * starts from here (HomeVideo.start), as the picture behind the app may still be on its way.
     */
    @Volatile
    private var videoLeftHere: Pair<String, Long>? = null

    fun leaveVideo(film: String, atMs: Long) { videoLeftHere = film to atMs }

    fun videoLeftSpot(): Pair<String, Long>? = videoLeftHere

    /** The same for the owner's videos: which one and where it last stopped. */
    fun videoSpot(): Pair<String, Long>? {
        val film = prefs.getString("video_film", null)?.takeIf { it.isNotEmpty() } ?: return null
        return film to prefs.getLong("video_at", 0L)
    }

    /** The owner's videos changed (sent or deleted from the phone): their cards come or go. */
    fun videosChanged() {
        synchronized(thumbs) { thumbs.keys.removeAll { isVideo(it) } }
        rebuildList()
        // The film the frame was taken from gone: so is the frame.
        val spot = prefs.getString("video_film", null)
        if (spot != null && items.none { it.id == VIDEO_PREFIX + spot }) {
            videoFrame.delete()
            prefs.edit { remove("video_film").remove("video_at") }
        }
        // The chosen one deleted: the others in turn, if any are left.
        if (isVideo() && items.none { it.id == selectedId }) select(if (items.any { it.id == VIDEOS }) VIDEOS else LATEST_DAILY)
        else if (isVideo()) rebuildBackdrop()
    }

    /** The TV inputs Home lists that can play behind it, as (TvInputInfo id, name). */
    fun setSources(list: List<Pair<String, String>>) {
        if (list == sources) return
        sources = list
        rebuildList()
    }

    /**
     * The glass for a moving wallpaper film that has just stopped, from a small frame near it: the
     * plate can stand over the paused film at once, before the exact frame is decoded for
     * [useLiveFrame]. [frame] is used up.
     */
    suspend fun useLiveFrost(frame: Bitmap) {
        if (selectedId != LIVE) return
        backdropJob?.cancel()
        // The frame the plate's glass was made from while the film moved: that glass, at once.
        frosted = filmFrost?.takeIf { frame === filmFrostOf }
            ?: withContext(Dispatchers.Default) { Images.frost(frame) }.asImageBitmap()
    }

    /**
     * The glass for a moving film: a small frame of it taken every few seconds while it plays
     * (LiveWallpaper, VideoWallpaper), frosted. Null until the first, when [frosted] (the frame
     * the film started from) stands in.
     */
    var filmFrost by mutableStateOf<ImageBitmap?>(null); private set
    private var filmFrostOf: Bitmap? = null

    suspend fun useFilmFrost(frame: Bitmap) {
        if (!moves()) return
        filmFrost = withContext(Dispatchers.Default) { Images.frost(frame) }.asImageBitmap()
        filmFrostOf = frame
    }

    /**
     * Where no frame can be taken while the film moves (LiveWallpaper.sampleGlass): the glass of the
     * frame it started from ([frosted]), blurred down to its broad colours, so the shapes that move
     * on behind the plate do not show twice through it.
     */
    suspend fun useStillFilmFrost() {
        val start = frosted ?: return
        if (!moves()) return
        filmFrostOf = null
        filmFrost = withContext(Dispatchers.Default) {
            val src = start.asAndroidBitmap()
            val quarter = Bitmap.createScaledBitmap(src, src.width / 4, src.height / 4, true)
            Images.frost(Bitmap.createScaledBitmap(quarter, 16, 9, true))
        }.asImageBitmap()
    }

    fun dropFilmFrost() {
        filmFrost = null
        filmFrostOf = null
    }

    private val clipGlassDir by lazy { File(app.filesDir, "clip-glass").apply { mkdirs() } }
    private val clipGlassMade = mutableSetOf<String>()

    /**
     * The grid's glass while the aerial wallpaper shows [clip][showClipGlass]: one for each film,
     * made once from the first frame taken of it ([keepClipGlass]) and kept on disk, so the grid
     * comes in on the same glass wherever the film stopped, and a film met again has it at once
     * (issue #727: a glass made where the film stopped came in seconds late, or changed in sight).
     */
    var clipGlass by mutableStateOf<Pair<String, ImageBitmap>?>(null); private set

    /** Shows [clip]'s glass if it has one: from memory, else from disk. */
    suspend fun showClipGlass(clip: String?) {
        if (clip == null || clipGlass?.first == clip) return
        val file = File(clipGlassDir, "$clip.png")
        val bmp = withContext(Dispatchers.IO) { if (file.exists()) BitmapFactory.decodeFile(file.path) else null }
        if (bmp != null) clipGlass = clip to bmp.asImageBitmap()
    }

    /** [frame], a small frame of [clip], becomes its glass unless it has one already. */
    suspend fun keepClipGlass(clip: String, frame: Bitmap, showing: () -> String?) {
        if (clip in clipGlassMade) return
        clipGlassMade += clip
        val file = File(clipGlassDir, "$clip.png")
        val bmp = withContext(Dispatchers.IO) {
            if (file.exists()) return@withContext BitmapFactory.decodeFile(file.path)
            val started = System.nanoTime()
            val frost = Images.frost(frame)
            DiagLog.i("clip glass made in ${(System.nanoTime() - started) / 1_000_000} ms")
            runCatching { file.outputStream().use { frost.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                .onFailure { Log.w(TAG, "could not keep the clip's glass", it) }
            frost
        } ?: return
        if (showing() == clip) clipGlass = clip to bmp.asImageBitmap()
    }

    /** Puts back the glass from before [useLiveFrost] when the exact frame could not be had. */
    fun restoreFrost(before: ImageBitmap?) {
        if (selectedId == LIVE && before != null) frosted = before
    }

    private fun rebuildList() {
        val listed = readDailyIndex()
        val kept = readFavourites().filter { f -> listed.none { it.first == f.first } }
        val deletedDaily = prefs.getStringSet("library_deleted_daily", emptySet()).orEmpty()
        val daily = (kept + listed).filter { it.first !in deletedDaily }
            .map { Wallpaper("daily:${it.first}", WallpaperKind.Daily, it.second, it.third) }
        val zh = Locale.getDefault().language == "zh"
        // 橙龙定制：原版自带的纯色/渐变壁纸一律不再列出（用户只要每日精选和自己的照片）
        val builtins = emptyList<Wallpaper>()
        val photos = (photoDir.listFiles { f -> f.extension.lowercase() in setOf("jpg", "gif") } ?: emptyArray())
            .sortedByDescending { it.lastModified() }
            .map { Wallpaper("photo:${it.nameWithoutExtension}", WallpaperKind.Photo, if (zh) "我的照片" else "My Photo") }
        val auto = Wallpaper(AUTO, WallpaperKind.Auto, if (zh) "跟随 App" else "Follow App")
        // 锦鲤池塘排在「跟随 App」前面：它自己就是一张动态壁纸，不吃别人的底。
        val pond = Wallpaper(POND, WallpaperKind.Pond, if (zh) "锦鲤池塘" else "Koi Pond")
        val catfish = Wallpaper(CATFISH, WallpaperKind.Catfish, if (zh) "小猫钓鱼" else "Cat Fishing")
        // 橙龙定制：航拍壁纸已整体去掉（户主 2026-12-03：没用，不要了），不再列出。
        // All of them in turn, then each on its own (#762); the pickers show the first only for two or more.
        val films = ScreensaverVideos.all(app)
        val videos = if (films.isEmpty()) emptyList() else
            listOf(Wallpaper(VIDEOS, WallpaperKind.Video, if (zh) "我的视频 · 轮播" else "My Videos, In Turn")) +
                films.map { Wallpaper(VIDEO_PREFIX + it.id, WallpaperKind.Video, it.name.substringBeforeLast('.').ifBlank { it.name }) }
        val inputs = sources.map { (id, name) -> Wallpaper(SOURCE_PREFIX + id, WallpaperKind.Source, name) }
        items = videos + daily + builtins + photos + pond + catfish + auto + inputs
    }

    // ---- daily photos ----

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
                    val keptNames = favouriteDates().map { "$it.jpg" }.toSet()
                    dailyDir.listFiles { f -> f.extension == "jpg" && f.name !in keptNames }?.forEach { it.delete() }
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
                // GIF 是动图，不能像照片那样解码成 JPEG：原样保存，渲染时由 Coil 播动画。
                val head = ByteArray(6)
                val isGif = tmp.inputStream().use { it.read(head) } >= 3 && String(head, 0, 3, Charsets.US_ASCII) == "GIF"
                if (isGif) {
                    val name = System.currentTimeMillis().toString(36)
                    File(photoDir, "$name.gif").outputStream().use { out -> tmp.inputStream().use { it.copyTo(out) } }
                    return@withContext "photo:$name"
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.path, bounds)
                if (bounds.outWidth <= 0) return@withContext null
                // Stored upright: the JPEG written below keeps no EXIF, so the turn is applied now.
                val orientation = Images.exifOrientation(tmp)
                val wide = if (Images.quarterTurn(orientation)) bounds.outHeight else bounds.outWidth
                var sample = 1
                while (wide / (sample * 2) >= 2560) sample *= 2
                val decoded = BitmapFactory.decodeFile(tmp.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@withContext null
                val bmp = Images.upright(decoded, orientation)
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

    /** Remove a concrete daily card from the library without breaking the daily download index. */
    fun deleteDaily(id: String) {
        val wp = items.firstOrNull { it.id == id && it.kind == WallpaperKind.Daily } ?: return
        if (id == LATEST_DAILY) return
        if (isFavourite(id)) toggleFavourite(wp)
        val deleted = prefs.getStringSet("library_deleted_daily", emptySet()).orEmpty().toMutableSet()
        deleted.add(id.removePrefix("daily:"))
        prefs.edit { putStringSet("library_deleted_daily", deleted) }
        synchronized(thumbs) { thumbs.remove(id) }
        rebuildList()
        if (selectedId == id) select(LATEST_DAILY)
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
