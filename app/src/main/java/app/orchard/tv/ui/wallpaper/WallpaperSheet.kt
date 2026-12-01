package app.orchard.tv.ui.wallpaper

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import app.orchard.tv.R
import app.orchard.tv.ui.home.PetKind
import app.orchard.tv.ui.home.focusLens
import app.orchard.tv.ui.home.rememberFocusGleam
import app.orchard.tv.ui.components.LocalSlidingLens
import app.orchard.tv.ui.components.SlidingLensLayer
import app.orchard.tv.ui.components.SlidingLensState
import app.orchard.tv.ui.components.slidingLensTarget
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.Restricted
import app.orchard.tv.settings.RestrictedKind
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.settings.UiSounds
import app.orchard.tv.settings.Effects
import app.orchard.tv.system.Sounds
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.wallpaper.PondAssets
import app.orchard.tv.wallpaper.PondSky
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.dismissOnTap
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.smoothBackground
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.components.smoothCut
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.wallpaper.AerialFormats
import app.orchard.tv.wallpaper.AerialQuality
import app.orchard.tv.wallpaper.AerialSet
import app.orchard.tv.wallpaper.AerialStream
import app.orchard.tv.wallpaper.ScreensaverMode
import app.orchard.tv.system.SystemScreensaver
import app.orchard.tv.wallpaper.Wallpaper
import app.orchard.tv.wallpaper.WallpaperKind
import app.orchard.tv.wallpaper.Wallpapers
import app.orchard.tv.weather.Weather
import app.orchard.tv.weather.WeatherKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Wallpaper and screensaver, chosen on the TV. A sheet rises from the bottom and leaves the top of
 * the screen showing Home, so a new wallpaper can be seen the moment it is chosen. A QR code on the
 * right opens the same settings on a phone, where sending photos is easy.
 */
@Composable
fun WallpaperSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    hiddenCount: Int,
    onHiddenApps: () -> Unit,
    onStartScreensaver: () -> Unit,
    onPin: (on: Boolean) -> Unit,
    /** Kids and Elders mode's setup (behind the PIN). */
    onKids: () -> Unit,
    /** 打开壁纸库（「更多 ›」）；库那一层由 HomeScreen 统一承载，控制中心那页也用它。 */
    onOpenLibrary: () -> Unit = {},
    /** The sheet is all the way in (true) or not: Home need not draw under it then ([SheetCovers]). */
    onSettled: (Boolean) -> Unit = {},
    /** Draw the closed sheet once, nearly clear, so that its first opening is not its first draw (HomeScreen). */
    warm: Boolean = false,
) {
    val context = LocalContext.current
    // 橙龙定制：壁纸/屏幕图片单独一层，主面板只留入口
    var showWallpapers by remember { mutableStateOf(false) }
    var showPond by remember { mutableStateOf(false) }
    // 焦点：打开面板先落「壁纸屏保」入口；进二级页焦点落后退/第一项
    // 每次打开或切页都给行重新编号，保证「记住的行序」和这次一致
    val rowCounter = remember(visible, showWallpapers, showPond) { RowCounter() }
    val scroll = rememberScrollState()
    // 临时诊断：记录滚动值变化，确认方向键时是否来回抖
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        snapshotFlow { scroll.value }.collect { app.orchard.tv.system.DiagLog.i("sheet scroll=$it") }
    }
    var sheetTop by remember { mutableStateOf(0f) }
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    val navFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val pageFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(visible, showWallpapers, showPond) {
        if (!visible) return@LaunchedEffect
        if (showWallpapers) scroll.scrollTo(0)
        kotlinx.coroutines.delay(60)
        if (showWallpapers) {
            runCatching { pageFocus.requestFocus() }
            return@LaunchedEffect
        }
        runCatching { navFocus.requestFocus() }
        // 记忆焦点：先把列表滚回上次的位置，再往下走同样多行
        val saved = AerialSettings.sheetFocusRow
        val savedY = AerialSettings.sheetFocusY
        if (savedY > 0) runCatching { scroll.animateScrollTo(savedY.coerceAtLeast(0)) }
        if (saved > 0) {
            // navFocus 在「壁纸屏保」上，第一次 Down 才到第 1 行
            repeat(saved + 1) { fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }
        }
    }
    // Return from pond settings to wallpapers before leaving the sheet.
    androidx.activity.compose.BackHandler(enabled = visible && showWallpapers) {
        if (showPond) showPond = false else showWallpapers = false
    }

    // 二级页时先回主面板，主面板才关掉
    BackHandler(enabled = visible && !showWallpapers, onBack = onDismiss)

    val shown = remember { MutableTransitionState(false) }
    shown.targetState = visible
    val settled = shown.isIdle && shown.currentState
    LaunchedEffect(settled) { onSettled(settled) }

    AnimatedVisibility(visible = visible, enter = fadeIn(tween(220, easing = Motion.EaseOut)), exit = fadeOut(tween(180, easing = Motion.EaseOut)), modifier = Modifier.fillMaxSize()) {
        // A tap above the sheet closes it, back to Control Center as Back does. Once the sheet is
        // in, the dimming stops where it starts: the sheet is opaque.
        Box(
            Modifier.fillMaxSize().dismissOnTap(onDismiss).drawBehind {
                val h = if (settled) size.height - SheetCovers.toPx() else size.height
                drawRect(Color.Black.copy(alpha = 0.25f), size = Size(size.width, h))
            },
        )
    }

    // The sheet as it opens, or (takeFocus false) drawn once nearly clear for the warm-up.
    val sheet: @Composable (takeFocus: Boolean) -> Unit = { takeFocus ->
        Row(
            Modifier
                .fillMaxWidth()
                .height(SheetHeight)
                .consumeTaps()
                // Glass made from the wallpaper itself, opaque: Home is not blurred behind
                // this sheet, so the wallpaper above it stays sharp while you choose, and the
                // app grid must not show through. The sheet outlives the picture it was opened
                // with — this is the one surface that should take a new one as you pick.
                .liquidGlass(SheetCorner, bottomCorners = false, snapshotKey = Wallpapers.selectedId)
                .padding(start = 40.dp, end = 32.dp, top = 24.dp),
        ) {
            val scope = rememberCoroutineScope()
            // How Home looks, in the order you see it: the picture behind everything, how Home
            // is laid out over it, what replaces it when idle, then the weather and the PIN.
            // Settings sit in tvOS-style grouped rows; each group's note follows the focused row.
            androidx.compose.runtime.CompositionLocalProvider(
                LocalSheetFocusMemory provides true,
                LocalSheetRowCounter provides rowCounter,
                LocalSheetScroll provides scroll,
                LocalSheetTop provides { sheetTop },
            ) {
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .onGloballyPositioned { sheetTop = it.localToWindow(androidx.compose.ui.geometry.Offset.Zero).y }
                    .verticalScroll(scroll),
            ) {
                BasicText(
                    stringResource(when {
                        showPond -> R.string.st_pond
                        showWallpapers -> R.string.wp_wallpaper_ss
                        else -> R.string.wp_title
                    }),
                    style = Type.LargeTitle,
                )
                Spacer(Modifier.height(16.dp))
                if (showWallpapers) {
                    ActionChip(
                        stringResource(if (showPond) R.string.wp_wallpaper_ss else R.string.wp_title),
                        Glyph.ChevronLeft,
                        onClick = { if (showPond) showPond = false else showWallpapers = false },
                        focusRequester = pageFocus,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (showPond) {
                        PondSection(topRequester = pageFocus, showTitle = false)
                    } else {
                        WallpaperScreensaverSection(takeFocus, onStartScreensaver, onOpenLibrary,
                            onOpenPond = { showPond = true }, topRequester = pageFocus)
                    }
                } else {
                // 橙龙定制：屏幕图片（壁纸）收进二级页面
                Pressable(
                    onClick = { showWallpapers = true },
                    focusRequester = navFocus,
                    focusedScale = 1.02f,
                    // 到顶再往上按，焦点留在这一项
                    modifier = Modifier.focusProperties { up = navFocus },
                ) { st ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            // 焦点跟着全局换成液态：白 0.16 填充 + 1.5dp 白 0.55 描边，文字保持白。
                            .then(
                                if (st.focused) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.55f), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                                else Modifier,
                            )
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .background(if (st.focused) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            stringResource(R.string.wp_wallpaper_ss),
                            style = Type.Body.copy(color = Color.White),
                        )
                        Spacer(Modifier.weight(1f))
                        BasicText("›", style = Type.Body.copy(color = Color.White))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Spacer(Modifier.height(6.dp))
                SectionTitle(R.string.desktop_card_title)
                Spacer(Modifier.height(10.dp))
                // What is on Home and where; then the clock; then how the remote feels.
                DesktopLooksSection(navFocus, hiddenCount, onHiddenApps)
                Spacer(Modifier.height(10.dp))
                ClockWeatherSection()
                Spacer(Modifier.height(10.dp))
                FeelSection()

                // One row says what it is; a title over it would only repeat it.
                Spacer(Modifier.height(10.dp))
                Group(stringResource(R.string.st_pin_hint)) { note ->
                    SettingRow(R.string.st_pin, null, note, first = true) {
                        PinChoice(onPin, onFocused = { scope.launch { scroll.animateScrollTo(scroll.maxValue) } })
                    }
                    SettingRow(R.string.st_kids, stringResource(R.string.st_kids_hint), note) {
                        // The last row that takes focus: bring the note under it into view too.
                        Box(Modifier.onFocusChanged { if (it.hasFocus) scope.launch { scroll.animateScrollTo(scroll.maxValue) } }) {
                            ActionChip(
                                when {
                                    !Restricted.enabled -> stringResource(R.string.st_off)
                                    Restricted.kind == RestrictedKind.Kids -> stringResource(R.string.kids_kind_kids)
                                    else -> stringResource(R.string.kids_kind_elders)
                                },
                                Glyph.ChevronRight,
                                onKids,
                            )
                        }
                    }
                }
                // 橙龙定制：桌面宠物
            }
            }
                }
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // 一条会滑动的液态透镜：卡片、chip、动作按钮都报给同一个宿主，由最上层画这一片玻璃。
        val lens = remember { SlidingLensState() }
        CompositionLocalProvider(LocalSlidingLens provides lens) {
        // The first opening composed the sheet and gave the GPU its pictures, glyphs and shaders
        // for the first time: frames of 250 and 316 ms, 1.16 s for the slide-in, against about
        // 140 ms at worst on later openings (Xiaomi MiTV-MFTR0). Drawn once at 1% while Home is
        // idle, without focus (HomeScreen, as Control Center), the first opening is like the next.
        if (warm && !visible) Box(Modifier.graphicsLayer { alpha = 0.01f }) { sheet(false) }
        AnimatedVisibility(
            visibleState = shown,
            enter = fadeIn(tween(200, easing = Motion.EaseOut)) + slideInVertically(tween(380, easing = Motion.Drawer)) { it / 3 },
            exit = fadeOut(tween(160, easing = Motion.EaseOut)) + slideOutVertically(tween(200, easing = Motion.EaseOut)) { it / 4 },
        ) {
            sheet(true)
        }
        SlidingLensLayer(lens, Modifier.fillMaxSize().zIndex(30f))
        }
    }
}

