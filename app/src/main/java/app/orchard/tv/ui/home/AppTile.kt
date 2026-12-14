package app.orchard.tv.ui.home

import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.apps.TileArt
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.system.Sounds
import app.orchard.tv.ui.components.isSelect
import app.orchard.tv.ui.components.baked
import app.orchard.tv.ui.components.frozen
import app.orchard.tv.ui.components.smoothMask
import app.orchard.tv.ui.components.smoothRectPath
import app.orchard.tv.system.DiagLog
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.ui.components.DiagLayers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt

// D-pad remotes give no tilt to follow, so the lift itself has to read from across the room.
private const val FOCUSED_SCALE = 1.10f

/** 焦点框由 HomeScreen 统一画时（滑动的那一只）要乘的倍率。 */
internal const val FOCUS_ZOOM = FOCUSED_SCALE
private const val PRESSED_SCALE = 1.05f

/**
 * A tile's rest bounds grown about their middle to its size when focused: where the launch
 * animation starts, since the focused tile is what the viewer sees.
 */
fun Rect.asFocusedTile(): Rect {
    val dx = width * (FOCUSED_SCALE - 1f) / 2f
    val dy = height * (FOCUSED_SCALE - 1f) / 2f
    return Rect(left - dx, top - dy, right + dx, bottom + dy)
}

/** Half a sine wave, so a back-and-forth eases through each turn. */
private val SineEasing = Easing { t -> (1f - cos(PI * t).toFloat()) / 2f }

/** The tiles' corners: the small arc (14dp) or the big one (21dp), as chosen in 桌面设置. */
internal fun appTileCorner(compact: Boolean): Dp = if (compact) 14.dp else 21.dp

/** Read through the state, so a tile redraws and rebakes its face when the arcs change. */
private val Corner: Dp get() = appTileCorner(AerialSettings.compactDockCorners)
private const val RIM_AT_REST = 0.07f

// High-contrast focus frame: a white ring hugging the tile's edge, the way Halo draws it (its 6dp
// is only the grow-in offset, never a visual gap).
private val RingGap = 0.dp
private val ShadowBlur = 8.dp
private val ShadowDrop = 4.dp
private val RingWidth = 3.dp

/**
 * One app on the home screen, drawn the tvOS way: it lifts toward you when focused, a soft light
 * lies across its top edge, its name appears beneath it, and it leans and springs back when you
 * push against the edge of the grid. Adaptive icons keep their two layers, so the logo shifts
 * against its background when the tile leans.
 */
