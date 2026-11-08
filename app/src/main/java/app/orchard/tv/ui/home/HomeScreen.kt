package app.orchard.tv.ui.home

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.orchard.tv.CcPage
import app.orchard.tv.apps.SourceLooks
import app.orchard.tv.HomeViewModel
import app.orchard.tv.Overlay
import app.orchard.tv.R
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.ui.control.ControlCenter
import app.orchard.tv.ui.wallpaper.WallpaperSheet
import app.orchard.tv.wallpaper.ScreensaverMode
import app.orchard.tv.wallpaper.Wallpapers
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Type
import androidx.compose.runtime.snapshotFlow
import app.orchard.tv.system.DiagLog
import app.orchard.tv.system.LaunchFallback
import app.orchard.tv.system.NetKind
import app.orchard.tv.system.SystemProbe
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Room under the tiles for every app's name, when all are shown. */
private val NameRoom = 22.dp

/** The plate's distance from the bottom edge with no second row peeking: as from the sides. */
private val PlateMarginBottom = 30.dp

/** How much taller the glass plate grows to hold the top row's names, with the second row kept clear of it. */
private val PlateNameRoom = 28.dp

/**
 * The dock's title: the focused app's name in large type, just above the plate's top-left corner,
 * on the wallpaper. The plate keeps its size: a title in it made the plate taller for one line.
 */
// 56dp for the 44sp title that sits in it.
private val DockTitleRoom = 56.dp

/** 家庭模式四只一起出现，整体缩一点才放得下。 */
private val FamilyScale = 0.85f

/** Clear air between the title's box and the plate's top edge. */
private val DockTitleGap = 10.dp

/** Grid geometry for the screen at hand. On a 1080p TV this is a 960×540 dp canvas. */
private class GridMetrics(screenW: Dp, screenH: Dp, oneRow: Boolean, val nameRoom: Dp, plateNames: Boolean, peek: Boolean, plate: Boolean, val columns: Int, square: Boolean) {
    /** 左右边距照欢喜桌面量出来的 78px（39dp）。 */
    val margin = 39.dp
    val avail = screenW - margin * 2
    /**
     * 照欢喜桌面：横幅 138px 高、方格 195px 见方，间距自动平均分掉剩下的宽度。
     */
    // 方格 77dp = 154px：按户主尺子量的 欢喜 13.2cm / 橙龙 16.7cm 等比换算（195px × 0.790）
    // 方格 154px：尺子 13.2/16.7 换算；横幅 146px：尺子 12.6/11.9 换算
    // 默认尺寸：横幅 6 个、方形 7 个时就是它；列数多了先缩磁贴（只缩不放）。
    // 间距最少 14dp，底板左右各留 24dp 内边距，7、8 个时不会顶到屏幕边。
    private val MinGap = 14.dp
    private val PlateInset = 24.dp
    private val usable = avail - PlateInset * 2
    private val defaultH = if (square) 77.dp else 73.dp
    private val fitH = run {
        val w = (usable - MinGap * (columns - 1)) / columns
        if (square) w else w * 9f / 16f
    }
    val tileH = minOf(defaultH, fitH)
    val tileW = if (square) tileH else tileH * 16f / 9f
    // 4 个时首尾也参与平分（n+1 段），其余只在图标之间平分；底板通栏，图标在底板内均布。
    val gap = if (columns == 4) (usable - tileW * 4) / 5 else (usable - tileW * columns) / (columns - 1)
    val rowW = avail
    val rowLeft = margin
    /** 4 个时第一列前面还有一段留白，等于图标间距；其余留出底板内边距。 */
    val leadIn = PlateInset + if (columns == 4) gap else 0.dp
    val slotW = tileW
    val bannerH = tileH
    val pitchX = tileW + gap
    val pitchY = tileH + 50.dp
    val inset = 0.dp

    /**
     * Extra room under the top row while it is the one in focus, for names on a plate grown to
     * hold them. Down in the grid the plate is gone and the rows close up to even spacing.
     */
    val firstGap = if (plateNames) PlateNameRoom else 0.dp

