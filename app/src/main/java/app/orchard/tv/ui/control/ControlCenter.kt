package app.orchard.tv.ui.control

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.CompositingStrategy
import kotlinx.coroutines.delay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.orchard.tv.CcPage
import app.orchard.tv.BuildConfig
import app.orchard.tv.HomeViewModel
import app.orchard.tv.Overlay
import app.orchard.tv.R
import app.orchard.tv.apps.SourceLooks
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.system.HomeStatus
import app.orchard.tv.system.LaunchFallback
import app.orchard.tv.system.NetKind
import app.orchard.tv.system.SourceKind
import app.orchard.tv.system.Sounds
import app.orchard.tv.system.SystemProbe
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.dismissOnTap
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.components.LocalSlidingLens
import app.orchard.tv.ui.components.SlidingLensLayer
import app.orchard.tv.ui.components.SlidingLensState
import app.orchard.tv.ui.components.slidingLensTarget
import app.orchard.tv.ui.home.MenuRow
import app.orchard.tv.ui.home.focusLens
import app.orchard.tv.ui.home.rememberFocusGleam
import app.orchard.tv.ui.components.MaskedQr
import app.orchard.tv.ui.components.QrPageContent
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.update.Updates
import app.orchard.tv.wallpaper.PhoneServer
import app.orchard.tv.wallpaper.StartResult
import app.orchard.tv.wallpaper.Wallpapers
import kotlin.math.roundToInt
import java.time.LocalDateTime
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.zIndex
import app.orchard.tv.ui.components.ControlFocusCycle
import app.orchard.tv.ui.components.LocalControlFocusCycle

/**
 * 控制中心各页在 [HomeViewModel.ccFocusMemo] 里的键。每页记自己上次聚焦的那一行，
 * 关掉面板也不清：重新打开照旧回到那行（需求：所有下级返回恢复进入它的上级焦点）。
 */
internal const val MEMO_MAIN = "Main"
internal const val MEMO_INPUTS = "Inputs"
internal const val MEMO_INPUT_SETTINGS = "InputSettings"
internal const val MEMO_UPDATE = "Update"
internal const val MEMO_SETUP = "Setup"
internal const val MEMO_SET_HOME = "SetHome"
internal const val MEMO_QUIZ = "Quiz"
internal const val MEMO_REWARD = "QuizReward"
internal const val MEMO_DESKTOP = "Desktop"
internal const val MEMO_PET = "Pet"
internal const val MEMO_WALLPAPER = "Wallpaper"
internal const val MEMO_POND = "Pond"
internal const val MEMO_CATFISH = "Catfish"
internal const val MEMO_ABOUT = "About"

/**
 * 把某页的焦点放回它上次停的行（[page] 是 MEMO_* 键）。行不在时（条件行消失、列表变空）
 * 落到 [fallback]，绝不把焦点留在「系统默认的第一项」上。
 */
internal suspend fun restoreFocus(
    vm: HomeViewModel,
    page: String,
    req: (String) -> androidx.compose.ui.focus.FocusRequester,
    fallback: androidx.compose.ui.focus.FocusRequester,
    /**
     * 这一页里这个 key 登记了没有（那一行这次还在不在）。
     * 没登记就别去 requestFocus：那是给一个从没挂载过的 requester 发的请求，
     * 只会返回 false，还刷一屏警告（以前每次进页面白等半秒就是这么来的）。
     */
    has: (String) -> Boolean = { true },
) {
    // 目标必须先定格：页面刚 place 出来时，焦点系统会先自动聚焦顶部的「返回」行，
    // 它的 onFocused 会把 memo 覆盖成 "back"——如果边恢复边读 memo，读到的是被污染的
    // "back"，恢复就「成功」地回到了顶部，看着就是二级页不记忆。所以进函数先把
    // 想去的行快照下来，循环里只认快照。
    val wanted = vm.ccFocusMemo[page]
    // 面板刚重开、二级页刚重新 place 出来时，控件要过几帧才接得上焦点；带页面切换
    // 动画时更晚（300ms ≈ 18 帧）。只试几帧就放弃会掉进兜底的「返回」。试满半秒。
    var miss = 0
    for (i in 0 until 30) {
        withFrameNanos { }
        val key = wanted ?: break
        if (!has(key)) {
            // 那一行这次还没挂上来（条件行还没出现）：再等几帧，还不行就落兜底。
            if (++miss > 10) break
            continue
        }
        if (runCatching { req(key).requestFocus() }.getOrDefault(false)) return
    }
    runCatching { fallback.requestFocus() }
}

/**
 * tvOS Control Center: a glass panel that drops in from the top-right corner over a blurred Home.
 * Inputs open as a second page inside the same panel, the way tvOS shows audio routes.
 */