@Composable
fun AppTile(
    app: AppEntry,
    width: Dp,
    height: Dp,
    focusRequester: FocusRequester,
    enabled: Boolean,
    moving: Boolean,
    /** Extra opacity applied inside each drawing layer, without a layer around the whole tile. */
    opacity: () -> Float = { 1f },
    onFocused: () -> Unit,
    onClick: (Rect?) -> Unit,
    onLongPress: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
    /** Last tile of its row: Right stops here instead of finding the status pill above (#211). */
    rowEnd: Boolean = false,
    /** False on the glass plate: the top row shows no names there, as on tvOS 26. */
    showName: Boolean = true,
    /** The name sits on the glass plate, which ends just under it: it does not step down past the focus frame. */
    nameOnPlate: Boolean = false,
    /**
     * 聚焦放大（Dock）：顶部那一行在有的卡被选中时，焦点卡最大、紧邻两张略大，整行随之让位。
     * 由 HomeScreen 算好倍率传进来，和这张卡自己的焦点缩放相乘；不在那一行时恒为 1。
     */
    dockScale: Float = 1f,
    /**
     * 是否自己画焦点框。默认画；当 HomeScreen 用一张会滑动的公共焦点框时传 false，
     * 免得同一格上出现两圈白边（Halo 的焦点框就是在外面画的，见 FocusGlide）。
     */
    focusRing: Boolean = true,
    /** 场景覆盖圆角（小猫钓鱼下小图标用更小圆角）；null 就用桌面设置的值。 */
    cornerOverride: Dp? = null,
) {
    val reduced = LocalReducedMotion.current
    // Capture one outline in composition so layers and draw caches invalidate together.
    val tileCorner = cornerOverride ?: appTileCorner(AerialSettings.compactDockCorners)
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var focused by remember { mutableStateOf(false) }
    // Once per tile: a focused one drawn from its artwork before its face was made (issue #654).
    val rawLogged = remember { booleanArrayOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }
    var longFired by remember { mutableStateOf(false) }
    var menuPressed by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    val longPress by rememberUpdatedState(onLongPress)

    val scale by animateFloatAsState(
        targetValue = when {
            reduced -> 1f
            pressed -> PRESSED_SCALE
            focused || moving -> FOCUSED_SCALE
            else -> 1f
        },
        // Press answers immediately; focus settles on a spring so rapid D-pad presses retarget
        // smoothly. Critically damped, as Android TV's focus zoom (Leanback, Compose for TV) is: an
        // overshoot reads as a wobble on a lit tile and makes the white frame shimmer.
        animationSpec = if (pressed) tween(110, easing = Motion.EaseOut) else spring(dampingRatio = 1f, stiffness = 520f),
        label = "tile-scale",
    )
    val liftState = animateFloatAsState(
        targetValue = if (focused || moving) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "tile-lift",
    )
    val lift by liftState
    // 每格固定白框随高对比度档一起去掉（2026-12-11）：现在两档都由 HomeScreen 的滑行焦点框
    // 负责，这里恒 0，避免同一格画两圈。
    val ringState = animateFloatAsState(
        targetValue = 0f,
        animationSpec = tween(200, easing = Motion.EaseOut),
        label = "tile-ring",
    )
    val ring by ringState
    // The frame comes on quickly with the zoom and goes off faster still, so moving along a row
    // never shows two frames at once. It grows out from the tile's edge to its place.
    val ringInState = animateFloatAsState(
        targetValue = if (focused || moving) 1f else 0f,
        animationSpec = if (focused || moving) spring(dampingRatio = 1f, stiffness = 700f) else spring(dampingRatio = 1f, stiffness = 2400f),
        label = "tile-ring-in",
    )
    val ringIn by ringInState
    // Whether the shadow and the frame are there at all changes once per focus move; the values
    // themselves are read only in the layers and draws below. Read in composition, every frame of
    // the springs recomposed the whole tile and threw away its drawing cache.
    val showShadow by remember { derivedStateOf { liftState.value > 0.01f } }
    val showFrame by remember { derivedStateOf { ringState.value > 0.01f && ringInState.value > 0.01f } }

    // 从 halo/quiet-tv 借来的三项卡片动画（取焦点扫光带、移动时抖动、边缘推倾）按用户要求撤掉：
    // 它们要给每张卡开离屏图层（rotationX/rotationY + cameraDistance）并在焦点变化时让整排重建，
    // 是「切换应用一卡一卡」的直接来源。焦点反馈只保留缩放、抬起和焦点框。

    Box(modifier.size(width, height)) {
        // 户主要求（2026-12-11）：去掉焦点图标上下那圈软阴影。深色图标看不见、浅色图标下缘
        // 又会露出缺一块，很难看。保留下面的代码仅供以后需要时恢复。
        if (false && showShadow && !AerialSettings.lite && DiagLayers.shows("shadow")) {
            // A lifted tile casts a soft shadow below it, as cards do on tvOS. The system's
            // elevation shadow is too faint to read on a TV; this one is baked, so it costs one
            // image draw while a tile is lifted.
            Canvas(
                Modifier
                    .size(width, height)
                    .graphicsLayer {
                        zoom(scale * dockScale)
                        translationY = ShadowDrop.toPx() * lift
                        // 贴身短投影：只投在卡片边缘一圈，别拉满黑度，否则又变成抹开的一片雾。
                        alpha = lift * 0.45f * opacity()
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            ) {
                val shadow = tileShadow(size.width.roundToInt(), size.height.roundToInt(), tileCorner.toPx(), ShadowBlur.toPx())
                translate(-shadow.ext, -shadow.ext) { drawImage(shadow.image) }
            }
        }
        Box(
            Modifier
                .size(width, height)
                .onGloballyPositioned { bounds = it.boundsInWindow() }
                .graphicsLayer {
                    alpha = opacity()
                    // Fading into the screensaver, without an offscreen buffer per tile: every tile
                    // of both rows fades at once (Xiaomi MiTV-MFTR0 over the aerial film, four
                    // screensaver entries: 49 janky frames with the buffers, 27 without). The logo
                    // over the plate lets a little of it through meanwhile, unseen in a fade that short.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    zoom(scale * dockScale)
                    // The plain rounded rect holds the continuous outline the tile draws itself,
                    // and the hardware clips to it for free.
                    shape = RoundedCornerShape(tileCorner)
                    clip = true
                }
                .focusRequester(focusRequester)
                .onFocusChanged {
                    if (it.isFocused && !focused) Sounds.focusMoved()
                    focused = it.isFocused
                    if (it.isFocused) onFocused() else {
                        pressed = false
                        longPressJob?.cancel()
                    }
                }
                .onKeyEvent { e ->
                    val code = e.nativeKeyEvent.keyCode
                    val down = e.type == KeyEventType.KeyDown
                    val dir = when (code) {
                        NativeKeyEvent.KEYCODE_DPAD_LEFT -> FocusDirection.Left
                        NativeKeyEvent.KEYCODE_DPAD_RIGHT -> FocusDirection.Right
                        NativeKeyEvent.KEYCODE_DPAD_UP -> FocusDirection.Up
                        NativeKeyEvent.KEYCODE_DPAD_DOWN -> FocusDirection.Down
                        else -> null
                    }
                    if (dir != null) {
                        // A held key repeats: the wall is told once, on the first press, or the tile
                        // stayed pushed and leaning and the limit sound ran on while the key was held.
                        if (down && !focusManager.moveFocus(dir) && e.nativeKeyEvent.repeatCount == 0) {
                            Sounds.limit()
                        }
                        return@onKeyEvent true
                    }
                    // The Menu key opens the same menu: old remotes (Phicomm boxes) rarely report a
                    // held OK as held (issue #28). On key-up, and only for a press that began on
                    // this tile, so no release is left over to choose the menu's first row.
                    if (e.nativeKeyEvent.keyCode == NativeKeyEvent.KEYCODE_MENU) {
                        if (down && e.nativeKeyEvent.repeatCount == 0) menuPressed = true
                        else if (e.type == KeyEventType.KeyUp && menuPressed) {
                            menuPressed = false
                            Sounds.select()
                            onLongPress(bounds)
                        }
                        return@onKeyEvent true
                    }
                    if (!e.isSelect()) return@onKeyEvent false
                    if (down) {
                        if (e.nativeKeyEvent.repeatCount > 0 && pressed && !longFired) {
                            // Remotes that auto-repeat a held key report the long press themselves.
                            longPressJob?.cancel()
                            longFired = true
                            pressed = false
                            Sounds.select()
                            onLongPress(bounds)
                        } else if (e.nativeKeyEvent.repeatCount == 0) {
                            pressed = true
                            longFired = false
                            longPressJob?.cancel()
                            longPressJob = scope.launch {
                                delay(550)
                                if (pressed) {
                                    longFired = true
                                    pressed = false
                                    Sounds.select()
                                    onLongPress(bounds)
                                }
                            }
                        }
                    } else if (e.type == KeyEventType.KeyUp) {
                        longPressJob?.cancel()
                        if (pressed && !longFired) {
                            Sounds.select()
                            onClick(bounds)
                        }
                        pressed = false
                    }
                    true
                }
                // Touch (issue #60): a tap opens the app and a long press opens its menu, both
                // focusing the tile first. The lift that ends a long press belongs to this tile's
                // gesture, so it cannot choose the menu's first row. A drag that scrolls the grid
                // cancels both.
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            tryAwaitRelease()
                            pressed = false
                        },
                        onTap = {
                            runCatching { focusRequester.requestFocus() }
                            Sounds.select()
                            click(bounds)
                        },
                        onLongPress = {
                            pressed = false
                            runCatching { focusRequester.requestFocus() }
                            Sounds.select()
                            longPress(bounds)
                        },
                    )
                }
                .focusProperties { if (rowEnd) right = FocusRequester.Cancel }
                .focusable(enabled),
        ) {
            Spacer(Modifier.fillMaxSize().drawWithCache {
                val art = app.art
                val w = size.width.roundToInt()
                val h = size.height.roundToInt()
                val full = IntSize(w, h)
                // The plate is a picture made once: the artwork cut to the continuous outline with
                // its rim, so a tile is one image draw, as before. Cut on the GPU (a path, or masks
                // sampled with the artwork) it took the Xiaomi MFTR0 from 11ms to 15-72ms a frame.
                // There are two, each shown pixel for pixel: one at rest size, and one at the focused
                // size, made the first time the tile is focused. With only the rest one, the focus
                // zoom stretched it and banners read soft (issue #307); with only the focused one,
                // tiles at rest were shrunk and lost a little.
                val fw = focusedPx(size.width)
                val fh = focusedPx(size.height)
                // Made in the background (TileFaces.prepare). Until it is there the artwork is drawn
                // as it is, inside the layer's rounded clip: nearly the same picture, and the tiles
                // show at once instead of waiting for the faces.
                fun face(fw: Int, fh: Int): ImageBitmap? = TileFaces.ready(art.back, fw, fh, tileCorner.toPx() * fw / w)
                    ?: if (TileFaces.background) null
                    else TileFaces.face(art.back, fw, fh, tileCorner.toPx() * fw / w, 0.5.dp.toPx() * fw / w)
                val shape = BitmapShader(smoothMask(w, h, tileCorner.toPx()), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    .apply { setLocalMatrix(Matrix().apply { setScale(size.width / w, size.height / h) }) }
                val rim = tileRim(w, h, tileCorner.toPx(), 0.5.dp.toPx())
                onDrawBehind {
                    // Plate and logo are placed in the face's pixels; at focus the zoom undoes the scale.
                    val lifted = scale > (1f + FOCUSED_SCALE) / 2f
                    val pw = if (lifted) fw else w
                    val ph = if (lifted) fh else h
                    // Read here so the tile draws again when the faces it waits for are made.
                    TileFaces.version
                    // Lite: no sheen (a shader per frame) and no parallax on the focused tile.
                    val lite = AerialSettings.lite
                    scale(size.width / pw, size.height / ph, pivot = Offset.Zero) {
                        val made = face(pw, ph)
                        if (made != null) drawImage(made)
                        else {
                            // Cut to the outline here too, not only by the layer: Redmi X50 (MiTV-NSOP0,
                            // Novatek, Android 9) showed the focused tile square-cornered as Back
                            // started the screensaver (issue #654). Only until the face is made.
                            if (!rawLogged[0] && (focused || lift > 0.01f)) { rawLogged[0] = true; DiagLog.i("tile ${app.label} drawn before its face, ${pw}x$ph") }
                            clipPath(smoothRectPath(Rect(0f, 0f, pw.toFloat(), ph.toFloat()), tileCorner.toPx() * pw / size.width)) {
                                // 橙龙定制：按 cover 裁切，任何比例的图都不会被拉变形
                                // （方格模式下图标类图源是 16:9，磁贴是 1:1，直接铺满会横向拉长）
                                run {
                                    val iw = art.back.width
                                    val ih = art.back.height
                                    val k = maxOf(pw.toFloat() / iw, ph.toFloat() / ih)
                                    val sw = (pw / k).roundToInt().coerceIn(1, iw)
                                    val sh = (ph / k).roundToInt().coerceIn(1, ih)
                                    drawImage(
                                        art.back,
                                        srcOffset = IntOffset((iw - sw) / 2, (ih - sh) / 2),
                                        srcSize = IntSize(sw, sh),
                                        dstSize = IntSize(pw, ph),
                                        filterQuality = FilterQuality.Medium,
                                    )
                                }
                            }
                        }
                        art.fore?.let { fore ->
                            val at = art.foreAt
                            drawImage(
                                fore,
                                dstOffset = IntOffset((at.left * pw).roundToInt(), (at.top * ph).roundToInt()),
                                dstSize = IntSize((at.width * pw).roundToInt(), (at.height * ph).roundToInt()),
                                filterQuality = FilterQuality.Medium,
                            )
                        }
                    }
                    if (lift > 0.01f && !lite) {
                        // Liquid glass focus lens (Halo TV 3.5): specular light only — no white
                        // wash, so the icon keeps its own colours. Two reflections, upper left and
                        // lower right, then a band that crosses the tile once as it takes focus.
                        val upper = RadialGradient(
                            size.width * 0.12f, -size.height * 0.20f, size.width * 0.52f,
                            0x22FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP,
                        )
                        val lower = RadialGradient(
                            size.width * 0.96f, size.height * 1.08f, size.width * 0.42f,
                            0x0EFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP,
                        )
                        drawRect(
                            ShaderBrush(ComposeShader(upper, shape, PorterDuff.Mode.DST_IN)),
                            alpha = lift, blendMode = BlendMode.Screen,
                        )
                        drawRect(
                            ShaderBrush(ComposeShader(lower, shape, PorterDuff.Mode.DST_IN)),
                            alpha = lift, blendMode = BlendMode.Screen,
                        )
                    }
                    // A focused tile's rim catches a little more light.
                    if (lift > 0.01f) drawImage(rim, dstSize = full, alpha = 0.08f * lift)
                }
            })
        }

        if (focusRing && showFrame) {
            // The frame sits outside the tile, so it is drawn on its own unclipped layer that moves
            // exactly as the tile does: same lift, lean, push and jiggle.
            Canvas(
                Modifier
                    .size(width, height)
                    .graphicsLayer {
                        zoom(scale * dockScale)
                        alpha = ring * ringIn * opacity()
                        // No offscreen buffer while fading: it would be only tile-sized and clip the
                        // frame down to the four corner arcs that reach inside the tile's bounds.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            ) {
                // The frame grows out from the tile's edge to its place: the gap is 0, so the pull
                // comes from the ring's own thickness.
                val frame = ringFrame(size.width.roundToInt(), size.height.roundToInt(), tileCorner.toPx(), RingGap.toPx(), RingWidth.toPx(), 1.dp.toPx())
                val e = frame.ext - 1.25f * 1.dp.toPx() * (1f - ringIn)
                translate(-e, -e) {
                    scale((size.width + 2 * e) / frame.image.width, (size.height + 2 * e) / frame.image.height, pivot = Offset.Zero) {
                        drawImage(frame.image)
                    }
                }
            }
        }

        if (showName) BasicText(
            text = app.label,
            style = Type.Headline.copy(
                textAlign = TextAlign.Center,
                // Names sit on the wallpaper; a soft shadow keeps them readable over bright photos.
                shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 8f),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = height + 10.dp)
                .requiredSize(width + 36.dp, 24.dp)
                .graphicsLayer {
                    // Only the focused app shows its name. With every name shown, the others stay a
                    // little dimmer than the focused one.
                    alpha = (if (AerialSettings.showAllNames) 0.7f + 0.3f * lift else lift) * opacity()
                    // Keep the shadow outside the text bounds when the name is dimmed or fading.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    // Sits just under the lifted tile, and rises into place as it appears.
                    translationY = height.toPx() * (scale - 1f) / 2f - (1f - lift) * 6.dp.toPx() +
                        if (nameOnPlate) 0f else ring * ringIn * (RingGap + RingWidth).toPx() * scale
                },
        )
    }
}


