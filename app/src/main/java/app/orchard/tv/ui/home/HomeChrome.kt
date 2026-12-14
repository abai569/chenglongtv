package app.orchard.tv.ui.home

import app.orchard.tv.ui.components.addSmoothRectWithTopTrough
import app.orchard.tv.ui.components.waveMask
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import android.graphics.PorterDuff
import android.graphics.Matrix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import android.app.ActivityManager
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.orchard.tv.ui.components.smoothBorder
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.TextUnit
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.orchard.tv.R
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.wallpaper.Images
import app.orchard.tv.system.NetKind
import app.orchard.tv.system.NetworkStatus
import app.orchard.tv.ui.components.Dissolve
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.frozen
import app.orchard.tv.ui.components.glassEdge
import app.orchard.tv.ui.components.rememberFrostSwap
import app.orchard.tv.ui.components.smoothMask
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.wallpaper.Wallpapers
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.ui.components.diagLayer
import app.orchard.tv.weather.Weather
import app.orchard.tv.weather.WeatherKind
import app.orchard.tv.weather.WeatherNow
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Tick on the minute and refresh immediately after waking or a system clock correction. */
@Composable
fun rememberNow(): State<LocalDateTime> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now = remember { mutableStateOf(LocalDateTime.now()) }
    DisposableEffect(context, lifecycle) {
        fun refresh() { now.value = LocalDateTime.now() }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        var registered = false
        fun stop() {
            if (registered) {
                context.unregisterReceiver(receiver)
                registered = false
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                    registered = true
                    refresh()
                }
                Lifecycle.Event.ON_RESUME -> refresh()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        // A minute-long coroutine delay survives standby with its old value on Hisense VIDAA.
        // Adding the observer also dispatches ON_START/ON_RESUME if already in the foreground.
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            stop()
        }
    }
    return now
}

@Composable
fun timeText(now: LocalDateTime): String {
    val context = LocalContext.current
    // 24-hour unless the owner chose 12-hour. With the setting unset, Android falls back to the
    // locale, and zh_CN means 12-hour, which TV clocks here never show (TCL 65S515D, issue #15).
    val twelve = runCatching { android.provider.Settings.System.getString(context.contentResolver, android.provider.Settings.System.TIME_12_24) }.getOrNull() == "12"
    val pattern = if (twelve) "h:mm" else "H:mm"
    return now.format(DateTimeFormatter.ofPattern(pattern))
}

@Composable
fun dateText(now: LocalDateTime): String {
    val locale = Locale.getDefault()
    // zh's best pattern runs the weekday into the date ("M月d日EEEE"); a space keeps them apart.
    val pattern = remember(locale) {
        DateFormat.getBestDateTimePattern(locale, "MMMMdEEEE")
            .replace(Regex("(?<=[^\\s,，'])EEEE"), " EEEE")
            .replace(Regex("EEEE(?=[^\\s,，'])"), "EEEE ")
    }
    // Android's SimpleDateFormat (ICU), not java.time: through desugaring, java.time gave the month
    // its stand-alone form, "23 октябрь" in Russian where a date needs "23 октября".
    val millis = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return SimpleDateFormat(pattern, locale).format(Date(millis))
}

/**
 * The home background, in two states as on tvOS 26. Focus in the top row: the picture itself, with
 * a plate of Liquid Glass under the row ([plate], in px at scroll 0). Focus down in the grid: the
 * whole screen turns to the plate's glass, the picture frosted and milky, not darkened (issue
 * #727: a darkened picture read as another background), so the plate spreads into it.
 *
 * Everything follows [scroll] (the grid's scroll, [collapse] being where the grid has fully come
 * in), so the change is exactly as fast as the movement that causes it. Nothing is blurred live:
 * the plate shows the part of a frosted copy baked small ahead of time (Images.frost) that lies
 * under it, stretched over the screen through a shader; the grid draws that same small glass
 * stretched. At rest a frame is one full-screen draw (plus the plate in the top row); both
 * pictures are drawn only through the middle of the scroll, since each frame that draws both costs
 * a second full-screen fill (Xiaomi MiTV-MFTR0: 90th percentile 20 -> 30 ms when the crossfade
 * ran end to end). Not the sharp picture dimmed by a colour filter instead: stretching the
 * full-size picture each frame made scrolling slower (MFTR0: median 40 -> 65 ms).
 */