@Composable
fun ControlCenter(
    visible: Boolean,
    page: CcPage,
    vm: HomeViewModel,
    now: LocalDateTime,
    onOpen: (android.content.Intent) -> Unit,
    onClose: () -> Unit,
    /** 上游的预热参数（本面板不用），保留以兼容调用方。 */
    warm: Boolean = true,
    onShelf: Boolean = true,
    /** 打开「隐藏的应用」页；null 时桌面设置页不显示那一行。 */
    onHiddenApps: (() -> Unit)? = null,
    /** 常用组里的「应用传装」：手机扫码传文件，面板关掉回到 Home。 */
    onOpenFiles: () -> Unit = {},
    /** 个性化组里的「壁纸屏保」：个性化面板自己管返回与焦点。 */
    onWallpaper: () -> Unit = {},
    /** 常用组里的「清理加速」：立即清一次后台，面板不关。 */
    onCleanup: () -> Unit = {},
    /** 「壁纸屏保」页里的「立即开始屏保」：关掉面板后交给桌面起屏保。 */
    onStartScreensaver: () -> Unit = {},
) {
    val context = LocalContext.current
    // The TV's own "animations off" setting: only a cross-fade then.
    val reduced = LocalReducedMotion.current
    // A subpage sits one glass layer in, so the panel itself lifts by a hair while it is open.
    val lift by animateFloatAsState(
        if (page == CcPage.Main) 0f else SUBPAGE_LIFT,
        tween(300, easing = Motion.EaseOut),
        label = "cc-lift",
    )
    // 返回键的去向只在这里定义一次：BackHandler 和面板的 preview 都用它。
    // 以前两份各写一遍，改一处漏一处，返回行为就分叉了。
    fun goBack() {
        when (page) {
            CcPage.Main -> onClose()
            CcPage.Inputs -> vm.overlay = Overlay.ControlCenter(CcPage.Main)
            CcPage.InputSettings -> vm.overlay = Overlay.ControlCenter(CcPage.Inputs)
            CcPage.AiSetup, CcPage.CloudDownload -> vm.overlay = Overlay.ControlCenter(CcPage.SetHome)
            CcPage.Pond, CcPage.Catfish -> vm.overlay = Overlay.ControlCenter(CcPage.Wallpaper)
            // 更新桌面、上传日志都是关于页的三级页，返回回到关于页。
            CcPage.Update, CcPage.LogUpload -> vm.overlay = Overlay.ControlCenter(CcPage.About)
            CcPage.Setup, CcPage.Brightness, CcPage.Donate, CcPage.SetHome, CcPage.Quiz,
            CcPage.Desktop, CcPage.Pet, CcPage.Wallpaper, CcPage.About ->
                vm.overlay = Overlay.ControlCenter(CcPage.Main)
        }
    }
    BackHandler(enabled = visible) { goBack() }

    LaunchedEffect(visible) { if (visible) Updates.checkIfStale(maxAgeMs = Updates.CONTROL_CENTER_MAX_AGE_MS) }

    // 打开/关闭只改透明度：缩放会把整个面板每帧渲进一张离屏帧缓冲再缩，7.1 的电视上就是
    // 那几百毫秒的大帧（实测 p99 750ms）。改成 alpha 之后动画帧数和尾部都跟 Halo 一个量级。
    val panelAlpha = animateFloatAsState(
        if (visible) 1f else 0f,
        if (reduced) snap() else tween(if (visible) 160 else 130, easing = Motion.EaseOut),
        label = "cc-alpha",
    )
    // Keep prepared pages in composition: switching pages must not recreate their controls.
    // Prepare one page at a time while closed, so warm-up does not compete with navigation.
    val preparedPages = remember { androidx.compose.runtime.mutableStateListOf(CcPage.Main) }
    // 这次导航的方向：+1 = 推进（进更深的页），-1 = 返回（回更浅的页），0 = 初始/平级。
    // 页的滑动方向按它定：推进新页从右入旧页往左出，返回正好相反——以前不分进退，
    // 不管往哪走旧页都往右滑，层级感出不来。组合期间同步算，保证切页第一帧方向就正确。
    val lastPage = remember { mutableStateOf(page) }
    val navDelta = remember { mutableStateOf(0) }
    if (page != lastPage.value) {
        navDelta.value = ccDepth(page) - ccDepth(lastPage.value)
        lastPage.value = page
    }
    val latestVisible = rememberUpdatedState(visible)
    LaunchedEffect(page) {
        if (page !in preparedPages) preparedPages.add(page)
    }
    LaunchedEffect(warm) {
        if (!warm) return@LaunchedEffect
        delay(1800)
        for (candidate in CcPage.entries) {
            while (latestVisible.value) delay(250)
            if (candidate !in preparedPages) preparedPages.add(candidate)
            repeat(3) { withFrameNanos { } }
            delay(120)
        }
    }
    val panelPlaced by remember(visible) {
        derivedStateOf { visible || panelAlpha.value > 0f }
    }

    // 一层遮罩，替掉原来「Home 淡入 + 面板淡入」两层半透明。
    // Home 那张截图里已经压好了同等的黑（HomeScreen 里烧进去的），就不必再画一层全屏。
    // 小猫钓鱼壁纸下不画这层全屏黑幕：池塘要保持原亮度正常显示，只靠面板自己的毛玻璃。
    // Canvas 依然挂着（点遮罩关闭面板的 dismissOnTap 在它上面），只是不画黑。
    if (panelPlaced && !vm.homeShotUp) {
        Canvas(Modifier.fillMaxSize().then(if (visible) Modifier.dismissOnTap(onClose) else Modifier)) {
            if (Wallpapers.selectedId != Wallpapers.CATFISH) {
                drawRect(Color.Black, alpha = 0.28f * panelAlpha.value)
            }
        }
    }

    Box(Modifier.fillMaxSize().padding(top = 30.dp, end = 28.dp), contentAlignment = Alignment.TopEnd) {
        androidx.compose.runtime.key(Unit) {
            Box(
                Modifier
                    .width(450.dp)
                    .layout { measurable, constraints ->
                        // Measure prepared controls while closed, but never place hidden content.
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            if (panelPlaced) placeable.place(0, 0)
                        }
                    }
                    .graphicsLayer {
                        alpha = panelAlpha.value
                        // 入场轻微上滑（120dp）+ 淡入，出场滑下去一半（60dp）：跟个性化抽屉的
                        // 「底部升起」同一个动效语言。平移是 GPU 直接挪纹理，不像缩放那样
                        // 每帧重渲离屏缓冲（见上面淡入的注释），老电视上安全。
                        // 系统关动画（reduced）保持纯淡入。
                        if (!reduced) {
                            val rise = if (visible) 120.dp else 60.dp
                            translationY = (1f - panelAlpha.value) * rise.toPx()
                        }
                        // 玻璃自己有小的缓存层，动画结束后不要为整个面板再留一张全屏帧缓冲。
                        compositingStrategy = CompositingStrategy.Auto
                    }
                    // 所有页同一个高度：主页和二级页之间切换时面板不再长高/缩矮，
                    // 玻璃也就不会按新尺寸重做——原来 450/380/382/≤484 四档，进去和返回都跳一下。
                    .height(PANEL_HEIGHT)
                    .consumeTaps()
                    .onPreviewKeyEvent { event ->
                        if (!visible || event.type != KeyEventType.KeyDown ||
                            event.nativeKeyEvent.keyCode != NativeKeyEvent.KEYCODE_BACK
                        ) {
                            return@onPreviewKeyEvent false
                        }
                        // 有子菜单开着：把返回键放下去，让子菜单自己收（它有更内层的 BackHandler）。
                        if (vm.ccInnerBack) return@onPreviewKeyEvent false
                        goBack()
                        true
                    }
                    .liquidGlass(22.dp, controlCenter = true, snapshotKey = visible)
                    .drawBehind { drawRect(Color.White.copy(alpha = lift)) }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                @Composable
                fun mounted(target: CcPage, content: @Composable () -> Unit) {
                    if (target !in preparedPages && target != page) return
                    val active = page == target
                    val focusCycle = remember(target) { ControlFocusCycle() }
                    val alpha by animateFloatAsState(
                        if (active) 1f else 0f,
                        if (reduced) snap() else tween(if (active) 160 else 120, easing = Motion.EaseOut),
                        label = "cc-page-$target",
                    )
                    Box(
                        Modifier.fillMaxSize().layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (panelPlaced && (active || alpha > 0f)) placeable.place(0, 0)
                            }
                    }.graphicsLayer {
                        this.alpha = alpha
                        if (!reduced) {
                            // 推进（navDelta>=0）：新页从右滑入、旧页往左滑出；
                            // 返回（navDelta<0）正好相反。淡入淡出和微缩放保持原样。
                            val direction = when {
                                active -> if (navDelta.value >= 0) 1f else -1f
                                else -> if (navDelta.value >= 0) -1f else 1f
                            }
                            translationX = (1f - alpha) * direction * size.width * 0.08f
                            val scale = 0.97f + 0.03f * alpha
                            scaleX = scale
                            scaleY = scale
                        }
                    }.focusProperties {
                            // Hidden mounted pages must not receive focus; the active page owns its boundary.
                            onEnter = { if (!active || !visible || vm.wallpaperLibraryOpen || vm.saverLibraryOpen) cancelFocusChange() }
                            onExit = { if (active && visible && !vm.wallpaperLibraryOpen && !vm.saverLibraryOpen) cancelFocusChange() }
                        }.focusGroup(),
                    ) {
                        CompositionLocalProvider(LocalControlFocusCycle provides if (target != CcPage.Main) focusCycle else null) {
                            content()
                        }
                    }
                }

                // 一条会滑动的液态透镜：一级页格子、二级页选项行都报给同一个宿主，
                // 由最上层画这一片玻璃，换焦点时从旧格滑到新格。
                val lens = remember { SlidingLensState() }
                LaunchedEffect(page) { lens.reset() }
                CompositionLocalProvider(LocalSlidingLens provides lens) {
                // Keep every page composed. Only the active host is visible and focusable; switching
                // pages now changes alpha and a graphics matrix instead of constructing a new page.
                mounted(CcPage.Main) { MainPage(vm, visible && page == CcPage.Main, onOpen, onOpenFiles, onWallpaper, onCleanup) }
                mounted(CcPage.Inputs) { InputsPage(vm, visible && page == CcPage.Inputs, onOpen) }
                mounted(CcPage.InputSettings) { InputSettingsPage(vm, visible && page == CcPage.InputSettings) }
                mounted(CcPage.Update) { UpdatePage(vm, visible && page == CcPage.Update) }
                mounted(CcPage.Setup) { SetupPage(vm, visible && page == CcPage.Setup) }
                mounted(CcPage.AiSetup) { SetupPage(vm, visible && page == CcPage.AiSetup, ai = true) }
                mounted(CcPage.Donate) { DonatePage(vm, visible && page == CcPage.Donate) }
                mounted(CcPage.Brightness) { BrightnessPage(vm, visible && page == CcPage.Brightness) }
                mounted(CcPage.SetHome) { SetHomePage(vm, visible && page == CcPage.SetHome) }
                mounted(CcPage.CloudDownload) { CloudDownloadPage(vm, visible && page == CcPage.CloudDownload) }
                mounted(CcPage.Quiz) { QuizPage(vm, visible && page == CcPage.Quiz) }
                mounted(CcPage.Desktop) { DesktopSettingsPage(vm, visible && page == CcPage.Desktop, onHiddenApps) }
                mounted(CcPage.Pet) { PetPage(vm, visible && page == CcPage.Pet) }
                mounted(CcPage.Wallpaper) {
                    WallpaperPage(vm, visible && page == CcPage.Wallpaper) {
                        vm.overlay = Overlay.None
                        onStartScreensaver()
                    }
                }
                mounted(CcPage.Pond) { PondPage(vm, visible && page == CcPage.Pond) }
                mounted(CcPage.Catfish) { CatfishPage(vm, visible && page == CcPage.Catfish) }
                mounted(CcPage.About) { AboutPage(vm, visible && page == CcPage.About) }
                mounted(CcPage.LogUpload) { LogUploadPage(vm, visible && page == CcPage.LogUpload) }
                }
                SlidingLensLayer(lens, Modifier.fillMaxSize().zIndex(80f))
            }
        }
    }
}

/**
 * 把第二屏的应用按类别收进文件夹；第一屏（沙发够得着的）不动。控制中心「系统」组调用此动作。
 */
private fun groupApps(context: android.content.Context, vm: HomeViewModel) {
    val moved = vm.groupAppsOnGrid()
    vm.notify(
        if (moved > 0) context.getString(R.string.apps_grouped, moved)
        else context.getString(R.string.apps_grouped_none),
    )
    vm.overlay = Overlay.None
}

/** How far a subpage's glass sits above the main one: the panel whitens by this much. */
private const val SUBPAGE_LIFT = 0.025f

/** 通用版首次点击入口后不再重复拉起系统默认桌面设置页。 */
private const val KEY_UNIVERSAL_HOME_PROMPTED = "universal_home_prompted"

/** 控制中心面板的唯一高度：主页和每个二级页都用这一档，切换时不再变尺寸。 */
private val PANEL_HEIGHT = 450.dp

/**
 * How deep a page sits: 0 is the main grid, 1 a page opened from it, 2 a page opened from that, as
 * [BackHandler] above walks back. Only the direction of the page slide is read from this.
 */
private fun ccDepth(page: CcPage): Int = when (page) {
    CcPage.Main -> 0
    CcPage.InputSettings, CcPage.AiSetup, CcPage.Pond, CcPage.Catfish, CcPage.Update -> 2
    else -> 1
}

/**
 * A brick of the same glass the panel is cut from: a soft top-lit gradient with a hairline edge, so
 * a card lying on the frosted panel reads as another pane rather than as a flat sticker. Resting is
 * the brick, focused fades to the white plate that keeps focus readable from the sofa. Two brush
 * fills and a colour fade, no shader of its own: dozens of cards would make low-end TV GPUs feel it.
 */
@Composable
private fun Modifier.ccBrick(radius: Dp, focused: Boolean): Modifier {
    // 焦点不再是整块纯白底板：跟二级页 chip、一级页行同一套液态焦点（白 0.08 填充 + 白描边），
    // 纯白板压在液态玻璃面板上既不透明也不搭。文字随之改白，不再翻成黑字。
    val plate by animateColorAsState(
        if (focused) Color.White.copy(alpha = 0.20f) else Color.Transparent,
        tween(140, easing = Motion.EaseOut),
        label = "brick-plate",
    )
    // 液态透镜样式：控制中心的格子也盖同一层玻璃高光，白边框按桌面图标同一比例淡掉。
    val lensRing = 1f
    val rimAlpha by animateFloatAsState(
        if (focused) 0.55f * lensRing else 0.16f,
        tween(140, easing = Motion.EaseOut),
        label = "brick-rim",
    )
    // 渐变笔刷缓存住：以前写在 drawBehind 里，等于每张卡每一帧 new 一个 Shader，
    // 一页十几张卡在 7.1 的电视上就是持续的分配和卡顿。
    val bodyBrush = remember(radius) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.15f),
            0.38f to Color.White.copy(alpha = 0.085f),
            1f to Color.White.copy(alpha = 0.05f),
        )
    }
    val rimBrush = remember(radius) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.22f),
            1f to Color.White.copy(alpha = 0.07f),
        )
    }
    return this
        .clip(RoundedCornerShape(radius))
        .drawBehind {
            val w = size.width
            val h = size.height
            val r = CornerRadius(radius.toPx())
            drawRoundRect(bodyBrush, size = Size(w, h), cornerRadius = r)
            if (focused) {
                drawRoundRect(
                    Color.White.copy(alpha = rimAlpha), size = Size(w, h), cornerRadius = r,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            } else {
                drawRoundRect(rimBrush, size = Size(w, h), cornerRadius = r, style = Stroke(width = 1.dp.toPx()))
            }
        }
        .background(plate)
}