/**
 * The tile at rest: [back] cut to the continuous outline, with a hairline rim as on tvOS icons so
 * dark artwork still reads against black.
 */
/**
 * A side of the focused tile in pixels: about [FOCUSED_SCALE] times [px], grown by the same whole
 * number of pixels at both ends, so a face of this size lands exactly on the screen's pixels. At
 * 294 px × 1.15 = 338.1 the face drifted across pixel boundaries and was resampled on the screen,
 * which cost about as much sharpness as the stretch it replaced (Xiaomi MiTV-MFTR0, issue #307).
 */
internal fun focusedPx(px: Float): Int {
    val r = px.roundToInt()
    return r + 2 * (r * (FOCUSED_SCALE - 1f) / 2f).roundToInt()
}

/** The tile's zoom for [scale], per axis, so that at [FOCUSED_SCALE] each side is exactly [focusedPx]. */
private fun GraphicsLayerScope.zoom(scale: Float) {
    val t = (scale - 1f) / (FOCUSED_SCALE - 1f)
    scaleX = 1f + t * (focusedPx(size.width) / size.width - 1f)
    scaleY = 1f + t * (focusedPx(size.height) / size.height - 1f)
}

/**
 * Tile faces by artwork and pixel size. A face is a path drawn with anti-aliasing on the CPU: made
 * on a tile's first draw, the whole grid's took the main thread about 120 ms in the frame the tiles
 * first appear on a cold start (Xiaomi MiTV-MFTR0, release build; more on slower TVs). Home makes
 * them on background threads before it shows the tiles ([prepare]); a tile only draws them.
 * Kept while the artwork is: AppCatalog keeps that as long as the app is installed and unchanged.
 */
