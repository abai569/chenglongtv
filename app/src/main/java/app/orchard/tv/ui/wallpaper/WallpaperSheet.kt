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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent

import androidx.compose.ui.input.key.type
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
import app.orchard.tv.wallpaper.PondInsects
import app.orchard.tv.wallpaper.PondSky
import app.orchard.tv.wallpaper.pondConfigNow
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
    /** 打开小猫钓鱼的二级设置页（由宿主切到控制中心的 CcPage.Catfish）。 */
    onOpenCatfish: () -> Unit = {},
    /** 打开屏保素材选择器（「视频图片」入口）；那一层由 HomeScreen 统一承载。 */
    onOpenSaverLibrary: () -> Unit = {},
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
                            onOpenSaverLibrary,
                            onOpenPond = { showPond = true }, topRequester = pageFocus,
                            onOpenCatfish = onOpenCatfish)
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
                    SettingRow(R.string.st_kids, null, note, subLabel = stringResource(R.string.st_kids_hint)) {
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
    /** 横排每张卡的「下」：往下要落到锦鲤池塘那个 chip。 */
    downRequester: FocusRequester? = null,
) {
    val page = LocalPageFocus.current
    val ownFirst = remember { FocusRequester() }
    val first = firstRequester ?: ownFirst
    LaunchedEffect(Unit) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    val list = Wallpapers.quickItems()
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
            // 目标卡可能还没进组合（LazyRow 只组合可见项）：滚过去，再等它真的组合上。
            // 以前只等一帧就请焦点，焦点请求落在还没挂载的 requester 上 → 白按。
            var ok = false
            for (i in 0 until 12) {
                if (row.layoutInfo.visibleItemsInfo.any { it.index == target }) {
                    ok = runCatching { requesterOf(list[target].id).requestFocus() }.getOrDefault(false)
                    if (ok) break
                } else {
                    row.scrollToItem(target)
                }
                withFrameNanos { }
            }
            if (!ok) runCatching { requesterOf(list[target].id).requestFocus() }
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
                val cardFocus = page?.requester?.invoke("wallpaper:${wp.id}") ?: cardRequester?.invoke(wp.id) ?: if (isFirst) first else null
                WallpaperCard(
                    wp,
                    cardFocus,
                    onFocused = { page?.remember?.invoke("wallpaper:${wp.id}") },
                    modifier = Modifier.focusProperties {
                        if (upRequester != null) up = upRequester
                        // 「下」直接落到锦鲤池塘那个 chip。
                        // 以前不写这一句，靠几何搜索找下方最近的可聚焦节点 —— 结果跳过了它：
                        // 那个 chip 在「屏保」分区的标题里，几何上离横排更远的是下面那排「屏保类型」。
                        downRequester?.let { down = it }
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
        if (wp.kind == WallpaperKind.Pond || wp.kind == WallpaperKind.Catfish) return@produceState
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
        // 航拍壁纸已整体去掉：遗留的航拍分支按普通壁纸处理。
        onClick = { Wallpapers.select(wp.id) },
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
                if (wp.kind == WallpaperKind.Pond || wp.kind == WallpaperKind.Catfish) {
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
)

internal val LocalPageFocus = androidx.compose.runtime.staticCompositionLocalOf<PageFocus?> { null }
private val LocalSheetScroll = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.foundation.ScrollState?> { null }
private val LocalSheetTop = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 0f } }

/** One row: the setting's name on the left, its control on the right, a hairline above all but the first. */
@Composable
internal fun SettingRow(label: Int, hint: String?, note: (String?) -> Unit, first: Boolean = false, labelText: String? = null,
    /** 行内小字说明：焦点落到这一行时显示在行名下面，移走就收起（不占固定空间）。 */
    subLabel: String? = null, control: @Composable () -> Unit) {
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
    var rowFocused by remember { mutableStateOf(false) }
    if (!first) Box(Modifier.padding(start = if (compact) 0.dp else 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 36.dp else 52.dp)
                .padding(start = if (compact) 0.dp else 18.dp, end = if (compact) 12.dp else 10.dp)
                .bringIntoViewRequester(bir)
                .onGloballyPositioned { c -> rowY = c.localToWindow(androidx.compose.ui.geometry.Offset.Zero).y }
                .onFocusChanged {
                    rowFocused = it.hasFocus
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
            // 标题自然宽度，控件盒 weight(1f) 占剩余空间贴右——同一行里不再有任何说明文字，
            // 宽度怎么分都不会互相挤（说明放整行下面，见 Row 外面）。
            BasicText(labelText ?: stringResource(label), style = Type.Body, maxLines = 1)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { control() }
        }
        // 说明独占一行放在按钮行下面：焦点落到这一行才出现，移走收起。它有自己的整行宽度，
        // 跟按钮的水平空间零竞争——不会再出现「说明把按钮挤了/按钮把说明挤了」。
        // 颜色用纯白小字（TertiaryLabel 那种 30% 透明灰在电视上根本看不清，户主 12-04 点名）。
        if (rowFocused && subLabel != null) {
            BasicText(
                subLabel,
                style = Type.Caption.copy(color = Palette.Label),
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (compact) 0.dp else 18.dp,
                        end = if (compact) 12.dp else 10.dp,
                        top = 2.dp,
                        bottom = 4.dp,
                    ),
            )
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
    /** 这一行显示的名字；不传就用 [label] 里的文案（用来补一句「现在为什么不能开」）。 */
    labelText: String? = null,
    /** 行内小字说明：焦点落到这一行时显示在行名下面，移走就收起。 */
    subLabel: String? = null,
    /** 最后一个 chip 的「下」指到哪：把焦点从这一行接到下一行的控件上。 */
    downRequester: FocusRequester? = null,
) {
    SettingRow(label, hint, note, first, labelText, subLabel) {
        val page = LocalPageFocus.current
        // 两个模式统一走 ChipRow：chip 宽度跟文字、整排贴右；总宽超过这一行的可见宽度才滚动，
        // 并且从最左开始（以前滚到最右，把最前面两项藏起来了）。
        ChipRow {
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
                        if (index == 0) left = FocusRequester.Cancel
                        if (index == options.lastIndex) right = FocusRequester.Cancel
                        // 「下」指到下一行的控件：几何搜索在这个长列表里靠不住（会跳过），
                        // 焦点链得一条一条接起来。
                        if (index == options.lastIndex && downRequester != null) down = downRequester
                    },
                ) { choose(value) }
            }
        }
    }
}

/**
 * 一排按钮的统一容器：宽度跟着文字、整排右端对齐；放不下才横向滚动，从最左开始。
 * 所有二级页（控制中心和个性化抽屉）的行都用它，别再各页各写一套 Row/Scroll——
 * 以前抽屉一套自然宽度 Row、控制中心一套 ChipRow，两套宽度语义正是「标题被挤没」的温床。
 */