/** One compact control-center tile with a high-contrast focus state. */
@Composable
private fun RowScope.CcTile(
    label: String,
    onClick: () -> Unit,
    requester: FocusRequester,
    tag: String,
    vm: HomeViewModel,
    trailing: String? = null,
    dot: Color? = null,
    navigation: FocusProperties.() -> Unit,
    onFocused: () -> Unit = {},
) {
    Pressable(
        onClick = onClick,
        focusRequester = requester,
        focusedScale = 1f,
        modifier = Modifier.weight(1f).height(32.dp).focusProperties(navigation)
            .slidingLensTarget(8.dp)
            .semantics { contentDescription = label },
    ) { state ->
        LaunchedEffect(state.focused) { if (state.focused) { vm.ccFocusMemo[MEMO_MAIN] = tag; onFocused() } }
        Column(
            Modifier
                .fillMaxSize()
                .ccBrick(8.dp, state.focused)
                .padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text = label,
                style = Type.Body.copy(
                    color = if (state.focused) Color.White else Palette.Label,
                    fontSize = 15.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            trailing?.let {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = it,
                    style = Type.Caption.copy(
                        color = if (state.focused) Color.White.copy(alpha = 0.72f) else Palette.TertiaryLabel,
                        fontSize = 10.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
        dot?.let {
            Box(
                Modifier
                    // 角标贴在右侧垂直中心，不再贴右上角（贴右上角会比卡片中线高 4.5dp，看着偏上）
                    .align(Alignment.CenterEnd)
                    .padding(end = 9.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(it)
            )
        }
    }
}

/** The three groups of Control Center: 常用 / 个性化 / 系统. */
@Composable
private fun CcSection(title: String) {
    BasicText(
        title,
        style = Type.Headline.copy(color = Color.White, fontSize = 12.sp, lineHeight = 14.sp),
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun MainPage(
    vm: HomeViewModel,
    takeFocus: Boolean,
    onOpen: (android.content.Intent) -> Unit,
    onOpenFiles: () -> Unit,
    onWallpaper: () -> Unit,
    onCleanup: () -> Unit,
) {
    val context = LocalContext.current
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    // Use the visible row/column order instead of Compose's geometric focus search.
    val rows = remember {
        listOf(
            listOf("quiz", "phone"),          // 答题解锁 | 扫码设置
            listOf("files", "cleanup"),       // 应用传装 | 清理加速
            listOf("desktop", "wallpaper"),   // 桌面设置 | 壁纸屏保
            listOf("pet", "config"),          // 桌面宠物 | 开启守护
            listOf("group", "inputs"),        // 应用归类 | 电视信源
            listOf("settings", "brightness"), // 电视设置 | 屏幕亮度
            listOf("donate", "about"),        // 打赏支持 | 关于桌面
        )
    }
    val ring = remember { rows.flatten() }
    fun navigate(tag: String): FocusProperties.() -> Unit {
        val row = rows.indexOfFirst { tag in it }
        // 这一格不在表里（以后加了新格子忘了排进 rows）：不接线，别拿 rows[-1] 去索引。
        if (row < 0) return {}
        val col = rows[row].indexOf(tag)
        val index = ring.indexOf(tag)
        return {
            left = req(ring[(index - 1 + ring.size) % ring.size])
            right = req(ring[(index + 1) % ring.size])
            // A row may hold one tile only (the last one), so a column can be missing there.
            up = req(rows[(row - 1 + rows.size) % rows.size].let { it.getOrNull(col) ?: it.first() })
            down = req(rows[(row + 1) % rows.size].let { it.getOrNull(col) ?: it.first() })
        }
    }
    // 每次「打开」都按 vm 里记的行恢复：从二级页返回、以及整个面板关掉重开，都回到上次那行。
    // 兜底是「答题解锁」，也就是常用组的第一行。
    val first = req("quiz")
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_MAIN, { key -> req(key) }, first, has = { reqs.containsKey(it) })
    }

    val network = vm.network
    Column(Modifier.fillMaxHeight().focusGroup()) {
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                stringResource(R.string.cc_title),
                style = Type.Title.copy(fontSize = 23.sp, lineHeight = 28.sp),
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val networkText = when (network.kind) {
                NetKind.Wifi -> network.name ?: stringResource(R.string.net_wifi)
                NetKind.Ethernet -> stringResource(R.string.net_ethernet)
                NetKind.Offline -> stringResource(R.string.net_offline)
            }
            BasicText(
                // 对外只叫普通版/G 版：构建里的 -guard 后缀在界面上显示成 -G。
                "$networkText · ${BuildConfig.VERSION_NAME.replace("-guard", "-G")}",
                style = Type.Caption.copy(color = Palette.SecondaryLabel, fontSize = 12.sp),
                modifier = Modifier.widthIn(max = 200.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(4.dp))
        CcSection(stringResource(R.string.cc_section_common))
        // 常用两列两行：四项都是开了面板就要动手的事，一行两个按键目标最大。
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CcTile(
                stringResource(R.string.cc_quiz),
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Quiz) },
                requester = req("quiz"),
                tag = "quiz",
                vm = vm,
                navigation = navigate("quiz"),
                dot = if (app.orchard.tv.system.QuizLink.enabled(context)) Palette.Green else Palette.Red,
            )
            CcTile(
                stringResource(R.string.cc_phone_setup),
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Setup) },
                requester = req("phone"),
                tag = "phone",
                vm = vm,
                navigation = navigate("phone"),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CcTile(
                stringResource(R.string.cc_app_send),
                onClick = onOpenFiles,
                requester = req("files"),
                tag = "files",
                vm = vm,
                navigation = navigate("files"),
            )
            CcTile(
                stringResource(R.string.cc_cleanup_boost),
                onClick = onCleanup,
                requester = req("cleanup"),
                tag = "cleanup",
                vm = vm,
                navigation = navigate("cleanup"),
            )
        }

        Spacer(Modifier.height(9.dp))
        CcSection(stringResource(R.string.cc_section_personal))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CcTile(
                stringResource(R.string.cc_desktop_settings),
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Desktop) },
                requester = req("desktop"),
                tag = "desktop",
                vm = vm,
                navigation = navigate("desktop"),
            )
            CcTile(
                stringResource(R.string.cc_wallpaper),
                onClick = onWallpaper,
                requester = req("wallpaper"),
                tag = "wallpaper",
                vm = vm,
                navigation = navigate("wallpaper"),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CcTile(
                stringResource(R.string.cc_pet),
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Pet) },
                requester = req("pet"), tag = "pet", vm = vm, navigation = navigate("pet"),
            )
            CcTile(
                stringResource(R.string.cc_desktop_config),
                onClick = {
                    if (BuildConfig.FLAVOR == "standard") {
                        // 通用版不启用守护：首次主动点击时只引导设置默认桌面，之后只提示。
                        vm.notify(context.getString(R.string.cc_universal_no_guard), Glyph.Check)
                        val prefs = context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                        if (!prefs.getBoolean(KEY_UNIVERSAL_HOME_PROMPTED, false)) {
                            val target = SystemProbe.homePageIntent(context) ?: SystemProbe.homeRoleIntent(context)
                            if (target != null) {
                                runCatching { context.startActivity(target) }
                                    .onSuccess {
                                        prefs.edit().putBoolean(KEY_UNIVERSAL_HOME_PROMPTED, true).apply()
                                    }
                            }
                        }
                    } else {
                        vm.overlay = Overlay.ControlCenter(CcPage.SetHome)
                    }
                },
                requester = req("config"),
                tag = "config",
                vm = vm,
                navigation = navigate("config"),
                dot = when {
                    BuildConfig.FLAVOR == "standard" -> Palette.SecondaryLabel
                    vm.homeGuardEnabled && vm.homeGuardRunning -> Palette.Green
                    vm.homeGuardEnabled -> Palette.Orange
                    else -> Palette.SecondaryLabel
                },
            )
        }

        Spacer(Modifier.height(9.dp))
        CcSection(stringResource(R.string.cc_section_system))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CcTile(
                stringResource(R.string.cc_group),
                onClick = { groupApps(context, vm) },
                requester = req("group"), tag = "group", vm = vm, navigation = navigate("group"),
            )
            CcTile(
                stringResource(R.string.cc_tv_source),
                onClick = {
                    if (vm.sources.isEmpty() && SystemProbe.openInputPicker(context)) vm.overlay = Overlay.None
                    else vm.overlay = Overlay.ControlCenter(CcPage.Inputs)
                },
                requester = req("inputs"), tag = "inputs", vm = vm, navigation = navigate("inputs"),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CcTile(
                stringResource(R.string.cc_tv_settings),
                onClick = {
                    val openSettings = { onOpen(SystemProbe.settingsIntent(context)) }
                    if (AerialSettings.locked) {
                        vm.overlay = Overlay.Pin(app.orchard.tv.ui.home.PinMode.Unlock, returnToControlCenter = true) {
                            vm.overlay = Overlay.None
                            openSettings()
                        }
                    } else openSettings()
                },
                requester = req("settings"), tag = "settings", vm = vm, navigation = navigate("settings"),
            )
            CcTile(stringResource(R.string.cc_brightness),
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Brightness) },
                requester = req("brightness"), tag = "brightness", vm = vm, navigation = navigate("brightness"))
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CcTile(stringResource(R.string.donate_title),
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Donate) },
                requester = req("donate"), tag = "donate", vm = vm, navigation = navigate("donate"))
            CcTile(stringResource(R.string.cc_about),
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.About) },
                requester = req("about"), tag = "about", vm = vm, navigation = navigate("about"),
                dot = if (Updates.available != null) Palette.Orange else null)
        }
    }
}