object TileFaces {
    private val made = java.util.WeakHashMap<ImageBitmap, HashMap<Long, ImageBitmap>>()

    /** Bumped when [prepare] has made a batch; tiles read it while drawing. */
    var version by mutableIntStateOf(0); private set

    /** Set while [prepare] is making faces: a tile then draws its artwork until its face is made. */
    @Volatile var background = false; private set

    /** The size [prepare] last made the faces at rest, packed as in [made]'s keys. */
    @Volatile private var restKey = 0L

    /** The corner radius those faces were cut with: another arc means every face is remade. */
    @Volatile private var restRadius = -1f

    /**
     * Drops the faces at any other size than at rest (the focused ones, about 250 KB each): a tile
     * makes its own again when it is next focused. For the system's low-memory signals.
     */
    /**
     * 圆角一换就把内存里所有面作废：不依赖 reload() 的时序，下一帧起磁贴立刻改成按新圆角重画，
     * 后台再补烤新的面。否则会先命中上一版圆角的那张，看着「点了没反应」。
     */
    fun dropAll() {
        synchronized(made) { made.clear() }
        restKey = 0L
        restRadius = -1f
        version++
    }

    fun trimMemory() = synchronized(made) {
        val keep = restKey
        for (sizes in made.values) sizes.keys.retainAll { it == keep }
    }