    /**
     * The top row sits a little past the middle, under the shelf, as on tvOS. In one-row mode, or
     * when every app fits in it, it sits low, with only the top of any second row showing under
     * the focused app's name. [nameRoom] is kept under the tiles when every name is shown.
     */
    val topRowY = when {
        !oneRow -> screenH * 0.555f
        peek -> screenH - pitchY - 12.dp - nameRoom - firstGap
        // Nothing peeks under the row, so it goes as low as it fits: the plate as far from the
        // bottom edge as from the sides, or without a plate, room for the focused app's name.
        plate -> screenH - tileH - (PlateMarginBottom + PlatePadV) - firstGap
        else -> screenH - tileH - 70.dp
    }

    /**
     * Top of the large clock: just under the status pill, left or right, in both layouts, as on the
     * lock screen. Hung from the row it floated mid-screen in one-row mode and pressed on the plate
     * in two-row mode; up here the middle of the screen stays the wallpaper's.
     */
    // 加了问候语以后整块被顶下去一行（约 28dp），这里把起点提回来，日期/时间的落点不变。
    val clockY = 30.dp      // 户主说时钟看着偏下，往上提 16dp（32px）

    /** Where a row rests once you go down into the grid: the row above stays in view. */
    val restY = screenH * 0.37f
    val screenH = screenH