@Composable
fun HomeBackground(
    backdrop: ImageBitmap?,
    frosted: ImageBitmap?,
    plate: Rect?,
    scroll: () -> Float,
    collapse: Float,
    /** Focused tile's offset from the row centre, -1..1; read at draw time, never recomposed per tile. */
    dockIconCx: () -> Float = { 0f },
    dockIconW: Float = 0f,
    dockWave: Boolean = false,
    /** How far the aerial wallpaper's film shows through (LiveWallpaper): picture and plate give way to it. */
    cover: () -> Float = { 0f },
    /**
     * Shade what shows through as a picture is shaded: an input's picture, which cannot be shaded
     * ahead. A film is not shaded, moving or stopped, nor is its picture (Wallpapers): shaded, the
     * aerials looked grey, and the screensaver carrying the film on was shaded twice (the owner,
     * Xiaomi MiTV-MFTR0).
     */
    shadeMoving: Boolean = false,
    /**
     * How far the film is stopped (0 to 1) with its glass ready ([frosted]) but its frame not yet
     * the picture, which takes a moment more where the frame is decoded again (Xiaomi
     * MiTV-MFTR0). Meanwhile the plate stands over the paused film, so the top row is back on
     * its glass with the rest of Home, the same plate it keeps once the picture is in.
     */
    filmStopped: () -> Float = { 0f },
    /** How far Home has given way to the screensaver carrying its wallpaper on: the plate goes. */
    toSaver: () -> Float = { 0f },
    /**
     * The glass for a moving film (Wallpapers.filmFrost, or [frosted] until it has one): the plate
     * stays over the film on it. Null where the film has none (an input's picture): the plate is
     * the smoke and the lit edge alone.
     */
    filmGlass: ImageBitmap? = null,
    /** The wallpaper's picture unshaded, shown [saverReveal] of the way and [saverPush] into its draw-in. */
    saverImage: ImageBitmap? = null,
    saverReveal: () -> Float = { 0f },
    saverPush: () -> Float = { 0f },
    /** How far Home is lifted on its shelf, apart from [scroll]: the plate goes up with the row, nothing fades. */
    lift: () -> Float = { 0f },
    /** The chosen wallpaper: a new [frosted] of the same one waits for the top row (see Pictures). */
    wallpaper: String? = null,
    /**
     * The film is the aerial wallpaper's, whose glass for where it stopped is ready once
     * [filmStopped]: until then the grid shows [filmGlass], the glass it had while it moved.
     */
    glassAwaitsStop: Boolean = false,
    /** The grid's own glass, where it is not the picture's ([frosted]): the aerial film's (Wallpapers.clipGlass). */
    gridGlass: ImageBitmap? = null,
    /** 选中了视频壁纸（老版叫 videoBackdrop）：视频一旦出画面，壁纸层整层不画。 */
    videoBackdrop: Boolean = false,
    /** Foreground fade used by the boot intro; the wallpaper remains visible below it. */
    foregroundAlpha: () -> Float = { 1f },
    /** 未压暗的原图：滚进网格后直接画它，和 1.3.9 的第二屏一致。 */
    plain: ImageBitmap? = null,
    /** GIF 壁纸：动图由外层 Coil 播，这里不再画静态首帧，只保留底板与压暗。 */
    pictureLayer: Boolean = true,
) {
    val shade = remember { Images.homeShade.asImageBitmap() }
    val foreground = foregroundAlpha()
    Box(Modifier.fillMaxSize()) {
        // Over an input's picture, under the pictures: the shading a picture has.
        if (shadeMoving) Canvas(Modifier.fillMaxSize().diagLayer("shade")) {
            val stopped = maxOf(filmStopped(), cover())
            // Deep in the grid its glass covers everything.
            if (stopped < 0.01f || cover() < 0.01f || scroll() > collapse * 0.7f) return@Canvas
            drawImage(shade, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Low, alpha = stopped)
        }
        if (pictureLayer) Box(Modifier.fillMaxSize().diagLayer("picture")) {
            // A custom video must never inherit an outgoing aerial image from Dissolve's retained content.
            androidx.compose.runtime.key(if (Wallpapers.isVideo()) wallpaper else "picture-wallpaper") {
                Pictures(backdrop, plain, gridGlass ?: frosted, filmGlass.takeIf { glassAwaitsStop }, wallpaper, scroll, collapse, cover, filmStopped, toSaver, videoBackdrop)
            }
        }
        if (saverImage != null) Canvas(Modifier.fillMaxSize()) {
            val a = saverReveal()
            if (a > 0.01f) drawDrawingIn(saverImage, saverPush(), a)
        }
        // 网格态 / 视频壁纸在播时，底板这一层不画
        val hidePlate = scroll() > collapse * 0.5f || (videoBackdrop && cover() > 0.01f)
        if (!hidePlate) Box(Modifier.fillMaxSize().diagLayer("plate")) {
            // Where the film's frames cannot be had (Wallpapers.filmGlassless), the plate is the one
            // over a still picture, of the picture's glass, over the film moving or stopped: the
            // picture is the frame decoded where the film was let go, and the film goes on from it
            // (LiveWallpaper.goOnFromPicture; owner, TCL MT5879, issue #1238).
            // Its glass follows the film where frames of it are decoded in the app while it moves
            // ([filmGlass], every 15 s), so it is not the colours of a shot long gone.
            val still = Wallpapers.filmGlassless && Wallpapers.moves() && (frosted ?: backdrop) != null
            val film = filmGlass.takeUnless { Wallpapers.filmGlassless }
            Plate(if (still) filmGlass ?: frosted ?: backdrop else frosted ?: backdrop, film, film != null, Wallpapers.filmGlassless, plate, scroll, collapse, cover, filmStopped, toSaver, lift, still, foreground, dockIconCx, dockIconW, dockWave)
        }
    }
}

/**
 * The sharp picture and the grid's glass. A new wallpaper fades in over the old, which stays whole
 * beneath it: crossfaded, the screen dimmed half-way through.
 *
 * The glass the grid shows stays while it shows (issue #727): a new [frosted] of the same
 * [wallpaper] (the aerial film stopped somewhere new: the exact frame's glass a few seconds after
 * it stopped) waits until the glass is out of sight, on the top row, where the plate takes it over
 * with its own fade. A film that has just stopped shows [filmGlass], the glass it had moving, until
 * the glass of where it stopped is in, which is mostly that same frame's (LiveWallpaper): holding
 * the grid's glass back meanwhile showed the film sharp as the grid came in, then frosted.
 */
@Composable
private fun Pictures(
    backdrop: ImageBitmap?,
    plain: ImageBitmap?,
    frosted: ImageBitmap?,
    filmGlass: ImageBitmap?,
    wallpaper: String?,
    scroll: () -> Float,
    collapse: Float,
    cover: () -> Float,
    filmStopped: () -> Float,
    toSaver: () -> Float,
    videoBackdrop: Boolean = false,
) {
    // The grid's glass goes as the film carries on into the screensaver, as the apps do: the
    // screensaver over it is see-through, and the film showed frosted under it.
    fun gridGlass(): Float = (((scroll() / collapse).coerceIn(0f, 1f) - 0.3f) / 0.4f).coerceIn(0f, 1f) * (1f - toSaver())
    fun moving(): Boolean = filmGlass != null && cover() > 0.01f && filmStopped() < 0.99f
    var held by remember { mutableStateOf(frosted to wallpaper) }
    LaunchedEffect(frosted, wallpaper) {
        if (wallpaper == held.second) snapshotFlow { gridGlass() < 0.01f || moving() }.first { it }
        held = frosted to wallpaper
    }
    Dissolve(
        targetState = backdrop,
        durationMs = 450,
        easing = Motion.EaseOut,
        modifier = Modifier.fillMaxSize(),
        label = "ambient",
    ) { bmp ->
        // In "Follow App" mode there is no frosted copy: the app's light is small and soft
        // already, so it makes the glass itself, changing with it.
        val own = remember(bmp, frosted == null) { bmp?.takeIf { frosted == null }?.let(::plateTinted) }
        Canvas(Modifier.fillMaxSize()) {
            val film = cover()
            // 网格态：直接画未压暗的原图（1.3.9 的第二屏就是原图，不叠任何遮罩）
            val gridPicture = plain ?: bmp
            if (scroll() > collapse * 0.5f && gridPicture != null && film < 0.01f) {
                drawImage(gridPicture, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Low)
                return@Canvas
            }
            // 老版：选中视频壁纸时，视频一有画面，这一层就整层不画（每一排都如此）
            if (videoBackdrop && film > 0.01f) return@Canvas
            // 网格态：画原图，不叠磨砂
            // On the top row, the film alone through the window: nothing of Compose's full-screen.
            if (!videoBackdrop && film > 0.99f && scroll() < collapse * 0.3f) return@Canvas
            if (bmp == null) {
                drawRect(Color.Black)
                return@Canvas
            }
            val full = IntSize(size.width.roundToInt(), size.height.roundToInt())
            // The sharp picture and the grid's glass cross only through the middle of the
            // scroll; each end is one full-screen draw.
            val g = gridGlass()
            if (g < 0.99f && film < 0.99f) drawImage(bmp, dstSize = full, filterQuality = FilterQuality.Low, alpha = 1f - film)
            if (own != null && g > 0.01f) drawImage(own, dstSize = full, filterQuality = FilterQuality.Low, alpha = g)
        }
    }
    // The glass of the chosen wallpaper: a new wallpaper fades in, a new glass of the same one is
    // put in only where it does not show.
    AnimatedContent(
        targetState = held,
        contentKey = { it.second },
        transitionSpec = {
            (fadeIn(tween(450, easing = Motion.EaseOut)) togetherWith ExitTransition.KeepUntilTransitionsFinished).using(null)
        },
        modifier = Modifier.fillMaxSize(),
        label = "glass",
    ) { (frost, _) ->
        val glass = remember(frost) { frost?.let(::plateTinted) }
        val moved = remember(filmGlass) { filmGlass?.let(::plateTinted) }
        Canvas(Modifier.fillMaxSize()) {
            // 户主要求：网格态不叠任何遮罩（图片壁纸、视频壁纸都一样）
            if (scroll() > collapse * 0.5f) return@Canvas
            if (videoBackdrop) return@Canvas
            val g = gridGlass()
            if (g < 0.01f) return@Canvas
            val src = (if (moving()) moved else null) ?: glass ?: return@Canvas
            drawImage(src, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Low, alpha = g)
        }
    }
}

