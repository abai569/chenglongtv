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
import androidx.compose.ui.unit.sp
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
/** 桌面无遥控操作多久后：池塘前景压暗 + 控制中心胶囊隐藏。 */
private const val IDLE_MS = 10_000L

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

/**
 * 磁贴的实际尺寸（宽、高）：预热封面（TileFaces.prepare）和实际绘制（[GridMetrics]）必须用同一套算式。
 * 以前两边各算各的：预热按 restTileWidth 算、绘制按 minOf(restTileWidth, baseW) 算，
 * 尺寸对不上 → 封面缓存永远不命中，每次进桌面都在主线程重烤一遍（应用多时明显卡）。
 */
internal fun tileSizeDp(screenW: Dp, columns: Int, square: Boolean, fishDock: Boolean): Pair<Dp, Dp> {
    val baseW = if (fishDock) 48.dp else if (square) 77.dp else 73.dp * 16f / 9f
    val tileW = if (fishDock) 48.dp else minOf(restTileWidth(screenW, columns), baseW)
    val tileH = if (fishDock) 48.dp else tileW * (if (square) 1f else 9f / 16f)
    return tileW to tileH
}

/** Grid geometry for the screen at hand. On a 1080p TV this is a 960×540 dp canvas. */
/** 拖动磁贴区时的滚动增量：攒起来由一个协程慢慢消化，别一个 delta 起一个协程。 */
private class DragAccumulator {
    var delta = 0f
    var job: kotlinx.coroutines.Job? = null
}

