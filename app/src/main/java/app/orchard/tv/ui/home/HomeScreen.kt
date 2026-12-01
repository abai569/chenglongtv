package app.orchard.tv.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import app.orchard.tv.ui.components.dismissOnTap
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.ui.zIndex
import app.orchard.tv.settings.FocusStyle
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import app.orchard.tv.ui.components.consumeTaps
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.orchard.tv.CcPage
import app.orchard.tv.apps.SourceLooks
import app.orchard.tv.HomeViewModel
import app.orchard.tv.Overlay
import app.orchard.tv.R
import app.orchard.tv.system.BootIntro
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.Restricted
import app.orchard.tv.guard.KidsWatch
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.ui.control.ControlCenter
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.wallpaper.SheetCovers
import app.orchard.tv.ui.wallpaper.WallpaperSheet
import app.orchard.tv.weather.Weather
import app.orchard.tv.wallpaper.AerialFormats
import app.orchard.tv.wallpaper.ScreensaverMode
import app.orchard.tv.wallpaper.Wallpapers
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.ui.components.diagLayer
import androidx.compose.runtime.snapshotFlow
import app.orchard.tv.system.DiagLog
import app.orchard.tv.system.LaunchFallback
import app.orchard.tv.system.SystemProbe
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextOverflow

/** The plate's distance from the bottom edge with no second row peeking: as from the sides. */
private val PlateMarginBottom = 30.dp

/**
 * The gap between the two rows on one plate in two-row mode, with no names under them there: the
 * 50 dp the grid keeps for names left a wide empty band across the glass, and with four a row
 * pushed the plate up into the weather line.
 */
private val ShelfRowGap = 30.dp

/**
 * Under the second row in two-row mode without a plate: its names and a margin. As much as the
 * plate's margin and padding, so with and without the plate the rows take the same height: at
 * 70 dp the rows without one stood 20 dp higher and, four a row, pushed the clock up.
 */
private val RowNameRoom = 50.dp

/** Where the large clock's date sits: just under the status pill. 户主要求整体上提，80 -> 64dp。 */
private val LargeClockTop = 64.dp

/**
 * From the large clock's top to where the shelf may start: its weather line ends some 136 dp down
 * (216 dp from the top, MiTV-MFTR0, 1.65), and a gap.
 */
private val LargeClockHeight = 152.dp

/**
 * The highest the large clock may go to make room for two rows, level with the status pill. Only
 * at the left: at the right it would run into the pill.
 */
private val LargeClockTopMin = 28.dp

/** How much taller the glass plate grows to hold the top row's names, with the second row kept clear of it. */
private val PlateNameRoom = 20.dp

/** Control Center has been drawn once in this process (HomeScreen's warm-up). */
private object ControlCenterWarmed { var done = false }

private const val CC_WARM_AFTER_MS = 3_000L

private val GridMargin = 56.dp

/** The highest the row above may sit once Home has scrolled into the grid: clear of the status pill. */
private val RowAboveTop = 72.dp

/**
 * The gap between tiles for [columns] a row (AerialSettings.homeColumns): about a fifth of a tile,
 * as tvOS keeps it when it fits six, so four or six look like five scaled rather than packed.
 */
internal fun gridGap(columns: Int): Dp = when (columns) {
    4 -> 34.dp
    6 -> 24.dp
    else -> 28.dp
}

/** A tile's width at rest on a screen [screenW] wide; TileFaces works out the same size. */
internal fun restTileWidth(screenW: Dp, columns: Int): Dp = (screenW - GridMargin * 2 - gridGap(columns) * (columns - 1)) / columns

/** Grid geometry for the screen at hand. On a 1080p TV this is a 960×540 dp canvas. */
private class GridMetrics(screenW: Dp, screenH: Dp, val columns: Int, oneRow: Boolean, plateNames: Boolean, peek: Boolean, plate: Boolean, largeClock: Boolean, clockRight: Boolean, square: Boolean) {
    val screenW = screenW
    val margin = GridMargin
    // 照 1.3.9：基准尺寸写死（方格 77dp / 横幅 73dp 高），列数多了只缩不放
    private val baseW = if (square) 77.dp else 73.dp * 16f / 9f
    val tileW = minOf(restTileWidth(screenW, columns), baseW)
    val tileH = tileW * (if (square) 1f else 9f / 16f)
    // 剩余宽度平均分给间距，不少于 gridGap（老版 14dp 起）
    val gap = if (columns > 1) {
        val usable = screenW - margin * 2 - tileW * columns
        maxOf(gridGap(columns), usable / (columns - 1))
    } else gridGap(columns)
    val pitchX = tileW + gap
    val pitchY = tileH + 50.dp

    /**
     * Extra room under the top row while it is the one in focus, for names on a plate grown to
     * hold them. Down in the grid the plate is gone and the rows close up to even spacing.
     */
    val firstGap = if (plateNames) PlateNameRoom else 0.dp

    /**
     * How far the second row sits under the top row in two-row mode while both are on the shelf:
     * a grid row where names go between them (no plate, or every name shown), closer on a plate
     * with none. Not the grid's row plus [firstGap]: that stacked two names' room between them.
     */
    val shelfSecond = if (plate && !plateNames) tileH + ShelfRowGap else pitchY

    /**
     * Two rows, laid from the bottom up: under the second row the plate's margin (and its names'
     * room), or without a plate room for names; then both rows.
     */
    private val twoRowFit = screenH - (if (plate) PlateMarginBottom + PlatePadV + firstGap else RowNameRoom) - shelfSecond - tileH

    /**
     * Top of the large clock: just under the status pill, left or right, in both layouts, as on the
     * lock screen. Hung from the row it floated mid-screen in one-row mode and pressed on the plate
     * in two-row mode; up here the middle of the screen stays the wallpaper's. This is the date's
     * cap top: the clock's lines are boxed to their capitals. Two rows that do not fit under it
     * (four a row with every name) take it up beside the pill, at the left.
     */
    val clockY = if (oneRow || !largeClock) LargeClockTop else
        (twoRowFit - (if (plate) PlatePadV else 0.dp) - LargeClockHeight)
            .coerceIn(if (clockRight) LargeClockTop else LargeClockTopMin, LargeClockTop)

    /** The highest two rows may start: under the large clock's weather line. What does not fit lifts in on the second row ([shelfLift]). */
    private val twoRowFloor = if (largeClock) clockY + LargeClockHeight + if (plate) PlatePadV else 0.dp else 0.dp

    /**
     * In two-row mode both rows sit low, laid from the bottom up ([twoRowFit]). In one-row mode, or
     * when every app fits in one row, the row sits low, with only the top of any second row showing
     * under the focused app's name. Every name shown changes nothing there: the names fit in the gap
     * between the rows, or on the plate, which grows by [firstGap]. Lifting the row for them as
     * well showed the second row nearly three times as far (issue #540).
     */
    val topRowY = when {
        !oneRow -> maxOf(twoRowFit, twoRowFloor)
        peek -> screenH - pitchY - 12.dp - firstGap
        // Nothing peeks under the row, so it goes as low as it fits: the plate as far from the
        // bottom edge as from the sides, or without a plate, room for the focused app's name.
        plate -> screenH - tileH - (PlateMarginBottom + PlatePadV) - firstGap
        else -> screenH - tileH - 70.dp
    }

    /**
     * Where a row rests once you go down into the grid: the row above stays in view, its top under
     * the status pill (28 dp down, 34 tall). Four a row are tall enough that 37% of the screen put
     * that row over the pill; six still rest at 37%, five some 5 dp lower.
     */
    val restY = maxOf(screenH * 0.37f, RowAboveTop + pitchY)
    val screenH = screenH

    /**
     * How far the grid scrolls before the shelf has given way: the clock and the plate fade over
     * it, the grid's glass comes in, the film stops past half of it. The top row's way up to
     * [restY], but never less than half a row: two rows four a row sit as high as [restY] or
     * higher, and at zero or less Home counted as scrolled past the shelf while still on it,
     * and the aerial film never played.
     */
    val collapse = (topRowY - restY).coerceAtLeast(pitchY / 2)

    /**
     * How far Home lifts, still on its shelf, for the second row in two-row mode: what did not fit
     * under the large clock, so the second row and its names clear the bottom edge. Nothing in
     * almost every layout; it used to lift whenever a name went under the second row.
     */
    val shelfLift = if (oneRow) 0.dp else topRowY - twoRowFit

    /** The rows on the shelf, over the plate: the top row, and in two-row mode the second too. */
    val shelfRows = if (oneRow) 1 else 2

    fun slot(index: Int, onTop: Boolean): Pair<Dp, Dp> {
        val row = index / columns
        val y = when {
            row == 1 && onTop && shelfRows > 1 -> topRowY + shelfSecond
            else -> topRowY + pitchY * row + if (row > 0 && onTop) firstGap else 0.dp
        }
        return Pair(margin + pitchX * (index % columns), y)
    }

    fun scrollFor(row: Int, rows: Int): Dp {
        if (row <= 0) return 0.dp
        val wanted = topRowY + pitchY * row - restY
        val bottom = topRowY + pitchY * rows + 36.dp - screenH
        return minOf(wanted, maxOf(bottom, topRowY + pitchY - restY))
    }
}

/** How long the screensaver waits for the wallpaper's film to move before playing its own. */
private const val FILM_SAVER_WAIT_MS = 10_000L

/** How long the large clock's time takes back from the screensaver's corner (ShelfClock waits for it). */
internal const val CLOCK_BACK_MS = 1000

/** How long Control Center takes to come in before a picture of Home stands in for it. */
private const val HOME_SHOT_AFTER_MS = 450L