/**
 * The plate under the top row, one layer over whatever is behind it: the picture, or the film
 * once stopped. It gives way only to a moving film, so the swap from the paused film to its
 * picture leaves it as it is. A new glass fades in over the old one, which stays whole beneath
 * it: two plates fading against each other let what is behind show through halfway.
 *
 * Under it, while a film moves, the film's plate ([film]): a film under the window cannot be
 * blurred, so a small key frame of it, frosted, a few seconds old (LiveWallpaper), lies
 * [FILM_FROST] of the way over the film, and a smoke tint and the lit edge over both. The film
 * shows through moving, so the frame's lag reads as the glass's softness. With no [film] (an
 * input's picture) only the smoke and the edge. Drawn only as the plate
 * moves or a new frame fades in, every [GLASS_EVERY_MS]: the film plays with Compose all but still.
 */
@Composable
private fun Plate(glass: ImageBitmap?, film: ImageBitmap?, filmPlate: Boolean, deepSmoke: Boolean, plate: Rect?, scroll: () -> Float, collapse: Float, cover: () -> Float, filmStopped: () -> Float, toSaver: () -> Float, lift: () -> Float, stillOverFilm: Boolean = false, foreground: Float = 1f, dockIconCx: () -> Float = { 0f }, dockIconW: Float = 0f, dockWave: Boolean = false) {
    var shown by remember { mutableStateOf(glass) }
    var under by remember { mutableStateOf<ImageBitmap?>(null) }
    val swap = remember { Animatable(1f) }
    fun visibility(): Float {
        val rest = 1f - smooth(((scroll() / collapse).coerceIn(0f, 1f) / 0.55f).coerceIn(0f, 1f))
        // [stillOverFilm]: the still plate over the film too, moving or not.
        return rest * (if (stillOverFilm) 1f else 1f - cover() * (1f - filmStopped())) * (1f - toSaver())
    }
    LaunchedEffect(glass) {
        if (glass === shown) return@LaunchedEffect
        // Not on screen (a moving film, or the grid): the new glass simply takes over. Faded in
        // over the old one, a plate appearing for a stopped film would flash the last film's colours.
        if (visibility() < 0.05f) {
            shown = glass
            under = null
            swap.snapTo(1f)
            return@LaunchedEffect
        }
        under = shown.takeIf { swap.value > 0.5f } ?: under
        shown = glass
        swap.snapTo(0f)
        swap.animateTo(1f, tween(450, easing = Motion.EaseOut))
        under = null
    }
    // Each glass and each new frame is baked off the main thread. Baked while drawing, the film's
    // frames held up a frame every few seconds (Xiaomi MiTV-MFTR0: frames of 50-70 ms), and the
    // glass of a film that had just stopped took the main thread for about 37 ms of a menu's
    // opening. A glass not baked yet is not drawn; until then the one before it stays.
    val density = LocalDensity.current
    // Read here so the plate is baked again when 大圆弧 / 小圆弧 changes.
    val corner = PlateCorner
    var screen by remember { mutableStateOf(Size.Zero) }
    suspend fun baked(glass: ImageBitmap?, edge: Boolean = true): ImageBitmap? {
        // A film's plate is never the still glass (below): nothing to bake.
        if (glass == null || plate == null || screen == Size.Zero || filmPlate) return null
        val size = screen
        return withContext(Dispatchers.Default) {
            bakePlate(plateTinted(glass), size, plate, with(density) { corner.toPx() },
                if (edge) with(density) { 1.2.dp.toPx() } else 0f, edge = edge)
        }
    }
    // Keep the last baked plate while a new one is baking. produceState(null, ...) dropped the
    // old glass the moment [plate] changed (switching catfish/pond/dock geometry), so the dock
    // lost its plate until the bake finished. Old glass stretched into the new rect beats no plate.
    var top by remember { mutableStateOf<ImageBitmap?>(null) }
    var bottom by remember { mutableStateOf<ImageBitmap?>(null) }
    // Wave mode: an edge-less pair. The single border stroke is then drawn on top, so there is
    // only ONE outline instead of a baked rim plus a drawn one (which left a visible seam).
    var topBare by remember { mutableStateOf<ImageBitmap?>(null) }
    var bottomBare by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(shown, plate, screen, corner) {
        baked(shown)?.let { top = it }
        topBare = baked(shown, edge = false)
    }
    LaunchedEffect(under, plate, screen, corner) {
        bottom = if (under == null) null else baked(under)
        bottomBare = if (under == null) null else baked(under, edge = false)
    }
    var filmTop by remember { mutableStateOf<ImageBitmap?>(null) }
    var filmBottom by remember { mutableStateOf<ImageBitmap?>(null) }
    var smoke by remember { mutableStateOf<ImageBitmap?>(null) }
    val filmSwap = remember { Animatable(1f) }
    LaunchedEffect(plate, screen, deepSmoke, corner) {
        if (plate == null || screen == Size.Zero) return@LaunchedEffect
        smoke = withContext(Dispatchers.Default) { bakePlate(smokeGlass(if (deepSmoke) FILM_SMOKE_ALONE else FILM_SMOKE), screen, plate, with(density) { corner.toPx() }, with(density) { 1.2.dp.toPx() }) }
    }
    LaunchedEffect(film, plate, screen, corner) {
        if (film == null || plate == null || screen == Size.Zero) {
            filmTop = null
            filmBottom = null
            return@LaunchedEffect
        }
        val baked = withContext(Dispatchers.Default) { bakePlate(plateTinted(film), screen, plate, with(density) { corner.toPx() }, 0f, edge = false) }
        // Not on screen: the new frame simply takes over.
        if (filmTop == null || cover() < 0.01f) {
            filmTop = baked
            filmBottom = null
            filmSwap.snapTo(1f)
            return@LaunchedEffect
        }
        filmBottom = filmTop.takeIf { filmSwap.value > 0.5f } ?: filmBottom
        filmTop = baked
        filmSwap.snapTo(0f)
        filmSwap.animateTo(1f, tween(FILM_SWAP_MS, easing = Motion.EaseOut))
        filmBottom = null
    }
    val frostPaint = remember { androidx.compose.ui.graphics.Paint() }

    Canvas(Modifier.fillMaxSize().onSizeChanged { screen = Size(it.width.toFloat(), it.height.toFloat()) }) {
        if (plate == null) return@Canvas
        // Focus cue is drawn on this layer only: no re-bake, no per-tile dockScale, no relayout.
        // A film's plate stays the film's, moving or stopped: switched to the still glass as the
        // film stopped (a menu, Control Center, the grid), it turned from see-through to frosted
        // all over, another colour (the owner, Xiaomi MiTV-MFTR0).
        // 橙龙定制：底板透明度三档在这里生效（画底板位图用的就是 alpha）
        val alpha = if (filmPlate) 0f else visibility() * app.orchard.tv.settings.AerialSettings.plateFactor * foreground
        // The film's plate, while the film shows and the plate over a picture does not hide it.
        // With no frame to frost (an input's picture, which cannot be copied) it is the smoke and
        // the lit edge alone, so the top row keeps a plate over anything.
        // 橙龙定制：底板透明度三档
        val base = (1f - smooth(((scroll() / collapse).coerceIn(0f, 1f) / 0.55f).coerceIn(0f, 1f))) * (1f - toSaver()) * app.orchard.tv.settings.AerialSettings.plateFactor * foreground
        val frame = filmTop
        val edge = smoke
        if (!stillOverFilm && edge != null && (filmPlate || cover() > 0.01f) && alpha < 0.99f && base > 0.01f) {
            val p = (scroll() / collapse).coerceIn(0f, 1f)
            val r = plate.translate(0f, -scroll() - lift()).inflate(PlateSwell.toPx() * smooth((p / 0.55f).coerceIn(0f, 1f)))
            val t = filmSwap.value
            val under = filmBottom
            // The old frame whole under the new, both in one layer laid over the film at FILM_FROST.
            if (frame != null && t < 1f && under != null) {
                frostPaint.alpha = FILM_FROST * base
                drawContext.canvas.saveLayer(r, frostPaint)
                drawBaked(under, r, 1f)
                drawBaked(frame, r, t)
                drawContext.canvas.restore()
            } else if (frame != null) {
                drawBaked(frame, r, FILM_FROST * base)
            }
            drawBaked(edge, r, base)
        }

        // The plate rides with its row and dissolves into the frosted background: it fades
        // over the first half of the scroll, swelling a little as if lifting off, and settles
        // back the same way when focus returns to the top row. Kept small on purpose: the
        // whole screen shrinking back into the plate read as too much.
        val p = (scroll() / collapse).coerceIn(0f, 1f)
        val rest = 1f - smooth((p / 0.55f).coerceIn(0f, 1f))
        if (alpha < 0.01f) return@Canvas
        val grow = PlateSwell.toPx() * (1f - rest)
        val r = plate.translate(0f, -scroll() - lift()).inflate(grow)
        val t = swap.value
        val waveOn = dockWave && alpha > 0.01f
        // Wave mode draws edge-less baked glass + ONE stroke, so both share the same outline.
        val below = (if (waveOn) bottomBare else bottom).takeIf { under != null }
        val above = if (waveOn) topBare else top
        // 橙龙定制：液态玻璃底板（照 Halo 3.5）。磨砂玻璃是整块烘好的磨砂图，画成全不透明；
        // 液态玻璃只留一层几乎全透的薄雾，再在外沿画一圈细白高光，观感是「一层玻璃」而不是「一块板」。
        val liquid = app.orchard.tv.settings.AerialSettings.liquidPlate
        val glass = if (liquid) alpha * LIQUID_PLATE_ALPHA else alpha

        // Dock wave geometry, computed once and shared by the fill mask and the outline stroke:
        // top outline dips into a trough above the focused icon. Both use the SAME continuous-corner
        // curve (SmoothCorner), so fill and stroke line up with no seam.
        val l = r.left
        val topY = r.top
        val rr = r.right
        val b = r.bottom
        val stretch = if (plate != null && plate.width > 0f) r.width / plate.width else 1f
        val wRadius = corner.toPx() * stretch
        val cr = wRadius.coerceAtLeast(0f).coerceAtMost((rr - l) / 2f).coerceAtMost((b - topY) / 2f)
        // Focused icon's real centre (px), from HomeScreen — accurate even at the first/last tile.
        val cx = dockIconCx().coerceIn(l + cr, rr - cr)
        val halfW = (dockIconW * 0.4f).coerceAtMost((rr - l) / 2f)
        val troughL = (cx - halfW).coerceAtLeast(l + cr)
        val troughR = (cx + halfW).coerceAtMost(rr - cr)
        val depth = 8.dp.toPx()
        val platePath = if (waveOn) {
            androidx.compose.ui.graphics.Path().apply {
                addSmoothRectWithTopTrough(
                    androidx.compose.ui.geometry.Rect(l, topY, rr, b), wRadius, troughL, troughR, depth,
                )
            }
        } else null

        // Wave fill: cut the bare plate with an ANTIALIASED mask (drawPath + AA baked to a bitmap),
        // so the trough shows wallpaper and the arcs stay smooth. clipPath would hard-cut to pixel
        // steps. The mask is cached by (size, radius, trough), so no per-frame re-bake.
        if (platePath != null) {
            val mw = r.width.roundToInt().coerceAtLeast(1)
            val mh = r.height.roundToInt().coerceAtLeast(1)
            val mask = waveMask(
                mw, mh, wRadius,
                troughL - l, troughR - l, depth,
            ).asImageBitmap()
            drawContext.canvas.saveLayer(
                androidx.compose.ui.geometry.Rect(l, topY, rr, b),
                androidx.compose.ui.graphics.Paint(),
            )
            if (t < 1f) below?.let { drawBaked(it, r, glass) }
            above?.let { drawBaked(it, r, if (below != null) glass * t else glass) }
            drawImage(
                mask,
                dstOffset = IntOffset(l.roundToInt(), topY.roundToInt()),
                dstSize = IntSize(mw, mh),
                blendMode = BlendMode.DstIn,
            )
            drawContext.canvas.restore()
        } else {
            if (t < 1f) below?.let { drawBaked(it, r, glass) }
            above?.let { drawBaked(it, r, if (below != null) glass * t else glass) }
        }
        if (liquid || platePath != null) {
            // 描边整条落在底板里面：以前压在 r 的边界上，一半画到底板外面，和磨砂底板、
            // 和控制中心面板的边线都对不齐。按半个线宽内缩，圆角一起收。
            if (platePath != null) {
                // 跟底板自带边同一支笔：横向渐变白 0.55→0.10→0.06→0.30、宽 1.2dp、圆角 corner。
                // 除凹谷段外整圈与底板边精确重合，看不出两圈；只有焦点处那条边是波浪。
                val waveBrush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f * alpha),
                        Color.White.copy(alpha = 0.10f * alpha),
                        Color.White.copy(alpha = 0.06f * alpha),
                        Color.White.copy(alpha = 0.30f * alpha),
                    ),
                    startX = r.left, endX = r.right,
                )
                // 不套 clipPath——Canvas.clipPath 硬裁切无抗锯齿，弧线会变像素台阶。直接
                // drawPath 走 Paint 抗锯齿，弧线和凹谷都丝滑。
                drawPath(platePath, waveBrush, style = Stroke(width = 1.2.dp.toPx()))
            } else {
                val rim = 1.4.dp.toPx()
                val inset = rim / 2f
                drawRoundRect(
                    Color.White.copy(alpha = LIQUID_PLATE_RIM * alpha),
                    androidx.compose.ui.geometry.Offset(r.left + inset, r.top + inset),
                    androidx.compose.ui.geometry.Size(r.width - rim, r.height - rim),
                    CornerRadius((corner.toPx() - inset).coerceAtLeast(0f)),
                    style = Stroke(width = rim),
                )
            }
        }
    }
}