    fun slot(index: Int, onTop: Boolean): Pair<Dp, Dp> {
        val row = index / columns
        return Pair(
            rowLeft + leadIn + pitchX * (index % columns),
            topRowY + pitchY * row + if (row > 0 && onTop) firstGap else 0.dp,
        )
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

    // 星空布局：整页换成圆形图标散布，控制中心照旧可用。
    if (app.orchard.tv.settings.AerialSettings.homeLayout == app.orchard.tv.settings.HomeLayout.Starfield) {
        StarfieldHome(vm, onLaunch)
        ControlCenter(
            visible = overlay is Overlay.ControlCenter,
            page = (overlay as? Overlay.ControlCenter)?.page ?: CcPage.Main,
            vm = vm,
            now = now,
            onOpen = onOpen,
            onClose = { vm.overlay = Overlay.None },
        )
        return
    }
    val scope = rememberCoroutineScope()

    val requesters = remember { HashMap<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    val pillRequester = remember { FocusRequester() }
    // 动作栏的「个性化」「传文件」各自记一个 requester：面板关掉后焦点回到开它的那个按钮，
    // 而不是掉到网格第一个磁贴上（清理和控制中心本来就不动焦点，没这个问题）。
    val personalizeReq = remember { FocusRequester() }
    val filesReq = remember { FocusRequester() }
    var actionBack by remember { mutableStateOf<FocusRequester?>(null) }
    val appContext = LocalContext.current
    val firmwareInputPanel = remember { SystemProbe.tclInputPanel(appContext) != null }

    var focusedKey by remember { mutableStateOf<String?>(null) }
    // 遥控器一动就让它开心一下
    var poke by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusedKey) { poke++ }
    // Where focus goes when the overlay closes, when that is not the tile it was on. Kept apart
    // from focusedKey: a closing menu hands focus to whatever tile lies under it first.
    var focusAfterOverlay by remember { mutableStateOf<String?>(null) }
    var indexAfterOverlay by remember { mutableStateOf(0) }
    var pillFocused by remember { mutableStateOf(false) }
    var lastFocusedIndex by remember { mutableStateOf(0) }
    val focusedIndex = apps.indexOfFirst { it.key == focusedKey }
    // 跟着欢喜桌面走：列数不用选，横幅图标 6 个一行、方格图标 7 个一行。
    val squareIcons = AerialSettings.squareIcons
    // 方格一行 7 个（84dp×7=588dp），横幅一行 5 个（149.3dp×5=746.7dp），剩下的自动分给间距
    val columns = AerialSettings.columns
    val focusedRow = if (pillFocused || focusedIndex < 0) 0 else focusedIndex / columns
    val gridEnabled = overlay == Overlay.None

    // The aerial wallpaper's film, and how far it shows through.
    val filmCover = remember { Animatable(0f) }
    // A video wallpaper that is no longer chosen leaves its cover behind, which hides Home's own
    // picture and plate (a photo chosen after a video showed a black screen, 1.1.4).
    LaunchedEffect(Wallpapers.selectedId) {
        if (Wallpapers.videoWallpaper(Wallpapers.selectedId) == null && filmCover.value > 0f) filmCover.snapTo(0f)
    }
    val liveFilm = remember { LiveFilm() }
    DisposableEffect(liveFilm) {
        LiveFilm.onHome = liveFilm
        onDispose { if (LiveFilm.onHome === liveFilm) LiveFilm.onHome = null }
    }
    // A screensaver of aerials over the aerial wallpaper carries the wallpaper's film on, one shot
    // from Home to screensaver: the apps fade, the clock moves to the corner. Whether the film is
    // moving already or still on its frame (Back on the top row), as long as Home shows it: on the
    // top row with nothing over it. A film that does not move within FILM_SAVER_WAIT_MS hands over
    // to the screensaver's own films.
    var filmFailed by remember(vm.screensaverVisible) { mutableStateOf(false) }
    val filmSaverChosen = remember(vm.screensaverVisible) {
        vm.screensaverVisible && Wallpapers.selectedId == Wallpapers.LIVE && Wallpapers.screensaver == ScreensaverMode.Aerial &&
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
        // 个性化/传文件 是从右上角按钮打开的：关掉后回到那个按钮，别去抢磁贴的焦点。
        actionBack?.let { back ->
            actionBack = null
            runCatching { back.requestFocus() }
            return@LaunchedEffect
        }
        val wanted = focusAfterOverlay
        focusAfterOverlay = null
        if (wanted != null) { focusedKey = wanted; pillFocused = false }
        val index = apps.indexOfFirst { it.key == focusedKey }
        // A tile that went while the overlay was up (hidden, put in a folder, a folder ungrouped)
        // leaves focus where it was.
        if (pillFocused && focusedKey != null) runCatching { pillRequester.requestFocus() }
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
                    val code = e.nativeKeyEvent.keyCode
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent code != NativeKeyEvent.KEYCODE_HOME
                    when (code) {
                        NativeKeyEvent.KEYCODE_DPAD_LEFT -> vm.moveBy(-1)
                        NativeKeyEvent.KEYCODE_DPAD_RIGHT -> vm.moveBy(1)
                        NativeKeyEvent.KEYCODE_DPAD_UP -> vm.moveBy(-columns)
                        NativeKeyEvent.KEYCODE_DPAD_DOWN -> vm.moveBy(columns)
                        NativeKeyEvent.KEYCODE_BACK, NativeKeyEvent.KEYCODE_DPAD_CENTER,
                        NativeKeyEvent.KEYCODE_ENTER, NativeKeyEvent.KEYCODE_NUMPAD_ENTER -> vm.endMove()
                        else -> return@onPreviewKeyEvent false
                    }
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Left and right never stop at an edge. The top row (the dock's apps) turns round
                // inside itself, as tvOS' dock does; the rows below carry on into their
                // neighbour, and the very last tile leads back to the first. Only the edges are
                // handled here: everywhere else Compose moves focus as it always did, and up and
                // down are untouched.
                if (overlay == Overlay.None && !pillFocused && focusedIndex >= 0 && focusedIndex < apps.size) {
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
                            val next = if (topRow) rowEnd else focusedIndex - 1
                            focusApp(next)
                            return@onPreviewKeyEvent true
                        }
                    }
                }
                when (e.nativeKeyEvent.keyCode) {
                    NativeKeyEvent.KEYCODE_MENU -> {
                        // On an app tile, Menu opens that app's menu (AppTile): remotes whose held
                        // OK never reads as held had no other way to it (issue #28). Control
                        // Center stays one press up, on the status pill, where Menu still opens it.
                        if (overlay == Overlay.None && !pillFocused && focusedIndex >= 0) return@onPreviewKeyEvent false
                        // Inside a folder, Menu is the focused app's, as on Home.
                        if (overlay is Overlay.Folder) return@onPreviewKeyEvent false
                        vm.overlay = if (overlay is Overlay.ControlCenter) Overlay.None else Overlay.ControlCenter()
                        true
                    }
                    NativeKeyEvent.KEYCODE_TV_INPUT -> {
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
        val nameRoom = if (AerialSettings.showAllNames) NameRoom else 0.dp
        // With every name shown, the top row's go on its glass plate, which grows to hold them.
        val plateNames = AerialSettings.showAllNames && AerialSettings.plateOpacity > 0
        val peek = AerialSettings.peekNextRow
        val hasPlate = AerialSettings.plateOpacity > 0
        val metrics = remember(maxWidth, maxHeight, oneRow, nameRoom, plateNames, peek, hasPlate, columns, squareIcons) {
            GridMetrics(maxWidth, maxHeight, oneRow, nameRoom, plateNames, peek, hasPlate, columns, squareIcons)
        }
        val collapsePx = with(density) { (metrics.topRowY - metrics.restY).toPx() }

        val target = with(density) { metrics.scrollFor(focusedRow, rows).toPx() }
        val maxScroll = with(density) { metrics.scrollFor(rows - 1, rows).toPx() }.coerceAtLeast(0f)
        LaunchedEffect(maxScroll) { scroll.updateBounds(0f, maxScroll) }
        val pastShelf by remember(collapsePx) { derivedStateOf { scroll.value > collapsePx / 2 } }
        val decay = rememberSplineBasedDecay<Float>()
        LaunchedEffect(target, dragged) {
            if (dragged) return@LaunchedEffect
            if (reduced) scroll.snapTo(target)
            // A spring keeps its velocity when a quick second press retargets it mid-flight.
            else scroll.animateTo(target, spring(dampingRatio = 1f, stiffness = 170f))
        }

        // The folder open, or under its app's menu.
        val openFolder = (overlay as? Overlay.Folder)?.id ?: (overlay as? Overlay.AppMenu)?.inFolder
        val folderOpen = overlay is Overlay.HiddenApps || openFolder != null
        val ccOpen = overlay is Overlay.ControlCenter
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
        // Taken again now and then for the clock.
        val homeLayer = rememberGraphicsLayer()
        var homeShot by remember { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(ccOpen) {
            homeShot = null
            if (!ccOpen) return@LaunchedEffect
            delay(HOME_SHOT_AFTER_MS)
            while (true) {
                homeShot = runCatching { homeLayer.toImageBitmap() }.getOrNull()
                delay(HOME_SHOT_EVERY_MS)
            }
        }

        val ambientApp = apps.getOrNull(focusedIndex) ?: apps.firstOrNull()

        // In one row with no peek, the rows below stay out of sight until Home scrolls to them.
        val hideBelow = oneRow && !peek

        val dragState = rememberDraggableState { delta ->
            dragged = true
            scope.launch(start = CoroutineStart.UNDISPATCHED) { scroll.snapTo(scroll.value - delta) }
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
                    // Under the frost once it is whole, Home is not drawn at all: on MFTR0 the
                    // picture, plate and tiles cost the GPU as much again as the panel over them.
                    alpha = if (backdropFrost > 0.999f || homeShot != null) 0f else 1f
                }
                // Recorded while Control Center is open, for the picture that stands in for Home.
                .drawWithContent {
                    if (ccOpen) {
                        homeLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(homeLayer)
                    } else drawContent()
                },
        ) {
            // The glass plate under the top row (tvOS 26), the row's full width however few apps
            // there are, which sit at its left: sized to three apps it read as a stray panel (#284).
            val plate = if (apps.isEmpty() || AerialSettings.plateOpacity <= 0) null else with(density) {
                Rect(
                    (metrics.rowLeft - PlatePadH).toPx(),
                    (metrics.topRowY - PlatePadV).toPx(),
                    (metrics.rowLeft + metrics.rowW + PlatePadH).toPx(),
                    (metrics.topRowY + metrics.tileH + PlatePadV + metrics.firstGap).toPx(),
                )
            }
            // The chosen wallpaper's film, under everything; it moves only on a still top row.
            val chosenVideo = Wallpapers.videoWallpaper(Wallpapers.selectedId)
            if (chosenVideo != null) {
                // The owner's own video plays for as long as Home is in front: an app over it or
                // the screensaver pauses it, and coming back carries on from where it stopped.
                VideoWallpaper(
                    video = chosenVideo,
                    visible = vm.resumed && !vm.screensaverVisible,
                    cover = filmCover,
                    // The screensaver's films take the decoder at once; an app keeps the place.
                    releaseWhenHidden = vm.screensaverVisible,
                )
            } else if (Wallpapers.selectedId == Wallpapers.LIVE) {
                LiveWallpaper(
                    moving = vm.resumed && overlay == Overlay.None && !vm.screensaverVisible && !pastShelf &&
                        focusedRow == 0 && moving == null,
                    keep = vm.resumed && (!vm.screensaverVisible || filmSaver),
                    lastInputAt = vm.lastInputAt,
                    cover = filmCover,
                    hold = filmSaver && vm.resumed,
                    standIn = overlay == Overlay.None,
                    live = liveFilm,
                )
            }
            HomeBackground(
                // The chosen wallpaper; in "Follow App" mode, light from the focused app.
                backdrop = Wallpapers.backdrop ?: ambientApp?.art?.backdrop,
                frosted = Wallpapers.frosted.takeIf { Wallpapers.backdrop != null },
                plate = plate,
                scroll = { scroll.value },
                collapse = collapsePx,
                cover = { filmCover.value },
                videoBackdrop = chosenVideo != null,
                filmStopped = { filmStopped },
                toSaver = { toSaver.value },
                saverImage = saverImage,
                saverReveal = { saverReveal.value },
                saverPush = { saverPush.value },
            )

            Box(Modifier.fillMaxSize().offset { IntOffset(0, -scroll.value.roundToInt()) }) {
                val clockRight = AerialSettings.clockRight
                val clockCenter = AerialSettings.clockCenter
                // The large clock stands over the top row; the small one is the time and weather in
                // one line, top left or beside the pill, so the wallpaper keeps the screen.
                if (AerialSettings.largeClock) {
                    ShelfClock(
                        now = now,
                        alignEnd = clockRight,
                        center = clockCenter,
                        modifier = Modifier
                            .align(
                                when {
                                    clockCenter -> Alignment.TopCenter
                                    clockRight -> Alignment.TopEnd
                                    else -> Alignment.TopStart
                                },
                            )
                            .padding(horizontal = metrics.margin)
                            .padding(top = metrics.clockY)
                            .graphicsLayer { alpha = 1f - (scroll.value / collapsePx * 1.6f).coerceIn(0f, 1f) },
                        toSaver = { toSaver.value },
                    )
                } else if (!clockRight) {
                    CornerClock(
                        now = now,
                        modifier = Modifier
                            .align(if (clockCenter) Alignment.TopCenter else Alignment.TopStart)
                            .padding(start = if (clockCenter) 0.dp else metrics.margin, top = 28.dp)
                            .graphicsLayer { alpha = 1f - (scroll.value / collapsePx * 1.6f).coerceIn(0f, 1f) },
                        toSaver = { toSaver.value },
                    )
                }
                // Down in the grid the clock above the top row has scrolled away: the time follows to
                // the top-left corner, so it is never missing from the screen. It sits in the
                // scrolling box, so its own offset undoes the scroll and it stays put.
                val timeShown = if (dragged) pastShelf else focusedRow > 0
                CornerTime(
                    now = now,
                    visible = timeShown && overlay == Overlay.None,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(0, scroll.value.roundToInt()) }
                        .padding(start = metrics.margin, top = 28.dp)
                        .graphicsLayer { alpha = 1f - (toSaver.value * 2f).coerceIn(0f, 1f) },
                )

                // The dock's title: the focused app's name in large type, just above the plate's
                // top-left corner, on the wallpaper as a launcher names what is selected. It goes
                // with the plate: down into the grid, under a menu, and into the screensaver's film.
                val dockApp = apps.getOrNull(focusedIndex)
                val dockShown by animateFloatAsState(
                    targetValue = if (dockApp != null && focusedRow == 0 && !pillFocused && overlay == Overlay.None) 1f else 0f,
                    animationSpec = tween(160, easing = Motion.EaseOut),
                    label = "dock-title",
                )
                if (dockShown > 0.01f && dockApp != null) BasicText(
                    dockApp.label,
                    style = Type.Dock.copy(
                        // Over the wallpaper, as the tile names are: dark type on a bright picture.
                        color = if (Wallpapers.backdropLight) Color.Black.copy(alpha = 0.85f) else Color.White,
                        shadow = if (Wallpapers.backdropLight) {
                            Shadow(Color.White.copy(alpha = 0.55f), blurRadius = 14f)
                        } else {
                            Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 14f)
                        },
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        // Its bottom edge sits [DockTitleGap] over the plate's top edge, the name's
                        // left edge on the first tile's.
                        .offset(x = metrics.rowLeft, y = metrics.topRowY - PlatePadV - DockTitleRoom - DockTitleGap)
                        .width(metrics.rowW)
                        .graphicsLayer {
                            // Goes where the plate goes: it dissolves over the first 55% of the
                            // scroll, as Home's plate does, and with the screensaver's film.
                            alpha = dockShown *
                                (1f - (scroll.value / collapsePx / 0.55f).coerceIn(0f, 1f)) *
                                (1f - toSaver.value)
                        },
                )


                // 桌面宠物：站在 dock 上沿，跟着滚动和屏保一起消失。
                // 家庭模式下四只各占一段泳道，互不重叠；面板/屏保/熄屏时暂停动画。
                run {
                    val petPaused = overlay != Overlay.None || toSaver.value > 0.01f
                    val fade = (1f - (scroll.value / collapsePx).coerceIn(0f, 1f)) * (1f - toSaver.value)
                    val petModifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer { alpha = fade }
                    if (AerialSettings.petMode == PetMode.Family) {
                        val members = AerialSettings.petFamily.members
                        members.forEachIndexed { i, pet ->
                            val lanes = members.size
                            DockPet(
                                kind = pet,
                                left = metrics.rowLeft,
                                span = metrics.rowW,
                                baseline = metrics.topRowY - PlatePadV,
                                size = AerialSettings.petSize.dp.dp * FamilyScale,
                                poke = poke,
                                paused = petPaused,
                                laneFrom = i.toFloat() / lanes,
                                laneTo = (i + 1).toFloat() / lanes,
                                modifier = petModifier,
                            )
                        }
                    } else if (AerialSettings.pet != PetKind.Off) {
                        DockPet(
                            kind = AerialSettings.pet,
                            left = metrics.rowLeft,
                            span = metrics.rowW,
                            baseline = metrics.topRowY - PlatePadV,
                            size = AerialSettings.petSize.dp.dp,
                            poke = poke,
                            paused = petPaused,
                            modifier = petModifier,
                        )
                    }
                }


                apps.forEachIndexed { index, app ->
                    key(app.key) {
                        val (x, y) = metrics.slot(index, onTop = focusedRow <= 0)
                        val slotPx = with(density) { IntOffset(x.roundToPx(), y.roundToPx()) }
                        val slot = animateIntOffsetAsState(
                            slotPx,
                            spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                            label = "slot",
                        )
                        AppTile(
                            app = app,
                            width = metrics.tileW,
                            height = metrics.tileH,
                            focusRequester = requester(app.key),
                            enabled = gridEnabled,
                            moving = moving == app.key,
                            appearDelayMs = (index * 28).coerceAtMost(320),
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
                                else if (mover == app.key) vm.endMove()
                                else {
                                    vm.moveBy(index - apps.indexOfFirst { it.key == mover })
                                    runCatching { requester(mover).requestFocus() }
                                }
                            },
                            onLongPress = { bounds ->
                                if (moving == null) {
                                    focusAfterOverlay = app.key
                                    indexAfterOverlay = index
                                    vm.overlay = Overlay.AppMenu(app.key, bounds ?: Rect.Zero)
                                }
                            },
                            modifier = Modifier
                                .offset { slot.value }
                                // On a tablet there is no remote: the tile being moved follows a
                                // finger, one slot at a time, and lets go where it is dropped.
                                // Tapping another tile still puts the app there, which also covers
                                // the cases a drag misses.
                                .then(
                                    if (moving == app.key) Modifier.pointerInput(app.key, columns) {
                                        var carry = Offset.Zero
                                        val stepX = metrics.pitchX.toPx()
                                        val stepY = metrics.pitchY.toPx()
                                        detectDragGestures(
                                            onDragStart = { carry = Offset.Zero },
                                            onDragEnd = { carry = Offset.Zero; vm.endMove() },
                                            onDragCancel = { carry = Offset.Zero },
                                        ) { change, delta ->
                                            change.consume()
                                            carry += delta
                                            val across = (carry.x / stepX).toInt()
                                            if (across != 0) {
                                                vm.moveBy(across)
                                                carry -= Offset(stepX * across, 0f)
                                            }
                                            val down = (carry.y / stepY).toInt()
                                            if (down != 0) {
                                                vm.moveBy(down * columns)
                                                carry -= Offset(0f, stepY * down)
                                            }
                                        }
                                    } else Modifier,
                                )
                                .then(
                                    if (hideBelow && index >= columns) Modifier.graphicsLayer {
                                        alpha = (scroll.value / collapsePx * 2.5f).coerceIn(0f, 1f)
                                        // No offscreen buffer: it would clip the focus frame to the tile.
                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                    } else Modifier,
                                )
                                // Into the screensaver, the apps go left to right, sinking a little.
                                .graphicsLayer {
                                    val f = ((toSaver.value - 0.05f * (index % columns)) / 0.6f).coerceIn(0f, 1f)
                                    if (f > 0f) {
                                        alpha = 1f - f
                                        translationY = f * 18.dp.toPx()
                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                    }
                                },
                            rowEnd = index % columns == columns - 1 || index == apps.lastIndex,
                            // On the glass plate only with every name shown (an earlier build showed
                            // the focused one alone there, but it sat oddly on the glass). The
                            // focused tile of the top row keeps none: the title above the plate names it.
                            showName = (plate == null || index >= columns || plateNames) &&
                                !(index < columns && app.key == focusedKey),
                            nameOnPlate = plate != null && index < columns,
                            // Wide enough for a long name, narrow enough to stay clear of the tile
                            // beside it however many columns there are.
                            nameWidth = minOf(metrics.tileW + 36.dp, metrics.pitchX - 8.dp),
                            square = squareIcons,
                        )
                    }
                }
            }
        }

        homeShot?.let { shot -> Canvas(Modifier.fillMaxSize()) { drawImage(shot) } }
        PanelBackdrop(Wallpapers.frosted.takeIf { Wallpapers.backdrop != null }, { backdropFrost }, { backdropVeil })

        // With the second row out of sight, nothing says there is more below: two small chevrons at
        // the bottom edge, as the box's own launcher shows, that go as Home scrolls down.
        if (hideBelow && rows > 1) Canvas(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = (-5).dp)
                .size(26.dp, 19.dp)
                .graphicsLayer {
                    alpha = 0.8f *
                        (1f - (scroll.value / collapsePx / 0.55f).coerceIn(0f, 1f)) *
                        (1f - toSaver.value) *
                        if (overlay == Overlay.None) 1f else 0f
                },
        ) {
            val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val step = (size.height - 2.2.dp.toPx()) / 2f
            for (i in 0..1) {
                val top = i * step
                val arm = size.height - top
                drawPath(
                    Path().apply {
                        moveTo(size.width * 0.1f, top + arm * 0.18f)
                        lineTo(size.width * 0.5f, top + arm * 0.82f)
                        lineTo(size.width * 0.9f, top + arm * 0.18f)
                    },
                    Color.White,
                    style = stroke,
                )
            }
        }