    /**
     * 缓存键里带上圆角：只按尺寸取面的旧做法，在「大圆弧 / 小圆弧」切换后仍会命中上一版圆角
     * 烘出来的那张图，于是图标看着一点没变。圆角按 1/16 像素量化，够细也不会因为浮点抖动失效。
     */
    private fun faceKey(w: Int, h: Int, radius: Float): Long =
        (w.toLong() shl 40) or (h.toLong() shl 20) or ((radius * 16f).roundToInt().toLong() and 0xFFFFFL)

    fun ready(back: ImageBitmap, w: Int, h: Int, radius: Float): ImageBitmap? =
        synchronized(made) { made[back]?.get(faceKey(w, h, radius)) }

    fun face(back: ImageBitmap, w: Int, h: Int, radius: Float, rimWidth: Float): ImageBitmap {
        val key = faceKey(w, h, radius)
        synchronized(made) { made[back]?.get(key) }?.let { return it }
        val face = tileFace(back, w, h, radius, rimWidth)
        synchronized(made) { made.getOrPut(back) { HashMap(2) }[key] = face }
        return face
    }

    /**
     * Makes the faces of [arts] at rest on a screen [screenW] px wide at [density], as AppTile will
     * draw them, several at a time; with [focused], the focused faces instead. Off the main thread.
     * Sizes worked out exactly as AppTile's: a face of another size is simply made there.
     */
    suspend fun prepare(arts: List<TileArt>, screenW: Int, density: Float, focused: Boolean = false) = coroutineScope {
        // 尺寸必须和实际绘制（GridMetrics）用同一套算式：以前这里按 restTileWidth 算、
        // 绘制按 minOf(restTileWidth, baseW) 算，两边对不上 → 缓存永远不命中，
        // 每次进桌面都在主线程重烤一遍封面（应用多时明显卡）。
        val fishDock = app.orchard.tv.wallpaper.Wallpapers.selectedId == app.orchard.tv.wallpaper.Wallpapers.CATFISH ||
            app.orchard.tv.wallpaper.Wallpapers.selectedId == app.orchard.tv.wallpaper.Wallpapers.POND
        val (tileWDp, tileHDp) = tileSizeDp(
            (screenW / density).dp,
            app.orchard.tv.settings.AerialSettings.homeColumns,
            app.orchard.tv.settings.AerialSettings.squareIcons,
            fishDock,
        )
        val tileW = tileWDp.value * density
        val tileH = tileHDp.value * density
        val w = tileW.roundToInt()
        val h = tileH.roundToInt()
        val fw = if (focused) focusedPx(tileW) else w
        val fh = if (focused) focusedPx(tileH) else h
        val radius = Corner.value * density * fw / w
        val rim = 0.5f * density * fw / w
        if (!focused) {
            // 大圆弧 / 小圆弧（以及一排几个 App 变了）：旧的那些面整批作废。
            // 这一段只在静置那一趟跑：以前焦点尺寸那一趟也会改 restRadius 并清空整张表，
            // 结果刚烤好的静置面被自己清掉，下一趟又要重烤。
            val key = faceKey(w, h, radius)
            val arcsChanged = restRadius >= 0f && restRadius != radius
            val resized = restKey != 0L && restKey != key
            restRadius = radius
            if (arcsChanged) synchronized(made) { for (sizes in made.values) sizes.clear() }
            restKey = key
            if (resized) trimMemory()
        }
        val todo = arts.distinctBy { System.identityHashCode(it.back) }.filter { ready(it.back, fw, fh, radius) == null }
        if (todo.isEmpty()) return@coroutineScope
        // Only for the faces at rest: the focused ones are made ahead of need, and a tile focused
        // before its turn still makes its own.
        if (!focused) background = true
        try {
            // A few at a time, so the tiles appear in order (and Home's first frames keep a core).
            for (batch in todo.chunked(BATCH)) {
                batch.map { art -> async { runCatching { face(art.back, fw, fh, radius, rim) } } }.awaitAll()
                withContext(Dispatchers.Main) { version++ }
            }
        } finally {
            if (!focused) background = false
        }
    }