@Composable
private fun AboutPage(vm: HomeViewModel, takeFocus: Boolean) {
    val first = remember { FocusRequester() }
    val update = remember { FocusRequester() }
    val changelog = remember { FocusRequester() }
    val uploadLog = remember { FocusRequester() }
    val backupConfig = remember { FocusRequester() }
    val restoreConfig = remember { FocusRequester() }
    val ctx = LocalContext.current
    var backupState by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var restoreAsk by remember { mutableStateOf<app.orchard.tv.system.ConfigBackup.Backup?>(null) }
    val backupScope = rememberCoroutineScope()
    val latest = Updates.available
    val notes = Updates.notes
    val logScroll = rememberScrollState()
    val logScope = rememberCoroutineScope()
    val logStep = with(LocalDensity.current) { 36.dp.roundToPx() }
    // 三个操作横向切换；从更新内容返回时回到上次选中的操作。
    val logEntry = if (notes.isNotEmpty()) changelog else FocusRequester.Cancel
    var aboveLog by remember { mutableStateOf(uploadLog) }
    val aboveUpload = if (latest != null) update else first
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        Updates.refreshChangelog()
        logScroll.scrollTo(0)
        restoreFocus(
            vm, MEMO_ABOUT,
            req = { key -> when (key) {
                "about_update" -> update
                "upload_log" -> uploadLog
                "backup_config" -> backupConfig
                "restore_config" -> restoreConfig
                "changelog" -> changelog
                else -> first
            } },
            fallback = first,
            has = { key -> when (key) {
                "about_update" -> Updates.available != null
                "upload_log" -> true
                "backup_config" -> true
                "restore_config" -> true
                "changelog" -> Updates.notes.isNotEmpty()
                else -> true
            } },
        )
    }
    Column(Modifier.fillMaxSize()) {
        MenuRow(
            Glyph.ChevronLeft, stringResource(R.string.cc_about),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            downRequester = if (latest != null) update else uploadLog,
            onFocused = { vm.ccFocusMemo[MEMO_ABOUT] = "back" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) },
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(10.dp))
            // 第一行：当前版本。
            BasicText(
                stringResource(R.string.cc_about_current, Updates.current),
                style = Type.Caption.copy(color = Palette.Label),
                maxLines = 1,
            )
            // 有新版本：下面显示新版本号 + 「更新桌面」按钮，点开三级页扫码下载。
            if (latest != null) {
                Spacer(Modifier.height(6.dp))
                BasicText(
                    stringResource(R.string.cc_about_new, latest),
                    style = Type.Caption.copy(color = Palette.Orange),
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                Pressable(
                    onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Update) },
                    focusRequester = update,
                    modifier = Modifier.focusProperties {
                        up = first
                        down = uploadLog
                    }.onFocusChanged { if (it.isFocused) vm.ccFocusMemo[MEMO_ABOUT] = "about_update" }
                        .slidingLensTarget(8.dp),
                ) { state ->
                    BasicText(
                        stringResource(R.string.cc_update_desktop),
                        style = Type.Body.copy(color = if (state.focused) Color.White else Palette.Label),
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pressable(
                    onClick = { if (!busy) vm.overlay = Overlay.ControlCenter(CcPage.LogUpload) },
                    focusRequester = uploadLog,
                    modifier = Modifier.weight(1f).focusProperties {
                        up = aboveUpload
                        down = logEntry
                        left = FocusRequester.Cancel
                        right = backupConfig
                    }.onFocusChanged {
                        if (it.isFocused) {
                            aboveLog = uploadLog
                            vm.ccFocusMemo[MEMO_ABOUT] = "upload_log"
                        }
                    }.slidingLensTarget(8.dp),
                ) { state -> LogActionButton(stringResource(R.string.cc_upload_log), state.focused, 4.dp) }
                Pressable(
                    onClick = {
                        if (!busy) {
                            busy = true
                            backupScope.launch {
                                try {
                                    val ok = withContext(Dispatchers.IO) { app.orchard.tv.system.ConfigBackup.exportManual(ctx) }
                                    backupState = ctx.getString(if (ok) R.string.cc_config_backup_done else R.string.cc_config_backup_failed)
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                    focusRequester = backupConfig,
                    modifier = Modifier.weight(1f).focusProperties {
                        up = aboveUpload
                        down = logEntry
                        right = restoreConfig
                        left = uploadLog
                    }.onFocusChanged {
                        if (it.isFocused) {
                            aboveLog = backupConfig
                            vm.ccFocusMemo[MEMO_ABOUT] = "backup_config"
                        }
                    }.slidingLensTarget(8.dp),
                ) { state -> LogActionButton(stringResource(R.string.cc_config_backup), state.focused, 4.dp) }
                Pressable(
                    onClick = {
                        if (AerialSettings.locked) {
                            backupState = ctx.getString(R.string.cc_config_restore_locked)
                        } else if (!busy) {
                            busy = true
                            backupState = ""
                            backupScope.launch {
                                try {
                                    restoreAsk = withContext(Dispatchers.IO) { app.orchard.tv.system.ConfigBackup.loadManual(ctx) }
                                    if (restoreAsk == null) backupState = ctx.getString(R.string.cc_config_restore_none)
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                    focusRequester = restoreConfig,
                    modifier = Modifier.weight(1f).focusProperties {
                        up = aboveUpload
                        down = logEntry
                        right = FocusRequester.Cancel
                        left = backupConfig
                    }.onFocusChanged {
                        if (it.isFocused) {
                            aboveLog = restoreConfig
                            vm.ccFocusMemo[MEMO_ABOUT] = "restore_config"
                        }
                    }.slidingLensTarget(8.dp),
                ) { state -> LogActionButton(stringResource(R.string.cc_config_restore), state.focused, 4.dp) }
            }
            if (backupState.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                BasicText(backupState, style = Type.Caption.copy(color = Palette.SecondaryLabel), maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
            // 联系方式原来贴在主页最下面，挪到这里，主页只留「关于」一行。
            BasicText(
                stringResource(R.string.cc_contact),
                style = Type.Caption.copy(color = Palette.Label),
                maxLines = 2,
            )
            Spacer(Modifier.height(4.dp))
            BasicText(
                stringResource(R.string.cc_repo),
                style = Type.Caption.copy(color = Palette.Label),
                maxLines = 2,
            )
            // 更新内容：打开关于页就实时拉一次清单，显示最近 5 个版本（最新在前）。
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                // 大标题不带版本号；每个版本的小标题在下面用小字单独标出来。
                BasicText(
                    stringResource(R.string.cc_changelog),
                    style = Type.Body.copy(color = Color.White),
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .focusRequester(changelog)
                        .focusProperties {
                            up = aboveLog
                            down = FocusRequester.Cancel
                        }
                        .onFocusChanged { if (it.isFocused) vm.ccFocusMemo[MEMO_ABOUT] = "changelog" }
                        .onPreviewKeyEvent { event ->
                            if (!takeFocus || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val delta = when (event.nativeKeyEvent.keyCode) {
                                NativeKeyEvent.KEYCODE_DPAD_DOWN -> logStep
                                NativeKeyEvent.KEYCODE_DPAD_UP -> {
                                    if (logScroll.value == 0) return@onPreviewKeyEvent false
                                    -logStep
                                }
                                else -> return@onPreviewKeyEvent false
                            }
                            if (delta < 0 || logScroll.canScrollForward) {
                                logScope.launch { logScroll.scrollTo(logScroll.value + delta) }
                            }
                            true
                        }
                        .focusable(),
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(logScroll)) {
                        notes.forEachIndexed { index, release ->
                            if (index > 0) Spacer(Modifier.height(10.dp))
                            BasicText(
                                release.version,
                                style = Type.Caption.copy(color = Palette.Orange),
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(2.dp))
                            release.changes.forEach { line ->
                                BasicText(
                                    "· $line",
                                    style = Type.Caption.copy(fontSize = 12.sp, color = Palette.Label),
                                )
                                Spacer(Modifier.height(3.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    val backup = restoreAsk
    if (takeFocus && backup != null) {
        val cancel = remember { FocusRequester() }
        fun dismiss() { if (!busy) restoreAsk = null }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { dismiss() },
            properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false),
        ) {
            LaunchedEffect(Unit) { withFrameNanos { }; runCatching { cancel.requestFocus() } }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1C1C1E)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BasicText(stringResource(R.string.cc_config_restore), style = Type.Headline)
                val date = remember(backup.at) { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(backup.at)) }
                BasicText(stringResource(R.string.config_restore_body, date, backup.versionName, backup.count), style = Type.Caption)
                BasicText(stringResource(R.string.cc_config_restore_hint), style = Type.Caption)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pressable(
                        onClick = { dismiss() }, focusRequester = cancel, modifier = Modifier.weight(1f),
                    ) { state -> LogActionButton(stringResource(android.R.string.cancel), state.focused, 4.dp) }
                    Pressable(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (AerialSettings.locked) {
                                backupState = ctx.getString(R.string.cc_config_restore_locked)
                                dismiss()
                            } else if (!busy) {
                                busy = true
                                com.datitv.app.ParentPinPad.show(
                                    context = ctx,
                                    onVerified = {
                                        backupScope.launch {
                                            try {
                                                val result = withContext(Dispatchers.IO) {
                                                    app.orchard.tv.system.ConfigBackup.restoreChecked(ctx, backup)
                                                }
                                                backupState = ctx.getString(when (result) {
                                                    app.orchard.tv.system.ConfigBackup.RestoreResult.Done -> R.string.cc_config_restore_done
                                                    app.orchard.tv.system.ConfigBackup.RestoreResult.Failed -> R.string.cc_config_restore_failed
                                                    app.orchard.tv.system.ConfigBackup.RestoreResult.RollbackFailed -> R.string.cc_config_restore_partial
                                                })
                                                restoreAsk = null
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    },
                                    onCancel = { busy = false; runCatching { cancel.requestFocus() } },
                                )
                            }
                        },
                    ) { state -> LogActionButton(stringResource(R.string.config_restore_yes), state.focused, 4.dp) }
                }
            }
        }
    }
    LaunchedEffect(takeFocus, restoreAsk, busy) {
        if (!takeFocus && !busy) restoreAsk = null
    }
    LaunchedEffect(takeFocus, restoreAsk) {
        if (takeFocus && restoreAsk == null && vm.ccFocusMemo[MEMO_ABOUT] == "restore_config") {
            withFrameNanos { }
            runCatching { restoreConfig.requestFocus() }
        }
    }
}

/**
 * How to move to the new version: a QR code to the APK in the local CHFS netdisk, downloaded on a
 * phone (as 橘果TV's TV build does); nothing is downloaded or installed on the TV itself, and the
 * prompt can be closed, so a new version never locks the owner out of the TV.
 */
@Composable
private fun UpdatePage(vm: HomeViewModel, takeFocus: Boolean) {
    // 关于页的三级页：返回回到关于页，不是主页。
    androidx.activity.compose.BackHandler(enabled = takeFocus) { vm.overlay = Overlay.ControlCenter(CcPage.About) }
    val first = remember { FocusRequester() }
    LaunchedEffect(takeFocus) { if (takeFocus) { withFrameNanos { }; runCatching { first.requestFocus() } } }
    Column {
        MenuRow(
            Glyph.ChevronLeft, stringResource(R.string.cc_update_desktop),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.About) },
        )
        QrPageContent(
            // 不要版本对比那句（「这台电视上是…当前版本…新版本…」），只留二维码和扫码说明。
            address = null,
            hint = stringResource(R.string.cc_update_scan_netdisk) + " " + stringResource(R.string.cc_update_keeps),
            // 码图只留二维码：换成裁掉白边的 445×445 正方形图，宽度对齐扫码设置的 200dp。
        ) {
        // The netdisk's own QR picture, as 橘果TV shows it, not one drawn per version: the
        // same page every time, so the owner can keep it on their phone.
        Box(
            Modifier.width(200.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.uc_qrcode),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        }
    }
}

/** 带背景色块的按钮：色块撑满内容区、与说明文字同宽，文字居中；聚焦时填充变实、文字转白。 */
@Composable
private fun LogActionButton(text: String, focused: Boolean, horizontalPadding: Dp = 30.dp) {
    val bg by animateColorAsState(
        if (focused) Palette.Orange else Palette.Orange.copy(alpha = 0.16f),
        tween(140, easing = Motion.EaseOut), label = "log-btn-bg",
    )
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = horizontalPadding, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = Type.Body.copy(color = if (focused) Color.White else Palette.Orange),
            maxLines = 1,
        )
    }
}

/**
 * 一键上传日志：说明内容 → 上传 → 显示 6 位码。返回回到关于页。
 */
@Composable
private fun LogUploadPage(vm: HomeViewModel, takeFocus: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    val action = remember { FocusRequester() }
    var phase by remember { mutableStateOf("intro") } // intro | running | done | failed
    var code by remember { mutableStateOf("") }

    androidx.activity.compose.BackHandler(enabled = takeFocus) {
        vm.overlay = Overlay.ControlCenter(CcPage.About)
    }
    LaunchedEffect(takeFocus) {
        // 页面常驻组合不销毁：离开时把结果清掉，回来重新显示「开始上传」而不是上次那串数字。
        if (!takeFocus) {
            phase = "intro"
            code = ""
            return@LaunchedEffect
        }
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }

    fun startUpload() {
        phase = "running"
        scope.launch {
            when (val result = app.orchard.tv.system.LogUpload.upload(context)) {
                is app.orchard.tv.system.LogUploadResult.Ok -> {
                    code = result.code
                    phase = "done"
                }
                is app.orchard.tv.system.LogUploadResult.Fail -> {
                    app.orchard.tv.system.DiagLog.trace("log upload failed: ${result.reason}")
                    phase = "failed"
                }
            }
        }
    }

    Column(
        Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
    ) {
        MenuRow(
            Glyph.ChevronLeft, stringResource(R.string.cc_upload_log),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            downRequester = action,
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.About) },
        )
        Spacer(Modifier.height(24.dp))
        // 跟关于桌面页一致：内容左对齐、左右 padding 14.dp，按钮跟文字同一基准。
        Column(Modifier.padding(horizontal = 14.dp)) {
        when (phase) {
            "intro" -> {
                BasicText(
                    stringResource(R.string.cc_upload_log_intro),
                    style = Type.Body.copy(color = Palette.Label),
                )
                Spacer(Modifier.height(28.dp))
                Pressable(
                    onClick = { startUpload() },
                    focusRequester = action,
                    modifier = Modifier.fillMaxWidth().focusProperties { up = first; down = FocusRequester.Cancel },
                ) { state ->
                    LogActionButton(stringResource(R.string.cc_upload_log_start), state.focused)
                }
            }
            "running" -> {
                BasicText(
                    stringResource(R.string.cc_upload_log_running),
                    style = Type.Body.copy(color = Palette.Label),
                )
            }
            "done" -> {
                BasicText(
                    stringResource(R.string.cc_upload_log_done),
                    style = Type.Body.copy(color = Palette.Label),
                )
                Spacer(Modifier.height(16.dp))
                BasicText(code, style = Type.Title.copy(color = Palette.Orange))
            }
            "failed" -> {
                BasicText(
                    stringResource(R.string.cc_upload_log_failed),
                    style = Type.Body.copy(color = Palette.Label),
                )
                Spacer(Modifier.height(28.dp))
                Pressable(
                    onClick = { startUpload() },
                    focusRequester = action,
                    modifier = Modifier.fillMaxWidth().focusProperties { up = first; down = FocusRequester.Cancel },
                ) { state ->
                    LogActionButton(stringResource(R.string.cc_upload_log_again), state.focused)
                }
            }
        }
        }
    }
}

/** Phone personalization and post-failure AI help deliberately use separate routes. */
@Composable
private fun SetupPage(vm: HomeViewModel, takeFocus: Boolean, ai: Boolean = false) {
    val context = LocalContext.current
    val qrFocus = remember { FocusRequester() }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    var address by remember { mutableStateOf<String?>(null) }
    var qrPlaceholder by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ai, takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        // 新码算出来之前，屏幕上不能留着上一次的旧码：扫了会连到旧端口/旧会话。
        qr = null
        address = null
        qrPlaceholder = context.getString(R.string.cc_phone_qr_loading)
        address = if (ai) {
            android.net.Uri.parse("https://abai569.github.io/chenglong-setup/setup.html")
                .buildUpon().encodedFragment("setup=1&tv=${PhoneServer.lanAddress(context).orEmpty()}&v=${BuildConfig.VERSION_NAME.removeSuffix("-guard")}&f=${BuildConfig.FLAVOR}").build().toString()
        } else when (val result = PhoneServer.startResult(context)) {
            is StartResult.Ready -> result.address
            StartResult.NoLanAddress -> {
                qrPlaceholder = context.getString(R.string.cc_phone_qr_no_network)
                null
            }
            StartResult.ServerUnavailable -> {
                qrPlaceholder = context.getString(R.string.cc_phone_qr_server_failed)
                null
            }
        }
        if (address != null) {
            runCatching {
                withContext(Dispatchers.Default) { PhoneServer.qr(address!!).asImageBitmap() }
            }.onSuccess {
                qr = it
                qrPlaceholder = null
            }.onFailure {
                qrPlaceholder = context.getString(R.string.cc_phone_qr_generate_failed)
                app.orchard.tv.system.DiagLog.trace("control center: qr failed, $it")
            }
        }
    }
    BackHandler(enabled = takeFocus) { vm.overlay = Overlay.ControlCenter(if (ai) CcPage.SetHome else CcPage.Main) }
    if (!ai) {
        // 顶部与其他页一致的返回行；首焦点给返回行，往下才到二维码。
        val first = remember { FocusRequester() }
        LaunchedEffect(takeFocus) { if (takeFocus) { withFrameNanos { }; runCatching { first.requestFocus() } } }
        Column {
            MenuRow(Glyph.ChevronLeft, stringResource(R.string.cc_phone_setup),
                focusRequester = first,
                upRequester = FocusRequester.Cancel,
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) })
            QrPageContent(
                address = address?.removePrefix("http://")?.removeSuffix("/"),
                hint = stringResource(R.string.cc_phone_local_hint),
            ) {
                MaskedQr(
                    qr = qr,
                    size = 200.dp,
                    focusRequester = qrFocus,
                    placeholder = qrPlaceholder,
                )
            }
        }
    } else {
        // 这页也得自己拿焦点：以前只有返回行、没给 requester，进页面焦点留在上一页
        //（那个页已经不可见），按方向键一点反应都没有——只有这一页漏了。
        val aiFirst = remember { FocusRequester() }
        LaunchedEffect(takeFocus) {
            if (!takeFocus) return@LaunchedEffect
            withFrameNanos { }
            runCatching { aiFirst.requestFocus() }
        }
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            MenuRow(Glyph.ChevronLeft, stringResource(R.string.cc_ai_help),
                focusRequester = aiFirst,
                upRequester = FocusRequester.Cancel,
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.SetHome) })
            BasicText(stringResource(R.string.cc_ai_help_hint), style = Type.Caption, modifier = Modifier.padding(vertical = 8.dp))
            MaskedQr(qr = qr, size = 196.dp, corner = 10.dp)
            Spacer(Modifier.height(8.dp))
            BasicText(address ?: stringResource(R.string.net_offline),
                style = Type.Caption.copy(color = Palette.Label), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DonatePage(vm: HomeViewModel, takeFocus: Boolean) {
    val first = remember { FocusRequester() }
    LaunchedEffect(takeFocus) { if (takeFocus) { withFrameNanos { }; runCatching { first.requestFocus() } } }
    androidx.activity.compose.BackHandler(enabled = takeFocus) { vm.overlay = Overlay.ControlCenter(CcPage.Main) }
    Column {
        MenuRow(Glyph.ChevronLeft, stringResource(R.string.donate_title),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            downRequester = FocusRequester.Cancel,
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) })
        // 两个收款码左右并排，各自下面跟标题和扫码说明；图片自带白边，不再加 padding。
        // 面板内容区 414dp（450 - 18*2），两列间距 8dp → 每列 200dp。
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PayQrColumn(
                drawable = R.drawable.alipay_qr,
                title = stringResource(R.string.donate_alipay),
                hint = stringResource(R.string.donate_alipay_hint),
            )
            PayQrColumn(
                drawable = R.drawable.wechatpay_qr,
                title = stringResource(R.string.donate_wechat),
                hint = stringResource(R.string.donate_wechat_hint),
            )
        }
        Spacer(Modifier.height(14.dp))
        BasicText(
            stringResource(R.string.donate_line1) + " " + stringResource(R.string.donate_line2),
            style = Type.Caption.copy(color = Palette.Label, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3,
        )
    }
}

@Composable
private fun RowScope.PayQrColumn(
    drawable: Int,
    title: String,
    hint: String,
) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painter = painterResource(drawable),
            contentDescription = title,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White),
        )
        Spacer(Modifier.height(10.dp))
        BasicText(title, style = Type.Body.copy(color = Color.White), maxLines = 1)
        Spacer(Modifier.height(3.dp))
        BasicText(hint, style = Type.Caption.copy(color = Palette.SecondaryLabel), maxLines = 1)
    }
}