/** 液态玻璃底板：磨砂图压到这么淡，剩下的靠那圈描边立起来（Halo 3.5 用的就是 0.16 / 0.19）。 */
private const val LIQUID_PLATE_ALPHA = 0.16f
private const val LIQUID_PLATE_RIM = 0.19f

/** A plate baked at its resting place, drawn stretched to [at]. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBaked(image: ImageBitmap, at: Rect, alpha: Float) = drawImage(
    image,
    dstOffset = IntOffset(at.left.roundToInt(), at.top.roundToInt()),
    dstSize = IntSize(at.width.roundToInt(), at.height.roundToInt()),
    alpha = alpha,
    filterQuality = FilterQuality.Low,
)

private fun smooth(x: Float) = x * x * (3f - 2f * x)

/** The film plate's tint over the film and its frosted frame, as one pixel the plate stretches. */
private fun smokeGlass(color: Int): ImageBitmap =
    android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        .apply { eraseColor(color) }.asImageBitmap()

/** How much of the film plate is its frosted key frame; the rest is the film itself, moving. */
private const val FILM_FROST = 0.55f

/**
 * The film plate's smoke: a little black, so the tiles keep their contrast over a bright film.
 * Deeper since the film is not shaded (18% before): the shade had darkened the film under it too.
 */