    private const val BATCH = 5
}

private fun tileFace(back: ImageBitmap, w: Int, h: Int, radius: Float, rimWidth: Float): ImageBitmap {
    val src = back.asAndroidBitmap()
    val bitmap = createBitmap(w, h)
    android.graphics.Canvas(bitmap).apply {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply {
                    // cover：按比例放大到刚好覆盖磁贴，再居中裁掉多余，不拉伸图
                    val k = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
                    val dx = (w - src.width * k) / 2f
                    val dy = (h - src.height * k) / 2f
                    setLocalMatrix(Matrix().apply {
                        setScale(k, k)
                        postTranslate(dx, dy)
                    })
                }
        }
        drawPath(smoothRectPath(Rect(0f, 0f, w.toFloat(), h.toFloat()), radius).asAndroidPath(), fill)
        // 户主要求（2026-12-11）：去掉静止图标那圈白色 hairline（深色图标顶部的一条高光线）。
        // 焦点态的 rim（AppTile lift 时那次）保留，那是选中提示。
    }
    return bitmap.frozen().asImageBitmap()
}

/** The tile's rim: a hairline just inside its continuous outline, white at [alpha] on clear. */
private fun tileRim(w: Int, h: Int, radius: Float, width: Float, alpha: Float = 1f): ImageBitmap = baked(listOf("tile-rim", w, h, radius, width, alpha)) {
    val bitmap = createBitmap(w, h)
    android.graphics.Canvas(bitmap).apply {
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.White.copy(alpha = alpha).toArgb() }
        drawPath(smoothRectPath(Rect(0f, 0f, w.toFloat(), h.toFloat()), radius).asAndroidPath(), white)
        val inner = smoothRectPath(Rect(width, width, w - width, h - width), radius - width).asAndroidPath()
        drawPath(inner, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }
    bitmap.frozen().asImageBitmap()
}