@Composable
private fun BrightnessPage(vm: HomeViewModel, takeFocus: Boolean) {
    val first = remember { FocusRequester() }
    val slider = remember { FocusRequester() }
    LaunchedEffect(takeFocus) { if (takeFocus) { withFrameNanos { }; first.requestFocus() } }
    Column {
        MenuRow(Glyph.ChevronLeft, stringResource(R.string.cc_brightness), focusRequester = first,
        upRequester = FocusRequester.Cancel,
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) })
        BrightnessRow(vm, slider) { up = first; down = first }
    }
}

/** A round Control Center button: frosted at rest, white when focused. */
@Composable
private fun RoundButton(
    glyph: Glyph,
    label: String,
    focusRequester: FocusRequester? = null,
    /** 聚焦时回调：控制中心用它记住主层最后停在哪一格（见 [HomeViewModel.ccFocusMemo]）。 */
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Pressable(onClick = onClick, focusRequester = focusRequester, focusedScale = 1.1f,
        modifier = Modifier.slidingLensTarget(29.dp)) { state ->
        if (onFocused != null) LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
            Box(Modifier.size(58.dp).ccBrick(29.dp, state.focused), contentAlignment = Alignment.Center) {
                GlyphIcon(glyph, if (state.focused) Color.White else Palette.Label, 24.dp)
            }
            Spacer(Modifier.height(8.dp))
            BasicText(
                label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = Type.Caption.copy(color = if (state.focused) Palette.Label else Palette.SecondaryLabel, textAlign = TextAlign.Center),
            )
        }
    }
}

/**
 * A Control Center slider: focus it, then Left and Right change the level, OK does [onClick].
 * Shared by volume and brightness so both feel identical. On a touch screen a tap does [onClick]
 * and a sideways drag steps the level, [steps] steps across the width of the row.
 */