@Composable
internal fun ChipRow(
    /** chips 间距；抽屉以前是 10dp，统一后跟控制中心一样默认 6dp。 */
    spacing: Dp = 6.dp,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        Row(
            Modifier.horizontalScroll(scroll).widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.End),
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
internal fun ActionChip(label: String, glyph: Glyph?, onClick: () -> Unit, focusRequester: FocusRequester? = null, onFocused: (() -> Unit)? = null, modifier: Modifier = Modifier, downRequester: FocusRequester? = null, onDown: (() -> Boolean)? = null) {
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
            if (glyph != null) GlyphIcon(glyph, if (compactAction) compactFg else fg, if (compactAction) 16.dp else 18.dp)
        }
    }
}

@Composable
/**
 * 屏保类型那一排。
 *
 * [firstRequester] 是第一个 chip 用的 requester（外面的「锦鲤池塘」chip 要拿它当「下」的目标）。
 * [upRequester] 是第一个 chip 的「上」指到的目标（锦鲤池塘那个 chip）。
 *
 * 这两个不能是同一个：以前「上」指回自己，按上键焦点原地不动 —— 看上去就是「上不去」。
 *
 * 「照片」和「视频」不再是两个 chip：它们合成一个「视频图片」入口（标题行右侧），
 * 进去以后再选具体播哪一条，或者整池轮播。
 */