/** A tile's shadow, soft black under its continuous outline; [ext] px of it lie outside the tile on each side. */
private class TileShadow(val image: ImageBitmap, val ext: Float)

private fun tileShadow(w: Int, h: Int, corner: Float, blur: Float): TileShadow = baked(listOf("shadow", w, h, corner, blur)) {
    val ext = ceil(blur * 1.5f)
    val bitmap = createBitmap(w + 2 * ext.toInt(), h + 2 * ext.toInt())
    android.graphics.Canvas(bitmap).apply {
        translate(ext, ext)
        drawPath(
            smoothRectPath(Rect(0f, 0f, w.toFloat(), h.toFloat()), corner).asAndroidPath(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.Black.copy(alpha = 0.7f).toArgb()
                maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            },
        )
    }
    TileShadow(bitmap.frozen().asImageBitmap(), ext)
}

/** The high-contrast frame at its full gap; [ext] px of the picture lie outside the tile on each side. */
internal class RingFrame(val image: ImageBitmap, val ext: Float)

internal fun ringFrame(w: Int, h: Int, corner: Float, gap: Float, width: Float, dp: Float): RingFrame =
    baked(listOf("ring", w, h, corner, gap, width, dp)) {
        // 框贴着图标边画（gap = 0 时不悬空）：白线内沿与图标边齐平，黑线紧跟它外侧。
        // Halo 的 6dp RingGap 只是「长出来」动画的起点，不是视觉间距；照抄成绘制位置会让框悬空。
        val stroke = if (width > 0f && gap > 0f) width else 2.5f * dp
        val out = gap + stroke / 2f
        val halo = out + stroke / 2f + 0.5f * dp
        val ext = ceil(halo + dp + 1f)
        val bitmap = createBitmap(w + 2 * ext.toInt(), h + 2 * ext.toInt())
        val canvas = android.graphics.Canvas(bitmap).apply { translate(ext, ext) }
        // Each line follows the tile's continuous corner, centred [d] outside its edge.
        fun around(d: Float) = smoothRectPath(Rect(-d, -d, w + d, h + d), corner + d).asAndroidPath()
        fun line(lineWidth: Float, color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = lineWidth
            this.color = color.toArgb()
        }
        // 户主要求（2026-12-11）：去掉焦点框外侧那圈黑边——浅色/木色背景下图标底部会露出一条
        // 深色硬边，很难看。白框本身（下面那条）保留。
        // canvas.drawPath(around(halo), line(dp, Color.Black.copy(alpha = 0.2f)))
        // 只留一圈硬边：不再往图标上加淡白填充——那层 9% 白会把图标压灰，液态透镜的高光反而看不清。
        canvas.drawPath(around(out), line(stroke, Color.White.copy(alpha = 0.9f)))
        RingFrame(bitmap.frozen().asImageBitmap(), ext)
    }