@Composable
private fun SliderRow(
    label: String,
    level: Float,
    value: String,
    steps: Int,
    onStep: (Int) -> Unit,
    onClick: () -> Unit,
    requester: FocusRequester,
    navigation: FocusProperties.() -> Unit,
    onFocused: () -> Unit,
) {
    // Each step ticks, as focus does; a step past either end bumps instead. Read through state:
    // the drag handler below is made once and outlives this composition's values.
    val atLevel by rememberUpdatedState(level)
    val doStep by rememberUpdatedState(onStep)
    val step = { by: Int ->
        if ((by > 0 && atLevel >= 0.999f) || (by < 0 && atLevel <= 0.001f)) Sounds.limit() else Sounds.step()
        doStep(by)
    }
    val stepCount by rememberUpdatedState(steps.coerceAtLeast(1))
    Pressable(
        onClick = onClick,
        focusRequester = requester,
        focusedScale = 1.03f,
        modifier = Modifier.fillMaxWidth().focusProperties(navigation)
            .slidingLensTarget(16.dp),
        onKey = { event ->
            val direction = when (event.nativeKeyEvent.keyCode) {
                NativeKeyEvent.KEYCODE_DPAD_LEFT -> -1
                NativeKeyEvent.KEYCODE_DPAD_RIGHT -> 1
                else -> 0
            }
            if (direction == 0) false else {
                if (event.type == KeyEventType.KeyDown) step(direction)
                true
            }
        },
    ) { state ->
        LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        val fg = if (state.focused) Color.White else Palette.Label
        val fraction by animateFloatAsState(level, spring(dampingRatio = 1f, stiffness = 700f), label = "slider-level")
        Row(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    // The level only moves in the steps the system takes, so the drag is counted
                    // out in steps rather than set to an exact point.
                    var travelled = 0f
                    detectHorizontalDragGestures(onDragStart = { travelled = 0f }) { change, dx ->
                        change.consume()
                        travelled += dx
                        val pitch = size.width.toFloat() / stepCount
                        while (travelled >= pitch) { step(1); travelled -= pitch }
                        while (travelled <= -pitch) { step(-1); travelled += pitch }
                    }
                }
                .ccBrick(16.dp, state.focused).height(34.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BasicText(label, style = Type.Headline.copy(color = fg, fontSize = 14.sp), maxLines = 1)
            Canvas(Modifier.weight(1f).height(6.dp)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(fg.copy(alpha = 0.2f), cornerRadius = r)
                drawRoundRect(fg, size = Size(size.width * fraction, size.height), cornerRadius = r)
            }
            BasicText(
                value,
                style = Type.Headline.copy(color = fg, textAlign = TextAlign.End),
                modifier = Modifier.widthIn(min = 28.dp),
            )
        }
    }
}

@Composable
private fun BrightnessRow(vm: HomeViewModel, requester: FocusRequester, navigation: FocusProperties.() -> Unit) {
    val context = LocalContext.current
    val level = vm.brightness
    if (level == null) {
        MenuRow(Glyph.Sun, stringResource(R.string.cc_brightness), onClick = {
            vm.overlay = Overlay.None
            SystemProbe.openPictureSettings(context)
        }, trailing = stringResource(R.string.cc_brightness_in_settings) + " ›",
            focusRequester = requester, modifier = Modifier.focusProperties(navigation),
            onFocused = { vm.ccFocusMemo[MEMO_MAIN] = "brightness" })
    } else {
        SliderRow(
            label = stringResource(R.string.cc_brightness),
            level = level,
            value = "${Math.round(level * 100)}%",
            // Brightness.adjust moves 5% a step, and stops at 1%.
            steps = 20,
            onStep = vm::adjustBrightness,
            onClick = { vm.overlay = Overlay.None; SystemProbe.openPictureSettings(context) },
            requester = requester,
            navigation = navigation,
            onFocused = { vm.ccFocusMemo[MEMO_MAIN] = "brightness" },
        )
    }
}

@Composable
private fun InputsPage(vm: HomeViewModel, takeFocus: Boolean, onOpen: (android.content.Intent) -> Unit) {
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("back")
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_INPUTS, { key -> req(key) }, first, has = { reqs.containsKey(it) })
    }
    Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.cc_inputs),
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) },
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            onFocused = { vm.ccFocusMemo[MEMO_INPUTS] = "back" },
        )
        Spacer(Modifier.height(8.dp))
        if (vm.sources.isEmpty()) {
            BasicText(stringResource(R.string.cc_no_inputs), style = Type.Callout, modifier = Modifier.padding(14.dp))
        }
        val connected = stringResource(R.string.input_connected)
        vm.sources.forEachIndexed { i, source ->
            MenuRow(
                glyph = when (source.kind) {
                    SourceKind.Hdmi, SourceKind.DisplayPort -> Glyph.Hdmi
                    SourceKind.Tuner -> Glyph.Antenna
                    SourceKind.Av -> Glyph.Av
                    SourceKind.Usb -> Glyph.Usb
                    SourceKind.Other -> Glyph.Input
                },
                text = source.label,
                // What the owner named the input on its tile, else what HDMI-CEC reports.
                trailing = SourceLooks.of(source.id)?.let { it.name ?: it.device?.let { d -> stringResource(d.label) } }
                    ?: source.deviceName ?: if (source.connected) connected else null,
                focusRequester = req("source$i"),
                onFocused = { vm.ccFocusMemo[MEMO_INPUTS] = "source$i" },
                onClick = { onOpen(source.intent) },
            )
        }
        // Switching is this page's one job; what Aerial does with the inputs is a page further in.
        if (vm.sources.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            MenuRow(
                Glyph.Gear,
                stringResource(R.string.cc_inputs_settings),
                onClick = { vm.overlay = Overlay.ControlCenter(CcPage.InputSettings) },
                focusRequester = req("inputsettings"),
                onFocused = { vm.ccFocusMemo[MEMO_INPUTS] = "inputsettings" },
            )
        }
    }
}

/**
 * What Aerial does with the inputs: which ones are tiles on Home (any number) and which one the
 * TV starts on (one, or none). Kept apart from the list that switches inputs.
 */
@Composable
private fun InputSettingsPage(vm: HomeViewModel, takeFocus: Boolean) {
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("back")
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_INPUT_SETTINGS, { key -> req(key) }, first, has = { reqs.containsKey(it) })
    }
    fun name(source: app.orchard.tv.system.TvSource) = source.deviceName?.let { "${source.label} · $it" } ?: source.label
    Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.cc_inputs_settings),
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Inputs) },
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            onFocused = { vm.ccFocusMemo[MEMO_INPUT_SETTINGS] = "back" },
        )

        Spacer(Modifier.height(10.dp))
        BasicText(stringResource(R.string.cc_inputs_pin), style = Type.Callout, modifier = Modifier.padding(start = 14.dp, bottom = 6.dp))
        vm.sources.forEachIndexed { i, source ->
            val pinned = source.id in AerialSettings.pinnedSources
            ChoiceRow(
                text = name(source),
                selected = pinned,
                focusRequester = req("pin$i"),
                onFocused = { vm.ccFocusMemo[MEMO_INPUT_SETTINGS] = "pin$i" },
                onClick = { vm.setSourcePinned(source, !pinned) },
            )
        }
        BasicText(
            stringResource(R.string.cc_inputs_pin_hint),
            style = Type.Caption,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp),
        )

        Spacer(Modifier.height(18.dp))
        BasicText(stringResource(R.string.cc_inputs_boot), style = Type.Callout, modifier = Modifier.padding(start = 14.dp, bottom = 6.dp))
        ChoiceRow(
            text = stringResource(R.string.cc_inputs_boot_none),
            selected = !AerialSettings.hasBootTarget,
            focusRequester = req("bootnone"),
            onFocused = { vm.ccFocusMemo[MEMO_INPUT_SETTINGS] = "bootnone" },
            onClick = { vm.chooseBootTarget() },
        )
        // An app is chosen from its tile's menu; here it only shows, and "nothing" clears it.
        AerialSettings.bootApp?.let { pkg ->
            ChoiceRow(
                text = vm.entry(pkg)?.label ?: pkg,
                selected = true,
                focusRequester = null,
                onClick = {},
                // 纯展示：不让它接焦点（以前焦点能停上来，按 OK 没反应）。
                enabled = false,
            )
        }
        vm.sources.forEachIndexed { i, source ->
            ChoiceRow(
                text = name(source),
                selected = source.id == AerialSettings.bootSource,
                focusRequester = req("bootsrc$i"),
                onFocused = { vm.ccFocusMemo[MEMO_INPUT_SETTINGS] = "bootsrc$i" },
                onClick = { vm.chooseBootTarget(sourceId = source.id) },
            )
        }
        BasicText(
            stringResource(R.string.cc_inputs_boot_hint),
            style = Type.Caption,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp),
        )
    }
}