/** Newest favourites first, then Pond and Follow App; the full catalogue lives in the library. */
@Composable
private fun WallpaperRows(
    takeFocus: Boolean,
    firstRequester: FocusRequester? = null,
    upRequester: FocusRequester? = null,
    rowState: androidx.compose.foundation.lazy.LazyListState? = null,
    cardRequester: ((String) -> FocusRequester)? = null,
) {
    val page = LocalPageFocus.current
    val ownFirst = remember { FocusRequester() }
    val first = firstRequester ?: ownFirst
    LaunchedEffect(Unit) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    val list = Wallpapers.quickItems().filter { it.kind != WallpaperKind.Pond }
    // 每次进入屏保弹窗都从最新收藏开始，不能沿用上次横排滚动位置。
    // 外层把同一个 state 传进来，好让「更多」的按下键知道现在最左可见的是哪张卡。
    val ownRowState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = 0)
    val row = rowState ?: ownRowState
    val rowScope = rememberCoroutineScope()
    fun requesterOf(id: String): FocusRequester =
        page?.requester?.invoke("wallpaper:$id") ?: cardRequester?.invoke(id) ?: first
    // 横排自己接管左右键：到头就绕回另一端。目标卡可能还没被组合（LazyRow 只组合可见项），
    // 所以先 scrollToItem 让它进组合、等一帧再请焦点；否则 requestFocus 落空，
    // 焦点会被 ControlFocusCycle 试到旁边那张，表现就是「一直按右停在第 2 张」。
    fun hop(wp: Wallpaper, forward: Boolean): Boolean {
        val size = list.size
        if (size == 0) return false
        val index = list.indexOfFirst { it.id == wp.id }
        if (index < 0) return false
        val target = if (forward) (index + 1) % size else (index + size - 1) % size
        rowScope.launch {
            if (row.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                row.scrollToItem(target)
                withFrameNanos { }
            }
            runCatching { requesterOf(list[target].id).requestFocus() }
        }
        return true
    }
    // A row clips to its bounds, and the focused card grows by 8%: room on the left for that,
    // with the row moved back by as much so the cards still line up with the titles.
    // 两张完整 + 第三张露出左边一截：宽度按可用宽度算，不再写死 168dp。
    androidx.compose.foundation.layout.BoxWithConstraints {
        val gap = 18.dp
        val peek = 34.dp
        val side = 24.dp
        val cardW = ((maxWidth - side * 2 - gap * 2 - peek) / 2).coerceIn(110.dp, 260.dp)
        LazyRow(
            state = row,
            modifier = Modifier.drawWithContent {
                // Keep the cards out of the phone column on old GPUs (#557), independently of the
                // scroll layer's clip. Leave vertical room for the focused card's 8% zoom.
                val focusRoom = 16.dp.toPx()
                clipRect(top = -focusRoom, bottom = size.height + focusRoom) {
                    this@drawWithContent.drawContent()
                }
            },
            horizontalArrangement = Arrangement.spacedBy(gap),
            contentPadding = PaddingValues(start = side, end = side, top = 6.dp, bottom = 4.dp),
        ) {
            items(list, key = { it.id }) { wp ->
                // 横排到头就别再往外找焦点：以前按到最后一张再按右键，焦点跑到面板外，看着就是「失联」。
                val isFirst = wp === list.firstOrNull()
                val isLast = wp === list.lastOrNull()
                WallpaperCard(
                    wp,
                    page?.requester?.invoke("wallpaper:${wp.id}") ?: cardRequester?.invoke(wp.id) ?: if (isFirst) first else null,
                    onFocused = { page?.remember?.invoke("wallpaper:${wp.id}") },
                    modifier = Modifier.focusProperties {
                        if (upRequester != null) up = upRequester
                        if (isFirst) left = FocusRequester.Cancel
                        if (isLast) right = FocusRequester.Cancel
                    },
                    cardWidth = cardW,
                    onHorizontal = { forward -> hop(wp, forward) },
                )
            }
        }
    }
}

private val CardCorner = 12.dp

/**
 * 锦鲤池塘那张卡的画面：程序画的俯视池塘——水面渐变、暖光、几圈涟漪、三尾锦鲤、荷叶、暗角。
 * 不用 MoYu 的任何素材，也不解码任何图片，所以卡片出来是即时的。
 */