/**
 * 会滑动的那只焦点框（跟 Halo 3.5 的 `liquid-focus-slide` 一个做法）：HomeScreen 把它当作
 * 公共浮层画在所有磁贴之上，位置用弹簧插值，所以遥控器一按焦点框是「划过去」的，
 * 而不是原来那样在旧格消失、在新格出现。尺寸按焦点放大后的磁贴算，倍率见 [FOCUS_ZOOM]。
 */
@Composable
internal fun FocusGlide(width: Dp, height: Dp, modifier: Modifier = Modifier, opacity: () -> Float = { 1f }, cornerOverride: Dp? = null) {
    val density = LocalDensity.current
    // Caller supplies the already enlarged tile bounds; never enlarge the ring a second time.
    val w = with(density) { width.roundToPx() }
    val h = with(density) { height.roundToPx() }
    // 焦点框圆角必须跟图标一致；小猫钓鱼下图标 8dp，不能用桌面 14/21dp。
    val corner = with(density) { (cornerOverride ?: appTileCorner(AerialSettings.compactDockCorners)).toPx() } * FOCUS_ZOOM
    val dp = density.density
    // 户主要求（2026-12-11）：标准档焦点框加粗到 2dp（原 1.5dp），高对比度档删除后统一用它。
    val frame = remember(w, h, corner, dp) { ringFrame(w, h, corner, 1f * dp, 2.0f * dp, dp) }
    val ext = frame.ext.roundToInt()
    Canvas(
        modifier
            .offset { IntOffset(-ext, -ext) }
            .size(with(density) { frame.image.width.toDp() }, with(density) { frame.image.height.toDp() })
            .graphicsLayer { alpha = opacity().coerceIn(0f, 1f) },
    ) {
        // Keep the full bitmap inside the alpha layer, including the outside stroke.
        drawImage(frame.image)
    }
}