private val FILM_SMOKE = android.graphics.Color.argb(72, 0, 0, 0)

/**
 * With no frosted frame under it (Wallpapers.filmGlassless): a milky white veil, not smoke. Black
 * (40%) made the plate a dark slab over the film, nothing like glass (the owner, TCL MT5879,
 * 2026-11-01). White lifts it as glass lit from within, as Tigris and CleanTV do with no blur; the
 * lit edge does the rest. The plate with a frosted frame (FILM_SMOKE) the owner keeps as it is.
 */
private val FILM_SMOKE_ALONE = android.graphics.Color.argb(38, 255, 255, 255)

/** A new key frame fades in over the last: slow, as the glass is soft, and seldom (GLASS_EVERY_MS). */
private const val FILM_SWAP_MS = 700

/** The Liquid Glass plate under the top row: how far it reaches past the tiles, and its corners. */
val PlatePadH = 26.dp
val PlatePadV = 20.dp
/** The top row's plate: the big arc (42dp) or, with 小圆弧, the small one (28dp). */
internal val PlateCorner: Dp get() = if (AerialSettings.compactDockCorners) 28.dp else 42.dp

/** Panels' background (PanelBackdrop): the frosted picture under this much black. */
private const val GRID_SHADE = 0.55f

/** How much the plate swells as it dissolves into the grid's background. */
private val PlateSwell = 14.dp

/** The plate's tint: the frosted picture a little darker, lifted with white, so it reads as milky glass. */
private val PlateTint = floatArrayOf(
    0.8f, 0f, 0f, 0f, 30f,
    0f, 0.8f, 0f, 0f, 30f,
    0f, 0f, 0.8f, 0f, 30f,
    0f, 0f, 0f, 1f, 0f,
)

/** The glass picture with the plate's tint applied ahead of time, so the plate is one plain draw. */
private fun plateTinted(src: ImageBitmap): ImageBitmap {
    val out = src.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, true)
    val paint = android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(PlateTint) }
    android.graphics.Canvas(out).drawBitmap(src.asAndroidBitmap(), 0f, 0f, paint)
    return out.frozen().asImageBitmap()
}

/**
 * The part of [glass] (stretched over [screen]) under [plate], cut to the plate's outline, with its
 * lit edge: glass, continuous outline and lit edge baked into one picture at the plate's resting
 * place and size, stretched as it swells and riding up with its row as it fades. The GPU draws one
 * image. Composing them in shaders while drawing (1.27) came out solid white on older GPUs (Xiaomi
 * MiTV-ASTP0, Android 9, Mali-G31, issue #183; a HuiQu projector, #181) and drawn apart they cost
 * 3 ms more a frame than the plain rounded plate.
 */