/** A row in a list of choices: the chosen one carries a check, as in tvOS settings. */
@Composable
private fun ChoiceRow(
    text: String,
    selected: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    onFocused: (() -> Unit)? = null,
    /** 纯展示的行：不给焦点（以前它能停住，按 OK 又什么都不做，像坏了）。 */
    enabled: Boolean = true,
) {
    Pressable(onClick = onClick, focusRequester = focusRequester, focusedScale = 1.03f, enabled = enabled,
        modifier = Modifier.fillMaxWidth().slidingLensTarget(36.dp)) { state ->
        if (onFocused != null) LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        // 跟面板里其它行同一套液态焦点：白 0.08 填充 + 1.5dp 白 0.55 描边，文字焦点变白。
        val bg by animateColorAsState(if (state.focused) Color.White.copy(alpha = 0.08f) else Color.Transparent, tween(140, easing = Motion.EaseOut), label = "choice-bg")
        val edge by animateFloatAsState(if (state.focused) 1f else 0f, tween(140, easing = Motion.EaseOut), label = "choice-edge")
        val fg = if (state.focused) Color.White else Palette.Label
        val choiceRing = if (AerialSettings.focusStyle == FocusStyle.LiquidLens) 0f else 1f
        Row(
            Modifier.fillMaxWidth()
                .smoothBorder(1.5.dp, Color.White.copy(alpha = 0.55f * edge * choiceRing), 8.dp)
                .clip(RoundedCornerShape(8.dp)).background(bg).height(36.dp)
                .padding(start = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(text, style = Type.Body.copy(color = fg), modifier = Modifier.weight(1f))
            if (selected) GlyphIcon(Glyph.Check, fg, 16.dp)
        }
    }
}

/** The Activity behind a composable context, for intents that need one. */
private fun android.content.Context.findActivity(): android.app.Activity? =
    generateSequence(this) { (it as? android.content.ContextWrapper)?.baseContext }
        .firstOrNull { it is android.app.Activity } as? android.app.Activity

/**
 * 设为默认桌面：先在自己的面板里解释清楚，再交给系统。
 * Android 10+ 的系统角色弹窗是系统画的，样式改不了，能做的是让用户点之前知道会发生什么。
 */
@Composable
private fun SetHomePage(vm: HomeViewModel, takeFocus: Boolean) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    // 焦点记忆：这一页的四行各自登记，重开页面回到上次那一行
    // （以前只有返回行有 requester，每次进来都回第一行）。
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val autoReq = req("auto")
    // 「下载应用管家」常显，焦点夹在自动配置和扫码之间。
    val managerReq = req("manager")
    val aiReq = req("ai")
    val refreshReq = req("refresh")
    val restoreReq = req("restore")
    // 原桌面这些信息要问系统（包管理器）再读一次盘：别在组合阶段做，进页面时再读。
    var loaded by remember { mutableStateOf<app.orchard.tv.system.HomeConfiguration.State?>(null) }
    val state = loaded ?: app.orchard.tv.system.HomeConfiguration.State(
        home = null, guardEnabled = false, guardRunning = false, original = null, restoring = false,
    )
    var failure by remember { mutableStateOf<String?>(null) }
    var configuring by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }
    // 标准版：本机 ADB 跑完后还要把系统的「默认桌面」页拉起来（设为默认桌面这一步
    // 只能用户在系统页里点）。standard 时才用得上。
    var pendingHomePicker by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<app.orchard.tv.system.LocalGuardAdb.Progress?>(null) }
    var detecting by remember { mutableStateOf(false) }
    var detectionResult by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun refresh(showFeedback: Boolean = false) {
        if (showFeedback) {
            detecting = true
            detectionResult = R.string.home_config_detecting
            failure = null
            withFrameNanos { }
        }
        runCatching { withContext(Dispatchers.Default) { app.orchard.tv.system.HomeConfiguration.read(context) } }
            .onSuccess {
                loaded = it
                if (showFeedback) detectionResult = R.string.home_config_detected
            }
            .onFailure {
                failure = it.message ?: it.javaClass.simpleName
                if (showFeedback) detectionResult = R.string.home_config_detect_failed
            }
        if (showFeedback) detecting = false
    }
    fun open(target: android.content.Intent?) {
        if (target == null) {
            failure = context.getString(R.string.home_config_no_settings)
            return
        }
        runCatching { context.startActivity(target) }.onFailure { failure = it.toString() }
    }
    LaunchedEffect(takeFocus) {
        if (takeFocus) {
            // 上一次的失败信息/检测结果不要一直挂在页面上（还没挂上就清掉）。
            failure = null
            detectionResult = null
            attempted = false
            loaded = app.orchard.tv.system.HomeConfiguration.rememberOriginal(context)
            withFrameNanos { }
            restoreFocus(vm, MEMO_SET_HOME, ::req, first, has = { reqs.containsKey(it) })
        }
    }
    // Poll while visible, including after returning from system permission screens.
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        while (true) { refresh(); kotlinx.coroutines.delay(1500) }
    }
    // 配置由应用级执行器跑，页面只订阅进度：返回上一级、切页都不会中途掐断配置。
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        // 上一次的失败信息不要一直挂在页面上；还在跑就保留。
        app.orchard.tv.system.GuardConfigExecutor.clear()
        app.orchard.tv.system.GuardConfigExecutor.progress.collect { next -> progress = next }
    }
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        app.orchard.tv.system.GuardConfigExecutor.running.collect { running ->
            configuring = running
            if (!running) {
                // progress 是另一条 collect 送过来的，两条协程谁先到不保证；这里不能拿
                // progress != null 当「这轮跑完了」的判据，否则会漏掉收尾。
                refresh()
                // 标准版：本机 ADB 这一轮跑完（成不成都算），接着把系统的默认桌面对话框
                // 拉起来——只有用户在那个系统页里点一下，橙龙TV 才真的成了默认桌面。
                // 守护开着时别把刚拉起的系统页顶掉，所以先压住接管一小会儿。
                if (pendingHomePicker) {
                    pendingHomePicker = false
                    app.orchard.tv.guard.HomeGuardService.suppressTakeover(20_000)
                    open(SystemProbe.homePageIntent(context) ?: SystemProbe.homeRoleIntent(context))
                }
            }
        }
    }
    Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
        MenuRow(Glyph.ChevronLeft, stringResource(R.string.cc_desktop_config),
            focusRequester = first, upRequester = FocusRequester.Cancel, downRequester = autoReq,
            onFocused = { vm.ccFocusMemo[MEMO_SET_HOME] = "back" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) })
        val ownHome = state.home?.startsWith(context.packageName + "/") == true
        val restored = state.restoring && state.original != null && state.home == state.original && !state.guardEnabled && !state.guardRunning
        // 桌面显示成「名字（包名/服务名）」；名字读不到就用组件串本身。
        fun describe(component: String?): String {
            if (component.isNullOrBlank()) return context.getString(R.string.home_config_no_home)
            val pkg = component.substringBefore('/')
            val label = runCatching {
                context.packageManager.getApplicationInfo(pkg, 0).loadLabel(context.packageManager).toString()
            }.getOrNull()
            return if (label.isNullOrBlank() || label == pkg) component else "$label（$component）"
        }
        // 总状态放最上面：权限全绿不等于生效。重启或关掉守护之后权限会丢，
        // 所以按「无障碍开着 + 服务在跑 + 体检无缺失」一起判，别让人看着绿灯就以为好了。
        val guardReady = state.guardEnabled && state.guardRunning &&
            state.checks.isNotEmpty() && state.checks.none { it.ok == false }
        BasicText(
            stringResource(if (guardReady) R.string.home_state_ready else R.string.home_state_not_ready),
            style = Type.Caption.copy(color = if (guardReady) Palette.Green else Palette.Red),
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
        )
        // 桌面这行说实话：standard 接管了才是自己的；G 版不声明 HOME 是设计如此，
        // 不是「没接管」——用单独的文案和绿色，别让人误会上面的「守护已生效」是假的。
        val isGuardFlavor = BuildConfig.FLAVOR == "guard"
        BasicText(
            stringResource(
                when {
                    ownHome -> R.string.home_state_desktop_ours
                    isGuardFlavor -> R.string.home_state_desktop_guard
                    else -> R.string.home_state_desktop_foreign
                },
                describe(state.home),
            ),
            style = Type.Caption.copy(color = if (ownHome || isGuardFlavor) Palette.Green else Palette.Orange),
        )
        Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(stringResource(R.string.home_state_guard_label), style = Type.Caption.copy(color = Palette.Label))
            BasicText(
                stringResource(if (state.guardEnabled) R.string.guard_state_on else R.string.guard_state_off),
                style = Type.Caption.copy(color = if (state.guardEnabled) Palette.Green else Palette.Red),
            )
            Spacer(Modifier.width(14.dp))
            BasicText(stringResource(R.string.home_state_service_label), style = Type.Caption.copy(color = Palette.Label))
            BasicText(
                stringResource(if (state.guardRunning) R.string.service_state_registered else R.string.service_state_unregistered),
                style = Type.Caption.copy(color = if (state.guardRunning) Palette.Green else Palette.Red),
            )
        }
        // 原桌面跟当前桌面一样时不重复说：两行同样的字只会让人以为没生效。
        if (!state.original.isNullOrBlank() && state.original != state.home) {
            BasicText(
                stringResource(R.string.home_state_original, describe(state.original)),
                style = Type.Caption.copy(color = Palette.Label),
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
            )
        } else {
            Spacer(Modifier.height(4.dp))
        }
        // 守护体检：逐项授权状态。上面那行「无障碍服务」已经说过无障碍了，这里不再重复列它。
        // null 是固件不支持（如非 TCL 的自启动 op），不算缺失；缺失项由「自动开启桌面守护」
        // 通过电视本机 ADB 一次补齐（app/src/main/java/app/orchard/tv/system/LocalGuardAdb.kt）。
        if (state.checks.isNotEmpty()) {
            // 小标题把「权限齐了」和「守护成了」分开，别让人把绿灯当成功。
            BasicText(
                stringResource(R.string.home_check_title),
                style = Type.Caption.copy(color = Palette.Label),
                modifier = Modifier.padding(bottom = 2.dp),
            )
            state.checks.forEach { check ->
                Row(Modifier.padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        stringResource(when (check.id) {
                            "secure" -> R.string.home_check_secure
                            "listener" -> R.string.home_check_listener
                            "usage" -> R.string.home_check_usage
                            "overlay" -> R.string.home_check_overlay
                            else -> R.string.home_check_autostart
                        }),
                        style = Type.Caption.copy(color = Palette.Label),
                    )
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        stringResource(when (check.ok) {
                            true -> R.string.home_check_ok
                            false -> R.string.home_check_missing
                            null -> R.string.home_check_na
                        }),
                        style = Type.Caption.copy(color = when (check.ok) {
                            true -> Palette.Green
                            false -> Palette.Red
                            null -> Palette.Label
                        }),
                    )
                }
            }
            if (state.checks.any { it.ok == false }) {
                BasicText(
                    stringResource(R.string.home_check_hint),
                    style = Type.Caption.copy(color = Palette.Orange),
                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                )
                // 授权窗拉不起来的两级引导：粉丝实测，装「应用管家」能把 TCL 的弹窗勾出来。
                BasicText(
                    stringResource(R.string.home_check_hint_restart),
                    style = Type.Caption.copy(color = Palette.Label),
                    modifier = Modifier.padding(bottom = 2.dp),
                )
                BasicText(
                    stringResource(R.string.home_check_hint_manager),
                    style = Type.Caption.copy(color = Palette.Label),
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            } else Spacer(Modifier.height(4.dp))
        }
        if (restored) BasicText(
            stringResource(R.string.home_config_restored),
            style = Type.Caption.copy(color = Palette.Label),
        )
        progress?.let { p ->
            BasicText(stringResource(when (p.stage) {
                app.orchard.tv.system.LocalGuardAdb.Stage.Connecting -> R.string.guard_adb_connecting
                app.orchard.tv.system.LocalGuardAdb.Stage.WaitingPermission -> R.string.guard_adb_waiting
                app.orchard.tv.system.LocalGuardAdb.Stage.Enabling -> R.string.guard_adb_enabling
                app.orchard.tv.system.LocalGuardAdb.Stage.EnabledUnbound -> R.string.guard_adb_unbound
                app.orchard.tv.system.LocalGuardAdb.Stage.Bound -> R.string.guard_adb_bound
                app.orchard.tv.system.LocalGuardAdb.Stage.PermissionIncomplete -> R.string.guard_adb_incomplete
                app.orchard.tv.system.LocalGuardAdb.Stage.ConnectionFailed -> R.string.guard_adb_connection_failed
                app.orchard.tv.system.LocalGuardAdb.Stage.Failed -> R.string.guard_adb_failed
            }) + if (p.detail.isEmpty()) "" else "\n" + p.detail,
                style = if (p.stage == app.orchard.tv.system.LocalGuardAdb.Stage.EnabledUnbound)
                    Type.Caption.copy(color = Palette.Orange) else Type.Caption,
            )
        }
        detectionResult?.let { BasicText(stringResource(it), style = Type.Caption.copy(color = if (it == R.string.home_config_detect_failed) Palette.Red else Palette.Label)) }
        failure?.let { BasicText(it, style = Type.Caption.copy(color = Palette.Red)) }
        MenuRow(Glyph.Check, stringResource(R.string.home_config_auto),
            focusRequester = autoReq, upRequester = first,
            downRequester = managerReq,
            onFocused = { vm.ccFocusMemo[MEMO_SET_HOME] = "auto" },
            onClick = {
            val waitingPermission = progress?.stage == app.orchard.tv.system.LocalGuardAdb.Stage.WaitingPermission
            if (configuring && waitingPermission) {
                // 上一轮的授权弹窗被关掉了：掐掉旧握手重新要一次，不能因为“正在配置”就让按钮没反应。
                attempted = true
                failure = null
                app.orchard.tv.system.GuardConfigExecutor.restart(context)
            } else if (!configuring) {
                attempted = true
                failure = null
                // 已经配好就别再连本机 ADB：TCL 上那张授权弹窗根本不会出现（adbd 请求了，
                // 系统把它拉起后 0.1 秒就收掉，之后干脆不拉起），一连接就会一直挂在
                // “等待电视授权”，用户看到的就是“明明配好了还在等授权”。
                // 只看守护本身：HOME 会被固件自己改回原桌面（TCL 就是这样），拿它当判据会让
                // 已经配好的电视又去连本机 ADB、再弹一次授权窗。
                //
                // 但体检项有缺失时必须还能再跑一次：守护在跑不等于授权都齐了（用量统计、
                // 通知监听这些是自愈能力，缺了守护照样会被强杀后回不来）。这时再走一遍本机
                // ADB 把缺的补上——授权窗弹不出来最多等 10 秒就超时，不会一直挂着。
                val ready = state.guardEnabled && state.guardRunning
                val missing = state.checks.any { it.ok == false }
                // 标准版还差「设为默认桌面」这一步（它是有 HOME filter 的真桌面）；
                // G 版没有这个身份，永远不需要。
                val needHomePicker = BuildConfig.FLAVOR == "standard" && !ownHome
                if (ready && !missing) {
                    progress = null
                    detectionResult = R.string.guard_adb_already_ready
                    scope.launch { refresh() }
                    // 授权都齐了、只差默认桌面：直接拉起系统的默认桌面对话框。
                    if (needHomePicker) {
                        open(SystemProbe.homePageIntent(context) ?: SystemProbe.homeRoleIntent(context))
                    }
                } else {
                    app.orchard.tv.system.HomeConfiguration.begin(context, false)
                    scope.launch { refresh() }
                    // 标准版也走本机 ADB：它同样需要 appops（用量统计/悬浮窗/自启动）、
                    // 通知监听和 WRITE_SECURE_SETTINGS，缺一项就少一条自愈路径。
                    // 跑完之后（不论成败）把系统的默认桌面对话框拉起来，让用户把橙龙TV 选为默认桌面。
                    pendingHomePicker = needHomePicker
                    configuring = true
                    app.orchard.tv.system.GuardConfigExecutor.start(context)
                }
            }
        })
        // 「下载应用管家」常显在弹窗底部：不再只在体检缺失时出现，用户随时能下。
        // 直接下，不跳浏览器：电视上不一定有浏览器，下完交给系统安装器。
        MenuRow(
            Glyph.Download,
            if (app.orchard.tv.system.AppManagerPack.busy) {
                stringResource(
                    R.string.guard_manager_downloading,
                    app.orchard.tv.system.AppManagerPack.progress,
                    app.orchard.tv.system.AppManagerPack.channel.ifBlank { "网络" },
                )
            } else {
                stringResource(R.string.guard_manager_download)
            },
            focusRequester = managerReq,
            upRequester = autoReq,
            downRequester = aiReq,
            onFocused = { vm.ccFocusMemo[MEMO_SET_HOME] = "manager" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.CloudDownload) },
        )
        app.orchard.tv.system.AppManagerPack.error?.let { why ->
            BasicText(why, style = Type.Caption.copy(color = Palette.Red))
        }
        BasicText(
            stringResource(R.string.guard_manager_fallback),
            style = Type.Caption.copy(color = Palette.Label),
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
        )
        // 扫码用电脑 AI 协助：随时都能扫，不再只在失败之后才出现。
        MenuRow(Glyph.Check, stringResource(R.string.cc_ai_help),
            focusRequester = aiReq,
            upRequester = managerReq,
            downRequester = refreshReq,
            onFocused = { vm.ccFocusMemo[MEMO_SET_HOME] = "ai" },
            onClick = {
                vm.overlay = Overlay.ControlCenter(CcPage.AiSetup)
            })
        MenuRow(Glyph.Check, stringResource(R.string.home_config_refresh),
            focusRequester = refreshReq, upRequester = aiReq, downRequester = restoreReq,
            onFocused = { vm.ccFocusMemo[MEMO_SET_HOME] = "refresh" },
            onClick = { scope.launch { refresh(showFeedback = true) } })
        MenuRow(Glyph.Power, stringResource(R.string.home_config_restore),
            focusRequester = restoreReq, upRequester = refreshReq,
            onFocused = { vm.ccFocusMemo[MEMO_SET_HOME] = "restore" },
            onClick = {
            failure = null
            detectionResult = null
            app.orchard.tv.system.HomeConfiguration.begin(context, true)
            val before = runCatching { app.orchard.tv.system.HomeConfiguration.read(context) }.getOrNull()
            // 守护开着的时候不能只提示“先关闭守护”：守护会把刚拉起的系统页顶掉，
            // 用户看到的就是“点了没反应”。这里直接关守护（WRITE_SECURE_SETTINGS 已授予），
            // 关掉后再拉系统默认桌面选择器；跳系统页期间守护不抢前台。
            val closed = if (before != null && (before.guardEnabled || before.guardRunning)) {
                runCatching { app.orchard.tv.guard.GuardSetup.disableGuard(context) }.getOrDefault(false)
            } else true
            if (before == null) {
                failure = context.getString(R.string.home_config_detect_failed)
            } else if (!closed) {
                failure = context.getString(R.string.home_config_guard_disable_failed)
                open(SystemProbe.guardSettingsIntent(context))
            } else {
                app.orchard.tv.guard.HomeGuardService.suppressTakeover(20_000)
                open(SystemProbe.homePageIntent(context) ?: SystemProbe.homeRoleIntent(context))
                failure = when {
                    before.original == null -> context.getString(R.string.home_config_no_original)
                    else -> context.getString(R.string.home_config_restore_pending)
                }
            }
            scope.launch { refresh() }
        })
    }
}