/** How often that picture is taken again while Control Center stays open, for the clock. */
private const val HOME_SHOT_EVERY_MS = 30_000L

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onLaunch: (AppEntry, Rect?) -> Unit,
    onOpen: (Intent) -> Unit,
    onAppInfo: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onStartScreensaver: () -> Unit,
) {
    val apps = vm.apps
    val overlay = vm.overlay
    val moving = vm.movingKey
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val now by rememberNow()
    val scope = rememberCoroutineScope()

    // 橙龙定制：右上角四个按钮的 requester，面板关掉后焦点回到打开它的那个按钮
    val controlReq = remember { FocusRequester() }
    var actionBack by remember { mutableStateOf<FocusRequester?>(null) }
    // 关闭动画期间按钮还不能拿焦点，等 overlay 真正回到 None 的下一帧再还
    LaunchedEffect(overlay) {
        DiagLog.trace("overlay -> $overlay")
        if (overlay == Overlay.None) {
            val back = actionBack ?: return@LaunchedEffect
            actionBack = null
            kotlinx.coroutines.delay(80)
            runCatching { back.requestFocus() }
        }
    }
    val requesters = remember { HashMap<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    val pillRequester = remember { FocusRequester() }
    val appContext = LocalContext.current
    val firmwareInputPanel = remember {
        SystemProbe.tclInputPanel(appContext) != null || SystemProbe.coocaaInputPanel(appContext)
    }

    var pkgToast by remember { mutableStateOf<String?>(null) }
    var focusedKey by remember { mutableStateOf<String?>(null) }
    // Where focus goes when the overlay closes, when that is not the tile it was on. Kept apart
    // from focusedKey: a closing menu hands focus to whatever tile lies under it first.
    var focusAfterOverlay by remember { mutableStateOf<String?>(null) }
    var indexAfterOverlay by remember { mutableStateOf(0) }
    var pillFocused by remember { mutableStateOf(false) }
    var lastFocusedIndex by remember { mutableStateOf(0) }
    val focusedIndex = apps.indexOfFirst { it.key == focusedKey }
    val columns = AerialSettings.homeColumns
    val focusedRow = if (pillFocused || focusedIndex < 0) 0 else focusedIndex / columns
    // Kids mode's lock covers Home: nothing under it takes focus.
    val kidsLock = if (Restricted.active) Restricted.lock else null
    val gridEnabled = overlay == Overlay.None && kidsLock == null && !vm.wallpaperLibraryOpen

    // The aerial wallpaper's film, and how far it shows through.
    val filmCover = remember { Animatable(0f) }
    val liveFilm = remember { LiveFilm() }
    DisposableEffect(liveFilm) {
        LiveFilm.onHome = liveFilm
        onDispose { if (LiveFilm.onHome === liveFilm) LiveFilm.onHome = null }
    }
    val homeVideo = remember { HomeVideo() }
    DisposableEffect(homeVideo) {
        HomeVideo.onHome = homeVideo
        onDispose { if (HomeVideo.onHome === homeVideo) HomeVideo.onHome = null }
    }
    // A screensaver of aerials over the aerial wallpaper, or of the owner's videos over their video
    // wallpaper, carries the wallpaper's film on, one shot from Home to screensaver: the apps fade,
    // the clock moves to the corner (saverCarriesWallpaper). Whether the film is moving already or
    // still on its frame (Back on the top row), as long as Home shows it: on the top row with
    // nothing over it. A film that does not move within FILM_SAVER_WAIT_MS hands over to the
    // screensaver's own films.
    var filmFailed by remember(vm.screensaverVisible) { mutableStateOf(false) }
    val filmSaverChosen = remember(vm.screensaverVisible) {
        vm.screensaverVisible && saverCarriesWallpaper(appContext) &&
            (filmCover.value > 0.5f || focusedRow == 0 && overlay == Overlay.None && moving == null)
    }
    val filmSaver = filmSaverChosen && !filmFailed
    LaunchedEffect(filmSaverChosen) {
        if (!filmSaverChosen) return@LaunchedEffect
        val moved = withTimeoutOrNull(FILM_SAVER_WAIT_MS) { snapshotFlow { filmCover.value > 0.99f }.first { it } }
        if (moved == null) {
            DiagLog.i("wallpaper film did not move for the screensaver; its own films instead")
            filmFailed = true
        }
    }
    // The plate over a stopped film, once its glass is ready; out as the film moves again.
    val filmStopped by animateFloatAsState(
        if (liveFilm.stopped) 1f else 0f,
        tween(if (liveFilm.stopped) 250 else 900, easing = Motion.EaseOut), label = "film-stopped",
    )
    // A photo screensaver over a picture wallpaper carries the picture on the same way: its shading
    // lifts and it slowly draws in from just as Home shows it (HomeBackground), and the photos move
    // on from it.
    val stillSaver = remember(vm.screensaverVisible) {
        if (vm.screensaverVisible && focusedRow == 0 && overlay == Overlay.None && moving == null && Wallpapers.backdrop != null) {
            Wallpapers.screensaverPicture()
        } else null
    }
    val stillCarry = remember(stillSaver) { stillSaver?.let { SaverCarry.Still(it) } }
    var saverImage by remember { mutableStateOf<ImageBitmap?>(null) }
    val saverReveal = remember { Animatable(0f) }
    val saverPush = remember { Animatable(0f) }
    LaunchedEffect(stillSaver) {
        if (stillSaver != null) {
            saverPush.snapTo(0f)
            saverImage = withContext(Dispatchers.Default) {
                Wallpapers.picture(stillSaver, Wallpapers.screenW, Wallpapers.screenH)?.asImageBitmap()
            } ?: return@LaunchedEffect
            coroutineScope {
                val pushing = if (reduced) null else launch { drawIn(saverPush) }
                launch { saverReveal.animateTo(1f, tween(1800, easing = Motion.EaseInOut)) }
                // Covered by the next photo: nothing of it shows, so it stops drawing.
                snapshotFlow { stillCarry?.covered == true }.first { it }
                pushing?.cancel()
                saverReveal.snapTo(0f)
                saverPush.snapTo(0f)
            }
        } else if (saverImage != null) {
            // Back to Home: the picture settles back as the shading returns.
            coroutineScope {
                launch { saverPush.animateTo(0f, tween(380, easing = Motion.EaseOut)) }
                saverReveal.animateTo(0f, tween(380, easing = Motion.EaseOut))
            }
            saverImage = null
        }
    }
    val carrying = filmSaver || stillSaver != null
    val toSaver = remember { Animatable(0f) }
    LaunchedEffect(carrying) {
        when {
            reduced -> toSaver.snapTo(if (carrying) 1f else 0f)
            carrying -> toSaver.animateTo(1f, tween(2000, easing = Motion.EaseInOut))
            // A key woke it: Home comes back at once and settles in, the way it went. At 380 ms the
            // apps' part of it (60% of the way) was over in a blink and read as a cut (issue #357).
            else -> toSaver.animateTo(0f, tween(650, easing = Motion.EaseOut))
        }
    }
    // The large clock's time goes back the way it came, at half the pace. On Home's 650 ms ease-out
    // it was most of the way back in two or three frames (Xiaomi MiTV-MFTR0: 45-57 ms a frame as it
    // wakes) and leapt; out of the corner and back are one motion run both ways.
    val clockToSaver = remember { Animatable(0f) }
    LaunchedEffect(carrying) {
        when {
            reduced -> clockToSaver.snapTo(if (carrying) 1f else 0f)
            carrying -> clockToSaver.animateTo(1f, tween(2000, easing = Motion.EaseInOut))
            else -> clockToSaver.animateTo(0f, tween(CLOCK_BACK_MS, easing = Motion.EaseInOut))
        }
    }

    // Grid scroll offset (px). The remote sets it from the focused row; a finger drags it freely
    // (issue #60), and then it stays where the finger left it until the next key press.
    val scroll = remember { Animatable(0f) }
    var dragged by remember { mutableStateOf(false) }
    val movingNow by rememberUpdatedState(moving)

    fun focusApp(index: Int) {
        val app = apps.getOrNull(index.coerceIn(0, (apps.size - 1).coerceAtLeast(0))) ?: return
        runCatching { requester(app.key).requestFocus() }
    }

    // First focus once the apps are in; afterwards, put focus back wherever it was when an overlay closes.
    LaunchedEffect(vm.loaded, overlay) {
        if (!vm.loaded || overlay != Overlay.None) return@LaunchedEffect
        withFrameNanos { }
        // 归类的收尾：面板关掉后停在第二屏第一个图标上
        val jump = vm.gridJumpKey
        vm.gridJumpKey = null
        if (jump != null) {
            val at = apps.indexOfFirst { it.key == jump }
            if (at >= 0) {
                focusedKey = jump
                pillFocused = false
                focusApp(at)
                return@LaunchedEffect
            }
        }
        val wanted = focusAfterOverlay
        focusAfterOverlay = null
        if (wanted != null) { focusedKey = wanted; pillFocused = false }
        val index = apps.indexOfFirst { it.key == focusedKey }
        // A tile that went while the overlay was up (hidden, put in a folder, a folder ungrouped)
        // leaves focus where it was.
        if (pillFocused && focusedKey != null) runCatching { runCatching { pillRequester.requestFocus() } }
        else focusApp(if (index >= 0) index else if (wanted != null) indexAfterOverlay else lastFocusedIndex)
    }
    // A folder whose last app left closes.
    LaunchedEffect(overlay, vm.folderApps) {
        val open = (overlay as? Overlay.Folder)?.id ?: (overlay as? Overlay.AppMenu)?.inFolder ?: return@LaunchedEffect
        if (vm.folderApps[open].isNullOrEmpty()) vm.overlay = Overlay.None
    }
    // An app vanished from under the focus (uninstalled or hidden): take its neighbour.
    LaunchedEffect(apps) {
        if (focusedKey != null && apps.none { it.key == focusedKey } && overlay == Overlay.None) {
            withFrameNanos { }
            focusApp(lastFocusedIndex)
        }
        // While moving, focus follows the app to its new slot.
        moving?.let { withFrameNanos { }; runCatching { requester(it).requestFocus() } }
    }
    // Moving starts from the menu, which is still on screen for a frame: focus the app once it is gone.
    LaunchedEffect(moving) {
        val key = moving ?: return@LaunchedEffect
        withFrameNanos { }
        runCatching { requester(key).requestFocus() }
    }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused, vm.homeResetPending, vm.loaded) {
        if (windowFocused && vm.homeResetPending && vm.loaded) {
            withFrameNanos { }
            dragged = false
            focusApp(0)
            vm.homeResetPending = false
        }
    }

    BackHandler(enabled = overlay == Overlay.None && moving == null) {
        // tvOS: Back from inside the grid returns to the top row; Back on the top row starts the
        // screensaver. A grid scrolled by touch counts as being inside it.
        val scrolled = dragged && scroll.value > 1f
        dragged = false
        // Handled even when that is turned off: unhandled, Back would close Home itself.
        if (focusedRow > 0 || scrolled) focusApp(focusedIndex.coerceAtLeast(0) % columns)
        else if (AerialSettings.backStartsScreensaver) onStartScreensaver()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e ->
                // The remote takes the grid back from the finger: scroll follows focus again.
                // Back leaves it to BackHandler, which needs to know the grid was dragged
                // (gesture navigation sends Back as a key too).
                if (e.nativeKeyEvent.keyCode != NativeKeyEvent.KEYCODE_BACK) dragged = false
                // Moving takes the remote here rather than on the moving tile: the tile does not
                // always get focus back when the menu closes, and focus then landed on the first
                // tile, which moved focus instead of the app (#58).
                if (moving != null) {
                    if (AerialSettings.desktopLocked) {
                        vm.endMove()
                        return@onPreviewKeyEvent true
                    }
                    val code = e.nativeKeyEvent.keyCode
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent code != NativeKeyEvent.KEYCODE_HOME
                    // 文件夹内移动：只在文件夹内部换位，不动主页顺序
                    val folderMove = vm.movingFolder
                    fun step(delta: Int) {
                        if (folderMove != null) vm.moveInFolderBy(delta) else vm.moveBy(delta)
                    }
                    when (code) {
                        NativeKeyEvent.KEYCODE_DPAD_LEFT -> step(-1)
                        NativeKeyEvent.KEYCODE_DPAD_RIGHT -> step(1)
                        NativeKeyEvent.KEYCODE_DPAD_UP -> step(-columns)
                        NativeKeyEvent.KEYCODE_DPAD_DOWN -> step(columns)
                        NativeKeyEvent.KEYCODE_BACK, NativeKeyEvent.KEYCODE_DPAD_CENTER,
                        NativeKeyEvent.KEYCODE_ENTER, NativeKeyEvent.KEYCODE_NUMPAD_ENTER -> vm.endMove()
                        else -> return@onPreviewKeyEvent false
                    }
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // 照 1.3.9：左右到边缘时循环
                //   第一屏（dock 那行）绕回本行另一端
                //   第二屏及以后：行末往右进下一行第一个；最后一行末回第一个
                if (gridEnabled && !pillFocused && focusedIndex >= 0 && focusedIndex < apps.size) {
                    val rowStart = (focusedIndex / columns) * columns
                    val rowEnd = minOf(rowStart + columns - 1, apps.lastIndex)
                    val topRow = focusedIndex < columns
                    when (e.nativeKeyEvent.keyCode) {
                        NativeKeyEvent.KEYCODE_DPAD_RIGHT -> if (focusedIndex == rowEnd) {
                            val next = when {
                                topRow -> rowStart
                                focusedIndex >= apps.lastIndex -> 0
                                else -> focusedIndex + 1
                            }
                            focusApp(next)
                            return@onPreviewKeyEvent true
                        }
                        NativeKeyEvent.KEYCODE_DPAD_LEFT -> if (focusedIndex == rowStart) {
                            focusApp(if (topRow) rowEnd else focusedIndex - 1)
                            return@onPreviewKeyEvent true
                        }
                    }
                }
                when (e.nativeKeyEvent.keyCode) {
                    NativeKeyEvent.KEYCODE_MENU -> {
                        if (kidsLock != null) return@onPreviewKeyEvent true
                        // On an app tile, Menu opens that app's menu (AppTile): remotes whose held
                        // OK never reads as held had no other way to it (issue #28). Control
                        // Center stays one press up, on the status pill, where Menu still opens it.
                        if (overlay == Overlay.None && !pillFocused && focusedIndex >= 0) return@onPreviewKeyEvent false
                        // Inside a folder, Menu is the focused app's, as on Home.
                        if (overlay is Overlay.Folder) return@onPreviewKeyEvent false
                        vm.overlay = if (overlay is Overlay.ControlCenter) Overlay.None else Overlay.ControlCenter()
                        true
                    }
                    NativeKeyEvent.KEYCODE_SETTINGS -> {
                        // The remote's gear key reaches Home where no firmware answers it: a stock
                        // Android TV launcher opens the settings on it, and with Aerial as Home it did
                        // nothing (Riviera RLED-GLT32TPQ10, MediaTek, Android 14, issue #1190).
                        // Kids and Elders mode keeps the settings shut, as Control Center does.
                        if (kidsLock != null || Restricted.active) return@onPreviewKeyEvent true
                        vm.whenUnlocked {
                            LaunchFallback.arm(SystemProbe.settingsFallbacks(appContext))
                            onOpen(SystemProbe.settingsIntent(appContext))
                        }
                        true
                    }
                    NativeKeyEvent.KEYCODE_TV_INPUT -> {
                        // Kids and Elders mode switches only to the inputs it shows, as tiles.
                        if (Restricted.active && !firmwareInputPanel) return@onPreviewKeyEvent true
                        // TCL's firmware opens its own input panel on this key; answering it here
                        // as well drew both panels at once (TCL MT5879, PR #334).
                        if (firmwareInputPanel) return@onPreviewKeyEvent false
                        vm.overlay = Overlay.ControlCenter(CcPage.Inputs)
                        true
                    }
                    else -> false
                }
            },
    ) {
        val rows = (apps.size + columns - 1) / columns
        // With a single row of apps the two-row layout would leave the bottom of the screen empty.
        val oneRow = AerialSettings.oneRowHome || rows <= 1
        // In two rows the second is on screen already: down to it stays on the shelf, under the
        // same picture and plate, and only the row after it goes into the grid (issue #633: the
        // grid's frosted picture flashed up on the way to an app in the second row).
        val inGrid = focusedRow >= if (oneRow) 1 else 2
        // With every name shown, the top row's go on its glass plate, which grows to hold them.
        val plateNames = AerialSettings.showAllNames && AerialSettings.homePlate
        val peek = AerialSettings.peekNextRow
        val hasPlate = AerialSettings.homePlate
        val largeClock = AerialSettings.largeClock
        val clockRightNow = AerialSettings.clockRight
        val squareIconsNow = AerialSettings.squareIcons
        val metrics = remember(maxWidth, maxHeight, columns, oneRow, plateNames, peek, hasPlate, largeClock, clockRightNow, squareIconsNow) {
            GridMetrics(maxWidth, maxHeight, columns, oneRow, plateNames, peek, hasPlate, largeClock, clockRightNow, squareIconsNow)
        }
        val collapsePx = with(density) { metrics.collapse.toPx() }

        // Into the grid as from one row: the first row whole at the top. Two rows go in a row
        // further down, from the second shelf row to the third, so they scroll a row less; scrolled
        // for the focused row itself, they opened on the first row cut in half under the pill.
        val target = with(density) { metrics.scrollFor(if (inGrid) focusedRow - (metrics.shelfRows - 1) else 0, rows).toPx() }
        val lift by animateFloatAsState(
            with(density) { if (focusedRow > 0 && !inGrid) metrics.shelfLift.toPx() else 0f },
            if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 280f), label = "shelf-lift",
        )
        val maxScroll = with(density) { metrics.scrollFor(rows - 1, rows).toPx() }.coerceAtLeast(0f)
        LaunchedEffect(maxScroll) { scroll.updateBounds(0f, maxScroll) }
        val pastShelf by remember(collapsePx) { derivedStateOf { scroll.value > collapsePx / 2 } }
        val decay = rememberSplineBasedDecay<Float>()
        LaunchedEffect(target, dragged) {
            if (dragged) return@LaunchedEffect
            if (reduced) scroll.snapTo(target)
            // A spring keeps its velocity when a quick second press retargets it mid-flight. At 170
            // a row took about 300 ms to get 90% of the way and half a second to settle.
            else scroll.animateTo(target, spring(dampingRatio = 1f, stiffness = 280f))
        }

        // The folder open, or under its app's menu.
        val openFolder = (overlay as? Overlay.Folder)?.id ?: (overlay as? Overlay.AppMenu)?.inFolder
        val folderOpen = overlay is Overlay.HiddenApps || openFolder != null
        val ccOpen = overlay is Overlay.ControlCenter
        var sheetIn by remember { mutableStateOf(false) }
        var sheetWarm by remember { mutableStateOf(false) }
        // Folders open on Home frosted, as on tvOS; Control Center keeps Home sharp, dimmed.
        val backdropFrost by animateFloatAsState(
            if (folderOpen) 1f else 0f,
            tween(320, easing = Motion.EaseOut), label = "backdrop-frost",
        )
        val backdropVeil by animateFloatAsState(
            if (ccOpen) 1f else 0f,
            tween(320, easing = Motion.EaseOut), label = "backdrop-veil",
        )
        // With Control Center open, Home is still: once the panel is in, a picture of it stands in
        // for it, one full-screen image a frame instead of every tile again under the panel
        // (MiTV-MFTR0: GPU 18-21 ms a frame drawing Home under it, as against 9-15 ms frosted).
        // Taken again now and then for the clock. Not before Android 7: on Android 6 the picture's
        // ImageReader surface leaves a RenderNode that the finalizer thread later frees together
        // with GPU layers, and hwui aborts with "Wrong thread!" (MiTV4-ANSM0, Android 6.0.1,
        // issue #466: the reporter rebuilt the same steps in a small app and got the same 16 frames).
        val homeLayer = rememberGraphicsLayer()
        var homeShot by remember { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(
            ccOpen,
            AerialSettings.showGreeting,
            AerialSettings.largeClock,
            AerialSettings.clockPlace,
            AerialSettings.weatherStyle,
            Weather.place, Weather.now, AerialSettings.showWeather,
            // 面板开着时背后是这张快照，下面这些开关都要重拍一次，否则改了看不到（运存、底板样式就是漏在这里）。
            AerialSettings.showDeviceCapacity, AerialSettings.liquidPlate, AerialSettings.glassLiquid,
            oneRow, peek, AerialSettings.showAllNames, squareIconsNow, columns,
            hasPlate, AerialSettings.plateOpacity, AerialSettings.focusStyle, AerialSettings.effects,
            AerialSettings.compactDockCorners,
            Wallpapers.selectedId, Wallpapers.backdrop, apps,
        ) {
            val opening = homeShot == null
            homeShot = null
            vm.homeShotUp = false
            // A WebView pond must remain live behind the panel, not be replaced by a still snapshot.
            if (!ccOpen || Wallpapers.moves() || Wallpapers.pondSelected ||
                Build.VERSION.SDK_INT < Build.VERSION_CODES.N
            ) return@LaunchedEffect
            if (opening) delay(HOME_SHOT_AFTER_MS)
            while (true) {
                // Let the live layer draw before taking its replacement snapshot.
                withFrameNanos { }
                withFrameNanos { }
                val shot = runCatching { homeLayer.toImageBitmap() }.getOrNull()
                // 整个取图过程都必须包住：截不到图只是背景退化成实时绘制，绝不能把异常抛进
                // LaunchedEffect（未捕获 = 进程崩，面板一开就回系统桌面，TCL 75V8M 实测）。
                homeShot = shot?.let { layer ->
                    // 面板那层 0.28 的黑预先压进这张图：面板打开期间每帧少一次全屏绘制，
                    // ControlCenter 见 vm.homeShotUp 就不再画那层（只在还没截到图时画）。
                    runCatching {
                        withContext(Dispatchers.Default) {
                            val src = layer.asAndroidBitmap()
                            val out = android.graphics.Bitmap.createBitmap(
                                src.width, src.height, android.graphics.Bitmap.Config.ARGB_8888,
                            )
                            val c = android.graphics.Canvas(out)
                            // GraphicsLayer 的截图是硬件位图（Bitmap.Config.HARDWARE），画进软件
                            // Canvas 会抛 "Software rendering doesn't support hardware bitmaps"
                            // （BaseCanvas.onHwBitmapInSwMode，TCL 75V8M / Android 11 实测），
                            // 所以先复制成 ARGB_8888 软件位图再画。
                            // Config.HARDWARE 是 API 26 才有的常量，低版本没有硬件位图，走原图。
                            val soft = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                src.config == android.graphics.Bitmap.Config.HARDWARE
                            ) {
                                src.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                            } else {
                                src
                            }
                            try {
                                c.drawBitmap(soft, 0f, 0f, null)
                                c.drawRect(
                                    0f, 0f, out.width.toFloat(), out.height.toFloat(),
                                    android.graphics.Paint().apply { color = 0x47000000 },
                                )
                            } finally {
                                if (soft !== src) soft?.recycle()
                            }
                            out.asImageBitmap()
                        }
                    }.getOrNull()
                }
                vm.homeShotUp = homeShot != null
                delay(HOME_SHOT_EVERY_MS)
                homeShot = null
                vm.homeShotUp = false
            }
        }

        val ambientApp = apps.getOrNull(focusedIndex) ?: apps.firstOrNull()

        val dragState = rememberDraggableState { delta ->
            dragged = true
            scope.launch(start = CoroutineStart.UNDISPATCHED) { scroll.snapTo(scroll.value - delta) }
        }
        // A moving wallpaper's film, under everything; it moves only on the shelf with nothing
        // over it (in two rows the second row too, which is on screen over the same film, issue
        // #810); the owner's videos there only once Home is still unless set to keep moving.
        // Beside Home rather than in it: Home is not drawn (alpha 0) under a whole frost or once
        // its picture stands in under Control Center, and a SurfaceView in a layer that is not
        // drawn cuts no hole in the window, so the paused film showed as the window's black
        // (Xiaomi MiTV-MFTR0, the aerial wallpaper under Control Center).
        val uiAlpha by animateFloatAsState(
            targetValue = if (vm.bootIntroActive) 0f else 1f,
            animationSpec = tween(if (vm.bootIntroActive) 0 else 900),
            label = "bootIntroUi",
        )
        val filmMoves = vm.filmFront && !vm.screensaverVisible
        // Owner video wallpaper keeps playing through every overlay opened inside Home.
        val videoFilmMoves = vm.filmFront && !vm.screensaverVisible
        val sourceInput = Wallpapers.sourceInput
        // 锦鲤池塘就是一张壁纸：选中它时动态壁纸（航拍/视频/手机投图）不再解码，免得两套一起耗。
        // 这时「壁纸选择」本身指的就是池塘，换掉池塘就是换壁纸，不存在池塘盖在别人上面。
        val pondOn = Wallpapers.selectedId == Wallpapers.POND
        // Nothing over Home blurs it: a paused film stays (why: at LiveWallpaper below).
        val filmStandsIn = overlay == Overlay.None || overlay is Overlay.ControlCenter || overlay is Overlay.Wallpaper ||
            (overlay is Overlay.AppMenu && overlay.inFolder == null)
        if (!pondOn) when {
            Wallpapers.selectedId == Wallpapers.LIVE -> LiveWallpaper(
                moving = filmMoves,
                // 面板/弹窗一开就放开解码器（户主 1.4.4 反馈：TCL 上开「传文件」「隐藏的 App」
                // 必崩 SIGSEGV，换静态壁纸就好）：视频那层 SurfaceView 和面板同时在，
                // 那台机器的显示驱动会在 DefaultDispatch 里解空指针。暂停帧由 standIn 顶上。
                keep = vm.filmFront && (!vm.screensaverVisible || filmSaver),
                cover = filmCover,
                hold = filmSaver && vm.filmFront,
                // Control Center, Personalize and an app's menu on Home leave Home sharp (dimmed,
                // above the sheet, beside the menu): the paused film stays. Swapped for its picture
                // there, the background jumped (another plane and processing; a key frame a second
                // off where the exact frame did not decode, Xiaomi MiTV-MFTR0 and TCL MT5879); the
                // menu flashed so as it opened (the owner, MFTR0). In a folder Home is frosted.
                standIn = filmStandsIn,
                panel = overlay != Overlay.None,
                otherFormatSaver = vm.screensaverVisible && !filmSaver && Wallpapers.screensaver == ScreensaverMode.Aerial &&
                    !AerialFormats.screensaverCarriesWallpaper(appContext),
                lastInputAt = { vm.lastInputAt },
                live = liveFilm,
            )
            // Anew for each choice, so another of the owner's videos does not keep the last one's player.
            Wallpapers.isVideo() -> key(Wallpapers.selectedId) {
                DiagLog.trace("video wallpaper in: keep=${vm.filmFront && overlay == Overlay.None && (!vm.screensaverVisible || filmSaver)} overlay=$overlay")
                VideoWallpaper(
                    moving = videoFilmMoves,
                    // 同 LiveWallpaper：面板/弹窗打开时仍保持视频播放，避开 TCL 上的 SIGSEGV。
                    keep = vm.filmFront && !vm.screensaverVisible,
                    hold = filmSaver && vm.filmFront,
                    home = homeVideo,
                    standIn = filmStandsIn,
                    lastInputAt = vm.lastInputAt,
                    cover = filmCover,
                )
            }
            sourceInput != null -> SourceWallpaper(sourceInput, show = vm.resumed && !vm.screensaverVisible, cover = filmCover)
        }
        Box(
            Modifier
                .fillMaxSize()
                .draggable(
                    dragState,
                    Orientation.Vertical,
                    enabled = gridEnabled && rows > 1,
                    onDragStopped = { velocity ->
                        if (!reduced) scroll.animateDecay(-velocity, decay)
                    },
                )
                // While moving an app, a tap on empty space ends the move, as OK does.
                .pointerInput(Unit) { detectTapGestures { if (movingNow != null) vm.endMove() } }
                .graphicsLayer {
                    // Keep the wallpaper/background layer independent from the boot foreground fade.
                    alpha = if (!vm.wallpaperLibraryOpen && (backdropFrost > 0.999f || homeShot != null)) 0f else 1f
                }
                // Recorded while Control Center is open, for the picture that stands in for Home.
                .drawWithContent {
                    if (ccOpen && !Wallpapers.pondSelected && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        homeLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(homeLayer)
                    } else if (sheetIn) {
                        // Under Personalize's settled sheet, only what shows above it.
                        clipRect(bottom = size.height - SheetCovers.toPx()) { this@drawWithContent.drawContent() }
                    } else drawContent()
                },
        ) {
            // The glass plate under the top row (tvOS 26), the row's full width however few apps
            // there are, which sit at its left: sized to three apps it read as a stray panel (#284).
            // In two rows it holds both: under the top row alone, the second sat beside it on the
            // bare wallpaper, as if left off the shelf.
            val plate = if (apps.isEmpty() || !AerialSettings.homePlate) null else with(density) {
                val second = if (metrics.shelfRows > 1) metrics.shelfSecond else 0.dp
                Rect(
                    (metrics.margin - PlatePadH).toPx(),
                    (metrics.topRowY - PlatePadV).toPx(),
                    (metrics.margin + metrics.pitchX * (columns - 1) + metrics.tileW + PlatePadH).toPx(),
                    (metrics.topRowY + metrics.tileH + PlatePadV + metrics.firstGap + second).toPx(),
                )
            }
            // Another wallpaper chosen: nothing shows through until the new one has a frame.
            LaunchedEffect(Wallpapers.selectedId) { filmCover.snapTo(0f) }
            // The aerial film's own glass for the grid: the one playing or stopped, else the one
            // the picture was taken from.
            val pictureClip = remember(Wallpapers.backdrop) { Wallpapers.livePictureSpot()?.first }
            val clip = if (Wallpapers.selectedId == Wallpapers.LIVE) liveFilm.film?.id ?: pictureClip else null
            LaunchedEffect(clip) { Wallpapers.showClipGlass(clip) }
            val clipGlass = Wallpapers.clipGlass?.takeIf { it.first == clip }?.second
            // 开机动画：开机（或待机唤醒）后先让壁纸单独播几秒，再淡入桌面图标与时钟。
            // 壁纸/视频一直在下面照常播放，所以到点只是把 UI 淡进来，视频不会重头开始。
            val introDue = remember { BootIntro.due(appContext) }
            val stillZoom by animateFloatAsState(
                targetValue = if (vm.bootIntroActive && !Wallpapers.moves()) 1.06f else 1f,
                animationSpec = tween(
                    if (vm.bootIntroActive) AerialSettings.bootAnimationSeconds * 1000 else 800,
                ),
                label = "bootIntroZoom",
            )
            // GIF 壁纸：静态首帧由 HomeBackground 跳过，动图交给 Coil 播（视频壁纸不受影响）。
            val gifWallpaper = remember(Wallpapers.selectedId) { Wallpapers.selectedGif() }
            val gifLoader = remember {
                coil.ImageLoader.Builder(appContext)
                    .components { runCatching { add(coil.decode.GifDecoder.Factory()) } }
                    .build()
            }
            LaunchedEffect(vm.bootIntroActive) {
                if (!vm.bootIntroActive) return@LaunchedEffect
                val ms = AerialSettings.bootAnimationSeconds.coerceAtLeast(1) * 1000L
                // MainActivity sets the flag before Compose's first frame; this coroutine only ends it.
                delay(ms)
                if (vm.bootIntroActive) vm.bootIntroActive = false
                BootIntro.markPlayed(appContext)
                DiagLog.i("boot intro: finished after ${ms} ms")
            }
            // 图片壁纸走缓慢推近，视频/GIF 不动尺寸（它们本来就在动）。
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = stillZoom
                        scaleY = stillZoom
                    },
            ) {
            if (!pondOn && gifWallpaper != null) {
                coil.compose.AsyncImage(
                    model = gifWallpaper,
                    contentDescription = null,
                    imageLoader = gifLoader,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().diagLayer("gifWallpaper"),
                )
            }
            key(if (Wallpapers.aerialTransitionBackdrop != null) Wallpapers.aerialRequestVersion else -1L) {
            HomeBackground(
                // The chosen wallpaper; in "Follow App" mode, light from the focused app.
                backdrop = Wallpapers.aerialTransitionBackdrop ?: if (Wallpapers.isVideo()) {
                    Wallpapers.videoTransitionBackdrop ?: Wallpapers.shownBackdrop
                } else Wallpapers.shownBackdrop ?: ambientApp?.art?.backdrop,
                frosted = Wallpapers.shownFrosted.takeIf { Wallpapers.shownBackdrop != null },
                plate = plate,
                scroll = { scroll.value },
                collapse = collapsePx,
                cover = { filmCover.value },
                // An input's picture gets the shade a picture has; in the grid it gives way to the
                // glass, as any wallpaper does (it cannot be blurred). Not a film, moving or not
                // (the owner, 2026-10-29): since the aerial wallpaper keeps moving under keys
                // (Wallpapers.keepsMoving) it was still shaded here, a full-screen draw each frame
                // (Xiaomi MiTV-MFTR0: GPU 9.8 -> 6.9 ms a frame moving focus over the film).
                shadeMoving = sourceInput != null,
                filmStopped = { filmStopped },
                toSaver = { toSaver.value },
                // 户主要求：网格态显示视频壁纸本身，不套磨砂；只有面板打开时才模糊
                filmGlass = (Wallpapers.filmFrost ?: Wallpapers.frosted).takeIf { ccOpen && Wallpapers.moves() && Wallpapers.backdrop != null },
                saverImage = saverImage,
                saverReveal = { saverReveal.value },
                saverPush = { saverPush.value },
                lift = { lift },
                videoBackdrop = if (pondOn) false else Wallpapers.moves(),
                plain = Wallpapers.shownPlain,
                wallpaper = Wallpapers.selectedId,
                glassAwaitsStop = Wallpapers.selectedId == Wallpapers.LIVE && clipGlass == null,
                gridGlass = clipGlass,
                pictureLayer = gifWallpaper == null,
                foregroundAlpha = { uiAlpha },
            )
            }
            }

            // 锦鲤池塘（实时壁纸）：和航拍/视频壁纸同级，选中才画。
            // 没选中时这里什么都不创建；选中后离开桌面或进屏保就整个销毁，不占 GPU。
            if (pondOn) {
                app.orchard.tv.wallpaper.PondBackdrop(active = vm.resumed && !vm.screensaverVisible)
            }

            // One parent layer owns every Home foreground element during the boot intro.
            // Wallpaper and its video surface stay below this layer.
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = uiAlpha },
            ) {
            // Before Android 7 there is no picture of Home under Control Center (issue #466), so the
            // GPU draws every tile again under the panel each frame. Lite there once let the clock and
            // tiles fade out under the veil; Home looked gone behind the panel (issue #823), so they stay.
            Box(
                Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, -scroll.value.roundToInt()) },
            ) {
                val clockRight = AerialSettings.clockRight
                // The large clock stands over the top row; the small one is the time and weather in
                // one line, top left or beside the pill, so the wallpaper keeps the screen.
                if (AerialSettings.largeClock) {
                    ShelfClock(
                        now = now,
                        alignEnd = clockRight,
                        alignCenter = app.orchard.tv.settings.AerialSettings.clockPlace == app.orchard.tv.settings.ClockPlace.Center,
                        // 橙龙定制：时钟可放左边、中间、右边；中间时让整块居中
                        // （ShelfClock 只认 alignEnd，中间用外层容器居中实现）
                        modifier = Modifier
                            .diagLayer("clock")
                            .align(
                                // 橙龙定制：时钟左/中/右三档
                                when (app.orchard.tv.settings.AerialSettings.clockPlace) {
                                    app.orchard.tv.settings.ClockPlace.Right -> Alignment.TopEnd
                                    app.orchard.tv.settings.ClockPlace.Center -> Alignment.TopCenter
                                    else -> Alignment.TopStart
                                },
                            )
                            .padding(horizontal = metrics.margin)
                            .padding(top = metrics.clockY)
                            // No offscreen buffer while it fades: it would be the clock's capBox, and the
                            // Chinese, the icon and the shadows above and below it were cut off (#727).
                            .graphicsLayer {
                                alpha = 1f - (scroll.value / collapsePx * 1.6f).coerceIn(0f, 1f)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                        toSaver = { clockToSaver.value },
                        saving = vm.screensaverVisible,
                        away = carrying,
                    )
                } else if (!clockRight) {
                    CornerClock(
                        now = now,
                        modifier = Modifier
                            .diagLayer("clock")
                            .padding(start = metrics.margin, top = 28.dp)
                            .graphicsLayer {
                                alpha = 1f - (scroll.value / collapsePx * 1.6f).coerceIn(0f, 1f)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                        toSaver = { toSaver.value },
                        saving = vm.screensaverVisible,
                    )
                }

                // The rows below the shelf stay out of sight until Home scrolls to them: in one row
                // unless set to peek; in two rows always, as the second row already shows there are more.
                val hiddenFrom = when {
                    !oneRow -> columns * 2
                    !peek -> columns
                    else -> Int.MAX_VALUE
                }
                // 顶行整行聚焦放大（Quiet TV 的 DockLayout 思路）已经撤掉，改回 Halo 3.5 的做法：
                // Dock 尺寸只由「Dock 与图标大小」这一档全局缩放决定，焦点移动时整行不重排、不让位，
                // 焦点反馈只由被选中的那张卡自己放大。原来每次焦点变化都要为整行算 dockScales/dockExtra
                // 并把新的 dockScale 传给同排每一张卡，等于一次按键就让整排重组，是切应用卡顿的主因。
                // 滑动焦点框只在标准焦点样式、单屏格子、没有浮层、没在搬动时出现；
                // 高对比样式仍然由每张卡自己画粗框。
                // 不再要求「单屏格子」：以前加了 !inGrid，焦点一滚到下面那一排，公共焦点框就消失，
                // 而卡片自身那圈只在「高对比度」档才画（ringState 的 targetValue），液态透镜档于是
                // 整片没有描边。现在网格里也由这一圈负责，`focusRing = glideFocus < 0` 保证不重复画。
                val glideFocus = if (
                    AerialSettings.focusStyle != FocusStyle.HighContrast && gridEnabled &&
                    !pillFocused && overlay == Overlay.None && moving == null && !AerialSettings.lite &&
                    focusedIndex in apps.indices
                ) focusedIndex else -1

                apps.forEachIndexed { index, app ->
                    key(app.key) {
                        val (x, y) = metrics.slot(index, onTop = !inGrid)
                        val slotPx = with(density) { IntOffset(x.roundToPx(), y.roundToPx()) }
                        // 卡片位置直接跟布局走：焦点框已经不再滑动，卡片再滑就会框卡错位；
                        // 每次焦点变化都跑一遍弹簧动画也是切换应用卡顿的来源之一，一并撤掉。
                        val slot = slotPx
                        val saverFade = { ((toSaver.value - 0.05f * (index % columns)) / 0.6f).coerceIn(0f, 1f) }
                        AppTile(
                            app = app,
                            width = metrics.tileW,
                            height = metrics.tileH,
                            focusRequester = requester(app.key),
                            enabled = gridEnabled,
                            moving = moving == app.key,
                            opacity = { 1f - saverFade() },
                            onFocused = {
                                focusedKey = app.key
                                lastFocusedIndex = index
                                pillFocused = false
                            },
                            onClick = { bounds ->
                                val mover = moving
                                if (mover == null) {
                                    val folder = app.folder
                                    if (folder == null) onLaunch(app, bounds)
                                    else {
                                        // Closing the folder comes back to its tile.
                                        focusAfterOverlay = app.key
                                        indexAfterOverlay = index
                                        vm.overlay = Overlay.Folder(folder.id)
                                    }
                                }
                                // While moving, tapping a tile puts the app there; tapping the app
                                // itself is done.
                                else if (AerialSettings.desktopLocked) vm.endMove()
                                else if (mover == app.key) vm.endMove()
                                else {
                                    vm.moveBy(index - apps.indexOfFirst { it.key == mover })
                                    runCatching { requester(mover).requestFocus() }
                                }
                            },
                            onLongPress = { bounds ->
                                // Nothing to rearrange in Kids and Elders mode (#1013).
                                if (moving == null && !Restricted.active) {
                                    focusAfterOverlay = app.key
                                    indexAfterOverlay = index
                                    vm.overlay = Overlay.AppMenu(app.key, bounds ?: Rect.Zero)
                                }
                            },
                            modifier = Modifier
                                .diagLayer("tiles")
                                // Lifted on the shelf with the plate; the clock above stays put.
                                .offset { slot - IntOffset(0, lift.roundToInt()) }
                                // Into the screensaver, the apps go left to right, sinking a little.
                                // Opacity lives in the tile's own layers: another layer around it dropped
                                // the focus zoom and rounded clip on Android 9 (issue #725).
                                .offset { IntOffset(0, (saverFade() * 18.dp.toPx()).roundToInt()) }
                                .then(
                                    if (index >= hiddenFrom) Modifier.graphicsLayer {
                                        alpha = (scroll.value / collapsePx * 2.5f).coerceIn(0f, 1f)
                                        // No offscreen buffer: it would clip the focus frame to the tile.
                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                    } else Modifier,
                                ),
                            rowEnd = index % columns == columns - 1 || index == apps.lastIndex,
                            // On the glass plate only with every name shown (an earlier build showed
                            // the focused one alone there, but it sat oddly on the glass).
                            // 橙龙定制：托盘里被选中那格也要有小名字。原版把它让给左上角的大名字，
                            // 而大名字在「全部显示」模式下是不画的（见下面 dock-title 的条件），
                            // 于是被选中的 App 底下会空着。大名字确实在画时（plateNames 为 false）
                            // 这一格本来就不进这个分支，不会重复。
                            showName = plate == null || index >= columns * metrics.shelfRows || plateNames,
                            nameOnPlate = plate != null && index < columns * metrics.shelfRows,
                            focusRing = glideFocus < 0,
                        )
                    }
                }

                // 焦点框照 Halo 3.5 走：位置用弹簧插值从旧格滑到新格（划过去），焦点卡上再盖一层
                // 液态玻璃透镜（LiquidFocusLens）——两处高光 + 按下时的斜向扫光，图标比纯白描边清楚。
                if (glideFocus >= 0) {
                    val (gx, gy) = metrics.slot(glideFocus, onTop = !inGrid)
                    val slotGx = with(density) { IntOffset(gx.roundToPx(), gy.roundToPx()) }
                    val glide by animateIntOffsetAsState(
                        slotGx,
                        if (reduced) snap() else spring(dampingRatio = 0.86f, stiffness = 320f),
                        label = "focus-glide",
                    )
                    // 每次换格扫一次光，和 Halo 的 gleam 一样 300ms 收掉。
                    val gleam = remember { Animatable(0f) }
                    LaunchedEffect(glideFocus, reduced) {
                        if (reduced) gleam.snapTo(0f) else {
                            gleam.snapTo(1f)
                            gleam.animateTo(0f, tween(300, easing = Motion.EaseOut))
                        }
                    }
                    // 焦点框不再跟任何整行倍率/让位走。尺寸和位置都按「焦点态实际放大后的磁贴」算：
                    // 卡片的放大是每边多 focusedPx() 的像素（不是简单 1.10 倍）。以前框按静置尺寸画、
                    // 再往上左挪一个 inset，结果框比图标小一圈、还偏左上——就是「光标没跟图标对齐」。
                    val focusW = with(density) { focusedPx(metrics.tileW.toPx()).toDp() }
                    val focusH = with(density) { focusedPx(metrics.tileH.toPx()).toDp() }
                    val frameOffset = Modifier
                        .zIndex(1f)
                        .offset {
                            glide - IntOffset(
                                (focusedPx(metrics.tileW.toPx()) - metrics.tileW.roundToPx()) / 2,
                                lift.roundToInt() + (focusedPx(metrics.tileH.toPx()) - metrics.tileH.roundToPx()) / 2,
                            )
                        }
                    // 透镜只盖在图标本体上（和焦点框同位置、同圆角），画在描边底下。
                    // 只有「液态透镜」这一档才盖：高对比度照旧是每格自己那圈白环。
                    if (AerialSettings.focusStyle == FocusStyle.LiquidLens) Box(
                        frameOffset
                            .size(focusW, focusH)
                            .graphicsLayer { alpha = 1f - (toSaver.value / 0.6f).coerceIn(0f, 1f) }
                            .liquidFocusLens(appTileCorner(AerialSettings.compactDockCorners) * (focusW.value / metrics.tileW.value)) { gleam.value },
                    )
                    // 描边跟着一起滑（Halo 也是这圈框在滚动）：液态透镜档把描边压到 0.72，
                    // 压在玻璃高光上仍看得清轮廓，又不至于把透镜糊掉；其它档保持满不透明。
                    val strokeAlpha = if (AerialSettings.focusStyle == FocusStyle.LiquidLens) 0.72f else 1f
                    FocusGlide(
                        focusW,
                        focusH,
                        frameOffset,
                        opacity = { (1f - (toSaver.value / 0.6f).coerceIn(0f, 1f)) * strokeAlpha },
                    )
                }
            } // End of the scrolling clock/tile container.

        // 户主要求：网格态显示视频壁纸本身，不套磨砂；第一屏保持原样
        PanelBackdrop(
            Wallpapers.frosted.takeIf { Wallpapers.backdrop != null && (!pastShelf || Wallpapers.sourceInput != null) },
            { backdropFrost }, { backdropVeil },
        )

        // 橙龙定制：托盘左上角的大名字（1.3.9 的 Type.Dock 44sp），跟着底板一起淡出
        run {
            val dockApp = apps.getOrNull(focusedIndex)
            val dockShown by animateFloatAsState(
                // 橙龙定制：设置里选「全部显示」(st_names_all) 时不显示托盘左上角的大名字
                targetValue = if (dockApp != null && focusedRow == 0 && overlay == Overlay.None && !AerialSettings.showAllNames) 1f else 0f,
                animationSpec = tween(160, easing = Motion.EaseOut),
                label = "dock-title",
            )
            if (dockShown > 0.01f && dockApp != null) BasicText(
                dockApp.label,
                style = Type.Dock.copy(
                    color = Color.White,
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 14f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Visible,
                modifier = Modifier
                    .offset {
                        val top = with(density) { (metrics.topRowY - PlatePadV - 56.dp - 10.dp).toPx() }
                        val left = with(density) { metrics.margin.toPx() }
                        IntOffset(left.roundToInt(), (top - scroll.value).roundToInt())
                    }
                    .width(metrics.screenW * 0.6f)
                    .graphicsLayer {
                        val p = (scroll.value / collapsePx).coerceIn(0f, 1f)
                        alpha = (1f - (p / 0.55f).coerceIn(0f, 1f)) * (1f - toSaver.value) * dockShown
                    },
            )
        }

                // 单排 + 第二排「不露出」时，底部两个小箭头提示下面还有 App（1.3.9 就有）
        if (AerialSettings.oneRowHome && !AerialSettings.peekNextRow && apps.size > columns && !pastShelf) {
            Canvas(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp)
                    .size(26.dp, 18.dp)
                    .graphicsLayer { alpha = 0.75f * (1f - (scroll.value / collapsePx).coerceIn(0f, 1f)) },
            ) {
                val w = size.width
                val h = size.height
                val stroke = 2.2.dp.toPx()
                fun chevron(top: Float) {
                    val p = androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * 0.18f, top)
                        lineTo(w * 0.5f, top + h * 0.3f)
                        lineTo(w * 0.82f, top)
                    }
                    drawPath(p, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                chevron(0f)
                chevron(h * 0.42f)
            }
        }

        // 橙龙定制：滚进网格后，左上角留一行小时间（1.3.9 就是这样）
        if (pastShelf) {
            Column(Modifier.padding(start = metrics.margin, top = 26.dp)) {
                BasicText(
                    timeText(now),
                    style = Type.Headline.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 10f)),
                )
                BasicText(
                    dateText(now),
                    style = Type.Caption.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 10f)),
                )
            }
        }

        // 橙龙定制：桌面宠物（单只 / 家庭，大小三档）
                // 位置按旧版：托盘那一行的左边界与宽度、基线在托盘上方，家庭模式按 lane 分道。
                val petKinds = when (AerialSettings.petModeKey) {
                    // 「关」就是不画：以前这里会走到 else 分支去读 petKindKey，导致关了仍显示
                    "off" -> emptyList()
                    "family" -> {
                        // 家庭模式：按「宠物家庭」选的那一家取全部成员
                        // 从左到右：爸爸、妈妈、小的、主角
                        if (AerialSettings.petFamilyKey == "peppa") {
                            listOf(PetKind.Daddy, PetKind.Mummy, PetKind.George, PetKind.Peppa)
                        } else {
                            listOf(PetKind.Bandit, PetKind.Chilli, PetKind.Bingo, PetKind.Bluey)
                        }
                    }
                    else -> listOfNotNull(PetKind.entries.firstOrNull { it.key == AerialSettings.petKindKey })
                }.filter { it.key != "off" }
                // 滚进网格就淡出：第二屏不该看到宠物
                val petFade = (1f - (scroll.value / collapsePx).coerceIn(0f, 1f)) * (1f - toSaver.value)
                if (petKinds.isNotEmpty() && petFade > 0.01f) {
                    val rowW = metrics.tileW * columns + metrics.gap * (columns - 1)
                    val rowLeft = (metrics.screenW - rowW) / 2
                    val baseline = metrics.topRowY - PlatePadV
                    val baseSize = when (AerialSettings.petSizeKey) {
                        "small" -> 44.dp
                        "large" -> 80.dp
                        else -> 64.dp
                    }
                    val lanes = petKinds.size
                    petKinds.forEachIndexed { i, kind ->
                        DockPet(
                            kind = kind,
                            left = rowLeft,
                            span = rowW,
                            // 家庭：大小按角色不同，但脚底都在玻璃上沿（不做任何上下补偿）
                            baseline = baseline,
                            size = if (lanes > 1) baseSize * kind.roleScale else baseSize,
                            poke = 0,
                            paused = overlay != Overlay.None,
                            laneFrom = if (lanes > 1) i.toFloat() / lanes else 0f,
                            laneTo = if (lanes > 1) (i + 1).toFloat() / lanes else 1f,
                            modifier = Modifier.graphicsLayer { alpha = petFade },
                        )
                    }
                }

        // 橙龙定制：右上角只剩「控制中心」；个性化、传文件、清理都收进面板里各归各组。
        TopActions(
            onControlCenter = { actionBack = controlReq; vm.overlay = Overlay.ControlCenter() },
            controlRequester = controlReq,
            // 一直往左/往右按到底：落到第一屏（dock 那行）的第一个／最后一个 App
            leftExit = apps.firstOrNull()?.let { requester(it.key) },
            rightExit = apps.getOrNull(columns - 1)?.let { requester(it.key) },
            onLeftEdge = { focusApp(0) },
            onRightEdge = { if (apps.isNotEmpty()) focusApp((columns - 1).coerceAtMost(apps.lastIndex)) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 26.dp, end = metrics.margin - 14.dp)
                // 这一行里任何一个按钮拿到焦点，就把「焦点在顶部按钮上」置位：
                // 下面左右键的 App 行循环靠它判断，不然会用上一个 App 的旧索引把焦点带走。
                .onFocusChanged { pillFocused = it.hasFocus }
                .graphicsLayer { alpha = if (overlay == Overlay.None) 1f else 0f },
        )

        // The pill holds only the network and Control Center. The time joins it once the clock
        // above the top row has scrolled away, so the screen never shows the time twice. The small
        // clock on the right puts the time and weather just left of the pill.
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 28.dp, end = metrics.margin - 14.dp)
                .graphicsLayer { alpha = if (overlay is Overlay.ControlCenter) 0f else 1f },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!AerialSettings.largeClock && AerialSettings.clockRight) {
                CornerClock(
                    now = now,
                    modifier = Modifier
                        .diagLayer("clock")
                        .padding(end = 14.dp)
                        .graphicsLayer {
                            alpha = 1f - (scroll.value / collapsePx * 1.6f).coerceIn(0f, 1f)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                    toSaver = { toSaver.value },
                    saving = vm.screensaverVisible,
                )
            }
            // 橙龙定制：上游的控制中心胶囊已由右上角四个菜单取代

        }

            AnimatedVisibility(
                visible = moving != null,
            enter = fadeIn(tween(200, easing = Motion.EaseOut)) + slideInVertically(tween(260, easing = Motion.EaseOut)) { it / 2 },
            exit = fadeOut(tween(150, easing = Motion.EaseOut)) + slideOutVertically(tween(150, easing = Motion.EaseOut)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
        ) {
            // Screens that can be touched also say how to move with a finger.
            val touch = LocalConfiguration.current.touchscreen != Configuration.TOUCHSCREEN_NOTOUCH
            BasicText(
                stringResource(if (touch) R.string.move_hint_touch else R.string.move_hint),
                style = Type.Body,
                modifier = Modifier
                    .liquidGlass(20.dp)
                    .height(40.dp)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

            } // End of the unified Home foreground fade layer.
        } // End of the recorded Home background/foreground container.

        // The replacement snapshot must be outside the live container it hides.
        if (!vm.wallpaperLibraryOpen) homeShot?.let { shot ->
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = uiAlpha }) { drawImage(shot) }
        }

        // Once per process, while Home is idle: Control Center, then Personalize, drawn for a few
        // frames, nearly transparent, so that their first opening is not their first draw (see
        // ControlCenter, WallpaperSheet).
        var ccWarm by remember { mutableStateOf(false) }
        LaunchedEffect(vm.loaded) {
            if (!vm.loaded || ControlCenterWarmed.done) return@LaunchedEffect
            while (true) {
                delay(CC_WARM_AFTER_MS)
                val idle = SystemClock.uptimeMillis() - vm.lastInputAt > CC_WARM_AFTER_MS
                if (idle && vm.overlay == Overlay.None && !vm.screensaverVisible && vm.resumed) break
            }
            ControlCenterWarmed.done = true
            ccWarm = true
            repeat(3) { withFrameNanos { } }
            ccWarm = false
            // A frame apart, so that the two first draws do not land in the same frame.
            withFrameNanos { }
            if (vm.overlay != Overlay.None) return@LaunchedEffect
            sheetWarm = true
            repeat(3) { withFrameNanos { } }
            sheetWarm = false
        }
        // 橙龙定制：清理浮层（点清理时出现）
        CleanupOverlay(visible = vm.cleanupVisible, freedMb = vm.cleanupFreed, restricted = vm.cleanupRestricted)

        // Where the hidden-apps sheet goes back to: the page that opened it.
        var hiddenReturn by remember { mutableStateOf<Overlay>(Overlay.Wallpaper) }

        ControlCenter(
            visible = overlay is Overlay.ControlCenter && !vm.wallpaperLibraryOpen,
            page = (overlay as? Overlay.ControlCenter)?.page ?: CcPage.Main,
            vm = vm,
            now = now,
            onOpen = { vm.overlay = Overlay.None; onOpen(it) },
            onClose = { vm.overlay = Overlay.None },
            warm = ccWarm,
            onShelf = !pastShelf,
            onHiddenApps = {
                vm.whenUnlocked {
                    hiddenReturn = Overlay.ControlCenter(CcPage.Desktop)
                    vm.overlay = Overlay.HiddenApps
                }
            },
            // 常用组：应用传装开手机页，清理加速就地执行（面板不关）。两个入口都只在
            // 控制中心里，右上角不再单独放按钮。
            onOpenFiles = { actionBack = controlReq; vm.overlay = Overlay.Files },
            onWallpaper = { actionBack = controlReq; vm.overlay = Overlay.ControlCenter(CcPage.Wallpaper) },
            onCleanup = { vm.runCleanup(appContext) },
            onStartScreensaver = onStartScreensaver,
        )

        FolderView(
            name = openFolder?.let { id -> apps.firstOrNull { it.folder?.id == id }?.label },
            apps = openFolder?.let { vm.folderApps[it] }.orEmpty(),
            visible = openFolder != null,
            enabled = overlay is Overlay.Folder,
            tileW = metrics.tileW,
            tileH = metrics.tileH,
            gap = metrics.gap,
            columns = columns,
            onLaunch = onLaunch,
            onLongPress = { app, bounds ->
                if (!AerialSettings.desktopLocked) vm.overlay = Overlay.AppMenu(app.key, bounds ?: Rect.Zero, inFolder = openFolder)
            },
            onDismiss = { vm.overlay = Overlay.None },
            movingKey = vm.movingKey?.takeUnless { AerialSettings.desktopLocked },
            onMoveBy = { delta -> if (!AerialSettings.desktopLocked) vm.moveInFolderBy(delta) },
            onMoveEnd = { vm.endMove() },
        )

        val menu = overlay as? Overlay.AppMenu
        // A menu opened in a folder closes back to the folder.
        fun closeMenu() { vm.overlay = menu?.inFolder?.let { Overlay.Folder(it) } ?: Overlay.None }
        AppMenu(
            app = menu?.let { vm.entry(it.key) },
            anchor = menu?.anchor,
            inFolder = menu?.inFolder != null,
            folders = vm.folders(),
            onMove = { key ->
                val folder = (vm.overlay as? Overlay.AppMenu)?.inFolder
                if (folder != null) vm.startMoveInFolder(folder, key) else vm.startMove(key)
            },
            onHide = { key ->
                closeMenu()
                vm.hide(key)
            },
            onInfo = { closeMenu(); onAppInfo(it) },
            onUninstall = { if (!AerialSettings.desktopLocked) { closeMenu(); onUninstall(it) } },
            onUnpin = { key ->
                closeMenu()
                vm.entry(key)?.source?.let { vm.setSourcePinned(it, false) }
            },
            onResetIcon = { key ->
                closeMenu()
                vm.resetIcon(key)
            },
            onBootTarget = { key ->
                closeMenu()
                val entry = vm.entry(key)
                val source = entry?.source
                when {
                    source != null -> vm.chooseBootTarget(sourceId = source.id.takeIf { it != AerialSettings.bootSource })
                    entry != null -> vm.chooseBootTarget(pkg = key.takeIf { it != AerialSettings.bootApp })
                }
            },
            onSourceDevice = { id, device ->
                closeMenu()
                SourceLooks.chooseDevice(id, device)
            },
            onToFolder = { key, id ->
                val folderKey = vm.putInFolder(key, id)
                // From Home, focus goes to the folder the app went into.
                if (menu?.inFolder == null) focusAfterOverlay = folderKey
                closeMenu()
            },
            onOutOfFolder = { key ->
                vm.takeOutOfFolder(key)
                closeMenu()
            },
            onRenameFolder = { id, name ->
                vm.renameFolder(id, name)
                closeMenu()
            },
            onUngroup = { id ->
                vm.ungroup(id)
                closeMenu()
            },
            onDismiss = { closeMenu() },
            onPackageCopied = { pkg -> pkgToast = "已复制：" + pkg },
        )
        // 包名复制提示：2 秒后消失
        pkgToast?.let { tip ->
            LaunchedEffect(tip) {
                kotlinx.coroutines.delay(2000)
                pkgToast = null
            }
            androidx.compose.foundation.text.BasicText(
                tip,
                style = Type.Body.copy(color = Color.White),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 40.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        KidsSetupSheet(
            visible = overlay is Overlay.Kids,
            candidates = vm.kidsCandidates,
            onStart = {
                if (!Restricted.enabled) Restricted.chooseEnabled(true)
                Restricted.start()
                vm.overlay = Overlay.None
                vm.homeResetPending = true
                KidsWatch.poke()
            },
            onDismiss = { vm.overlay = Overlay.Wallpaper },
            // 开守护不要密码，关守护要：这里走家长 PIN。
            onTurnOff = { vm.whenUnlocked { Restricted.chooseEnabled(false); KidsWatch.poke() } },
        )

        // Locked mid-panel (the day's time ran out with Control Center open): the lock is all there is.
        LaunchedEffect(kidsLock != null) {
            if (kidsLock != null && vm.overlay !is Overlay.Pin) vm.overlay = Overlay.None
        }
        // 橙龙定制：到点这一层固定是桌面自己的锁屏。答题解锁由 datitv 自己计时并拉起答题页，
        // 不再往这一层加按钮，两边各归各的。
        KidsLockScreen(
            lock = kidsLock,
            pinOpen = overlay is Overlay.Pin,
            onParent = { right -> vm.overlay = Overlay.Pin(PinMode.Verify) { vm.overlay = Overlay.None; right() } },
            onLeave = { Restricted.suspend(); KidsWatch.poke() },
        )

        HiddenAppsSheet(
            visible = overlay is Overlay.HiddenApps,
            apps = vm.hiddenApps,
            onUnhide = { key ->
                vm.unhide(key)
                if (vm.hiddenApps.isEmpty()) vm.overlay = hiddenReturn
            },
            // Hidden apps are reached from Personalization or Control Center, and Back returns to
            // whichever page opened them.
            onDismiss = { vm.overlay = hiddenReturn },
        )

        // 传文件弹窗：右上角「传文件」按钮打开，显示手机页地址和二维码。
        // 粉丝要这个功能，1.4.3 恢复；求打赏现在在个性化面板里，不再占这个弹窗。
        FilesDialog(
            visible = overlay is Overlay.Files,
            onDismiss = {
                vm.ccFocusMemo[app.orchard.tv.ui.control.MEMO_MAIN] = "files"
                vm.overlay = Overlay.ControlCenter(CcPage.Main)
            },
        )

        WallpaperSheet(
            visible = overlay is Overlay.Wallpaper && !vm.wallpaperLibraryOpen,
            onSettled = { sheetIn = it },
            warm = sheetWarm,
            // 个性化面板从控制中心的「壁纸屏保」沿用下来时，关闭回到控制中心主层；
            // 直接从别处打开时也走这一条，返回不会掉回桌面。
            onDismiss = { vm.overlay = Overlay.ControlCenter(CcPage.Main) },
            hiddenCount = vm.hiddenApps.size,
            onHiddenApps = {
                vm.whenUnlocked {
                    hiddenReturn = Overlay.Wallpaper
                    vm.overlay = Overlay.HiddenApps
                }
            },
            onKids = vm::setUpKidsMode,
            onOpenLibrary = { vm.wallpaperLibraryOpen = true },
            onStartScreensaver = {
                vm.overlay = Overlay.None
                onStartScreensaver()
            },
            onPin = { on ->
                if (on) vm.overlay = Overlay.Pin(PinMode.Create) { vm.overlay = Overlay.Wallpaper }
                // Kids mode cannot be left without a PIN: it goes with it.
                else vm.whenUnlocked { AerialSettings.choosePin(null); Restricted.chooseEnabled(false); vm.overlay = Overlay.Wallpaper }
            },
        )

        // Draw above the cached Home/control panels so a focused picture is actually visible.
        if (vm.wallpaperLibraryOpen) Wallpapers.shownPlain?.let { preview ->
            Canvas(Modifier.fillMaxSize()) {
                drawImage(preview, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
            }
        }
        app.orchard.tv.ui.wallpaper.WallpaperLibrary(
            visible = vm.wallpaperLibraryOpen,
            onDismiss = { applied ->
                vm.wallpaperLibraryOpen = false
                if (applied) vm.overlay = Overlay.None
            },
        )

        val pin = overlay as? Overlay.Pin
        PinPad(
            visible = pin != null,
            mode = pin?.mode,
            fromControlCenter = pin?.returnToControlCenter == true,
            onDone = { pin?.onDone?.invoke() },
            onCancel = {
                vm.overlay = if (pin?.returnToControlCenter == true) Overlay.ControlCenter(CcPage.Main) else Overlay.None
            },
        )

        NoticeBanner(vm.notice, Modifier.align(Alignment.TopCenter).padding(top = 24.dp), vm.noticeGlyph)

        // 橙龙定制：重装/换盒子后第一次起来已经自动导回上次的配置，这里让桌面自己重建一次生效。
        val restoredHost = LocalContext.current as? Activity
        LaunchedEffect(vm.configRestored) {
            if (vm.configRestored) {
                delay(1_800)
                vm.configReloadDone()
                restoredHost?.recreate()
            }
        }

        // 黑屏屏保：在最上层再盖一层纯黑，确保没有任何壁纸/渐变透上来（电视上会看着发蓝）
        if (vm.screensaverVisible && Wallpapers.screensaver == app.orchard.tv.wallpaper.ScreensaverMode.Black) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black))
        }
        Screensaver(visible = vm.screensaverVisible, apps = apps, now = now, skips = vm.screensaverSkips, carry = when {
                filmSaver -> if (Wallpapers.isVideo()) SaverCarry.Video(homeVideo) else SaverCarry.Film(liveFilm)
                stillCarry != null -> stillCarry
                else -> null
            },
        )
    }
}