private class GridMetrics(screenW: Dp, screenH: Dp, val columns: Int, oneRow: Boolean, plateNames: Boolean, peek: Boolean, plate: Boolean, largeClock: Boolean, clockRight: Boolean, square: Boolean, fishDock: Boolean = false) {
    val screenW = screenW
    val margin = GridMargin
    // 小猫钓鱼：dock 按 GenTV 原版几何——小圆角方块（48dp）+ 小间距 + 整排居中，
    // 只换视觉，焦点/文件夹/拖拽逻辑全不动。第二排同样的格子，保持在屏幕中下部。
    private val size = tileSizeDp(screenW, columns, square, fishDock)
    val tileW = size.first
    val tileH = size.second
    // 剩余宽度平均分给间距，不少于 gridGap（老版 14dp 起）
    val gap = if (fishDock) 12.dp else if (columns > 1) {
        val usable = screenW - margin * 2 - tileW * columns
        maxOf(gridGap(columns), usable / (columns - 1))
    } else gridGap(columns)
    /** 小猫钓鱼下整排居中的左起点：原版 dock 不铺满屏，左下角留给三按钮。 */
    private val fishLeft = if (fishDock) (screenW - (tileW * columns + gap * (columns - 1))) / 2 else margin
    /** 第一个应用图标的左边缘：大标题跟它对齐。 */
    val leftOfFirstTile: Dp get() = fishLeft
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
        fishDock -> screenH * 0.75f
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
        return Pair(fishLeft + pitchX * (index % columns), y)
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
    // 小猫钓鱼壁纸：GenTV 原生 GL 池塘。它与锦鲤池塘互斥，桌面 UI 照常盖在上面。
    val fishOn = Wallpapers.selectedId == Wallpapers.CATFISH
    // 锦鲤池塘壁纸：跟小猫钓鱼同一套沉浸模式（方图标居中 + 左下角喂鱼 + 10s 压暗）。
    val pondWall = Wallpapers.selectedId == Wallpapers.POND
    // 两种池塘壁纸共用一套桌面 dock 模式（48dp 方图标居中、小标题、循环、唤醒）。
    val dockSmall = fishOn || pondWall
    var fishAchievements by remember { mutableStateOf(false) }
    // 小猫钓鱼的四个功能键 requester 放这一层，方便把「4 功能键 + 顶行应用」接成一个左右闭环。
    val fishAchievementReq = remember { FocusRequester() }
    val fishFishingReq = remember { FocusRequester() }
    val fishChumReq = remember { FocusRequester() }
    val fishFeedReq = remember { FocusRequester() }
    val dockFirstReq = apps.firstOrNull()?.let { requester(it.key) }
    // 原版 15 秒无操作把三按钮/dock/页眉压暗到 30%（本项目改成 10 秒），这里桌面层统一压暗。
    var fishAsleep by remember { mutableStateOf(false) }
    // 打盹唤醒用的那一次按键 code：连 KeyUp 一起吞掉，避免唤醒那下误触发按钮。
    var fishWakeKey by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(fishOn, overlay) {
        while (fishOn && overlay == Overlay.None) {
            delay(1000L)
            val idle = SystemClock.uptimeMillis() - app.orchard.tv.fish.FishScene.lastInput
            if ((idle >= IDLE_MS) != fishAsleep) {
                fishAsleep = idle >= IDLE_MS
                app.orchard.tv.fish.FishScene.asleep = fishAsleep
            }
        }
        fishAsleep = false
        app.orchard.tv.fish.FishScene.asleep = false
    }
    // 焦点在四个功能键之一上：预览层不能拿左右键去做应用行循环（focusedIndex 留着旧值），
    // 否则喂鱼/成就以外的按钮永远轮不到，必须让按钮自己的 focusProperties 链生效。
    var fishButtonFocused by remember { mutableStateOf(false) }
    // 从应用行往左跳到功能键时记住出发的那一格：成就键再往左回到它（左右大循环）。
    var fishReturnKey by remember { mutableStateOf<String?>(null) }
    // 小猫钓鱼下：左下角三按钮、右上角控制中心、应用图标同一套显隐。
    // 不再按 overlay 隐藏——打开控制中心时它们跟时钟一样留在那儿（用户 21:46 要求）；
    // 只在实际进屏保时收起。打盹只压暗不隐藏。
    val fishBarVisible = fishOn && !vm.screensaverVisible
    // 锦鲤池塘沉浸模式：10s 无操作压暗 30%（图标+左下角喂鱼键），按键唤醒。
    var pondAsleep by remember { mutableStateOf(false) }
    var homeInputAt by remember { mutableStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(pondWall && !fishOn, overlay) {
        while (pondWall && !fishOn && overlay == Overlay.None) {
            delay(1000L)
            val dim = SystemClock.uptimeMillis() - homeInputAt >= IDLE_MS
            if (dim != pondAsleep) pondAsleep = dim
        }
        pondAsleep = false
    }
    val pondBarVisible = pondWall && !vm.screensaverVisible
    val pondFeedReq = remember { FocusRequester() }
    // 打开面板：从这一刻重新打盹计时。面板期间计时循环已停（见上面的 fish/pond LaunchedEffect），
    // 关掉面板后不会一回来就因为面板里停留太久立刻淡出，也不会在面板里按一下键就让桌面亮起来。
    LaunchedEffect(overlay) {
        if (overlay != Overlay.None) {
            homeInputAt = SystemClock.uptimeMillis()
            app.orchard.tv.fish.FishScene.lastInput = SystemClock.uptimeMillis()
        }
    }
    // 从应用按 Home 回桌面：桌面只 onPause、Composable 没销毁，打盹循环在后台照跑，
    // 在应用里待过 10 秒就会把 asleep 置成压暗，回来就是暗的。所以 resumed 那一刻重置计时，
    // 只改「回桌面这一下」，10 秒打盹功能本身保留。
    LaunchedEffect(vm.resumed) {
        if (vm.resumed) {
            homeInputAt = SystemClock.uptimeMillis()
            app.orchard.tv.fish.FishScene.lastInput = SystemClock.uptimeMillis()
            fishAsleep = false
            app.orchard.tv.fish.FishScene.asleep = false
            pondAsleep = false
        }
    }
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
    // 控制中心胶囊：无操作 IDLE_MS 后隐藏；按键立即恢复。计时跟打盹共用 homeInputAt。
    // 面板展开时不计时（homeInputAt 在 overlay 打开那一下已刷新），关掉面板不会立刻又藏。
    var ccIdleHidden by remember { mutableStateOf(false) }
    LaunchedEffect(overlay) {
        while (overlay == Overlay.None) {
            delay(1000L)
            ccIdleHidden = SystemClock.uptimeMillis() - homeInputAt >= IDLE_MS
        }
        ccIdleHidden = false
    }
    var lastFocusedIndex by remember { mutableStateOf(0) }
    val focusedIndex = apps.indexOfFirst { it.key == focusedKey }
    val columns = AerialSettings.homeColumns
    // Dock focus cue: animated value is the focused icon's REAL centre in canvas px (not a
    // normalised -1..1). HomeChrome's wave uses it directly, so the trough lands dead centre over
    // the icon even at the first/last column — a linear remap drifted off there.
    // (Animation target is set below, once GridMetrics is available.)
    val dockIconCx = remember { androidx.compose.animation.core.Animatable(0f) }
    val focusedRow = if (pillFocused || focusedIndex < 0) 0 else focusedIndex / columns
    // Kids mode's lock covers Home: nothing under it takes focus.
    val kidsLock = if (Restricted.active) Restricted.lock else null
    val gridEnabled = overlay == Overlay.None && kidsLock == null && !vm.wallpaperLibraryOpen && !vm.saverLibraryOpen

    // The moving wallpaper's cover as it hands over to the screensaver.
    val filmCover = remember { Animatable(0f) }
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
    // 屏保层可见 = 真实屏保开着，或屏保库开着（弹窗背后预览屏保）。桌面视频壁纸、
    // 池塘/钓鱼的让位行为都以它为准：屏保库打开时桌面要表现得跟真实进屏保一样，
    // 视频壁纸该停的停（承接时播放器保活、画面透出），不许两套解码器同时跑。
    val saverUp = vm.screensaverVisible || vm.saverLibraryOpen
    // 这个判断的每一项都会变（封面动画、焦点行、浮层、拖拽），以前只用 screensaverVisible
    // 当 key，把它们快照在进屏保那一帧：封面动画涨上去也不重算 → 视频壁纸进屏保接不上（闪一下）。
    val filmSaverChosen = remember(
        saverUp, filmCover.value > 0.5f, focusedRow, overlay, moving,
    ) {
        saverUp && saverCarriesWallpaper(appContext) &&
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
    // A photo screensaver over a picture wallpaper carries the picture on the same way: its shading
    // lifts and it slowly draws in from just as Home shows it (HomeBackground), and the photos move
    // on from it.
    // 这几项都会变（焦点行、浮层、拖拽、壁纸图），以前只用 screensaverVisible 当 key，
    // 把它们快照在进屏保那一帧：拖动磁贴时进屏保，壁纸的静态图就接不上。
    val stillSaver = remember(
        saverUp, focusedRow, overlay, moving, Wallpapers.backdrop,
    ) {
        if (saverUp && focusedRow == 0 && overlay == Overlay.None && moving == null && Wallpapers.backdrop != null) {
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
        if (pillFocused && focusedKey != null) {
            // 状态胶囊就是右上角那颗控制中心按钮（它的 requester 是 controlReq）。
            // 以前这里用的 pillRequester 从来没挂到任何控件上，请求发出去也没人接，
            // 关掉浮层后焦点就丢在那儿了。现在用真的那个，接不住再退回磁贴。
            if (!runCatching { controlReq.requestFocus() }.getOrDefault(false)) {
                focusApp(if (index >= 0) index else lastFocusedIndex)
            }
        } else focusApp(if (index >= 0) index else if (wanted != null) indexAfterOverlay else lastFocusedIndex)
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
                // 控制中心（或其它 overlay）打开时：面板里的按键不算桌面的操作，
                // 也不触发打盹唤醒——否则面板里按一下方向键，桌面淡出会跟着亮一下，
                // 而且那次按键被唤醒逻辑吞掉，面板里的焦点不动。
                if (overlay != Overlay.None) return@onPreviewKeyEvent false
                // 锦鲤池塘沉浸模式的打盹计时源：任何按键都算「有操作」。
                homeInputAt = SystemClock.uptimeMillis()
                // 控制中心胶囊隐藏后，任何桌面按键立即让它恢复显示（不等下一秒轮询）。
                // 胶囊隐藏时已 enabled=false、焦点不在它上面，这次按键不会误触发它。
                ccIdleHidden = false
                if (dockSmall) {
                    // 打盹压暗时第一次收到遥控器信号：只把东西显示出来（唤醒），不执行这次按键；
                    // 下次按键才照常执行。KEYCODE_HOME 是系统键，不吞。
                    // 用 fishWakeKey 记住这一按的 code，连它的 KeyUp 一起吞掉，免得抬起时触发 click。
                    if (e.nativeKeyEvent.keyCode != NativeKeyEvent.KEYCODE_HOME) {
                        if (fishWakeKey != null) {
                            if (e.nativeKeyEvent.keyCode == fishWakeKey) {
                                if (e.type == KeyEventType.KeyUp) fishWakeKey = null
                                return@onPreviewKeyEvent true
                            }
                            fishWakeKey = null
                        }
                        // 锦鲤池塘打盹跟钓鱼同一套唤醒（用户 2026-12-03 对齐）。
                        val asleepNow = if (fishOn) fishAsleep else pondAsleep
                        if (asleepNow && e.type == KeyEventType.KeyDown) {
                            fishWakeKey = e.nativeKeyEvent.keyCode
                            if (fishOn) {
                                app.orchard.tv.fish.FishScene.lastInput = SystemClock.uptimeMillis()
                                fishAsleep = false
                                app.orchard.tv.fish.FishScene.asleep = false
                            } else {
                                homeInputAt = SystemClock.uptimeMillis()
                                pondAsleep = false
                            }
                            return@onPreviewKeyEvent true
                        }
                    }
                    if (fishOn) app.orchard.tv.fish.FishScene.lastInput = SystemClock.uptimeMillis()
                    // 一日鱼缘面板开着时：返回键/菜单键关掉面板，其余按键吞掉（不落到桌面）。
                    if (fishAchievements) {
                        if (e.type == KeyEventType.KeyDown && (
                                e.nativeKeyEvent.keyCode == NativeKeyEvent.KEYCODE_BACK ||
                                e.nativeKeyEvent.keyCode == NativeKeyEvent.KEYCODE_MENU
                            )
                        ) {
                            fishAchievements = false
                        }
                        return@onPreviewKeyEvent true
                    }
                }
                // The remote takes the grid back from the finger: scroll follows focus again.
                // Back leaves it to BackHandler, which needs to know the grid was dragged
                // (gesture navigation sends Back as a key too).
                if (e.nativeKeyEvent.keyCode != NativeKeyEvent.KEYCODE_BACK) dragged = false
                // Moving takes the remote here rather than on the moving tile: the tile does not
                // always get focus back when the menu closes, and focus then landed on the first
                // tile, which moved focus instead of the app (#58).
                if (moving != null) {
                    // 桌面锁定只挡桌面换位；文件夹内换位不改桌面布局，照常允许。
                    if (AerialSettings.desktopLocked && vm.movingFolder == null) {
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
                // 焦点在四个功能键上时，左右键交给按钮自己的 focusProperties 链：
                // focusedIndex 还是上次应用的旧值，这里若接管会把中间两颗按钮跳过。
                if (dockSmall && fishButtonFocused &&
                    (e.nativeKeyEvent.keyCode == NativeKeyEvent.KEYCODE_DPAD_LEFT ||
                     e.nativeKeyEvent.keyCode == NativeKeyEvent.KEYCODE_DPAD_RIGHT)
                ) return@onPreviewKeyEvent false
                // 照 1.3.9：左右到边缘时循环
                //   第一屏（dock 那行）绕回本行另一端
                //   第二屏及以后：行末往右进下一行第一个；最后一行末回第一个
                if (gridEnabled && !pillFocused && focusedIndex >= 0 && focusedIndex < apps.size) {
                    val rowStart = (focusedIndex / columns) * columns
                    val rowEnd = minOf(rowStart + columns - 1, apps.lastIndex)
                    val topRow = focusedIndex < columns
                    when (e.nativeKeyEvent.keyCode) {
                        NativeKeyEvent.KEYCODE_DPAD_RIGHT -> if (focusedIndex == rowEnd) {
                            // 小猫钓鱼：顶行最后一格往右绕回第一个功能键（成就）；
                            // 锦鲤池塘只有一个喂鱼键，顶行末尾往右直接绕回它。
                            if (fishOn && topRow) {
                                runCatching { fishAchievementReq.requestFocus() }
                            } else if (pondWall && topRow) {
                                runCatching { pondFeedReq.requestFocus() }
                            } else {
                                val next = when {
                                    topRow -> rowStart
                                    focusedIndex >= apps.lastIndex -> 0
                                    else -> focusedIndex + 1
                                }
                                focusApp(next)
                            }
                            return@onPreviewKeyEvent true
                        }
                        NativeKeyEvent.KEYCODE_DPAD_LEFT -> if (focusedIndex == rowStart) {
                            // 小猫钓鱼/锦鲤池塘：任意一行第一格往左都落到左下角喂鱼按钮（功能键加入左右
                            // 大循环），并记住出发点；成就键/喂鱼键再往左回到这一格。
                            if (dockSmall) {
                                fishReturnKey = focusedKey
                                runCatching { (if (fishOn) fishFeedReq else pondFeedReq).requestFocus() }
                            } else {
                                focusApp(if (topRow) rowEnd else focusedIndex - 1)
                            }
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
        val metrics = remember(maxWidth, maxHeight, columns, oneRow, plateNames, peek, hasPlate, largeClock, clockRightNow, squareIconsNow, fishOn, pondWall) {
            GridMetrics(maxWidth, maxHeight, columns, oneRow, plateNames, peek, hasPlate, largeClock, clockRightNow, squareIconsNow, fishOn || pondWall)
        }
        val collapsePx = with(density) { metrics.collapse.toPx() }

        // Focus icon's real centre/width for the dock wave (metrics is only available in this scope).
        val dockIconW = with(density) { metrics.tileW.toPx() }
        LaunchedEffect(focusedIndex, columns, AerialSettings.dockWave, AerialSettings.dockUnderline, metrics) {
            val col = if (focusedIndex < 0) 0 else focusedIndex % columns
            val targetCx = with(density) { (metrics.leftOfFirstTile + metrics.pitchX * col + metrics.tileW / 2f).toPx() }
            if (!AerialSettings.dockWave && !AerialSettings.dockUnderline) {
                dockIconCx.snapTo(targetCx)
            } else {
                dockIconCx.animateTo(targetCx, spring(dampingRatio = 1f, stiffness = 420f))
            }
        }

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
            AerialSettings.clockRight,
            AerialSettings.weatherStyle,
            Weather.place, Weather.now, AerialSettings.showWeather,
            // 面板开着时背后是这张快照，下面这些开关都要重拍一次，否则改了看不到（运存、底板样式就是漏在这里）。
            AerialSettings.showDeviceCapacity, AerialSettings.liquidPlate, AerialSettings.glassLiquid,
            oneRow, peek, AerialSettings.showAllNames, squareIconsNow, columns,
            hasPlate, AerialSettings.plateOpacity, AerialSettings.focusStyle, AerialSettings.effects,
            AerialSettings.compactDockCorners,
            // 宠物在控制中心里改时，背后是这张静态快照：不把这些 key 列进来，改了形象/家庭/动作
            // 要等关掉面板撤掉快照才看得到（用户实测「退出控制中心才换」）。
            AerialSettings.petModeKey, AerialSettings.petFamilyKey, AerialSettings.petKindKey,
            AerialSettings.petDances, AerialSettings.petSizeKey,
            Wallpapers.selectedId, Wallpapers.backdrop, apps,
        ) {
            val opening = homeShot == null
            homeShot = null
            vm.homeShotUp = false
            // A WebView pond must remain live behind the panel, not be replaced by a still snapshot.
            // 小猫钓鱼的 GL 池塘也一样：SurfaceView 截不进 toImageBitmap，快照会变成全黑，
            // 所以猫钓鱼下保持实时画面，不生成快照。
            if (!ccOpen || Wallpapers.moves() || Wallpapers.pondSelected ||
                Wallpapers.selectedId == Wallpapers.CATFISH ||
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

        // 拖动：以前每个 delta 起一个协程，snapTo 的先后跟手指的先后对不上，
        // 快速拖动时图标跟手会漂。现在只留一个协程：新的 delta 累加进去，由它接着算。
        val dragAcc = remember { DragAccumulator() }
        val dragState = rememberDraggableState { delta ->
            dragged = true
            dragAcc.delta += delta
            if (dragAcc.job?.isActive != true) {
                dragAcc.job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    while (true) {
                        val d = dragAcc.delta
                        if (d == 0f) break
                        dragAcc.delta = 0f
                        scroll.snapTo(scroll.value - d)
                    }
                }
            }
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
        // Owner video wallpaper keeps playing through every overlay opened inside Home.
        // 屏保层可见时（真实屏保或屏保库）桌面视频不自己动：承接时交给屏保画面透出，
        // 不承接时直接停，屏保/预览自己放。
        val videoFilmMoves = vm.filmFront && !saverUp
        val sourceInput = Wallpapers.sourceInput
        // 锦鲤池塘就是一张壁纸：选中它时动态壁纸（视频/手机投图）不再解码，免得两套一起耗。
        // 这时「壁纸选择」本身指的就是池塘，换掉池塘就是换壁纸，不存在池塘盖在别人上面。
        val pondOn = Wallpapers.selectedId == Wallpapers.POND
        // 池塘屏保：桌面那口池塘直接当屏保接着游，不再另开一个 WebView（另开一个要重载十几秒，
        // 两个实例还不共享存档）。所以屏保起来时桌面图标要让开，池塘自己占满屏。
        val pondSaver = pondOn && saverUp &&
            Wallpapers.screensaver == app.orchard.tv.wallpaper.ScreensaverMode.Pond &&
            app.orchard.tv.wallpaper.PondAssets.ready
        // 池塘屏保时桌面这一层淡掉（图标、时钟让位给池塘）。
        val fishSaverEarly = fishOn && saverUp &&
            (Wallpapers.screensaver == app.orchard.tv.wallpaper.ScreensaverMode.Pond ||
             Wallpapers.screensaver == app.orchard.tv.wallpaper.ScreensaverMode.Catfish)
        val homeAlpha by animateFloatAsState(
            targetValue = if (pondSaver || fishSaverEarly) 0f else 1f,
            animationSpec = tween(if (pondSaver || fishSaverEarly) 420 else 260),
            label = "pondSaverHome",
        )
        // 切图标样式（横幅/方格）整屏重做时，前景淡出再淡入，掩盖那一下卡顿。
        // 设置面板画在这一层外面，操作时不受影响。
        val iconSwitchAlpha by animateFloatAsState(
            targetValue = if (vm.iconStyleSwitching) 0f else 1f,
            animationSpec = tween(if (vm.iconStyleSwitching) 150 else 220, easing = Motion.EaseOut),
            label = "iconStyleSwitch",
        )
        // Nothing over Home blurs it: a paused film stays (why: at VideoWallpaper below).
        val filmStandsIn = overlay == Overlay.None || overlay is Overlay.ControlCenter || overlay is Overlay.Wallpaper ||
            (overlay is Overlay.AppMenu && overlay.inFolder == null)
        // 橙龙定制：航拍壁纸已整体去掉（户主 2026-12-03），动态壁纸只剩自定义视频和信号源。
        if (!pondOn) when {
            // Anew for each choice, so another of the owner's videos does not keep the last one's player.
            Wallpapers.isVideo() -> key(Wallpapers.selectedId) {
                DiagLog.trace("video wallpaper in: keep=${vm.filmFront && !saverUp && (overlay == Overlay.None || filmSaver)} overlay=$overlay")
                VideoWallpaper(
                    moving = videoFilmMoves,
                    // 面板/弹窗打开时仍保持视频播放，避开 TCL 上的 SIGSEGV；
                    // 屏保层可见时跟真实屏保同一套：承接的保活（hold），不承接的停（keep=false）。
                    keep = vm.filmFront && !saverUp,
                    hold = filmSaver && vm.filmFront,
                    home = homeVideo,
                    standIn = filmStandsIn,
                    lastInputAt = vm.lastInputAt,
                    cover = filmCover,
                )
            }
            sourceInput != null -> SourceWallpaper(sourceInput, show = vm.resumed && !saverUp, cover = filmCover)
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
                val left = metrics.leftOfFirstTile
                Rect(
                    (left - PlatePadH).toPx(),
                    (metrics.topRowY - PlatePadV).toPx(),
                    (left + metrics.pitchX * (columns - 1) + metrics.tileW + PlatePadH).toPx(),
                    (metrics.topRowY + metrics.tileH + PlatePadV + metrics.firstGap + second).toPx(),
                )
            }
            // Another wallpaper chosen: nothing shows through until the new one has a frame.
            LaunchedEffect(Wallpapers.selectedId) { filmCover.snapTo(0f) }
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
            HomeBackground(
                // The chosen wallpaper; in "Follow App" mode, light from the focused app.
                backdrop = if (Wallpapers.isVideo()) {
                    Wallpapers.videoTransitionBackdrop ?: Wallpapers.shownBackdrop
                } else Wallpapers.shownBackdrop ?: ambientApp?.art?.backdrop,
                frosted = Wallpapers.shownFrosted.takeIf { Wallpapers.shownBackdrop != null },
                plate = plate,
                scroll = { scroll.value },
                collapse = collapsePx,
                dockIconCx = { dockIconCx.value },
                dockIconW = dockIconW,
                dockWave = AerialSettings.dockWave,
                cover = { filmCover.value },
                // An input's picture gets the shade a picture has; in the grid it gives way to the
                // glass, as any wallpaper does (it cannot be blurred).
                shadeMoving = sourceInput != null,
                filmStopped = { 0f },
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
                pictureLayer = gifWallpaper == null,
                foregroundAlpha = { uiAlpha },
            )
            }

            // 锦鲤池塘（实时壁纸）：和航拍/视频壁纸同级，选中才画。
            // 没选中时这里什么都不创建；选中后这个 WebView 就一直留着：离开桌面、进屏保、别的
            // 应用抢到前台都不销毁，回来接着游，不用重新加载那十几秒。
            // 看不见的时候只是让页面停下画（省电），不占 GPU。
            if (pondOn) {
                app.orchard.tv.wallpaper.PondBackdrop(
                    active = true,
                    running = vm.resumed && (!saverUp || pondSaver),
                )
            }
            // 小猫钓鱼：原生 GL 池塘壁纸。屏保设为池塘时同一个实例继续游，不另开。
            val fishSaver = fishOn && saverUp &&
                (Wallpapers.screensaver == app.orchard.tv.wallpaper.ScreensaverMode.Pond ||
                 Wallpapers.screensaver == app.orchard.tv.wallpaper.ScreensaverMode.Catfish)
            if (fishOn) {
                app.orchard.tv.fish.FishBackdrop(
                    active = true,
                    running = vm.resumed && (!saverUp || fishSaver),
                    // 钓鱼屏保：小猫一直钓不睡觉（会话结束自动重开）。
                    screensaverFishing = saverUp &&
                        Wallpapers.screensaver == app.orchard.tv.wallpaper.ScreensaverMode.Catfish,
                )
            }

            // One parent layer owns every Home foreground element during the boot intro.
            // Wallpaper and its video surface stay below this layer.
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    // 小猫钓鱼/锦鲤池塘打盹（10s 无操作）：整个前景一起压暗到 30%（原版三按钮+dock+页眉同时压暗）。
                    // 之前只压暗了三按钮，应用/时钟/控制中心没跟上。
                    alpha = uiAlpha * homeAlpha * iconSwitchAlpha * (if ((fishOn && fishAsleep) || (pondWall && pondAsleep)) 0.3f else 1f)
                },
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
                // 滑行焦点框：两档（标准/液态透镜）都由它负责，网格里也一样。高对比度档已删
                // （2026-12-11），`focusRing = glideFocus < 0` 保证不重复画。
                val glideFocus = if (
                    gridEnabled &&
                    !pillFocused && !fishButtonFocused && overlay == Overlay.None && moving == null && !AerialSettings.lite &&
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
                            // 小猫钓鱼/锦鲤池塘下图标只有 48dp，桌面那套 14dp/21dp 圆角显得太大，按小图标比例缩到 8dp。
                            cornerOverride = if (fishOn || pondWall) 8.dp else null,
                            focusRequester = requester(app.key),
                            enabled = gridEnabled,
                            moving = moving == app.key,
                            // 小猫钓鱼：应用图标跟三按钮同显隐；不是小猫钓鱼时恒 1。
                            opacity = { (if ((fishOn && !fishBarVisible) || (pondWall && !pondBarVisible)) 0f else 1f) * (1f - saverFade()) },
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
                                // 小猫钓鱼/锦鲤池塘：顶行每个应用往上按都落到右上角控制中心按钮，
                                // 第一格往左落到左下角喂鱼键（左右大循环的入口）。
                                .then(if (dockSmall && index < columns) Modifier.focusProperties {
                                    // 第一格往左落到左下角喂鱼键（左右大循环的入口）。
                                    // 喂鱼键只在没进屏保时挂着（屏保里那排按钮不画）：指向一个
                                    // 没挂载的 requester，左键就彻底没反应，所以那时候不接。
                                    val feed = when {
                                        fishOn && fishBarVisible -> fishFeedReq
                                        pondWall && pondBarVisible -> pondFeedReq
                                        else -> null
                                    }
                                    // 只给顶行第一格接喂鱼键：744 行已负责所有行的第一格（并记 fishReturnKey），
                                    // 这里若把整个顶行都指向喂鱼，第 2~6 格往左就全跳回喂鱼，没法逐格退回。
                                    left = if (index == 0) (feed ?: FocusRequester.Default) else FocusRequester.Default
                                    up = controlReq
                                } else Modifier)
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
                            // 小猫钓鱼：原版 dock 图标不画名字（选中时上方大名字照旧）。
                            // 小猫钓鱼/锦鲤池塘**只在玻璃板那一排**不画名字，让给左上角的大名字；
                            // 第二屏、普通网格照常显示——之前把 !(fishOn||pondWall) 加到了全局，
                            // 结果选中第二屏的应用时图标下面空空一片。
                            showName = plate == null || index >= columns * metrics.shelfRows ||
                                (!(fishOn || pondWall) && plateNames),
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
                    // 扫光独立动画：人眼要看清得 1.5 秒，不能跟透镜的 300ms gleam 共用。
                    val sweep = remember { Animatable(0f) }
                    LaunchedEffect(glideFocus, reduced, AerialSettings.dockSweep) {
                        if (reduced || !AerialSettings.dockSweep) sweep.snapTo(0f) else {
                            sweep.snapTo(0f)
                            // 扫 1 次，2 秒扫过。
                            sweep.animateTo(1f, tween(2000, easing = androidx.compose.animation.core.LinearEasing))
                        }
                    }
                    // 跑马灯：一道涟漪光带沿图标边框顺时针转 1 圈（2 秒），转完消失。
                    // 光带占周长 0.28，前缘必须走到 1.28 尾部才越过起点算跑完整圈；
                    // 原来只走到 1 就把尾部裁了，看着像没转完。目标改成 1.28，时长仍是 2 秒。
                    val marquee = remember { Animatable(0f) }
                    val marqueeTarget = 1.28f
                    LaunchedEffect(glideFocus, reduced, AerialSettings.dockMarquee) {
                        if (reduced || !AerialSettings.dockMarquee) marquee.snapTo(0f) else {
                            marquee.snapTo(0f)
                            marquee.animateTo(marqueeTarget, tween(2000, easing = androidx.compose.animation.core.LinearEasing))
                        }
                    }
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
                        // 焦点框圆角跟图标：小猫钓鱼/锦鲤池塘下都是 8dp。
                        cornerOverride = if (dockSmall) 8.dp else null,
                    )
                    // 焦点下划线：图标下沿下方 6dp 画一条粗线，规格跟焦点框（白、3dp）。
                    // 用同一个 frameOffset 跟着滑，所以换格时和焦点框同步移动。
                    if (AerialSettings.dockUnderline) Canvas(
                        frameOffset.size(focusW, focusH + 12.dp)
                            .graphicsLayer { alpha = 1f - (toSaver.value / 0.6f).coerceIn(0f, 1f) },
                    ) {
                        val y = focusH.toPx() + 6.dp.toPx()
                        val w = size.width * 0.8f
                        drawRoundRect(
                            Color.White,
                            topLeft = androidx.compose.ui.geometry.Offset((size.width - w) / 2f, y),
                            size = androidx.compose.ui.geometry.Size(w, 3.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()),
                        )
                    }
                    // 扫光：一片光从图标左上扫到右下，扫 1 次（2 秒），扫完消失。
                    // 白色图标上看白色高光会看不见：按焦点图标主色亮度选白光/暗光。
                    if (AerialSettings.dockSweep && sweep.value < 1f) Canvas(
                        frameOffset.size(focusW, focusH)
                            .graphicsLayer { alpha = 1f - (toSaver.value / 0.6f).coerceIn(0f, 1f) },
                    ) {
                        val t = sweep.value.coerceIn(0f, 1f)
                        val w = size.width; val h = size.height
                        val span = (w + h) * 0.85f          // 光带更宽，过渡更柔
                        val cx = -span + (w + span * 2f) * t
                        val cy = -span + (h + span * 2f) * t
                        val radius = appTileCorner(AerialSettings.compactDockCorners).toPx() * (focusW.value / metrics.tileW.value)
                        val start = androidx.compose.ui.geometry.Offset(cx - span / 2f, cy - span / 2f)
                        val end = androidx.compose.ui.geometry.Offset(cx + span / 2f, cy + span / 2f)
                        // 焦点图标偏亮就用深色光，否则用白色高光，保证两种图标都看得见。
                        val tint = apps.getOrNull(glideFocus)?.art?.tint ?: Color.White
                        val lum = 0.299f * tint.red + 0.587f * tint.green + 0.114f * tint.blue
                        val peak = if (lum > 0.6f) Color.Black.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.55f)
                        val feather: List<Pair<Float, Color>> = listOf(
                            0.00f to Color.Transparent,
                            0.28f to peak.copy(alpha = peak.alpha * 0.36f),
                            0.50f to peak,
                            0.72f to peak.copy(alpha = peak.alpha * 0.36f),
                            1.00f to Color.Transparent,
                        )
                        clipRect {
                            drawRoundRect(
                                androidx.compose.ui.graphics.Brush.linearGradient(*feather.toTypedArray(), start = start, end = end),
                                topLeft = androidx.compose.ui.geometry.Offset.Zero,
                                size = androidx.compose.ui.geometry.Size(w, h),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                            )
                        }
                    }
                    // 跑马灯：一道涟漪光带沿图标边框顺时针转 3 圈（过四个角），转完消失。
                    // 光带前缘亮、尾部渐淡；白图标上换成暗带保证可见。
                    if (AerialSettings.dockMarquee && marquee.value < marqueeTarget) Canvas(
                        frameOffset
                            .offset { IntOffset(-(2.25.dp.toPx()).roundToInt(), -(2.25.dp.toPx()).roundToInt()) }
                            .size(focusW + 4.5.dp, focusH + 4.5.dp)
                            .graphicsLayer { alpha = 1f - (toSaver.value / 0.6f).coerceIn(0f, 1f) },
                    ) {
                        val lap = marquee.value
                        val frac = lap % 1f
                        val out = 2.25.dp.toPx()
                        val radius = appTileCorner(AerialSettings.compactDockCorners).toPx() * (focusW.value / metrics.tileW.value) + out
                        val path = androidx.compose.ui.graphics.Path().apply {
                            addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    out, out, size.width - out, size.height - out,
                                    androidx.compose.ui.geometry.CornerRadius(radius, radius),
                                ),
                                androidx.compose.ui.graphics.Path.Direction.Clockwise,
                            )
                        }
                        val pm = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
                        val len = pm.length
                        val tint = apps.getOrNull(glideFocus)?.art?.tint ?: Color.White
                        val lum = 0.299f * tint.red + 0.587f * tint.green + 0.114f * tint.blue
                        val base = if (lum > 0.6f) Color.Black else Color.White
                        val band = len * 0.28f                          // 光带长度（约周长 1/4，跨一个角）
                        val segments = 12                               // 切成小段做头亮尾淡
                        val segLen = band / segments
                        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx())
                        val head = ((frac * len) % len + len) % len
                        for (k in 0 until segments) {
                            // k=0 前缘（最亮），越靠尾部越淡。
                            val a = (1f - k / segments.toFloat()) * 0.5f
                            val from = ((head - k * segLen) % len + len) % len
                            val to = from - segLen
                            val ranges = if (to >= 0f) listOf(to to from) else listOf(0f to from, (to + len) to len)
                            ranges.forEach { (s, e) ->
                                val seg = androidx.compose.ui.graphics.Path().apply { pm.getSegment(s, e, this, true) }
                                drawPath(seg, base.copy(alpha = a), style = stroke)
                            }
                        }
                    }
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
                // 小猫钓鱼下不按 overlay 隐藏：打开控制中心时大标题跟时钟一样留着。
                targetValue = if (dockApp != null && focusedRow == 0 && (!dockSmall || overlay == Overlay.None) && !AerialSettings.showAllNames) 1f else 0f,
                animationSpec = tween(160, easing = Motion.EaseOut),
                label = "dock-title",
            )
            if (dockShown > 0.01f && dockApp != null) BasicText(
                dockApp.label,
                // 小猫钓鱼/锦鲤池塘下图标是 48dp 小方块，大名字按原版比例调小（44sp → 22sp）。
                style = (if (dockSmall) Type.Dock.copy(fontSize = 22.sp) else Type.Dock).copy(
                    color = Color.White,
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 14f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Visible,
                modifier = Modifier
                    .offset {
                        // 小猫钓鱼/锦鲤池塘下图标只有 48dp（普通桌面 77dp），标题紧贴图标上方，不再按大图标抬高。
                        val top = with(density) {
                            // 22sp 标题约 26dp 高，底部距 48dp 图标上沿留 5dp 间距。
                            (if (dockSmall) metrics.topRowY - 31.dp else metrics.topRowY - PlatePadV - 56.dp - 10.dp).toPx()
                        }
                        // 小猫钓鱼/锦鲤池塘下 dock 整排居中，大名字必须跟第一个应用左对齐（fishLeft），不是页边距。
                        val left = with(density) { (if (dockSmall) metrics.leftOfFirstTile else metrics.margin).toPx() }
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
                    .graphicsLayer { alpha = 0.75f * (1f - (scroll.value / collapsePx).coerceIn(0f, 1f)) * (1f - toSaver.value) },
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

        // 左下角三按钮：小猫钓鱼壁纸下才挂，钓鱼/喂鱼/成就全按 GenTV 原版。
        // 右上角那颗喂鱼胶囊此时隐藏（左下角已经有喂鱼，不再重复占位）。
        FisherBar(
            modifier = Modifier.align(Alignment.BottomStart),
            active = fishBarVisible,
            achievementRequester = fishAchievementReq,
            fishingRequester = fishFishingReq,
            chumRequester = fishChumReq,
            feedRequester = fishFeedReq,
            dockFirst = dockFirstReq,
            onAchievements = { fishAchievements = true },
            // 打盹压暗已由整个前景层统一处理，这里不再单独传，避免 0.3×0.3 叠成 0.09。
            asleep = false,
            controlCenter = controlReq,
            // 功能键按下键落到第二行第一个应用。
            downTo = apps.getOrNull(columns)?.let { requester(it.key) } ?: dockFirstReq,
            // 成就键往左回到出发的那一格；没有记录（比如从控制中心下来）回第一行最后一格。
            leftExit = run {
                val at = fishReturnKey?.let { k -> apps.indexOfFirst { it.key == k } }
                apps.getOrNull(if (at != null && at >= 0) at else (columns - 1))?.let { requester(it.key) }
            },
            onFishFocus = { fishButtonFocused = it },
        )
        FishCatchToast(visible = fishOn && app.orchard.tv.fish.FishScene.catchMessage.isNotEmpty())
        FishAchievementPanel(visible = fishOn && fishAchievements, onDismiss = { fishAchievements = false })
        // 锦鲤池塘沉浸模式：左下角单颗喂鱼键（右上角那颗胶囊撤掉）。
        // 左右大循环：喂鱼键往左回出发的那一格（没记过就回顶行最后一格），往右也回顶行最后一格。
        PondFeedBar(
            modifier = Modifier.align(Alignment.BottomStart),
            active = pondBarVisible,
            feedRequester = pondFeedReq,
            controlCenter = controlReq,
            leftTo = run {
                val at = fishReturnKey?.let { k -> apps.indexOfFirst { it.key == k } }
                apps.getOrNull(if (at != null && at >= 0) at else (columns - 1))?.let { requester(it.key) }
            },
            rightTo = apps.getOrNull(columns - 1)?.let { requester(it.key) },
            // 按「下」回到 dock 第一格（不接的话焦点原地不动）。
            downTo = dockFirstReq,
            onFocus = { fishButtonFocused = it },
        )

        // 橙龙定制：右上角只剩「控制中心」；个性化、传文件、清理都收进面板里各归各组。
        // 锦鲤池塘的喂鱼键已移到左下角（跟小猫钓鱼同一套），右上角不再放喂鱼胶囊。
        TopActions(
            onControlCenter = { actionBack = controlReq; vm.overlay = Overlay.ControlCenter() },
            controlRequester = controlReq,
            // 无操作 IDLE_MS 后胶囊隐藏：不可聚焦、焦点自动离开，按键立即恢复显示。
            enabled = !ccIdleHidden,
            onFeed = null,
            // 一直往左/往右按到底：落到第一屏（dock 那行）的第一个／最后一个 App
            leftExit = apps.firstOrNull()?.let { requester(it.key) },
            rightExit = apps.getOrNull(columns - 1)?.let { requester(it.key) },
            onLeftEdge = { focusApp(0) },
            onRightEdge = { if (apps.isNotEmpty()) focusApp((columns - 1).coerceAtMost(apps.lastIndex)) },
            // 小猫钓鱼/锦鲤池塘：控制中心按钮按下键回 dock 第一格，形成上下闭环。
            downTo = if (dockSmall) dockFirstReq else null,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 26.dp, end = metrics.margin - 14.dp)
                // 这一行里任何一个按钮拿到焦点，就把「焦点在顶部按钮上」置位：
                // 下面左右键的 App 行循环靠它判断，不然会用上一个 App 的旧索引把焦点带走。
                .onFocusChanged { pillFocused = it.hasFocus }
                .graphicsLayer {
                    // 右上角胶囊在控制中心展开时一律隐藏（2026-12-05 用户拍板，推翻 21:46 的
                    // 「小猫钓鱼下留着」做法：面板展开时这个按钮露在边上不好看）。
                    // 只改这一处的 alpha，不动 fishBarVisible —— 左下角按钮和应用图标还按原逻辑显示。
                    alpha = when {
                        ccIdleHidden -> 0f
                        fishOn -> if (fishBarVisible && overlay == Overlay.None) 1f else 0f
                        pondWall -> if (pondBarVisible && overlay == Overlay.None) 1f else 0f
                        else -> if (overlay == Overlay.None && !vm.screensaverVisible) 1f else 0f
                    }
                },
        )

        // The pill holds only the network and Control Center. The time joins it once the clock
        // above the top row has scrolled away, so the screen never shows the time twice. The small
        // clock on the right puts the time and weather just left of the pill.
        Row(
            Modifier
                .align(Alignment.TopEnd)
                // 橙龙定制：右上角有控制中心胶囊，小钟靠右时要往左让开这一排的宽度，否则重叠。
                .padding(top = 28.dp, end = metrics.margin - 14.dp + if (!AerialSettings.largeClock && AerialSettings.clockRight) {
                    116.dp
                } else 0.dp),
            // 上游这里在控制中心打开时把整行藏掉（这行原本放控制中心胶囊，藏是对的）；
            // 现在只剩小时钟，再藏就会让壁纸页里选「右」看不到变化，关面板才出现。
            // 改成一直显示：面板区域它自然被盖住，露出的地方即时生效。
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
            visible = overlay is Overlay.ControlCenter && !vm.wallpaperLibraryOpen && !vm.saverLibraryOpen,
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
                // 跟桌面长按一致：锁定桌面也能弹菜单（文件夹内换位不改桌面布局）。
                if (moving == null && !Restricted.active) {
                    vm.overlay = Overlay.AppMenu(app.key, bounds ?: Rect.Zero, inFolder = openFolder)
                }
            },
            onDismiss = { vm.overlay = Overlay.None },
            movingKey = vm.movingKey,
            onMoveBy = { delta -> vm.moveInFolderBy(delta) },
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
            visible = overlay is Overlay.Wallpaper && !vm.wallpaperLibraryOpen && !vm.saverLibraryOpen,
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
            onOpenSaverLibrary = { vm.saverLibraryOpen = true },
            onOpenCatfish = { vm.overlay = Overlay.ControlCenter(CcPage.Catfish) },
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

        // 屏保层：真实屏保走这里（可见时盖住桌面）；屏保库打开时也走这里——弹窗背后
        // 跑的就是真实屏保，焦点停在库的卡片上时临时放那张（Wallpapers.saverPreview）。
        // 必须在库弹窗之前组合：两者同时可见时屏保要垫在弹窗底下。
        // 黑屏屏保：在最上层再盖一层纯黑，确保没有任何壁纸/渐变透上来（电视上会看着发蓝）
        if ((vm.screensaverVisible || vm.saverLibraryOpen) &&
            Wallpapers.screensaver == app.orchard.tv.wallpaper.ScreensaverMode.Black) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black))
        }
        Screensaver(visible = vm.screensaverVisible || vm.saverLibraryOpen, apps = apps, now = now, skips = vm.screensaverSkips, carry = when {
                filmSaver -> SaverCarry.Video(homeVideo)
                stillCarry != null -> stillCarry
                else -> null
            },
        )

        // Draw above the cached Home/control panels so a focused picture is actually visible.
        // 视频壁纸时打开库不盖这层大图：plain 是视频的海报帧，盖上去就像视频卡住不动了；
        // 让下面的视频透出来照常播。焦点落到卡片上（有预览图）才盖。
        // 屏保库不走这层：它的背景预览是上面真实跑着的屏保，不是桌面壁纸的大图。
        if (vm.wallpaperLibraryOpen && (Wallpapers.previewId != null || !Wallpapers.isVideo())) Wallpapers.shownPlain?.let { preview ->
            Canvas(Modifier.fillMaxSize()) {
                drawImage(preview, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
            }
        }
        // 壁纸库 / 屏保库：同一个弹窗。屏保库（saverMode）由「视频图片」入口打开，
        // 标题换「屏保库」，确定键选屏保素材而不是壁纸。
        // 选完（applied）不关 overlay：回到打开前的界面（控制中心那一页 / 个性化抽屉），
        // 用户可能还要继续调别的设置；只有按返回退出才走原 overlay 自身的关闭逻辑。
        app.orchard.tv.ui.wallpaper.WallpaperLibrary(
            visible = vm.wallpaperLibraryOpen || vm.saverLibraryOpen,
            onDismiss = { _ ->
                vm.wallpaperLibraryOpen = false
                vm.saverLibraryOpen = false
            },
            saverMode = vm.saverLibraryOpen,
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
            MenuRow(
                app.orchard.tv.ui.theme.Glyph.ChevronLeft, stringResource(R.string.files_dialog_title),
                onClick = onDismiss,
            )
            app.orchard.tv.ui.components.QrPageContent(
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