/**
 * 中国移动云盘扫码下载「应用管家」：电视上画二维码，手机云盘 App 扫码确认，
 * 拿到登录态后自动取直链、下载、交给系统安装器。复用控制中心现有的玻璃面板/焦点机制。
 */
@Composable
private fun CloudDownloadPage(vm: HomeViewModel, takeFocus: Boolean) {
    val context = LocalContext.current
    val backReq = remember { FocusRequester() }
    val qrFocus = remember { FocusRequester() }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    val phase = app.orchard.tv.system.McloudDownloader.phase
    val message = app.orchard.tv.system.McloudDownloader.message
    val progress = app.orchard.tv.system.McloudDownloader.progress
    val qrContent = app.orchard.tv.system.McloudDownloader.qrContent

    BackHandler(enabled = takeFocus) { vm.overlay = Overlay.ControlCenter(CcPage.SetHome) }
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        runCatching { backReq.requestFocus() }
    }
    // 进页面就启动扫码；二维码内容就绪后画出来；离开页面就取消轮询。
    LaunchedEffect(takeFocus) {
        if (takeFocus) app.orchard.tv.system.McloudDownloader.start(context)
    }
    LaunchedEffect(qrContent) {
        qr = qrContent?.let { url -> withContext(Dispatchers.Default) { PhoneServer.qr(url).asImageBitmap() } }
    }
    DisposableEffect(Unit) {
        onDispose { app.orchard.tv.system.McloudDownloader.cancel() }
    }

    Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        MenuRow(Glyph.ChevronLeft, stringResource(R.string.cloud_dl_title),
            focusRequester = backReq,
            upRequester = FocusRequester.Cancel,
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.SetHome) })
        Spacer(Modifier.height(6.dp))
        val hint = when (phase) {
            app.orchard.tv.system.McloudDownloader.Phase.WAITING_SCAN,
            app.orchard.tv.system.McloudDownloader.Phase.SCANNED,
            app.orchard.tv.system.McloudDownloader.Phase.CREATING_QR -> message
            app.orchard.tv.system.McloudDownloader.Phase.DOWNLOADING ->
                stringResource(R.string.cloud_dl_downloading, progress.coerceAtLeast(0))
            app.orchard.tv.system.McloudDownloader.Phase.GETTING_LINK,
            app.orchard.tv.system.McloudDownloader.Phase.LOGGING_IN -> message
            app.orchard.tv.system.McloudDownloader.Phase.SUCCESS -> message
            app.orchard.tv.system.McloudDownloader.Phase.ERROR -> message
            else -> stringResource(R.string.cloud_dl_hint)
        }
        if (phase == app.orchard.tv.system.McloudDownloader.Phase.DOWNLOADING) {
            Spacer(Modifier.height(56.dp))
            BasicText(stringResource(R.string.cloud_dl_downloading, progress.coerceAtLeast(0)),
                style = Type.Title, modifier = Modifier.padding(20.dp))
            Spacer(Modifier.height(8.dp))
            Canvas(Modifier.fillMaxWidth().padding(horizontal = 48.dp).height(6.dp)) {
                val r = CornerRadius(size.height / 2)
                val fg = Palette.Orange
                drawRoundRect(fg.copy(alpha = 0.2f), cornerRadius = r)
                drawRoundRect(fg, size = Size(size.width * (progress.coerceAtLeast(0) / 100f).coerceIn(0f, 1f), size.height), cornerRadius = r)
            }
        } else {
            QrPageContent(hint = hint) {
                if (qr != null) {
                    MaskedQr(qr = qr, size = 196.dp, corner = 10.dp, focusRequester = qrFocus)
                } else {
                    BasicText(stringResource(R.string.cloud_dl_preparing), style = Type.Caption)
                }
            }
        }
    }
}