@Composable
private fun PondThumb(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFF35696D), Color(0xFF12333A))),
            size = size,
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x40FFEBC0), Color(0x00FFEBC0)),
                center = Offset(w * 0.72f, h * 0.16f),
                radius = w * 0.6f,
            ),
            size = size,
        )
        repeat(4) { i ->
            val cx = w * (0.22f + 0.2f * i)
            val cy = h * (0.74f - 0.1f * i)
            drawOval(
                Color(0x22FFFFFF),
                Offset(cx - w * 0.1f, cy - h * 0.035f),
                Size(w * 0.2f, h * 0.07f),
                style = Stroke(1.2f),
            )
        }
        val koi = listOf(Triple(0.30f, 0.44f, -12f), Triple(0.60f, 0.68f, 34f), Triple(0.76f, 0.32f, -28f))
        koi.forEachIndexed { i, fish ->
            val cx = w * fish.first
            val cy = h * fish.second
            rotate(fish.third, pivot = Offset(cx, cy)) {
                val bodyW = w * 0.15f
                val bodyH = h * 0.072f
                drawOval(
                    Color(0x66FFFFFF),
                    Offset(cx - bodyW * 0.86f, cy - bodyH * 0.26f),
                    Size(bodyW * 0.5f, bodyH * 0.52f),
                )
                drawOval(
                    if (i == 1) Color(0xFFE9A23B) else Color(0xFFF6F1E4),
                    Offset(cx - bodyW / 2f, cy - bodyH / 2f),
                    Size(bodyW, bodyH),
                )
                drawOval(
                    if (i == 2) Color(0xFF1E2727) else Color(0xFFCC4A2C),
                    Offset(cx - bodyW * 0.08f, cy - bodyH * 0.3f),
                    Size(bodyW * 0.32f, bodyH * 0.5f),
                )
            }
        }
        drawOval(Color(0xFF357A42), Offset(w * 0.06f, h * 0.08f), Size(w * 0.15f, h * 0.15f))
        drawOval(Color(0xFF2A6134), Offset(w * 0.87f, h * 0.76f), Size(w * 0.11f, h * 0.13f))
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x00000000), Color(0x70000000)),
                center = Offset(w / 2f, h / 2f),
                radius = w * 0.62f,
            ),
            size = size,
        )
    }
}

@Composable
private fun WallpaperCard(
    wp: Wallpaper,
    focusRequester: FocusRequester?,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: androidx.compose.ui.unit.Dp = 168.dp,
    /** 左右键：参数是「往右」还是「往左」；返回 true 表示这次按键已经被处理。 */
    onHorizontal: ((Boolean) -> Boolean)? = null,
) {
    val aerial = wp.id.startsWith(app.orchard.tv.wallpaper.AerialLibrary.PREFIX) && wp.id != Wallpapers.LIVE
    val selected = if (aerial) Wallpapers.selectedId == Wallpapers.LIVE && Wallpapers.liveSpot()?.first == wp.id.removePrefix(app.orchard.tv.wallpaper.AerialLibrary.PREFIX) else Wallpapers.selectedId == wp.id
    // A moving wallpaper's card is made again when the frame it stopped on changes, also while the
    // sheet is open: the film stopped as the sheet opened is decoded seconds later (Xiaomi MiTV-MFTR0).
    val picture = if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video) Wallpapers.pictureVersion else 0
    // The picture is cut to the card's continuous outline once, at the size it is drawn, so the
    // card is one image draw and nothing is clipped (see SmoothCorners.kt).
    val context = LocalContext.current
    val density = LocalDensity.current
    // 卡片宽度由外层按「两张完整 + 第三张露一截」算出来，缩略图也按同一尺寸裁，焦点放大不会糊。
    val cardW = with(density) { cardWidth.roundToPx() }
    val cardH = with(density) { (cardWidth * 0.56f).roundToPx() }
    val corner = with(density) { CardCorner.toPx() }
    val thumb by produceState<ImageBitmap?>(null, wp.id, Wallpapers.items, picture, cardW, cardH) {
        // 锦鲤池塘没有缩略图文件：卡片上的画面是我们自己画的（PondThumb），不占内存也不用等解码。
        if (wp.kind == WallpaperKind.Pond) return@produceState
        value = withContext(Dispatchers.Default) {
            val bitmap = if (aerial) app.orchard.tv.wallpaper.AerialLibrary.poster(context = context, id = wp.id) else Wallpapers.thumbnail(wp.id)
            bitmap?.let { smoothCut(it, cardW, cardH, corner).asImageBitmap() }
        }
    }
    // 长按确定键 = 收藏/取消收藏这张每日壁纸（菜单键被控制中心占了，短按仍是选中）
    val dailyPast = wp.kind == WallpaperKind.Daily && wp.id != Wallpapers.LATEST_DAILY
    var holdDown by remember(wp.id) { mutableStateOf(false) }
    val holdJob = remember(wp.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val favourite = dailyPast && Wallpapers.isFavourite(wp.id)
    // 壁纸横排也会滚：焦点到了就把这张卡滚进视野。
    @OptIn(ExperimentalFoundationApi::class)
    val bringIntoView = remember { BringIntoViewRequester() }
    Pressable(
        // 锦鲤池塘那张卡点进去是它的设置（开关 + 几条鱼、什么天气），不是直接换壁纸。
        onClick = {
            when {
                aerial -> Wallpapers.selectAerial(wp.id)
                else -> Wallpapers.select(wp.id)
            }
        },
        modifier = modifier.bringIntoViewRequester(bringIntoView).slidingLensTarget(CardCorner),
        focusRequester = focusRequester,
        focusedScale = 1.08f,
        onKey = { e ->
            // 左右键由横排自己接：先把目标卡滚进组合再请求焦点，避免目标还没被组合、
            // requestFocus 落空后焦点被 ControlFocusCycle 试到隔壁那张（一直按右会停在第二张）。
            val shift = e.key == androidx.compose.ui.input.key.Key.DirectionLeft ||
                e.key == androidx.compose.ui.input.key.Key.DirectionRight
            if (onHorizontal != null && shift && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) {
                onHorizontal(e.key == androidx.compose.ui.input.key.Key.DirectionRight)
            } else {
            val ok = e.key == androidx.compose.ui.input.key.Key.DirectionCenter || e.key == androidx.compose.ui.input.key.Key.Enter
            if (!dailyPast || !ok) {
                false
            } else when (e.type) {
                androidx.compose.ui.input.key.KeyEventType.KeyDown -> {
                    if (e.nativeKeyEvent.repeatCount == 0) {
                        holdDown = false
                        holdJob.value?.cancel()
                        holdJob.value = scope.launch {
                            kotlinx.coroutines.delay(600)
                            holdDown = true
                            Wallpapers.toggleFavourite(wp)
                        }
                    }
                    false
                }
                androidx.compose.ui.input.key.KeyEventType.KeyUp -> {
                    holdJob.value?.cancel()
                    holdJob.value = null
                    if (holdDown) { holdDown = false; true } else false
                }
                else -> false
            }
            }
        },
    ) { state ->
        LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        // 液态透镜样式下，卡片上也盖同一层玻璃高光；图上的高光要画在缩略图之上。
        val cardRing = if (AerialSettings.focusStyle == FocusStyle.LiquidLens) 0f else 1f
        Column(Modifier.width(cardWidth)) {
            Box(
                Modifier
                    .size(cardWidth, cardWidth * 0.56f)
                    .smoothBackground(if (thumb == null) Palette.Fill else Color.Transparent, CardCorner)
                    // 焦点也走液态：白色细环 1.5dp／55%，选中 30%，不再用 3dp 纯白粗环。
                    .smoothBorder(
                        if (state.focused) 1.5.dp else 1.dp,
                        when {
                            state.focused -> Color.White.copy(alpha = 0.55f * cardRing)
                            selected -> Color.White.copy(alpha = 0.30f)
                            else -> Palette.Hairline
                        },
                        CardCorner,
                    ),
            ) {
                thumb?.let {
                    Canvas(Modifier.fillMaxSize()) {
                        drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                    }
                }
                if (wp.kind == WallpaperKind.Pond) {
                    PondThumb(Modifier.fillMaxSize())
                    if (!PondAssets.ready) {
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(6.dp)
                                .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            BasicText(
                                stringResource(R.string.pond_card_missing),
                                style = Type.Caption.copy(color = Color.White),
                            )
                        }
                    }
                }
                if (selected) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(7.dp).size(22.dp).clip(CircleShape).background(Palette.Focus),
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Check, Palette.OnFocus, 13.dp) }
                }
                if (favourite) {
                    Box(
                        Modifier.align(Alignment.TopStart).padding(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) { BasicText("♥", style = Type.Caption.copy(color = Color(0xFFFF6B81))) }
                }
                // The aerial wallpaper moves; its card shows the last frame it stopped on.
                if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video) {
                    GlyphIcon(Glyph.Play, Color.White, 22.dp, Modifier.align(Alignment.BottomStart).padding(7.dp))
                }
                // An input's picture cannot be copied for a card: its mark over the dark picture.
                if (wp.kind == WallpaperKind.Source) {
                    GlyphIcon(Glyph.Hdmi, Color.White, 34.dp, Modifier.align(Alignment.Center))
                }
            }
            Spacer(Modifier.height(6.dp))
            BasicText(
                wp.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = Type.Caption.copy(color = if (state.focused) Palette.Label else Palette.SecondaryLabel),
            )
        }
    }
}