private fun bakePlate(glass: ImageBitmap, screen: Size, plate: Rect, radius: Float, rim: Float, edge: Boolean = true): ImageBitmap {
    val w = plate.width.roundToInt().coerceAtLeast(1)
    val h = plate.height.roundToInt().coerceAtLeast(1)
    val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    canvas.drawBitmap(
        glass.asAndroidBitmap(),
        Matrix().apply { setScale(screen.width / glass.width, screen.height / glass.height); postTranslate(-plate.left, -plate.top) },
        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
    )
    canvas.drawBitmap(smoothMask(w, h, radius), 0f, 0f, android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
    if (edge) canvas.drawBitmap(glassEdge(w, h, radius, rim).asAndroidBitmap(), 0f, 0f, null)
    return out.frozen().asImageBitmap()
}

/**
 * What Home shows behind panels. Folders and Hidden Apps open on Home frosted, as on tvOS: the
 * grid's frosted background fading over it [frost] of the way, one full-screen draw of a small
 * picture (in "Follow App" mode, which has none, a dark veil). Control Center keeps Home sharp
 * under a dark [veil], its own panel the glass (1.41 frosted all of Home behind it too, which
 * owners took for everything gone blurry).
 */
@Composable
fun PanelBackdrop(frosted: ImageBitmap?, frost: () -> Float, veil: () -> Float) {
    val (shown, under, swap) = rememberFrostSwap(frosted)
    val dark = remember(shown) { shown?.let { darkened(it, GRID_SHADE) } }
    val darkUnder = remember(under) { under?.let { darkened(it, GRID_SHADE) } }
    Canvas(Modifier.fillMaxSize()) {
        val f = frost()
        if (f >= 0.01f) {
            val full = IntSize(size.width.roundToInt(), size.height.roundToInt())
            val t = swap()
            if (dark == null) drawRect(Color.Black, alpha = 0.55f * f)
            else if (darkUnder != null && t < 1f) {
                drawImage(darkUnder, dstSize = full, filterQuality = FilterQuality.Low, alpha = f)
                drawImage(dark, dstSize = full, filterQuality = FilterQuality.Low, alpha = f * t)
            } else drawImage(dark, dstSize = full, filterQuality = FilterQuality.Low, alpha = f)
        }
        val v = veil()
        if (v >= 0.01f) drawRect(Color.Black, alpha = 0.45f * v)
    }
}

/** A small picture darkened ahead of time, so the grid's background costs no tint per frame. */
private fun darkened(src: ImageBitmap, alpha: Float): ImageBitmap {
    val out = src.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, true)
    android.graphics.Canvas(out).drawColor(android.graphics.Color.argb((alpha * 255).roundToInt(), 0, 0, 0))
    return out.asImageBitmap()
}

/**
 * The large clock, as on the lock screen: the date (in Chinese, with the lunar one) over the time
 * in heavy digits, and under it the weather, the city it is for (issue #59) and today's high and
 * low. Left or right, the three lines share one edge, the tiles' edge. Each line's box is its
 * capitals' height ([capBox]), so the gaps between them are the gaps a reader sees. A soft shadow
 * keeps them readable on bright photos. The clock screensaver shows the same.
 */