        // No scrim across the top any more: with the grid no longer turning to its frosted copy,
        // the band read as a dark stripe over the wallpaper (owner, 1.2.3). The pill and the
        // actions keep their own background, which is enough to separate them.

        // The pill holds only the network and Control Center. The time joins it once the clock
        // above the top row has scrolled away, so the screen never shows the time twice. The small
        // clock on the right puts the time and weather just left of the pill.
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 16.dp, end = metrics.margin - 14.dp)
                .graphicsLayer { alpha = if (overlay is Overlay.ControlCenter) 0f else 1f },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!AerialSettings.largeClock && AerialSettings.clockRight) {
                CornerClock(
                    now = now,
                    modifier = Modifier
                        .padding(end = 14.dp)
                        .graphicsLayer { alpha = 1f - (scroll.value / collapsePx * 1.6f).coerceIn(0f, 1f) },
                    toSaver = { toSaver.value },
                )
            }
            // The one-tap actions, left of the pill: they used to sit inside Control Center, which
            // meant two presses for the three things Home is most often asked for.
            TopActions(
                onPersonalize = { actionBack = personalizeReq; vm.overlay = Overlay.Wallpaper },
                onFiles = { actionBack = filesReq; vm.overlay = Overlay.Files },
                onCleanup = { vm.cleanUp() },
                firstRequester = pillRequester,
                personalizeRequester = personalizeReq,
                filesRequester = filesReq,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .graphicsLayer { alpha = 1f - (toSaver.value * 2f).coerceIn(0f, 1f) },
            )
            StatusPill(
                enabled = gridEnabled && moving == null,
                vpn = vm.network.vpn,
                focusRequester = pillRequester,
                modifier = Modifier.graphicsLayer {
                    alpha = 1f - (toSaver.value * 2f).coerceIn(0f, 1f)
                    // No offscreen buffer: it would cut the focused pill's 8% growth to a box.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
                onFocused = { gained ->
                    // The window hands its first focus to the top-most control; the top row is where Home starts.
                    if (gained) {
                        if (focusedKey == null) {
                            if (apps.isNotEmpty()) focusApp(0)
                        } else {
                            pillFocused = true
                        }
                    }
                },
                onClick = {
                    // A tap focuses the pill and opens Control Center in the same frame, before
                    // onFocused hears of it: note it here so focus comes back to the pill.
                    pillFocused = true
                    vm.overlay = Overlay.ControlCenter()
                },
            )
        }

        AnimatedVisibility(
            visible = moving != null,
            enter = fadeIn(tween(200)) + slideInVertically(tween(260, easing = Motion.EaseOut)) { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(150, easing = Motion.EaseOut)) { it / 2 },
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

        ControlCenter(
            visible = overlay is Overlay.ControlCenter,
            page = (overlay as? Overlay.ControlCenter)?.page ?: CcPage.Main,
            vm = vm,
            now = now,
            onOpen = { vm.overlay = Overlay.None; onOpen(it) },
            onClose = { vm.overlay = Overlay.None },
        )

        FolderView(
            name = openFolder?.let { id -> apps.firstOrNull { it.folder?.id == id }?.label },
            apps = openFolder?.let { vm.folderApps[it] }.orEmpty(),
            visible = openFolder != null,
            enabled = overlay is Overlay.Folder,
            tileW = metrics.tileW,
            tileH = metrics.tileH,
            columns = columns,
            square = squareIcons,
            onLaunch = onLaunch,
            onLongPress = { app, bounds -> vm.overlay = Overlay.AppMenu(app.key, bounds ?: Rect.Zero, inFolder = openFolder) },
            onDismiss = { vm.overlay = Overlay.None },
        )

        val menu = overlay as? Overlay.AppMenu
        // A menu opened in a folder closes back to the folder.
        fun closeMenu() { vm.overlay = menu?.inFolder?.let { Overlay.Folder(it) } ?: Overlay.None }
        AppMenu(
            app = menu?.let { vm.entry(it.key) },
            anchor = menu?.anchor,
            inFolder = menu?.inFolder != null,
            folders = vm.folders(),
            onMove = { vm.startMove(it) },
            onHide = { key ->
                closeMenu()
                vm.hide(key)
            },
            onInfo = { closeMenu(); onAppInfo(it) },
            onUninstall = { closeMenu(); onUninstall(it) },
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
        )

        HiddenAppsSheet(
            visible = overlay is Overlay.HiddenApps,
            apps = vm.hiddenApps,
            onUnhide = { key ->
                vm.unhide(key)
                if (vm.hiddenApps.isEmpty()) vm.overlay = Overlay.Wallpaper
            },
            // Hidden apps are reached from Personalization, and Back returns there.
            onDismiss = { vm.overlay = Overlay.Wallpaper },
        )

        WallpaperSheet(
            visible = overlay is Overlay.Wallpaper,
            // Back to Home. Personalization used to be reached from Control Center and returned
            // there; it is opened from Home's own action row now, and landing in the panel instead
            // read as the panel popping up by itself (owner, 1.2.4).
            onDismiss = { vm.overlay = Overlay.None },
            hiddenCount = vm.hiddenApps.size,
            onHiddenApps = { vm.whenUnlocked { vm.overlay = Overlay.HiddenApps } },
            onStartScreensaver = {
                vm.overlay = Overlay.None
                onStartScreensaver()
            },
            onPin = { on ->
                if (on) vm.overlay = Overlay.Pin(PinMode.Create) { vm.overlay = Overlay.Wallpaper }
                else vm.whenUnlocked { AerialSettings.choosePin(null); vm.overlay = Overlay.Wallpaper }
            },
        )

        val pin = overlay as? Overlay.Pin
        PinPad(
            visible = pin != null,
            mode = pin?.mode,
            onDone = { pin?.onDone?.invoke() },
            onCancel = { vm.overlay = Overlay.None },
        )

        if (overlay is Overlay.Files) FilesPanel(onDismiss = { vm.overlay = Overlay.None })

        // Over everything else: the cleanup screen takes the remote while it runs.
        CleanupOverlay(visible = vm.cleaning || vm.cleanedMb != null, freedMb = vm.cleanedMb)

        val update = overlay as? Overlay.Update
        UpdateDialog(
            version = update?.version,
            onDismiss = { vm.dismissUpdate(update?.version ?: "") },
        )

        NoticeBanner(vm.notice, Modifier.align(Alignment.TopCenter).padding(top = 24.dp))

        Screensaver(visible = vm.screensaverVisible, apps = apps, now = now, skips = vm.screensaverSkips, carry = when {
                filmSaver -> SaverCarry.Film(liveFilm)
                stillCarry != null -> stillCarry
                else -> null
            },
        )
    }
}