private fun ScreensaverChoice(firstRequester: FocusRequester? = null, upRequester: FocusRequester? = null) {
    val choices: List<Pair<ScreensaverMode, Int>> = listOf(
        // 户主要求：钓鱼排第一——不管当前壁纸是什么都能开小猫钓鱼池塘屏保。
        ScreensaverMode.Catfish to R.string.ss_catfish_saver,
        // 锦鲤第二——池塘也是一张壁纸，屏保可以直接接着它游。
        ScreensaverMode.Pond to R.string.ss_pond,
        ScreensaverMode.Clock to R.string.ss_clock,
        // 橙龙定制：航拍屏保已整体去掉（户主 2026-12-03）。
        ScreensaverMode.System to R.string.ss_system,
        ScreensaverMode.Black to R.string.ss_black,
    )
    // 控制中心的页按「第几个」记住这一排的焦点：关掉素材选择器回来时，
    // 焦点回到这一排，而不是掉回页面顶部的「返回」。
    // 「视频图片」入口不在这排里了：它居右贴在「屏保」标题同一行（见调用处）。
    val page = LocalPageFocus.current
    val own = remember { List(choices.size) { FocusRequester() } }
    fun reqOf(index: Int): FocusRequester =
        if (index == 0 && firstRequester != null) firstRequester
        else page?.requester("s${R.string.ss_kind}.c$index") ?: own[index]
    // 跟其它行一样：宽度跟着文字走、间距固定 6dp、整排贴右，放不下才滚动。
    // 以前这里写死 84dp 宽，六个选项撑出一整行，还被滚到最右，「航拍」「照片」直接看不见了。
    // 「开始」不再是这一排的尾巴：户主要它挪到下面「开始时间」那行的头部。
    ChipRow {
        choices.indices.forEach { index ->
            val (mode, label) = choices[index]
            val chipRequester = reqOf(index)
            val on = Wallpapers.screensaver == mode
            Chip(
                stringResource(label), on = on,
                onFocused = page?.let { p -> { p.remember("s${R.string.ss_kind}.c$index") } },
                modifier = Modifier.focusRequester(chipRequester).focusProperties {
                    // 第一个 chip 挂的是外面给的 requester，它左边那个也得是同一个，
                    // 不然往左一步会指向一个从没挂载过的 requester，焦点就断在这儿了。
                    left = when {
                        index == 0 -> FocusRequester.Cancel
                        index == 1 && firstRequester != null -> firstRequester
                        else -> reqOf(index - 1)
                    }
                    right = if (index < choices.lastIndex) reqOf(index + 1) else FocusRequester.Cancel
                    // 「上」指回「屏保」标题行右侧的「视频图片」入口。
                    if (index == 0 && upRequester != null) up = upRequester
                },
            ) {
                Wallpapers.chooseScreensaver(mode)
            }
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
    // 控制中心里这页有焦点记忆：滑块必须用自己的 requester，否则「记住了位置也回不去」。
    val page = LocalPageFocus.current
    Group { note ->
        Choices(
            R.string.st_layout, null, note,
            listOf(true to R.string.st_home_one_row, false to R.string.st_home_standard),
            AerialSettings.oneRowHome, AerialSettings::chooseOneRowHome, first = true,
            firstChipModifier = upTo?.let { m -> Modifier.focusProperties { up = m } } ?: Modifier,
            subLabel = stringResource(R.string.st_home_layout_hint),
        )
        // Two rows show the second row whole; only one row has a peek to hide.
        if (AerialSettings.oneRowHome) Choices(
            R.string.st_peek, null, note,
            listOf(true to R.string.st_peek_show, false to R.string.st_peek_hide),
            AerialSettings.peekNextRow, AerialSettings::choosePeekNextRow,
            subLabel = stringResource(R.string.st_peek_hint),
        )
        if (!LocalCompactDesktop.current) DesktopPlateChoices(note, page)
        Choices(
            R.string.dock_corners, null, note,
            listOf(false to R.string.dock_corners_round, true to R.string.dock_corners_compact),
            AerialSettings.compactDockCorners, AerialSettings::chooseCompactDockCorners,
            subLabel = stringResource(R.string.dock_corners_hint),
        )
        Choices(
            R.string.st_names, null, note,
            listOf(false to R.string.st_names_focused, true to R.string.st_names_all),
            AerialSettings.showAllNames, AerialSettings::chooseShowAllNames,
            subLabel = stringResource(R.string.st_names_hint),
        )
        Choices(
            R.string.icon_style, null, note,
            listOf(false to R.string.icon_style_banner, true to R.string.icon_style_square),
            AerialSettings.squareIcons, AerialSettings::chooseSquareIcons,
            subLabel = stringResource(R.string.icon_style_hint),
        )
        // 每排数量：条形控制 4~8。方形/横幅各存一套的逻辑在 chooseHomeColumns 里，不变。
        PondStepSlider(
            labelRes = R.string.st_columns,
            label = stringResource(R.string.st_columns),
            value = AerialSettings.homeColumns,
            range = AerialSettings.HOME_COLUMNS,
            focusRequester = page?.requester("s${R.string.st_columns}.c0"), up = null,
            subLabel = stringResource(R.string.st_columns_hint),
            onChange = { AerialSettings.chooseHomeColumns(it) },
        )
        if (LocalCompactDesktop.current) DesktopPlateChoices(note, page)
        // Apps taken off Home are kept with the rest of how Home looks.
        if (onHiddenApps != null) SettingRow(R.string.st_hidden_apps, null, note, subLabel = stringResource(R.string.st_hidden_apps_hint)) {
            ActionChip(
                if (hiddenCount == 0) stringResource(R.string.st_hidden_none) else stringResource(R.string.st_hidden_count, hiddenCount),
                Glyph.ChevronRight,
                onHiddenApps, hiddenRequester, onHiddenFocused,
            )
        }
        Choices(
            R.string.home_hold_title, null, note,
            listOf(false to R.string.home_hold_recents, true to R.string.home_hold_cleanup),
            AerialSettings.homeHoldCleanup, AerialSettings::chooseHomeHoldCleanup,
            subLabel = stringResource(R.string.home_hold_hint),
        )
    }
}


@Composable
private fun DesktopPlateChoices(note: (String?) -> Unit, page: PageFocus? = null) {
    // 「底板样式」一项管两处：第一排底板和控制中心面板，磨砂玻璃 or 液态玻璃，选哪个两处一起变。
    Choices(
        R.string.plate_style, null, note,
        listOf(
            false to R.string.plate_glass_frosted,
            true to R.string.plate_glass_liquid,
        ),
        AerialSettings.liquidPlate,
        choose = { liquid -> AerialSettings.choosePlateStyle(liquid) },
        subLabel = stringResource(R.string.plate_style_hint),
    )
    // 底板透明度：条形控制 0~100%，5% 一档；0% = 不透明（默认），100% = 完全透明。
    // UI 是透明度语义，底层 plateOpacity 存的是不透明度，读写各反一次。
    PondStepSlider(
        labelRes = R.string.plate_opacity,
        label = stringResource(R.string.plate_opacity),
        value = 100 - AerialSettings.plateOpacity,
        range = 0..100, step = 5,
        display = { "$it%" },
        focusRequester = page?.requester("s${R.string.plate_opacity}.c0"), up = null,
        subLabel = stringResource(R.string.plate_opacity_hint),
        onChange = { AerialSettings.choosePlateOpacity(100 - it) },
    )
    Choices(
        R.string.desktop_locked, null, note,
        listOf(false to R.string.st_off, true to R.string.st_on),
        AerialSettings.desktopLocked, AerialSettings::chooseDesktopLocked,
        // 户主要求：说明就写在「锁定桌面」下面，小字，焦点到了才显示，移走收起。
        subLabel = stringResource(R.string.desktop_locked_hint),
    )
}

/**
 * 壁纸与屏保的全部设置行（壁纸横排、播放开关、屏保六项）。个性化抽屉和 Control Center 的
 * 「壁纸屏保」页渲染同一段代码，两边不会漂开。
 */
@Composable
internal fun WallpaperScreensaverSection(takeFocus: Boolean, onStartScreensaver: () -> Unit, onOpenLibrary: () -> Unit,
    onOpenSaverLibrary: () -> Unit,
    onOpenPond: (() -> Unit)? = null, moreRequester: FocusRequester? = null, topRequester: FocusRequester? = null,
    onOpenCatfish: (() -> Unit)? = null) {
    val context = LocalContext.current
    val ownMore = remember { FocusRequester() }
    val more = moreRequester ?: ownMore
    val ownAerial = remember { FocusRequester() }
    val page = LocalPageFocus.current
    val rowItems = Wallpapers.quickItems()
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
    // 锦鲤池塘那个 chip 和它下面的「屏保类型」行，各自要有一个稳定的 requester：
    // 焦点链靠 focusProperties 里的 up/down 指路，两个都得真实存在才能指。
    //
    // 整条链是这样接的（原来只接了出口那一端，入口那一端没接，所以从上往下会跳过）：
    //   壁纸横排任一张卡的「下」 → 锦鲤池塘 chip
    //   锦鲤池塘 chip 的「下」   → 屏保类型第一行
    //   屏保类型第一行的「上」   → 锦鲤池塘 chip
    //   锦鲤池塘 chip 的「上」   → 走几何搜索，横排的卡在它上方，就近能找到
    val ownSaver = remember { FocusRequester() }
    val saverFirst = ownSaver
    // 「视频图片」入口居右贴在「屏保」标题同一行（户主 2026-12-03）：不在屏保类型那排里了。
    // 抽屉里没有 PageFocus，得有自己的 requester 才接得住焦点。
    val ownMedia = remember { FocusRequester() }
    val mediaChip = page?.requester?.invoke("media") ?: ownMedia
    val ownCatfish = remember { FocusRequester() }
    val catfishChip = page?.requester?.invoke("catfish") ?: ownCatfish
    val ownPondChip = remember { FocusRequester() }
    val pondChip = page?.requester?.invoke("pond") ?: ownPondChip
    fun downToRow(): Boolean {
        if (rowItems.isEmpty()) return false
        val index = rowState.firstVisibleItemIndex.coerceIn(0, rowItems.size - 1)
        val id = rowItems[index].id
        return runCatching { cardRequesterOf(id).requestFocus() }.getOrDefault(false)
    }
    SectionTitle(R.string.wp_wallpaper) {
        // 三个 chip 之间留固定间距，别挤在一起（SectionTitle 的 trailing 没有默认间距）。
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            // 小猫钓鱼 / 锦鲤池塘两个入口放在「更多」前面，跟更多一起居右。
            // 从页面顶部（控制中心返回行）按「下」第一个落到小猫钓鱼，不是「更多」。
            ActionChip(stringResource(R.string.st_catfish), null, { onOpenCatfish?.invoke() },
                focusRequester = catfishChip, onFocused = { page?.remember?.invoke("catfish") },
                modifier = Modifier.focusProperties {
                    if (topRequester != null) up = topRequester
                    down = aerial
                })
            ActionChip(stringResource(R.string.st_pond), null, { onOpenPond?.invoke() },
                focusRequester = pondChip, onFocused = { page?.remember?.invoke("pond") },
                modifier = Modifier.focusProperties { down = aerial })
            ActionChip(stringResource(R.string.wp_more), Glyph.ChevronRight, onOpenLibrary,
                focusRequester = more, onFocused = { page?.remember?.invoke("more") },
                modifier = Modifier.focusProperties { down = aerial }, onDown = ::downToRow)
        }
    }
    // 锦鲤池塘的入口已经移进壁纸横排（第二张），屏保分区标题不再另放 chip。
    // 横排下面还有一行（视频壁纸的「播放方式」）时别把「下」抢到屏保那排。
    // 两个入口按钮已移到「壁纸」标题行，「视频图片」入口贴在「屏保」标题行右侧：
    // 横排的「下」先落到入口 chip，再一「下」才是屏保类型那排。
    WallpaperRows(takeFocus, aerial, catfishChip, rowState, ::cardRequesterOf,
        if (Wallpapers.isVideo()) null else mediaChip)
    // 视频壁纸音量（桌面）：跟锦鲤池塘的滑块同一套（单行左右键调值，5% 一档吸附，默认 50%）。
    // 只有壁纸本身有声音可调（自定义视频）才出现。开关关掉时静音并收起音量条。
    if (Wallpapers.isVideo()) Group { note ->
        Choices(
            R.string.st_video_sound_desktop, null, note,
            listOf(false to R.string.st_off, true to R.string.st_on),
            AerialSettings.desktopVideoSoundEnabled, AerialSettings::chooseDesktopVideoSoundEnabled, first = true,
            subLabel = stringResource(R.string.st_video_sound_desktop_hint),
        )
        if (AerialSettings.desktopVideoSoundEnabled) PondVolumeSlider(
            labelRes = R.string.st_video_volume_desktop,
            label = stringResource(R.string.st_video_volume_desktop),
            value = AerialSettings.desktopVideoVolume / 100f,
            focusRequester = page?.requester("s${R.string.st_video_volume_desktop}.c0"),
            up = null,
            onChange = { AerialSettings.chooseDesktopVideoVolume(Math.round(it * 100)) },
        )
    }
    SectionTitle(R.string.wp_screensaver) {
        // 入口 chip 贴在标题右边（SectionTitle 的 trailing 天然居右）：进去选具体素材或整池轮播。
        // 左右都封死——标题行就它一个可聚焦的，别让几何搜索把它带去面板外。
        ActionChip(stringResource(R.string.ss_media), Glyph.ChevronRight, onOpenSaverLibrary,
            focusRequester = mediaChip, onFocused = { page?.remember?.invoke("media") },
            modifier = Modifier.focusProperties {
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
                // 「上」回壁纸横排第一张卡（跟标题行其它 chip 的 down = aerial 对称）；
                // 抽屉里 cardRequesterOf 给的是真挂载的 requester，别用 ownAerial（没挂过）。
                rowItems.firstOrNull()?.let { up = cardRequesterOf(it.id) }
                // 「下」落到屏保类型那排的第一颗（钓鱼）。
                down = saverFirst
            })
    }
    Group { note ->
        SettingRow(
            R.string.ss_kind,
            null,
            note, first = true,
            labelText = null,
            // 动态说明：跟随壁纸 / 放哪一条 / 播放方式 / 返回键，随当前状态换文案。
            subLabel = when {
                // 「跟随壁纸」排在最前：还没选过时，屏保类型是跟着壁纸定的，
                // 先说清楚这一点，再谈具体是照片还是视频。
                Wallpapers.screensaverFollows -> stringResource(R.string.ss_follow_hint)
                // 选定了具体那一条：直接说现在放的是哪一条。
                Wallpapers.saverPickName() != null ->
                    stringResource(R.string.ss_pick_one, Wallpapers.saverPickName()!!)
                Wallpapers.screensaver == ScreensaverMode.Videos -> stringResource(R.string.ss_videos_hint)
                Wallpapers.screensaver == ScreensaverMode.Photos -> stringResource(R.string.ss_photos_hint)
                AerialSettings.backStartsScreensaver -> stringResource(R.string.ss_back_hint)
                else -> null
            },
        ) { ScreensaverChoice(saverFirst, mediaChip) }
        // 视频壁纸音量（屏保）：屏保里的自定义视频跟桌面那根分开管；滑块样式同锦鲤池塘。
        // 只有屏保有视频画面（选了视频屏保，或「跟随」且壁纸是视频）才出现。开关关掉时静音并收起音量条。
        val saverHasFilm = Wallpapers.screensaver == ScreensaverMode.Videos ||
            (Wallpapers.screensaverFollows && Wallpapers.isVideo())
        if (saverHasFilm) Group { note ->
            Choices(
                R.string.st_video_sound_saver, null, note,
                listOf(false to R.string.st_off, true to R.string.st_on),
                AerialSettings.saverVideoSoundEnabled, AerialSettings::chooseSaverVideoSoundEnabled, first = true,
                subLabel = stringResource(R.string.st_video_sound_saver_hint),
            )
            if (AerialSettings.saverVideoSoundEnabled) PondVolumeSlider(
                labelRes = R.string.st_video_volume_saver,
                label = stringResource(R.string.st_video_volume_saver),
                value = AerialSettings.saverVideoVolume / 100f,
                focusRequester = page?.requester("s${R.string.st_video_volume_saver}.c0"),
                up = null,
                onChange = { AerialSettings.chooseSaverVideoVolume(Math.round(it * 100)) },
            )
        }
        // The clock screensaver is its clock, and the others show none.
        if (Wallpapers.screensaver == ScreensaverMode.Photos) Choices(
            R.string.ss_show_time, null, note,
            listOf(true to R.string.st_on, false to R.string.st_off),
            AerialSettings.screensaverClock, AerialSettings::chooseScreensaverClock,
            subLabel = stringResource(R.string.ss_show_time_hint),
        )
        // The firmware's screensaver starts on the firmware's timer: Aerial's delay
        // did nothing there, and Xiaomi's 1 minute came before the 5 chosen (issue #675).
        // 开始时间：条形控制 0~20 分钟，1 分钟一档；0 显示「从不」。默认 5 分钟。
        PondStepSlider(
            labelRes = R.string.ss_delay,
            label = stringResource(R.string.ss_delay),
            value = AerialSettings.screensaverMinutes,
            range = 0..20,
            display = { if (it == AerialSettings.NEVER) stringResource(R.string.ss_never) else stringResource(R.string.ss_minutes, it) },
            focusRequester = page?.requester("s${R.string.ss_delay}.c0"), up = null,
            subLabel = stringResource(R.string.ss_delay_hint),
            onChange = { AerialSettings.chooseScreensaverMinutes(it) },
        )
        Choices(
            R.string.ss_back, null, note,
            listOf(true to R.string.ss_back_on, false to R.string.ss_back_off),
            AerialSettings.backStartsScreensaver, AerialSettings::chooseBackStartsScreensaver,
            subLabel = stringResource(R.string.ss_back_choice_hint),
        )

        // 开机动画：开机后先让壁纸单独播放几秒，再显示桌面（视频/GIF 不重头开始）。
        Choices(
            R.string.ss_boot_anim, null, note,
            listOf(true to R.string.st_on, false to R.string.st_off),
            AerialSettings.bootAnimation, AerialSettings::chooseBootAnimation,
            subLabel = stringResource(R.string.ss_boot_anim_hint),
        )
        if (AerialSettings.bootAnimation) {
            // 时长：条形控制 3~20 秒，1 秒一档，默认 5 秒。
            PondStepSlider(
                labelRes = R.string.ss_boot_anim_len,
                label = stringResource(R.string.ss_boot_anim_len),
                value = AerialSettings.bootAnimationSeconds,
                range = AerialSettings.BOOT_ANIMATION_RANGE,
                display = { stringResource(R.string.ss_seconds, it) },
                focusRequester = page?.requester("s${R.string.ss_boot_anim_len}.c0"), up = null,
                subLabel = stringResource(R.string.ss_boot_anim_len_hint),
                onChange = { AerialSettings.chooseBootAnimationSeconds(it) },
            )
            Choices(
                R.string.ss_boot_anim_when, null, note,
                listOf("boot" to R.string.ss_boot_anim_when_boot, "wake" to R.string.ss_boot_anim_when_wake),
                AerialSettings.bootAnimationTrigger, AerialSettings::chooseBootAnimationTrigger,
                subLabel = stringResource(R.string.ss_boot_anim_when_hint),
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
            R.string.pet_count, null, note,
            listOf("single" to R.string.pet_count_single, "family" to R.string.pet_count_family, "off" to R.string.pet_off),
            AerialSettings.petModeKey, AerialSettings::choosePetModeKey, first = true,
            subLabel = stringResource(R.string.pet_count_hint),
        )
        if (AerialSettings.petModeKey == "off") {
            // 关：下面不再显示宠物形象/家庭/动作/大小
        } else if (AerialSettings.petModeKey == "family") {
            Choices(
                R.string.pet_family_title, null, note,
                listOf("bluey" to R.string.pet_family_bluey, "peppa" to R.string.pet_family_peppa),
                AerialSettings.petFamilyKey, AerialSettings::choosePetFamilyKey,
                subLabel = stringResource(R.string.pet_family_hint2),
            )
        } else {
            Choices(
                R.string.pet_shape, null, note,
                listOf(
                    "long" to R.string.pet_long,
                    "peppa" to R.string.pet_peppa,
                    "bluey" to R.string.pet_bluey,
                ),
                AerialSettings.petKindKey, AerialSettings::choosePetKind,
                subLabel = stringResource(R.string.pet_shape_hint),
            )
        }
        if (AerialSettings.petModeKey != "off") {
        Choices(
            R.string.pet_move, null, note,
            listOf("walk" to R.string.pet_move_walk, "dance" to R.string.pet_move_dance),
            if (AerialSettings.petDances) "dance" else "walk",
            { key -> AerialSettings.choosePetDances(key == "dance") },
            subLabel = stringResource(R.string.pet_move_hint),
        )
        Choices(
            R.string.pet_size_title, null, note,
            listOf("small" to R.string.pet_size_s, "medium" to R.string.pet_size_m, "large" to R.string.pet_size_l),
            AerialSettings.petSizeKey, AerialSettings::choosePetSizeKey,
            subLabel = stringResource(R.string.pet_size_hint),
        )
        }
    }
}

/** 锦鲤池塘：一张动态壁纸（MoYu 的 WebGL 池塘跑在 WebView 里），开关就是「把这张设为壁纸」。 */
@Composable
internal fun PondSection(topRequester: FocusRequester? = null, showTitle: Boolean = true) {
    val context = LocalContext.current
    // 进设置页就比对一次在线版本：有新版会在后台顺手下，用户在这儿能看到进度。
    LaunchedEffect(Unit) { PondAssets.prefetch(context) }
    if (showTitle) SectionTitle(R.string.st_pond)
    // 这一刻真正生效的环境（季节永远是手选，天气和昼夜看「跟随桌面天气」）。
    // 开关显示的就是它算出来的结果：下雨天蝴蝶出不来，开关就显示关，不是「开着却看不见」。
    val cfg = pondConfigNow()
    val follow = AerialSettings.pondFollowWeather
    // 三个音量条的焦点请求器：它们不在 Chip 那一套里，得自己接进页面的焦点记忆和焦点链。
    // 只有控制中心的页有 PageFocus，焦点链在那儿接；个性化抽屉里没有 PageFocus，
    // 这几个就都是 null —— 不挂载的 requester 不能当焦点目标（会抛异常），那边靠几何搜索。
    val page = LocalPageFocus.current
    val volReq = page?.requester("s${R.string.st_pond_volume}.c0")
    val waterReq = page?.requester("s${R.string.st_pond_water_vol}.c0")
    val weatherVolReq = page?.requester("s${R.string.st_pond_weather_vol}.c0")
    // 「声音」那一行最后一个 chip（开）的请求器：音量条的第一个要靠它往上接。
    val soundOnReq = page?.requester("s${R.string.st_pond_sound}.c1")
    // 这一页有十来行选项，几何搜索在这个长列表里靠不住（会跳过行），
    // 焦点链得一条一条接起来：每行的「下」指到下一行第一个 chip。
    // page 为 null（壁纸 sheet 不在控制中心的分页里时）也要有 requester，
    // 否则开关的「下」指向空，素材行就接不上焦点链。
    val ownDownloadReq = remember { FocusRequester() }
    val downloadReq = page?.requester("pond_download") ?: ownDownloadReq
    val fishReq = page?.requester("s${R.string.st_pond_fish}.c0")
    val skyReq = page?.requester("s${R.string.st_pond_sky}.c0")
    val speedReq = page?.requester("s${R.string.st_pond_speed}.c0")
    val seasonReq = page?.requester("s${R.string.st_pond_season}.c0")
    val weatherReq = page?.requester("s${R.string.st_pond_weather}.c0")
    val nightReq = page?.requester("s${R.string.st_pond_night}.c0")
    val resolutionReq = page?.requester("s${R.string.pond_resolution}.c0")
    val brightnessReq = page?.requester("s${R.string.pond_brightness}.c0")
    val qualityReq = page?.requester("s${R.string.st_pond_quality}.c0")
    val crabReq = page?.requester("s${R.string.st_pond_crab}.c0")
    val soundReq = page?.requester("s${R.string.st_pond_sound}.c0")
    Group { note ->
        Choices(
            R.string.st_pond_switch,
            null,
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
            // 「下」：素材没下好时先落到「下载素材」按钮，否则落到「养几条鱼」行。
            // 「下」先落到素材行（未就绪是下载按钮，就绪是「检查更新」），再到养鱼行。
            downRequester = downloadReq,
            subLabel = stringResource(R.string.st_pond_hint),
        )
        // 素材状态：紧跟在开关下面。
        // 就绪时是一行可点的「池塘素材 1.2.9 · 检查更新」——点了清掉清单缓存重新比对；
        // 没下载/下载中/失败时还是原来那套说明 + 下载按钮。
        Spacer(Modifier.height(8.dp))
        val failed = PondAssets.error
        if (PondAssets.ready) {
            Pressable(
                onClick = { PondAssets.forceCheck(context) },
                enabled = !PondAssets.busy,
                focusedScale = 1.06f,
                focusRequester = downloadReq,
                modifier = Modifier
                    // 焦点框只包这一行文字，不占满整行宽度。
                    .wrapContentWidth()
                    .onFocusChanged { if (it.hasFocus) page?.remember?.invoke("pond_download") }
                    .focusProperties {
                        // 「下」落到「养几条鱼」行；「上」回到开关行（跟着开关现在是关还是开）。
                        down = fishReq ?: FocusRequester.Default
                        up = page?.requester(
                            "s${R.string.st_pond_switch}.c${if (Wallpapers.pondSelected) 1 else 0}"
                        ) ?: FocusRequester.Default
                    },
            ) { state ->
                // 1.02 的缩放几乎看不出来，以前焦点落上来像没反应。聚焦时文字变白、加粗。
                BasicText(
                    if (PondAssets.busy) {
                        stringResource(R.string.st_pond_downloading, PondAssets.progress)
                    } else {
                        stringResource(R.string.st_pond_material, PondAssets.currentVersion ?: "?")
                    },
                    style = Type.Caption.copy(
                        color = if (state.focused) Color.White else Palette.SecondaryLabel,
                        fontWeight = if (state.focused) androidx.compose.ui.text.font.FontWeight.SemiBold else null,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // 点「检查更新」的结果：已是最新 / 清单读不到。没有这句，点完跟没按一样。
            (PondAssets.notice ?: PondAssets.error)?.let { text ->
                BasicText(
                    text,
                    style = Type.Caption.copy(
                        color = if (PondAssets.error != null) Palette.Orange else Palette.Label,
                    ),
                )
            }
        } else {
            BasicText(
                when {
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
            Spacer(Modifier.height(8.dp))
            Pressable(
                onClick = { PondAssets.start(context) },
                enabled = !PondAssets.busy,
                focusedScale = 1.06f,
                focusRequester = downloadReq,
                modifier = Modifier
                    // 焦点框只包这一行文字，不占满整行宽度。
                    .wrapContentWidth()
                    .onFocusChanged { if (it.hasFocus) page?.remember?.invoke("pond_download") }
                    .focusProperties {
                        // 「下」落到「养几条鱼」行；「上」回到开关行（跟着开关现在是关还是开）。
                        down = fishReq ?: FocusRequester.Default
                        up = page?.requester(
                            "s${R.string.st_pond_switch}.c${if (Wallpapers.pondSelected) 1 else 0}"
                        ) ?: FocusRequester.Default
                    },
            ) { _ ->
                BasicText(
                    stringResource(if (PondAssets.busy) R.string.st_pond_downloading_short else R.string.st_pond_download),
                    style = Type.Body.copy(color = Color.White),
                )
            }
        }
        // Controls stay available before the wallpaper is enabled.
        Spacer(Modifier.height(8.dp))
            // Fish count is freely adjustable within the original pond's 1–60 limit.
            val alive = AerialSettings.pondFish
            SettingRow(
                R.string.st_pond_fish,
                null,
                note,
                subLabel = stringResource(R.string.st_pond_fish_hint, alive),
            ) {
                val page = LocalPageFocus.current
                // 只有 -1 和 +1：以前还有 -10/+10 两个按钮，一按就跳十条，看不清中间过程。
                val steps = listOf(-1, 1)
                ChipRow {
                    steps.forEachIndexed { index, step ->
                        if (index == 1) {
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
                                // 上下键：往上是开关（或下载按钮），往下是「跟随桌面天气」那行。
                                if (index == 0) {
                                    up = (if (!PondAssets.ready) downloadReq
                                    else page?.requester("s${R.string.st_pond_switch}.c1"))
                                        ?: FocusRequester.Default
                                }
                                if (index == steps.lastIndex) down = skyReq ?: FocusRequester.Default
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
                null,
                note,
                listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                if (AerialSettings.pondFollowWeather) "on" else "off",
                { key ->
                    AerialSettings.choosePondFollowWeather(key == "on")
                },
                downRequester = speedReq,
                subLabel = stringResource(R.string.st_pond_sky_hint),
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_speed, null, note,
                listOf("slow" to R.string.pond_speed_slow, "normal" to R.string.pond_speed_normal, "fast" to R.string.pond_speed_fast),
                AerialSettings.pondSpeedKey,
                { AerialSettings.choosePondSpeed(it) },
                downRequester = seasonReq,
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_season, null, note,
                listOf(
                    // 「跟随」按当前月份自动走：3–5 春、6–8 夏、9–11 秋、12–2 冬。
                    // 放第一项，但要用户自己点，默认仍是手选的春天。
                    "auto" to R.string.pond_season_auto,
                    "spring" to R.string.pond_season_spring,
                    "summer" to R.string.pond_season_summer,
                    "autumn" to R.string.pond_season_autumn,
                    "winter" to R.string.pond_season_winter,
                ),
                AerialSettings.pondSeasonKey,
                { AerialSettings.choosePondSeason(it) },
                downRequester = if (follow) resolutionReq else weatherReq,
            )
            Spacer(Modifier.height(8.dp))
            // 「天气」和「月下观鱼」这两行只在自己说了算的时候才摆出来。
            // 开着「跟随桌面天气」时，桌面已经定了天气和昼夜，这两行摆出来就是个
            // 骗人的开关（选了没反应 —— 以前就是这样）。要自己控制，先把跟随关掉。
            if (!follow) {
                Choices(
                    R.string.st_pond_weather, null, note,
                    listOf(
                        "sunny" to R.string.pond_weather_sunny,
                        "cloudy" to R.string.pond_weather_cloudy,
                        "rain" to R.string.pond_weather_rain,
                        "snow" to R.string.pond_weather_snow,
                    ),
                    AerialSettings.pondWeatherKey,
                    { AerialSettings.choosePondWeather(it) },
                    downRequester = nightReq,
                )
                Spacer(Modifier.height(8.dp))
                Choices(
                    R.string.st_pond_night, null, note,
                    listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                    // 显示的是真正生效的昼夜：跟随时是桌面的昼夜，不跟随时是手选的。
                    if (cfg.night) "on" else "off",
                    { AerialSettings.choosePondNight(it == "on") },
                    downRequester = resolutionReq,
                )
                Spacer(Modifier.height(8.dp))
            }
            // 画面精细度（720p/1080p）：独立档，只改渲染像素数，不影响下面的画面流畅度(30/60帧)。
            Choices(
                R.string.pond_resolution, null, note,
                listOf("720" to R.string.pond_res_720, "1080" to R.string.pond_res_1080),
                AerialSettings.pondResolution,
                { AerialSettings.choosePondResolution(it) },
                downRequester = brightnessReq,
            )
            Spacer(Modifier.height(8.dp))
            // 整体亮度：底图本身偏深，加上天气还会再压，白天容易看着闷。
            // 夜景不加滤镜（夜里本来就该暗），滑到 100% 等于完全不干预。
            PondStepSlider(
                labelRes = R.string.pond_brightness,
                label = stringResource(R.string.pond_brightness),
                value = AerialSettings.pondBrightness,
                range = AerialSettings.POND_BRIGHTNESS_RANGE, step = AerialSettings.POND_BRIGHTNESS_STEP,
                display = { "$it%" },
                focusRequester = brightnessReq, up = null,
                subLabel = stringResource(R.string.pond_brightness_hint),
                onChange = { AerialSettings.choosePondBrightness(it) },
            )
            Spacer(Modifier.height(8.dp))
            Choices(
                R.string.st_pond_quality, null, note,
                listOf("eco" to R.string.pond_quality_eco, "high" to R.string.pond_quality_high),
                if (AerialSettings.pondEcoFps) "eco" else "high",
                { AerialSettings.choosePondEcoFps(it == "eco") },
                downRequester = crabReq,
            )
            Spacer(Modifier.height(8.dp))
            // 螃蟹和乌龟住在水下，不看天气季节，只看开关。
            Choices(
                R.string.st_pond_crab, null, note,
                listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                if (AerialSettings.pondCrab) "on" else "off",
                { AerialSettings.choosePondCrab(it == "on") },
                downRequester = soundReq,
            )
            Spacer(Modifier.height(8.dp))
            // 蝴蝶、蜻蜓、萤火虫和乌龟都没有开关：出场只看季节、天气和昼夜。
            // 春天有蝴蝶蜻蜓、夏天最盛、秋天只剩一种、冬天一只没有；
            // 雨雪天躲起来，白天是蝴蝶蜻蜓，夜里（跟着「月下观鱼」）是萤火虫。
            // 想要哪种，季节和天气说了算 —— 这行不用管。
            // 声音开关放在三个音量条**上面**：音量是声音的一部分，声音关着就没必要摆音量条。
            Choices(
                R.string.st_pond_sound, null, note,
                listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                if (AerialSettings.pondSound) "on" else "off",
                { AerialSettings.choosePondSound(it == "on") },
                // 「下」接到第一个音量条：这一行下面就是音量条，别让几何搜索跳过它。
                downRequester = if (AerialSettings.pondSound) volReq else null,
            )
            // 声音开着才显示音量条，关着的时候这一排整排不占地方。
            if (AerialSettings.pondSound) {
                Spacer(Modifier.height(8.dp))
                // 音量三项：总音量 / 池水声 / 四季环境音。
                // 上下键把三个滑块串成一条链：声音那行的「下」→ 总音量 → 池水声 → 环境音。
                PondVolumeSlider(
                    labelRes = R.string.st_pond_volume,
                    label = stringResource(R.string.st_pond_volume),
                    value = AerialSettings.pondVolume,
                    focusRequester = volReq,
                    up = soundOnReq,
                    down = waterReq,
                    onChange = { value ->
                        AerialSettings.choosePondVolume(
                            value,
                            AerialSettings.pondWaterVol,
                            AerialSettings.pondWeatherVol,
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                PondVolumeSlider(
                    labelRes = R.string.st_pond_water_vol,
                    label = stringResource(R.string.st_pond_water_vol),
                    value = AerialSettings.pondWaterVol,
                    focusRequester = waterReq,
                    up = volReq,
                    down = weatherVolReq,
                    onChange = { value ->
                        AerialSettings.choosePondVolume(
                            AerialSettings.pondVolume,
                            value,
                            AerialSettings.pondWeatherVol,
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                PondVolumeSlider(
                    labelRes = R.string.st_pond_weather_vol,
                    label = stringResource(R.string.st_pond_weather_vol),
                    value = AerialSettings.pondWeatherVol,
                    focusRequester = weatherVolReq,
                    up = waterReq,
                    onChange = { value ->
                        AerialSettings.choosePondVolume(
                            AerialSettings.pondVolume,
                            AerialSettings.pondWaterVol,
                            value,
                        )
                    },
                )
            }
    }
}

/** How the remote feels: focus style, sounds, effects. */
@Composable
internal fun FeelSection() {
    Group { note ->
        Choices(
            R.string.st_focus_style,
            null,
            note,
            listOf(
                FocusStyle.Standard to R.string.st_focus_standard,
                FocusStyle.LiquidLens to R.string.st_focus_liquid,
            ),
            AerialSettings.focusStyle, AerialSettings::chooseFocusStyle, first = true,
            subLabel = stringResource(
                if (AerialSettings.focusStyle == FocusStyle.LiquidLens) R.string.st_focus_liquid_hint
                else R.string.st_focus_standard_hint,
            ),
        )
        // 焦点动效：一行互斥按钮（下划线 / 跑马灯 / 扫光 / 波浪线 / 关）。
        SettingRow(R.string.st_focus_follow_title, null, note,
            subLabel = stringResource(R.string.st_dock_follow_hint)) {
            val page = LocalPageFocus.current
            ChipRow {
                val effects = listOf(
                    stringResource(R.string.st_dock_underline) to app.orchard.tv.settings.DockEffect.Underline,
                    stringResource(R.string.st_dock_marquee) to app.orchard.tv.settings.DockEffect.Marquee,
                    stringResource(R.string.st_dock_sweep) to app.orchard.tv.settings.DockEffect.Sweep,
                    stringResource(R.string.st_dock_wave) to app.orchard.tv.settings.DockEffect.Wave,
                    stringResource(R.string.st_off) to app.orchard.tv.settings.DockEffect.Off,
                )
                effects.forEachIndexed { i, (label, effect) ->
                    val key = "focusfollow.c$i"
                    Chip(label, on = AerialSettings.dockEffect == effect,
                        onFocused = page?.let { p -> { p.remember(key) } },
                        focusRequester = page?.requester(key),
                    ) { AerialSettings.chooseDockEffect(effect) }
                }
            }
        }
        Choices(
            R.string.st_sounds,
            null,
            note,
            listOf(UiSounds.Tv to R.string.st_sounds_tv, UiSounds.Aerial to R.string.st_sounds_aerial, UiSounds.Off to R.string.st_off),
            AerialSettings.uiSounds, { AerialSettings.chooseUiSounds(it); Sounds.prepare() },
            subLabel = stringResource(if (AerialSettings.uiSounds == UiSounds.Tv) R.string.st_sounds_tv_hint else R.string.st_sounds_hint),
        )
        Choices(
            R.string.st_effects,
            null,
            note,
            listOf(Effects.Auto to R.string.st_effects_auto, Effects.Full to R.string.st_effects_full, Effects.Lite to R.string.st_effects_lite),
            AerialSettings.effects, AerialSettings::chooseEffects,
            subLabel = stringResource(
                if (AerialSettings.effects == Effects.Auto && AerialSettings.lowEnd) R.string.st_effects_auto_lite_hint
                else R.string.st_effects_hint,
            ),
        )
    }
}

/**
 * 一个音量滑块。
 *
 * 项目里没有 material3 的 Slider（不想为一个控件多引一个依赖），所以自己画：
 * 一条轨道 + 一个滑块 + 一段已选中的部分。遥控器用左右键调，OK 键没用（已经到头了）。
 *
 * **为什么用 [Pressable] 而不是自己 `focusable()`**：
 * 上一版这个滑块是个裸 Column + `focusable()`，结果焦点根本停不到它上面 ——
 * 表现就是「选不中，更谈不上用左右键调」。原因不在 `focusable()` 本身
 * （它不消费方向键），而在这个滑块跟页面上其它控件不是一套：
 *
 *  - 别的控件都是 [Pressable]：有 requester、登记在控制中心的焦点环里、页面重开时能记住；
 *  - 裸 focusable 的 Column 这些都没有，几何搜索又会被长列表里更近的目标抢走。
 *
 * 现在滑块也走 [Pressable]：requester 接进 [LocalPageFocus]，`focusProperties` 接进焦点链
 * （上下键串成一条线），左右键由 [Pressable] 的 `onKey` 先吃掉（它比焦点环的左右键处理早一步），
 * 焦点框跟 chip 一个样式。聚焦时轨道外面套一圈白框、滑块变白。
 */
/** 音量滑块共用（锦鲤池塘三个、视频壁纸桌面/屏保两个、猫钓鱼一个）：左右键调值，5% 一档吸附。 */
@Composable
internal fun PondVolumeSlider(
    labelRes: Int,
    label: String,
    value: Float,
    focusRequester: FocusRequester?,
    up: FocusRequester?,
    down: FocusRequester? = null,
    onChange: (Float) -> Unit,
) {
    PondStepSlider(
        labelRes = labelRes,
        label = label,
        value = Math.round(value * 100),
        range = 0..100,
        step = 5,
        display = { "$it%" },
        focusRequester = focusRequester,
        up = up,
        down = down,
        onChange = { onChange(it / 100f) },
    )
}

/**
 * 整数步进滑块（每排数量、底板透明度、屏保开始时间、开机动画时长共用）：左右键按 [step] 调值，
 * 界线由 [range] 限定；样式与音量滑块（[PondVolumeSlider]）同一套。
 */
@Composable
internal fun PondStepSlider(
    labelRes: Int,
    label: String,
    value: Int,
    range: IntRange,
    step: Int = 1,
    /** 值的显示文本（可为 Composable，如 stringResource）；不传就显示数字本身。 */
    display: (@Composable (Int) -> String)? = null,
    /** 焦点请求器：由外面给（控制中心的页接进 PageFocus，其它地方 null，Pressable 自己造一个）。 */
    focusRequester: FocusRequester?,
    /** 焦点链的上一站、下一站：null 就不接线（靠几何搜索）。 */
    up: FocusRequester?,
    down: FocusRequester? = null,
    /** 聚焦时送进 Group note 的提示（同 Choices 行的 hint）。 */
    hint: String? = null,
    /** 行内小字说明：焦点落到滑块上时显示在行名下面，移走收起（同 Choices 的 subLabel）。 */
    subLabel: String? = null,
    note: ((String?) -> Unit)? = null,
    onChange: (Int) -> Unit,
) {
    val page = LocalPageFocus.current
    // 焦点记忆的 key 和别的行一个规矩：行文案 + 第几个。
    val key = "s$labelRes.c0"
    fun nudge(delta: Int) {
        val next = (value + delta).coerceIn(range.first, range.last)
        if (next != value) onChange(next)
    }
    Pressable(
        // OK 键对滑块没用：左右键才是调值的。
        onClick = {},
        focusRequester = focusRequester,
        focusedScale = 1f,
        // 左右键在焦点环接管之前就吃掉：焦点环的左右键是「在同一排里挪」，不是调值。
        onKey = { event ->
            if (event.type == KeyEventType.KeyDown) {
                when (event.key) {
                    Key.DirectionLeft -> { nudge(-step); true }
                    Key.DirectionRight -> { nudge(step); true }
                    else -> false
                }
            } else {
                false
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusProperties {
                // 左右键是调值用的，焦点不许从这一行甩出去。
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
                if (up != null) this.up = up
                if (down != null) this.down = down
            }
            .onFocusChanged {
                if (it.hasFocus) {
                    // 页面重开时回到这个滑块：跟别的控件一个规矩，聚焦了按 key 记进 memo。
                    // 只有真的挂了 requester 才记：记了一个找不到的 key，下次进页面回不去，
                    // 还会白等半秒（restoreFocus 反复试一个从没挂载过的 requester）。
                    if (focusRequester != null) page?.remember?.invoke(key)
                    // hint 送进 Group 的 note，跟 Choices 行一个待遇。
                    note?.invoke(hint)
                }
            },
    ) { state ->
        val focused = state.focused
        val frac = if (range.last > range.first)
            (value - range.first).toFloat() / (range.last - range.first).toFloat()
        else 1f
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    label,
                    style = Type.Body.copy(color = if (focused) Color.White else Palette.Label),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    display?.invoke(value) ?: value.toString(),
                    style = Type.Caption.copy(color = if (focused) Color.White else Palette.SecondaryLabel),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            // 轨道：已选中的部分用亮色，剩下的用淡色；聚焦时整条外面套一圈焦点框。
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(18.dp),
            ) {
                val trackH = 6.dp.toPx()
                val trackY = (size.height - trackH) / 2f
                val radius = trackH / 2f
                if (focused) {
                    // 焦点框：白描边 + 0.08 白填充，跟 chip 的焦点一个样式。
                    val pad = 5.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.08f),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, trackY - pad),
                        size = androidx.compose.ui.geometry.Size(size.width, trackH + pad * 2),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius + pad, radius + pad),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.55f),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, trackY - pad),
                        size = androidx.compose.ui.geometry.Size(size.width, trackH + pad * 2),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius + pad, radius + pad),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
                drawRoundRect(
                    color = Palette.Fill,
                    topLeft = androidx.compose.ui.geometry.Offset(0f, trackY),
                    size = androidx.compose.ui.geometry.Size(size.width, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                )
                val filled = size.width * frac
                if (filled > 0f) {
                    drawRoundRect(
                        color = Palette.Focus,
                        topLeft = androidx.compose.ui.geometry.Offset(0f, trackY),
                        size = androidx.compose.ui.geometry.Size(filled, trackH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                    )
                }
                // 滑块本体：焦点在它身上时更亮更大，看得出来焦点停在这儿。
                val knob = if (focused) 6.dp.toPx() else 4.5.dp.toPx()
                val knobX = (size.width * frac).coerceIn(knob, (size.width - knob).coerceAtLeast(knob))
                drawCircle(
                    color = if (focused) Color.White else Palette.Label,
                    radius = knob,
                    center = androidx.compose.ui.geometry.Offset(knobX, size.height / 2f),
                )
            }
            // 说明独占一行放在滑块下面：焦点落到滑块才出现，移走收起（跟 Choices 行同一个规矩）。
            if (subLabel != null && focused) {
                Spacer(Modifier.height(2.dp))
                BasicText(subLabel, style = Type.Caption.copy(color = Palette.Label), maxLines = 2)
            }
        }
    }
}