@Composable
fun ShelfClock(
    now: LocalDateTime,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    /** 时钟放在顶部正中：每一行都居中（照 Halo 的 StackedHomeClock）。 */
    alignCenter: Boolean = false,
    /** How far the time has moved to the screensaver's place ([toSaverClock]); the date and weather go. */
    toSaver: () -> Float = { 0f },
    /** The screensaver is up over Home, carrying this clock: it wanders as the screensaver's does. */
    saving: Boolean = false,
    /** The screensaver is carrying Home's wallpaper on: the date and weather go before the time moves. */
    away: Boolean = false,
) {
    val shadow = Shadow(Color.Black.copy(alpha = 0.28f), Offset(0f, 2f), blurRadius = 18f)
    // The Chinese calendar's date and the weather's details in white too, only lighter in weight:
    // dimmed, they faded into an unshaded film (the owner, Xiaomi MiTV-MFTR0).
    val second = SpanStyle(fontWeight = FontWeight.W500)
    // Gone in the first 400 ms, while the time has barely set off (its 2 s ease-in-out). Fading
    // along its progress (1.52), they were still there as the time rose through the date, and over
    // a moving film, at 8-10 frames a second on Xiaomi MiTV-MFTR0, they read as cut away in steps.
    // Back on Home they return once the time is nearly in place (CLOCK_BACK_MS), as they went.
    val reduced = LocalReducedMotion.current
    val asideGone by animateFloatAsState(
        if (away) 1f else 0f,
        if (reduced) snap() else if (away) tween(400, easing = Motion.EaseOut) else tween(400, delayMillis = CLOCK_BACK_MS * 7 / 10, easing = Motion.EaseOut),
        label = "clock-aside",
    )
    val aside = Modifier.graphicsLayer {
        alpha = 1f - asideGone
        // No offscreen buffer: it would be the line's capBox, and while the line faded the Chinese,
        // the icon and the shadow above and below it were cut off, the whole line springing open
        // as the fade ended (the owner, Xiaomi MiTV-MFTR0).
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
    // 橙龙定制：按 Halo TV 的层次重排——问候 → 时间 → 日期 → 农历 → 天气 → 运存，
    // 时间用细体（W300）撑字号，日期移到时间下方并跟时间同一侧对齐，农历单独一行；
    // 左/中/右三档各自整块对齐，中间档每一行都居中（照 Halo 的 StackedHomeClock）。
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = if (alignCenter) Alignment.CenterHorizontally else if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        // 屏保期间（时钟以屏保身份挂着时）不出问候语：户主要求照片屏保上没有问候。
        if (!saving) greetingLine(now)?.let { line: String ->
            BasicText(
                line,
                style = Type.ClockDetail.copy(
                    shadow = shadow, fontWeight = FontWeight.W500,
                    fontSize = 15.sp, letterSpacing = 0.18.em,
                    color = Color.White.copy(alpha = 0.92f),
                ),
            )
            Spacer(Modifier.height(4.dp))
        }
        // 户主反馈：104sp 的 24 小时数字压得太大，跟下面 16sp 的日期不成比例；
        // 收到 76sp 细体，数字与日期的比例接近 Halo 的 54/16。
        val timeSize = 76.sp
        BasicText(
            timeText(now),
            style = Type.Clock.copy(shadow = shadow, fontWeight = FontWeight.W300, fontSize = timeSize),
            modifier = Modifier.padding(top = 8.dp)
                .toSaverClock(toSaver, timeSize, 0.dp)
                .capBox(timeSize),
        )
        // 农历并到阳历后面同一行，用小一号的浅色字（原先它自己占一行）。
        val lunar = if (Locale.getDefault().language == "zh") Lunar.text(now.toLocalDate()) else null
        BasicText(
            buildAnnotatedString {
                append(dateText(now))
                if (lunar != null) {
                    withStyle(SpanStyle(fontSize = 12.sp, color = Color.White.copy(alpha = 0.90f))) {
                        append("  $lunar")
                    }
                }
            },
            style = Type.ClockDate.copy(
                shadow = shadow, fontWeight = FontWeight.W400,
                fontSize = 16.sp, letterSpacing = 0.10.em,
            ),
            modifier = aside.padding(top = 8.dp).capBox(Type.ClockDate.fontSize),
        )
        val weather = Weather.now
        if (AerialSettings.showWeather && weather == null) {
            BasicText(
                stringResource(R.string.weather_unavailable),
                style = Type.ClockDetail.copy(shadow = shadow),
                modifier = aside.padding(top = 10.dp),
            )
        }
        weather?.takeIf { AerialSettings.showWeather }?.let { w ->
            val place = Weather.place?.takeIf { it.length <= 12 }
            val range = if (w.high != null && w.low != null) stringResource(R.string.weather_high_low, w.high, w.low) else null
            // 三档天气都收在同一列里，间距统一 10dp：简要一行 / 时显两行 / 大号两行。
            when (AerialSettings.weatherStyle) {
                app.orchard.tv.settings.WeatherStyle.Brief -> Row(
                    aside.padding(top = 10.dp).capBox(Type.ClockDetail.fontSize).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (alignCenter) Arrangement.Center else if (alignEnd) Arrangement.End else Arrangement.Start,
                ) {
                    GlyphIcon(glyphFor(w), Color.White, 22.dp, Modifier.padding(end = 7.dp))
                    BasicText(
                        buildAnnotatedString {
                            append("${w.celsius}°")
                            place?.let { withStyle(second) { append("  $it") } }
                        },
                        style = Type.ClockDetail.copy(shadow = shadow, fontSize = 17.sp),
                    )
                }
                app.orchard.tv.settings.WeatherStyle.Big -> Column(
                    aside.padding(top = 10.dp).fillMaxWidth(),
                    horizontalAlignment = if (alignCenter) Alignment.CenterHorizontally else if (alignEnd) Alignment.End else Alignment.Start,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(glyphFor(w), Color.White, 26.dp, Modifier.padding(end = 7.dp))
                        BasicText(
                            "${w.celsius}°",
                            style = Type.ClockDetail.copy(shadow = shadow, fontSize = Type.ClockDetail.fontSize * 1.5f),
                        )
                        range?.let {
                            BasicText(
                                it,
                                style = Type.ClockDetail.copy(shadow = shadow, fontSize = 13.sp),
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    }
                    BasicText(
                        listOfNotNull(place, stringResource(conditionName(w.kind))).joinToString(" · "),
                        style = Type.Caption.copy(shadow = shadow, fontSize = 12.sp, color = Color.White.copy(alpha = 0.90f)),
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                else -> Column(
                    aside.padding(top = 10.dp).fillMaxWidth(),
                    horizontalAlignment = if (alignCenter) Alignment.CenterHorizontally else if (alignEnd) Alignment.End else Alignment.Start,
                ) {
                    if (w.hours.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlyphIcon(glyphFor(w), Color.White, 22.dp, Modifier.padding(end = 7.dp))
                            BasicText(stringResource(R.string.weather_hours_unavailable), style = Type.ClockDetail.copy(shadow = shadow, fontSize = 17.sp))
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (alignCenter) Arrangement.Center else if (alignEnd) Arrangement.End else Arrangement.Start,
                        ) {
                            GlyphIcon(glyphFor(w), Color.White, 22.dp, Modifier.padding(end = 7.dp))
                            BasicText(
                                buildAnnotatedString {
                                    append("${w.celsius}°")
                                    place?.let { withStyle(second) { append("  $it") } }
                                },
                                style = Type.ClockDetail.copy(shadow = shadow, fontSize = 17.sp),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row {
                            w.hours.take(6).forEach { h ->
                                Column(
                                    Modifier.padding(end = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    BasicText("${h.hour}时", style = Type.Caption.copy(shadow = shadow, fontSize = 14.sp, color = Color.White.copy(alpha = 0.96f)))
                                    GlyphIcon(glyphFor(WeatherNow(h.celsius, h.kind, true)), Color.White, 14.dp)
                                    BasicText("${h.celsius}°", style = Type.Caption.copy(shadow = shadow, fontSize = 14.sp, color = Color.White.copy(alpha = 0.96f)))
                                }
                            }
                        }
                    }
                }
            }
        }
        // 天气下面那一行：运存剩余 · 存储剩余（跟 Halo 3.5 一致，桌面设置里可关）。
        // 户主反馈开关不即时生效：像上面的天气一样，在 ShelfClock 自己的作用域里读这个状态再决定要不要放这一行，
        // 不再交给子组件在里面读（子组件的提前 return 在面板开着时不跟着重组）。
        if (AerialSettings.showDeviceCapacity) DeviceCapacityLine(aside.padding(top = 10.dp), shadow)
    }
}

/**
 * 时钟下面的一行系统余量：「运存剩余 1.2 GB · 存储剩余 8.4 GB」。
 * 只在桌面可见时轮询（每 30 秒一次，IO 线程），取 ActivityManager.MemoryInfo 与 StatFs 的可用字节。
 */
@Composable
private fun DeviceCapacityLine(modifier: Modifier = Modifier, shadow: Shadow?) {
    if (!AerialSettings.showDeviceCapacity) return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val values by produceState<Pair<Long, Long>?>(null, context) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                        val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
                        memory.availMem to StatFs(Environment.getDataDirectory().path).availableBytes
                    }.getOrNull()
                }
                delay(30_000)
            }
        }
    }
    values?.let { (memory, storage) ->
        BasicText(
            stringResource(
                R.string.home_device_capacity,
                Formatter.formatShortFileSize(context, memory),
                Formatter.formatShortFileSize(context, storage),
            ),
            style = Type.Caption.copy(shadow = shadow, color = Color.White.copy(alpha = 0.92f)),
            modifier = modifier.capBox(Type.Caption.fontSize),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Inter's cap top below the top of a line of natural height, as a share of the font size. */
private const val CAP_TOP = 0.242f

/** Inter's cap height (and its digits' height), as a share of the font size. */
private const val CAP_HEIGHT = 0.727f

/**
 * Carries Home's time to where the screensaver shows it, top right and at its size, as [progress]
 * goes from 0 to 1: when the screensaver carries on the aerial wallpaper's film, Home's clock
 * becomes the screensaver's rather than one fading out and another in. [fontSize] is the time's
 * size on Home and [capTop] where its digits' cap top lies in this element's box.
 */
private fun Modifier.toSaverClock(progress: () -> Float, fontSize: TextUnit, capTop: Dp, drift: DpOffset = DpOffset.Zero): Modifier = composed {
    // Where Home lays the time out, read before this element's own transform.
    var placed by remember { mutableStateOf<Pair<Rect, Float>?>(null) }
    onGloballyPositioned { placed = it.boundsInRoot() to it.findRootCoordinates().size.width.toFloat() }
        .graphicsLayer {
            val p = progress()
            val (box, rootW) = placed ?: return@graphicsLayer
            if (p <= 0f) return@graphicsLayer
            val s = SaverTimeStyle.fontSize.toPx() / fontSize.toPx()
            val k = 1f + (s - 1f) * p
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = k
            scaleY = k
            val targetCapTop = SaverTimeTop.toPx() + SaverTimeStyle.fontSize.toPx() * CAP_TOP
            // 屏保时间统一在右上角（SaverTime），不再分左右、也不再漂移。
            val targetLeft = rootW - SaverTimeEnd.toPx() - box.width * s
            translationX = p * (targetLeft - box.left)
            translationY = p * (targetCapTop - s * capTop.toPx() - box.top)
            // The screensaver shows no time: Home's goes as the screensaver comes.
            if (!AerialSettings.screensaverClock) alpha = 1f - p
            // Its shadow lies outside the capBox: an offscreen buffer would cut it as it fades.
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
}

/**
 * Lays a line of text out as just its capitals' height, from their top to the baseline, drawn where
 * it was: so a line's box is the ink a reader sees, and lines line up by their tops and baselines.
 * Descenders and accents hang outside the box.
 */
private fun Modifier.capBox(fontSize: TextUnit) = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val baseline = p[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: p.height
    val top = (baseline - fontSize.toPx() * CAP_HEIGHT).roundToInt().coerceAtLeast(0)
    layout(p.width, baseline - top) { p.place(0, -top) }
}

private fun conditionName(kind: WeatherKind): Int = when (kind) {
    WeatherKind.Clear -> R.string.weather_clear
    WeatherKind.PartlyCloudy -> R.string.weather_partly_cloudy
    WeatherKind.Cloudy -> R.string.weather_cloudy
    WeatherKind.Fog -> R.string.weather_fog
    WeatherKind.Rain -> R.string.weather_rain
    WeatherKind.Snow -> R.string.weather_snow
    WeatherKind.Thunder -> R.string.weather_thunder
}

/**
 * The small clock: the time and the weather in one quiet line in the top left, level with the status
 * pill, so the wallpaper keeps the rest of the screen. A soft shadow keeps it readable on photos.
 */
@Composable
fun CornerClock(now: LocalDateTime, modifier: Modifier = Modifier, toSaver: () -> Float = { 0f }, saving: Boolean = false) {
    val dim = Color.White.copy(alpha = 0.92f)
    val shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 8f)
    // 跟右上角控制中心胶囊（ActionPill 29dp）等高，两个在同一行时才齐平。
    Row(modifier.height(29.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            timeText(now), style = Type.SmallClock.copy(fontSize = Type.Title.fontSize, color = dim, shadow = shadow),
            modifier = Modifier.toSaverClock(toSaver, Type.Title.fontSize, Type.Title.fontSize.value.dp * CAP_TOP),
        )
        if (AerialSettings.showWeather) {
            val aside = Modifier.graphicsLayer {
                alpha = 1f - (toSaver() * 2.5f).coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            val weather = Weather.now
            val style = Type.Headline.copy(color = dim, shadow = shadow)
            if (weather == null) {
                BasicText(stringResource(R.string.weather_unavailable), style = style, modifier = aside.padding(start = 12.dp))
            } else {
                GlyphIcon(glyphFor(weather), dim, 18.dp, aside.padding(start = 16.dp, end = 6.dp))
                val place = Weather.place?.takeIf { it.length <= 12 }
                BasicText(listOfNotNull(place, "${weather.celsius}°").joinToString(" "), style = style, modifier = aside)
            }
        }
    }
}

private fun glyphFor(w: WeatherNow): Glyph = when (w.kind) {
    WeatherKind.Clear -> if (w.day) Glyph.Sun else Glyph.Moon
    WeatherKind.PartlyCloudy -> if (w.day) Glyph.CloudSun else Glyph.Cloud
    WeatherKind.Cloudy -> Glyph.Cloud
    WeatherKind.Fog -> Glyph.CloudFog
    WeatherKind.Rain -> Glyph.CloudRain
    WeatherKind.Snow -> Glyph.CloudSnow
    WeatherKind.Thunder -> Glyph.CloudBolt
}

/** "VPN" in a thin frame beside the network glyph while a VPN is up, as iOS's status bar has it (issue #809). */
@Composable
fun VpnBadge(color: Color, modifier: Modifier = Modifier, fontSize: TextUnit = 10.sp) {
    BasicText(
        stringResource(R.string.net_vpn),
        style = Type.Caption.copy(color = color, fontSize = fontSize, fontWeight = FontWeight.W700, letterSpacing = 0.04.em),
        modifier = modifier
            .smoothBorder(1.2.dp, color, 4.dp)
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

/**
 * Top right: network and, once the shelf clock has scrolled away, the time. Focusable: it is
 * where Up from the top row leads, and it opens Control Center.
 */
@Composable
fun StatusPill(
    now: LocalDateTime,
    network: NetworkStatus,
    showTime: Boolean,
    enabled: Boolean,
    focusRequester: FocusRequester,
    onFocused: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Pressable(
        onClick = onClick,
        enabled = enabled,
        focusRequester = focusRequester,
        focusedScale = 1.08f,
        modifier = modifier,
    ) { state ->
        LaunchedEffect(state.focused) { onFocused(state.focused) }
        // 跟右上角那排胶囊（TopActions）同一套液态焦点：焦点白 0.20 + 1.5dp 白 0.55 描边，
        // 文字图标保持白色。这里以前是整块纯白底 + 暗色字，压在壁纸上是块白板。
        val bg by animateColorAsState(
            if (state.focused) Color.White.copy(alpha = 0.20f) else Color.Transparent,
            tween(160, easing = Motion.EaseOut), label = "pill-bg",
        )
        val pillEdge by animateFloatAsState(
            if (state.focused) 0.55f else 0f, tween(160, easing = Motion.EaseOut), label = "pill-edge",
        )
        val fg = if (state.focused) Color.White else Color.White.copy(alpha = 0.9f)
        Row(
            Modifier
                .smoothBorder(1.5.dp, Color.White.copy(alpha = pillEdge), 17.dp)
                .clip(RoundedCornerShape(50))
                .drawBehind { drawRect(bg) }
                .height(34.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val glyph = when (network.kind) {
                NetKind.Wifi -> Glyph.Wifi
                NetKind.Ethernet -> Glyph.Ethernet
                NetKind.Offline -> Glyph.Offline
            }
            GlyphIcon(glyph, fg, 17.dp, level = network.level)
            if (network.vpn) VpnBadge(fg)
            if (showTime) {
                BasicText(timeText(now), style = Type.Headline.copy(color = fg))
            }
            GlyphIcon(Glyph.Switches, fg, 17.dp)
        }
    }
}

/** 当前时段该显示的问候语；关掉或该时段为空时返回 null。 */
private fun greetingLine(now: LocalDateTime): String? {
    if (!AerialSettings.showGreeting) return null
    val minute = now.hour * 60 + now.minute
    return app.orchard.tv.ui.home.Greetings.at(
        app.orchard.tv.ui.home.Greetings.slots(AerialSettings.greetings), minute,
    )
}