@Composable
internal fun SectionTitle(title: Int, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(stringResource(title), style = Type.Headline, modifier = Modifier.padding(start = 4.dp))
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
    Spacer(Modifier.height(10.dp))
}

/**
 * A card of setting rows, as in tvOS Settings, with one note under it: the focused row's, or
 * [note] when the row has none or focus is elsewhere. The note keeps two lines of room so the
 * sheet does not shift as focus moves.
 */
internal val LocalCompactDesktop = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
internal fun Group(note: String? = null, rows: @Composable ColumnScope.(note: (String?) -> Unit) -> Unit) {
    if (LocalCompactDesktop.current) {
        Column(Modifier.fillMaxWidth()) { rows {} }
        return
    }
    var focusedNote by remember { mutableStateOf<String?>(null) }
    var inside by remember { mutableStateOf(false) }
    var height by remember { mutableStateOf(0f) }
    // A focused row asks the sheet to show it from its top down to the group's note: the
    // screensaver's group sits at the sheet's bottom, and showing the row alone (on TV, Compose
    // keeps a focused row about a third down) left the quality's note below the screen. One
    // request, so the sheet scrolls once; a second scroll after the focus's own made the sheet
    // jump back and forth on every press (TCL MT5879).
    Column(Modifier.fillMaxWidth().onSizeChanged { height = it.height.toFloat() }) {
        Column(
            Modifier
                .fillMaxWidth()
                .focusGroup()
                .smoothBackground(Color.White.copy(alpha = 0.05f), 16.dp)
                .onFocusChanged { inside = it.hasFocus },
        ) { rows { focusedNote = it } }
        Box(Modifier.height(32.dp).padding(start = 16.dp, top = 5.dp)) {
            (if (inside) focusedNote ?: note else note)?.let {
                BasicText(it, style = Type.Caption.copy(color = Palette.TertiaryLabel), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private class RowCounter { var next = 0 }
private val LocalSheetRowCounter = androidx.compose.runtime.staticCompositionLocalOf { RowCounter() }
// 行的滚动跟随：不依赖 BringIntoViewResponder（Group 里的 responder 会把请求吃掉）
/** True inside the personalize sheet, where SettingRow records the row it was focused on. */
internal val LocalSheetFocusMemory = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Control Center 各页的焦点记忆：每个控件按自己的 key 要一个 requester，聚焦时再按同一个 key
 * 记进页面的 memo。这样重开页面能回到**上次那一个按钮**，而不是只回到某一行。
 * key 由所在行的文案资源号拼出来（`s<label>` / `s<label>.c<index>`），页里不再出现就没得恢复，
 * `restoreFocus` 会落到返回行。
 */
internal class PageFocus(
    val requester: (String) -> FocusRequester,
    val remember: (String) -> Unit,
    val restoredKey: () -> String? = { null },
)

internal val LocalPageFocus = androidx.compose.runtime.staticCompositionLocalOf<PageFocus?> { null }
private val LocalSheetScroll = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.foundation.ScrollState?> { null }
private val LocalSheetTop = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 0f } }

/** One row: the setting's name on the left, its control on the right, a hairline above all but the first. */
@Composable
internal fun SettingRow(label: Int, hint: String?, note: (String?) -> Unit, first: Boolean = false, labelText: String? = null, control: @Composable () -> Unit) {
    // 焦点到了就把它滚进视野（不依赖 Compose 的默认行为，个性化里曾出现「焦点上去了窗口不动」）
    @OptIn(ExperimentalFoundationApi::class)
    val bir = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val counter = LocalSheetRowCounter.current
    val myRow = remember { counter.next++ }
    val sheetScroll = LocalSheetScroll.current
    val sheetTopProvider = LocalSheetTop.current
    val keepsRowMemory = LocalSheetFocusMemory.current
    val compact = LocalCompactDesktop.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    var rowY by remember { mutableStateOf(0f) }
    if (!first) Box(Modifier.padding(start = if (compact) 0.dp else 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (compact) 36.dp else 52.dp)
            .padding(start = if (compact) 0.dp else 18.dp, end = if (compact) 12.dp else 10.dp)
            .bringIntoViewRequester(bir)
            .onGloballyPositioned { c -> rowY = c.localToWindow(androidx.compose.ui.geometry.Offset.Zero).y }
            .onFocusChanged {
                if (it.hasFocus) {
                    note(hint)
                    // Only the personalize sheet keeps its row memory; Control Center's pages have
                    // their own (ccFocusMemo) and must not overwrite the sheet's.
                    if (keepsRowMemory) {
                        AerialSettings.chooseSheetFocusRow(myRow)
                        AerialSettings.chooseSheetFocusY(rowY.toInt())
                    }

                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (compact) {
            // 控制中心：标题按自己的字宽，永远完整显示。以前给它 weight(1f)，右边的 chip 一多就把它
            // 挤成 0 宽，再套 maxLines=2 + Ellipsis，标题就被截断了。控件放进剩余空间的右端。
            BasicText(labelText ?: stringResource(label), style = Type.Body, maxLines = 1)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { control() }
        } else {
            BasicText(labelText ?: stringResource(label), style = Type.Body, modifier = Modifier.weight(1f).padding(end = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            control()
        }
    }
}

/** A row of chips for one of a few values. */
@Composable
internal fun <T> Choices(
    label: Int,
    hint: String?,
    note: (String?) -> Unit,
    options: List<Pair<T, Any>>,
    current: T,
    choose: (T) -> Unit,
    first: Boolean = false,
    /** 第一个 chip 的额外修饰：用来把「向上」指回面板第一项。 */
    firstChipModifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** 放在这一行最前面的一个额外按钮（「开始时间」行头部的「开始」）。 */
    leading: (@Composable () -> Unit)? = null,
) {
    val compact = LocalCompactDesktop.current
    SettingRow(label, hint, note, first) {
        val page = LocalPageFocus.current
        // 控制中心的行：chip 宽度跟着文字走、间距固定 6dp、整排贴右；总宽超过这一行的可见宽度才滚动，
        // 并且从最左开始（以前滚到最右，把最前面两项藏起来了）。个性化抽屉那套不变。
        if (compact) ChipRow {
            leading?.invoke()
            options.forEachIndexed { index, (value, text) ->
                val key = "s$label.c$index"
                Chip(
                    if (text is Int) stringResource(text) else text.toString(),
                    on = current == value,
                    enabled = enabled,
                    onFocused = page?.let { p -> { p.remember(key) } },
                    focusRequester = page?.requester(key),
                    // 最左、最右都不许再往外找：以前右到头之后焦点会跳出行外，看着就是「焦点失联」。
                    modifier = (if (index == 0) firstChipModifier else Modifier).focusProperties {
                        if (index == 0 && leading == null) left = FocusRequester.Cancel
                        if (index == options.lastIndex) right = FocusRequester.Cancel
                    },
                ) { choose(value) }
            }
        } else {
        Row(
            Modifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            leading?.invoke()
            options.forEachIndexed { index, (value, text) ->
                // 控制中心的页按「行文案 + 第几个」记住焦点；个性化抽屉没有 PageFocus，行为不变。
                val key = "s$label.c$index"
                Chip(
                    if (text is Int) stringResource(text) else text.toString(),
                    on = current == value,
                    enabled = enabled,
                    onFocused = page?.let { p -> { p.remember(key) } },
                    focusRequester = page?.requester(key),
                    // 抽屉里同样是「到头就停」，别把焦点甩到这一排外面去。
                    modifier = (if (index == 0) firstChipModifier else Modifier).focusProperties {
                        if (index == 0 && leading == null) left = FocusRequester.Cancel
                        if (index == options.lastIndex) right = FocusRequester.Cancel
                    },
                ) { choose(value) }
            }
        }
        }
    }
}

/**
 * 一排按钮的统一容器：宽度跟着文字、间距固定 6dp、整排右端对齐；放不下才横向滚动，从最左开始。
 * 所有二级页的行都用它，别再各页各写一套 Row/Scroll。
 */
@Composable
internal fun ChipRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        Row(
            Modifier.horizontalScroll(scroll).widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Parental PIN on or off; either way goes through the PIN pad (issue #10). */
@Composable
private fun PinChoice(onPin: (on: Boolean) -> Unit, onFocused: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false to R.string.st_pin_off, true to R.string.st_pin_on).forEach { (on, label) ->
            Chip(stringResource(label), on = AerialSettings.pinSet == on, onFocused = onFocused) {
                if (AerialSettings.pinSet != on) onPin(on)
            }
        }
    }
}

/** The selected weather city also serves as the picker button. */
@Composable
internal fun WeatherValue(onPick: () -> Unit) {
    val city = Weather.place ?: stringResource(R.string.wp_weather_none)
    // 控制中心的页里也记住这一格（按文案取 key，城市名变了 key 就换，旧 key 失效会落回返回行）。
    val page = LocalPageFocus.current
    val key = "a$city"
    Chip(
        city, on = false,
        onFocused = page?.let { p -> { p.remember(key) } },
        focusRequester = page?.requester(key),
        modifier = Modifier.widthIn(min = 76.dp, max = 180.dp),
        glyph = Glyph.ChevronRight,
        onClick = onPick,
    )
}

/** A pill to pick one of a few options: a check on the chosen one, white when focused. */
@Composable
internal fun Chip(label: String, on: Boolean, onFocused: (() -> Unit)? = null, focusRequester: FocusRequester? = null, modifier: Modifier = Modifier, fillWidth: Boolean = false, enabled: Boolean = true, glyph: Glyph? = null, onClick: () -> Unit) {
    val compact = LocalCompactDesktop.current
    // 一排放不下时会横向滚动：焦点到了就把这一颗滚进视野，否则焦点停在屏幕外，看着像丢了。
    @OptIn(ExperimentalFoundationApi::class)
    val bringIntoView = remember { BringIntoViewRequester() }
    Pressable(onClick = onClick, enabled = enabled, focusRequester = focusRequester, focusedScale = if (compact) 1f else 1.06f,
        modifier = modifier.bringIntoViewRequester(bringIntoView).slidingLensTarget(if (compact) 8.dp else 20.dp)) { state ->
        LaunchedEffect(state.focused) {
            if (state.focused) runCatching { bringIntoView.bringIntoView() }
        }
        // 焦点记忆要在两种排版里都生效：控制中心的页是 compact 排版，以前这里提前 return，
        // 导致页里除了「隐藏应用」没有别的按钮记得住自己。
        if (onFocused != null) LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        if (compact) {
            val shape = RoundedCornerShape(8.dp)
            // 液态玻璃底上不压实色块：焦点只铺最淡的一层白 + 一圈细高光，选中只把文字和圆点染成橙色。
            // 这样「焦点在哪」和「当前是哪一项」分开看，玻璃也还能透出来。
            val fill = if (state.focused) Color.White.copy(alpha = 0.08f) else Color.Transparent
            val edge = when {
                state.focused -> Color.White.copy(alpha = 0.55f)
                on -> Color.White.copy(alpha = 0.30f)
                else -> Color.White.copy(alpha = 0.16f)
            }
            Box(Modifier.height(32.dp).background(fill, shape)
                .border(if (state.focused) 1.5.dp else 1.dp, edge, shape)
                .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    // 选中只靠文字变橙，不再在前面加个橙点（用户要求去掉）。
                    // 户主要求：选中就是橙色，不管焦点是否还停在这一项（刚按确认时焦点仍在这里）。
                    val textColor = when {
                        on -> Palette.Orange
                        state.focused -> Color.White
                        else -> Palette.Label.copy(alpha = 0.78f)
                    }
                    BasicText(label, style = Type.Callout.copy(
                        color = textColor,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    // 能点的项后面给个右箭头，跟「隐藏的APP」那个按钮一致，让人知道点得进去。
                    glyph?.let { GlyphIcon(it, textColor, 14.dp) }
                }
            }
            return@Pressable
        }
        val bg by animateColorAsState(
            when {
                state.focused -> Color.White.copy(alpha = 0.08f)
                on -> Palette.FillStrong
                else -> Palette.Fill
            },
            tween(140, easing = Motion.EaseOut), label = "chip-bg",
        )
        val edge by animateFloatAsState(if (state.focused) 0.55f else 0f, tween(140, easing = Motion.EaseOut), label = "chip-edge")
        // 液态透镜：选了这档焦点样式，chip 上也盖同一层玻璃高光与扫光，白描边跟着淡下来。
        val lensRing = if (AerialSettings.focusStyle == FocusStyle.LiquidLens) 0f else 1f
        val fg = if (on) Palette.Orange else if (state.focused) Color.White else Palette.Label
        Row(
            Modifier.then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .smoothBorder(1.5.dp, Color.White.copy(alpha = edge * lensRing), 20.dp)
                .clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            if (on) GlyphIcon(Glyph.Check, fg, 14.dp)
            BasicText(label, style = Type.Body.copy(color = fg))
            glyph?.let { GlyphIcon(it, fg, 14.dp) }
        }
    }
}

/** A pill that does something rather than choosing a value: white when focused, a glyph after its label. */
@Composable
internal fun ActionChip(label: String, glyph: Glyph, onClick: () -> Unit, focusRequester: FocusRequester? = null, onFocused: (() -> Unit)? = null, modifier: Modifier = Modifier, downRequester: FocusRequester? = null, onDown: (() -> Boolean)? = null) {
    // 控制中心的页给每个动作按钮一个 key（按文案取），重开页面能回到它；个性化抽屉里没有 PageFocus，照旧。
    val page = LocalPageFocus.current
    val key = "a$label"
    val requester = focusRequester ?: page?.requester(key)
    val focused = onFocused ?: page?.let { p -> { p.remember(key) } }
    Pressable(onClick = onClick, modifier = modifier.slidingLensTarget(8.dp).onKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == androidx.compose.ui.input.key.Key.DirectionDown &&
            (onDown != null || downRequester != null)
        ) {
            // 只有真的把焦点交出去才吃掉这一下。以前 requestFocus() 失败也 return true，
            // 横排滚过几张后第一张被 LazyRow 回收，下键就成了静默无效。
            when {
                onDown != null -> onDown()
                downRequester != null -> runCatching { downRequester.requestFocus() }.getOrDefault(false)
                else -> false
            }
        } else false
    }, focusedScale = 1.06f, focusRequester = requester) { state ->
        if (focused != null) LaunchedEffect(state.focused) { if (state.focused) focused() }
        val bg by animateColorAsState(if (state.focused) Color.White.copy(alpha = 0.08f) else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "action-bg")
        val fg = if (state.focused) Color.White else Palette.Label
        // 控制中心的动作按钮跟选项 chip 用同一套液态玻璃：8dp 圆角、白 0.08 填充 + 白描边。
        // 以前这里是圆角 50 的实心胶囊，混在一排 chip 里明显不是一路东西。
        val compactAction = LocalCompactDesktop.current
        val actionShape = RoundedCornerShape(8.dp)
        val actionFill = if (state.focused) Color.White.copy(alpha = 0.08f) else Color.Transparent
        // 液态透镜样式下，动作按钮和 chip 一样走玻璃高光，白描边按同一比例淡掉。
        val lensRing = if (AerialSettings.focusStyle == FocusStyle.LiquidLens) 0f else 1f
        val actionEdge = Color.White.copy(alpha = (if (state.focused) 0.55f else 0.16f) * lensRing)
        val compactFg = if (state.focused) Color.White else Palette.Label.copy(alpha = 0.78f)
        Row(
            if (compactAction) {
                Modifier
                    .clip(actionShape).background(actionFill, actionShape)
                    .border(if (state.focused) 1.5.dp else 1.dp, actionEdge, actionShape)
                    .height(32.dp).padding(horizontal = 10.dp)
            } else {
                Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(start = 20.dp, end = 14.dp)
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(label, style = Type.Body.copy(color = if (compactAction) compactFg else fg))
            GlyphIcon(glyph, if (compactAction) compactFg else fg, if (compactAction) 16.dp else 18.dp)
        }
    }
}

@Composable
private fun ScreensaverChoice() {
    val modes = listOf(
        // 户主要求：锦鲤在头部——池塘也是一张壁纸，屏保可以直接接着它游。
        ScreensaverMode.Pond to R.string.ss_pond,
        ScreensaverMode.Aerial to R.string.ss_aerial,
        ScreensaverMode.Photos to R.string.ss_photos,
        ScreensaverMode.Clock to R.string.ss_clock,
        ScreensaverMode.Videos to R.string.ss_videos,
        ScreensaverMode.System to R.string.ss_system,
        ScreensaverMode.Black to R.string.ss_black,
    )
    val requesters = remember { List(modes.size) { FocusRequester() } }
    // 跟其它行一样：宽度跟着文字走、间距固定 6dp、整排贴右，放不下才滚动。
    // 以前这里写死 84dp 宽，六个选项撑出一整行，还被滚到最右，「航拍」「照片」直接看不见了。
    // 「开始」不再是这一排的尾巴：户主要它挪到下面「开始时间」那行的头部。
    ChipRow {
        modes.indices.forEach { index ->
            val (mode, label) = modes[index]
            Chip(
                stringResource(label), on = Wallpapers.screensaver == mode,
                modifier = Modifier.focusRequester(requesters[index]).focusProperties {
                    left = if (index > 0) requesters[index - 1] else FocusRequester.Cancel
                    right = if (index < modes.lastIndex) requesters[index + 1] else FocusRequester.Cancel
                },
            ) { Wallpapers.chooseScreensaver(mode) }
        }
    }
}

private val SheetHeight = 430.dp
private val SheetCorner = 30.dp

/**
 * How much of the screen's bottom the settled sheet hides whole: its height less its rounded top
 * corners, under which Home shows. Home drew all of itself under the opaque sheet every frame,
 * three full-screen layers and the tiles that nobody sees (Xiaomi MiTV-MFTR0).
 */
val SheetCovers = SheetHeight - SheetCorner

/**
 * Home's look and where its things are: one row or two, the tray, the plate, names, icons,
 * columns, hidden apps and long press. [part] 1 keeps the four rows an owner changes most (for
 * Control Center's「桌面设置」), 2 the rest (its「更多设置」), 0 all of them (the sheet).
 */
@Composable
internal fun DesktopLooksSection(
    upTo: androidx.compose.ui.focus.FocusRequester? = null,
    hiddenCount: Int = 0,
    onHiddenApps: (() -> Unit)? = null,
    hiddenRequester: FocusRequester? = null,
    onHiddenFocused: (() -> Unit)? = null,
) {
    Group { note ->
        Choices(
            R.string.st_layout, stringResource(R.string.st_home_layout_hint), note,
            listOf(true to R.string.st_home_one_row, false to R.string.st_home_standard),
            AerialSettings.oneRowHome, AerialSettings::chooseOneRowHome, first = true,
            firstChipModifier = upTo?.let { m -> Modifier.focusProperties { up = m } } ?: Modifier,
        )
        // Two rows show the second row whole; only one row has a peek to hide.
        if (AerialSettings.oneRowHome) Choices(
            R.string.st_peek, stringResource(R.string.st_peek_hint), note,
            listOf(true to R.string.st_peek_show, false to R.string.st_peek_hide),
            AerialSettings.peekNextRow, AerialSettings::choosePeekNextRow,
        )
        if (!LocalCompactDesktop.current) DesktopPlateChoices(note)
        Choices(
            R.string.dock_corners, stringResource(R.string.dock_corners_hint), note,
            listOf(false to R.string.dock_corners_round, true to R.string.dock_corners_compact),
            AerialSettings.compactDockCorners, AerialSettings::chooseCompactDockCorners,
        )
        Choices(
            R.string.st_names, stringResource(R.string.st_names_hint), note,
            listOf(false to R.string.st_names_focused, true to R.string.st_names_all),
            AerialSettings.showAllNames, AerialSettings::chooseShowAllNames,
        )
        Choices(
            R.string.icon_style, stringResource(R.string.icon_style_hint), note,
            listOf(false to R.string.icon_style_banner, true to R.string.icon_style_square),
            AerialSettings.squareIcons, AerialSettings::chooseSquareIcons,
        )
        Choices(
            R.string.st_columns, stringResource(R.string.st_columns_hint), note,
            AerialSettings.HOME_COLUMNS.map { it to it.toString() },
            AerialSettings.homeColumns, AerialSettings::chooseHomeColumns,
        )
        if (LocalCompactDesktop.current) DesktopPlateChoices(note)
        // Apps taken off Home are kept with the rest of how Home looks.
        if (onHiddenApps != null) SettingRow(R.string.st_hidden_apps, stringResource(R.string.st_hidden_apps_hint), note) {
            ActionChip(
                if (hiddenCount == 0) stringResource(R.string.st_hidden_none) else stringResource(R.string.st_hidden_count, hiddenCount),
                Glyph.ChevronRight,
                onHiddenApps, hiddenRequester, onHiddenFocused,
            )
        }
        Choices(
            R.string.home_hold_title, stringResource(R.string.home_hold_hint), note,
            listOf(false to R.string.home_hold_recents, true to R.string.home_hold_cleanup),
            AerialSettings.homeHoldCleanup, AerialSettings::chooseHomeHoldCleanup,
        )
    }
}


@Composable
private fun DesktopPlateChoices(note: (String?) -> Unit) {
    // 「底板样式」一项管两处：第一排底板和控制中心面板，磨砂玻璃 or 液态玻璃，选哪个两处一起变。
    Choices(
        R.string.plate_style, stringResource(R.string.plate_style_hint), note,
        listOf(
            false to R.string.plate_glass_frosted,
            true to R.string.plate_glass_liquid,
        ),
        AerialSettings.liquidPlate,
        choose = { liquid -> AerialSettings.choosePlateStyle(liquid) },
    )
    Choices(
        R.string.plate_opacity, stringResource(R.string.plate_opacity_hint), note,
        // 四档：关闭 / 低 / 中 / 高，选关闭就是底板不画。
        listOf(
            0 to R.string.plate_off,
            1 to R.string.plate_low,
            2 to R.string.plate_mid,
            3 to R.string.plate_high,
        ),
        AerialSettings.plateLevel, AerialSettings::choosePlateLevel,
    )
    Choices(
        R.string.desktop_locked, stringResource(R.string.desktop_locked_hint), note,
        listOf(false to R.string.st_off, true to R.string.st_on),
        AerialSettings.desktopLocked, AerialSettings::chooseDesktopLocked,
    )
}

/**
 * 壁纸与屏保的全部设置行（壁纸横排、播放开关、屏保六项）。个性化抽屉和 Control Center 的
 * 「壁纸屏保」页渲染同一段代码，两边不会漂开。
 */
@Composable
internal fun WallpaperScreensaverSection(takeFocus: Boolean, onStartScreensaver: () -> Unit, onOpenLibrary: () -> Unit,
    onOpenPond: () -> Unit, moreRequester: FocusRequester? = null, topRequester: FocusRequester? = null) {
    val context = LocalContext.current
    val ownMore = remember { FocusRequester() }
    val more = moreRequester ?: ownMore
    val ownAerial = remember { FocusRequester() }
    val page = LocalPageFocus.current
    val rowItems = Wallpapers.quickItems().filter { it.kind != WallpaperKind.Pond }
    val firstWallpaper = rowItems.firstOrNull()
    val aerial = firstWallpaper?.let { page?.requester?.invoke("wallpaper:${it.id}") } ?: ownAerial
    // 横排的滚动状态提到这一层：「更多」的按下键要落到「当前最左可见的那张卡」，
    // 不能写死列表第一张——横排往右滚过之后那张已被 LazyRow 回收，requester 没有挂载节点，
    // requestFocus() 返回 false，下键就静默失效（按右键能走，是因为走了另一条几何搜索）。
    val rowState = androidx.compose.foundation.lazy.rememberLazyListState()
    // 个性化抽屉里没有 PageFocus，每张卡也得各有自己的 requester，否则只有第一张能接焦点。
    val drawerCards = remember { mutableMapOf<String, FocusRequester>() }
    fun cardRequesterOf(id: String): FocusRequester =
        page?.requester?.invoke("wallpaper:$id") ?: drawerCards.getOrPut(id) { FocusRequester() }
    fun downToRow(): Boolean {
        if (rowItems.isEmpty()) return false
        val index = rowState.firstVisibleItemIndex.coerceIn(0, rowItems.size - 1)
        val id = rowItems[index].id
        return runCatching { cardRequesterOf(id).requestFocus() }.getOrDefault(false)
    }
    SectionTitle(R.string.wp_wallpaper) {
        ActionChip(stringResource(R.string.wp_more), Glyph.ChevronRight, onOpenLibrary,
            focusRequester = more, onFocused = { page?.remember?.invoke("more") }, modifier = Modifier.focusProperties {
                if (topRequester != null) up = topRequester
                down = aerial
            }, onDown = ::downToRow)
    }
    WallpaperRows(takeFocus, aerial, more, rowState, ::cardRequesterOf)
    // Only for the owner's videos: whether keys stop them. The aerial films always move.
    if (Wallpapers.isVideo()) Group { note ->
        Choices(
            R.string.st_play, stringResource(R.string.st_play_hint), note,
            listOf(false to R.string.st_play_still, true to R.string.st_play_always),
            AerialSettings.wallpaperAlwaysMoves, AerialSettings::chooseWallpaperAlwaysMoves, first = true,
        )
    }
    SectionTitle(R.string.wp_screensaver) {
        ActionChip(
            stringResource(R.string.st_pond), Glyph.ChevronRight, onOpenPond,
            focusRequester = page?.requester?.invoke("pond"),
            modifier = Modifier.padding(top = 2.dp).focusProperties {
                if (topRequester != null) up = topRequester
            },
        )
    }
    Group { note ->
        SettingRow(
            R.string.ss_kind,
            when {
                Wallpapers.screensaver == ScreensaverMode.Videos -> stringResource(R.string.ss_videos_hint)
                Wallpapers.screensaverFollows -> stringResource(R.string.ss_follow_hint)
                AerialSettings.backStartsScreensaver -> stringResource(R.string.ss_back_hint)
                else -> null
            },
            note, first = true,
        ) { ScreensaverChoice() }
        // Only the qualities this TV can play; a 1080p-only TV has nothing to choose.
        val qualities = remember { AerialFormats.supported(context) }
        if (qualities.size > 1) {
            // The films kept on the TV (AerialSet, AerialStream): how many, how much
            // space at most, and how they change. In place of the quality's own note,
            // as a note shows two lines at most.
            val keeps = stringResource(
                R.string.ss_aerial_keeps,
                remember { android.text.format.Formatter.formatShortFileSize(context, AerialStream.keepLimit(context)) },
                AerialSet.MAX,
            )
            Choices(
                R.string.ss_quality, keeps, note,
                listOf(AerialQuality.Auto to R.string.ss_quality_auto, AerialQuality.Hd to R.string.ss_quality_hd) +
                    listOf(AerialQuality.Uhd to R.string.ss_quality_uhd, AerialQuality.DolbyVision to R.string.ss_quality_dv)
                        .filter { it.first in qualities },
                AerialSettings.aerialQuality, AerialSettings::chooseAerialQuality,
            )
        }
        // The clock screensaver is its clock, and the others show none.
        if (Wallpapers.screensaver == ScreensaverMode.Aerial || Wallpapers.screensaver == ScreensaverMode.Photos) Choices(
            R.string.ss_show_time, stringResource(R.string.ss_show_time_hint), note,
            listOf(true to R.string.st_on, false to R.string.st_off),
            AerialSettings.screensaverClock, AerialSettings::chooseScreensaverClock,
        )
        // The firmware's screensaver starts on the firmware's timer: Aerial's delay
        // did nothing there, and Xiaomi's 1 minute came before the 5 chosen (issue #675).
        Choices(
            R.string.ss_delay, null, note,
            AerialSettings.screensaverChoices.map {
                it to if (it == AerialSettings.NEVER) stringResource(R.string.ss_never) else stringResource(R.string.ss_minutes, it)
            },
            AerialSettings.screensaverMinutes, AerialSettings::chooseScreensaverMinutes,
            // 户主要求：「开始」从屏保类型那一排的尾巴挪到「开始时间」这行的头部。
            leading = {
                Chip(stringResource(R.string.ss_start), on = false) { onStartScreensaver() }
            },
        )
        Choices(
            R.string.ss_back, stringResource(R.string.ss_back_choice_hint), note,
            listOf(true to R.string.ss_back_on, false to R.string.ss_back_off),
            AerialSettings.backStartsScreensaver, AerialSettings::chooseBackStartsScreensaver,
        )

        // 开机动画：开机后先让壁纸单独播放几秒，再显示桌面（视频/GIF 不重头开始）。
        Choices(
            R.string.ss_boot_anim, stringResource(R.string.ss_boot_anim_hint), note,
            listOf(true to R.string.st_on, false to R.string.st_off),
            AerialSettings.bootAnimation, AerialSettings::chooseBootAnimation,
        )
        if (AerialSettings.bootAnimation) {
            val seconds = AerialSettings.BOOT_ANIMATION_CHOICES.map { it to stringResource(R.string.ss_seconds, it) }
            Choices(
                R.string.ss_boot_anim_len, stringResource(R.string.ss_boot_anim_len_hint), note,
                seconds, AerialSettings.bootAnimationSeconds, AerialSettings::chooseBootAnimationSeconds,
            )
            Choices(
                R.string.ss_boot_anim_when, stringResource(R.string.ss_boot_anim_when_hint), note,
                listOf("boot" to R.string.ss_boot_anim_when_boot, "wake" to R.string.ss_boot_anim_when_wake),
                AerialSettings.bootAnimationTrigger, AerialSettings::chooseBootAnimationTrigger,
            )
        }
    }
}

/** The desktop pet: how many, which one, how it moves, how big. */
@Composable
internal fun PetSection() {
    SectionTitle(R.string.st_pet)
    Group { note ->
        Choices(
            R.string.pet_count, stringResource(R.string.pet_count_hint), note,
            listOf("single" to R.string.pet_count_single, "family" to R.string.pet_count_family, "off" to R.string.pet_off),
            AerialSettings.petModeKey, AerialSettings::choosePetModeKey, first = true,
        )
        if (AerialSettings.petModeKey == "off") {
            // 关：下面不再显示宠物形象/家庭/动作/大小
        } else if (AerialSettings.petModeKey == "family") {
            Choices(
                R.string.pet_family_title, stringResource(R.string.pet_family_hint2), note,
                listOf("bluey" to R.string.pet_family_bluey, "peppa" to R.string.pet_family_peppa),
                AerialSettings.petFamilyKey, AerialSettings::choosePetFamilyKey,
            )
        } else {
            Choices(
                R.string.pet_shape, stringResource(R.string.pet_shape_hint), note,
                listOf(
                    "long" to R.string.pet_long,
                    "peppa" to R.string.pet_peppa,
                    "bluey" to R.string.pet_bluey,
                ),
                AerialSettings.petKindKey, AerialSettings::choosePetKind,
            )
        }
        if (AerialSettings.petModeKey != "off") {
        Choices(
            R.string.pet_move, stringResource(R.string.pet_move_hint), note,
            listOf("walk" to R.string.pet_move_walk, "dance" to R.string.pet_move_dance),
            if (AerialSettings.petDances) "dance" else "walk",
            { key -> AerialSettings.choosePetDances(key == "dance") },
        )
        Choices(
            R.string.pet_size_title, stringResource(R.string.pet_size_hint), note,
            listOf("small" to R.string.pet_size_s, "medium" to R.string.pet_size_m, "large" to R.string.pet_size_l),
            AerialSettings.petSizeKey, AerialSettings::choosePetSizeKey,
        )
        }
    }
}

/** 锦鲤池塘：一张动态壁纸（MoYu 的 WebGL 池塘跑在 WebView 里），开关就是「把这张设为壁纸」。 */
@Composable
internal fun PondSection(topRequester: FocusRequester? = null, showTitle: Boolean = true) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { PondAssets.refresh(context) }
    if (showTitle) SectionTitle(R.string.st_pond)
    Group { note ->
        Choices(
            R.string.st_pond_switch,
            stringResource(R.string.st_pond_hint),
            note,
            listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
            if (Wallpapers.pondSelected) "on" else "off",
            { key ->
                // 走 Wallpapers.select：和别的壁纸一条路，底层动态壁纸立刻停，不需要重启桌面。
                Wallpapers.choosePond(key == "on")
                // 打开开关时才去下素材；关掉不删，下次开还是现成的。
                if (key == "on") PondAssets.start(context)
            },
            first = true,
            firstChipModifier = Modifier.focusProperties {
                if (topRequester != null) up = topRequester
            },
        )
        // Controls stay available before the wallpaper is enabled.
        Spacer(Modifier.height(8.dp))
            // Fish count is freely adjustable within the original pond's 1–60 limit.
            val alive = AerialSettings.pondFish
            SettingRow(
                R.string.st_pond_fish,
                stringResource(R.string.st_pond_fish_hint, alive),
                note,
            ) {
                val page = LocalPageFocus.current
                val steps = listOf(-10, -1, 1, 10)
                ChipRow {
                    steps.forEachIndexed { index, step ->
                        if (index == 2) {
                            BasicText(
                                "$alive",
                                style = Type.Body.copy(
                                    color = Palette.Label,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                ),
                                modifier = Modifier.widthIn(min = 32.dp),
                            )
                        }
                        val key = "s${R.string.st_pond_fish}.c$index"
                        Chip(
                            if (step > 0) "+$step" else "−${-step}",
                            on = false,
                            focusRequester = page?.requester(key),
                            onFocused = page?.let { p -> { p.remember(key) } },
                            modifier = Modifier.focusProperties {
                                if (index == 0) left = FocusRequester.Cancel
                                if (index == steps.lastIndex) right = FocusRequester.Cancel
                            },
                        ) {
                            // Clamp without disabling the focused button at either limit.
                            AerialSettings.choosePondFish(alive + step)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_sky,
                stringResource(R.string.st_pond_sky_hint),
                note,
                listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                if (AerialSettings.pondAutoWeather) "on" else "off",
                { key ->
                    AerialSettings.choosePondAutoWeather(key == "on")
                    // 打开就立刻取一次，不用等半小时；取不到也不影响池塘，用书里那套手选天气。
                    if (key == "on") PondSky.refresh(force = true)
                },
            )
            if (AerialSettings.pondAutoWeather) {
                Spacer(Modifier.height(6.dp))
                val label = when (PondSky.weather) {
                    "rain" -> stringResource(R.string.pond_weather_rain)
                    "snow" -> stringResource(R.string.pond_weather_snow)
                    "cloudy" -> stringResource(R.string.st_pond_sky_cloudy)
                    else -> stringResource(R.string.pond_weather_sunny)
                }
                val temp = PondSky.temperature
                val failed = PondSky.error
                BasicText(
                    when {
                        PondSky.ok && temp != null -> stringResource(R.string.st_pond_sky_ok, PondSky.city, label, temp)
                        PondSky.ok -> stringResource(R.string.st_pond_sky_ok_n, PondSky.city, label)
                        failed != null -> stringResource(R.string.st_pond_sky_failed, failed)
                        else -> stringResource(R.string.st_pond_sky_waiting)
                    },
                    style = Type.Caption.copy(
                        color = if (failed != null) Palette.Orange else Palette.SecondaryLabel,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_speed, null, note,
                listOf("slow" to R.string.pond_speed_slow, "normal" to R.string.pond_speed_normal, "fast" to R.string.pond_speed_fast),
                AerialSettings.pondSpeedKey,
                { AerialSettings.choosePondSpeed(it) },
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_season, null, note,
                listOf(
                    "spring" to R.string.pond_season_spring,
                    "summer" to R.string.pond_season_summer,
                    "autumn" to R.string.pond_season_autumn,
                    "winter" to R.string.pond_season_winter,
                ),
                AerialSettings.pondSeasonKey,
                { AerialSettings.choosePondSeason(it) },
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_weather, null, note,
                listOf(
                    "sunny" to R.string.pond_weather_sunny,
                    "rain" to R.string.pond_weather_rain,
                    "snow" to R.string.pond_weather_snow,
                ),
                AerialSettings.pondWeatherKey,
                { AerialSettings.choosePondWeather(it) },
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_night, null, note,
                listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                if (AerialSettings.pondNight) "on" else "off",
                { AerialSettings.choosePondNight(it == "on") },
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_quality, null, note,
                listOf("eco" to R.string.pond_quality_eco, "high" to R.string.pond_quality_high),
                if (AerialSettings.pondEcoFps) "eco" else "high",
                { AerialSettings.choosePondEcoFps(it == "eco") },
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_life, null, note,
                listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                if (AerialSettings.pondLife) "on" else "off",
                { AerialSettings.choosePondLife(it == "on") },
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_sound, null, note,
                listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                if (AerialSettings.pondSound) "on" else "off",
                { AerialSettings.choosePondSound(it == "on") },
            )
        Spacer(Modifier.height(10.dp))
        val failed = PondAssets.error
        BasicText(
            when {
                PondAssets.ready -> stringResource(R.string.st_pond_ready)
                PondAssets.busy -> stringResource(R.string.st_pond_downloading, PondAssets.progress)
                failed != null -> stringResource(R.string.st_pond_failed, failed)
                else -> stringResource(R.string.st_pond_missing)
            },
            style = Type.Caption.copy(
                color = if (failed != null) Palette.Orange else Palette.SecondaryLabel,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!PondAssets.ready) {
            Spacer(Modifier.height(8.dp))
            Pressable(
                onClick = { PondAssets.start(context) },
                enabled = !PondAssets.busy,
                focusedScale = 1.02f,
            ) { _ ->
                BasicText(
                    stringResource(if (PondAssets.busy) R.string.st_pond_downloading_short else R.string.st_pond_download),
                    style = Type.Body.copy(color = Color.White),
                )
            }
        }
    }
}

/** How the remote feels: focus style, sounds, effects. */
@Composable
internal fun FeelSection() {
    Group { note ->
        Choices(
            R.string.st_focus_style,
            stringResource(
                when (AerialSettings.focusStyle) {
                    FocusStyle.HighContrast -> R.string.st_focus_high_hint
                    FocusStyle.LiquidLens -> R.string.st_focus_liquid_hint
                    else -> R.string.st_focus_standard_hint
                },
            ),
            note,
            listOf(
                FocusStyle.HighContrast to R.string.st_focus_high,
                FocusStyle.LiquidLens to R.string.st_focus_liquid,
                FocusStyle.Standard to R.string.st_focus_standard,
            ),
            AerialSettings.focusStyle, AerialSettings::chooseFocusStyle, first = true,
        )
        Choices(
            R.string.st_sounds,
            stringResource(if (AerialSettings.uiSounds == UiSounds.Tv) R.string.st_sounds_tv_hint else R.string.st_sounds_hint),
            note,
            listOf(UiSounds.Tv to R.string.st_sounds_tv, UiSounds.Aerial to R.string.st_sounds_aerial, UiSounds.Off to R.string.st_off),
            AerialSettings.uiSounds, { AerialSettings.chooseUiSounds(it); Sounds.prepare() },
        )
        Choices(
            R.string.st_effects,
            stringResource(
                if (AerialSettings.effects == Effects.Auto && AerialSettings.lowEnd) R.string.st_effects_auto_lite_hint
                else R.string.st_effects_hint,
            ),
            note,
            listOf(Effects.Auto to R.string.st_effects_auto, Effects.Full to R.string.st_effects_full, Effects.Lite to R.string.st_effects_lite),
            AerialSettings.effects, AerialSettings::chooseEffects,
        )
    }
}