private fun cleanupText(context: android.content.Context, freedMb: Int): String = when {
    freedMb >= 1 -> context.getString(R.string.cc_cleanup_freed, freedMb)
    else -> context.getString(R.string.cc_cleanup_none)
}

/** File transfer uses the Control Center panel anchor; dismiss returns to its entry. */
@Composable
private fun FilesDialog(visible: Boolean, onDismiss: () -> Unit) {
    if (!visible) return
    val context = LocalContext.current
    var url by remember { mutableStateOf<String?>(null) }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    val qrFocus = remember { FocusRequester() }
    LaunchedEffect(qr) { if (qr != null) runCatching { qrFocus.requestFocus() } }
    LaunchedEffect(Unit) {
        DiagLog.trace("files dialog: open")
        val address = app.orchard.tv.wallpaper.PhoneServer.start(context)
        url = address
        DiagLog.trace("files dialog: server=${address != null}, drawing qr")
        // A breadcrumb either side of the pixel work: the fan's TCL crashed with us only knowing
        // that the process died in a coroutine worker.
        qr = address?.let { a ->
            runCatching {
                withContext(Dispatchers.Default) { app.orchard.tv.wallpaper.PhoneServer.qr(a).asImageBitmap() }
            }.onFailure { DiagLog.trace("files dialog: qr failed, $it") }.getOrNull()
        }
        DiagLog.trace("files dialog: qr=${qr != null}, done")
    }
    BackHandler { onDismiss() }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f))
            .dismissOnTap(onDismiss).padding(top = 30.dp, end = 28.dp),
        contentAlignment = Alignment.TopEnd,
    ) {
        Column(
            Modifier
                .width(450.dp)
                .height(382.dp)
                .consumeTaps()
                .liquidGlass(22.dp, controlCenter = true)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            app.orchard.tv.ui.components.QrPageContent(
                title = stringResource(R.string.files_dialog_title),
                address = url?.removePrefix("http://")?.removeSuffix("/"),
                hint = stringResource(R.string.files_dialog_hint),
            ) {
                if (qr != null) {
                    app.orchard.tv.ui.components.MaskedQr(
                        qr = qr,
                        size = 200.dp,
                        focusRequester = qrFocus,
                    )
                } else {
                    androidx.compose.foundation.text.BasicText(
                        stringResource(R.string.files_dialog_offline),
                        style = Type.Caption,
                    )
                }
            }
        }
    }
}

/** 传文件：中间一个弹窗，手机页地址 + 二维码，关掉回首页。 */
@Composable
private fun DonateDialog(visible: Boolean, onDismiss: () -> Unit) {
    if (!visible) return
    BackHandler { onDismiss() }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).dismissOnTap(onDismiss),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Column(
            Modifier
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                .background(Color(0xFF1C1C1E))
                .padding(28.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            androidx.compose.foundation.text.BasicText(stringResource(R.string.donate_title), style = Type.Dock)
            Spacer(Modifier.height(16.dp))
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.donate),
                contentDescription = null,
                modifier = Modifier.size(340.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.height(14.dp))
            androidx.compose.foundation.text.BasicText(
                stringResource(R.string.donate_line1),
                style = Type.Body.copy(color = app.orchard.tv.ui.theme.Palette.SecondaryLabel),
            )
            Spacer(Modifier.height(4.dp))
            androidx.compose.foundation.text.BasicText(
                stringResource(R.string.donate_line2),
                style = Type.Body.copy(color = app.orchard.tv.ui.theme.Palette.SecondaryLabel),
            )
        }
    }
}
