package app.orchard.tv.ui.components

import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import kotlin.math.roundToInt

/**
 * 一条会滑动的液态透镜：控制中心弹窗、二级页、壁纸横排、壁纸库都把「焦点那一格」的位置报给这个宿主，
 * 由 [SlidingLensLayer] 在容器上层画唯一的一片玻璃，换焦点时按 200ms 从旧格滑到新格，而不是旧格熄灭、
 * 新格突然亮起。主屏幕图标本来就有自己的滑动焦点框（FocusGlide），不接这里。
 */
internal class SlidingLensState {
    internal val bounds = mutableStateMapOf<Any, Rect>()
    internal val corners = mutableStateMapOf<Any, Float>()
    var focused: Any? by mutableStateOf(null)
        internal set

    internal fun report(id: Any, rect: Rect, cornerPx: Float) {
        bounds[id] = rect
        corners[id] = cornerPx
    }

    internal fun forget(id: Any) {
        bounds.remove(id)
        corners.remove(id)
        if (focused == id) focused = null
    }

    internal fun take(id: Any) {
        focused = id
    }

    internal fun drop(id: Any) {
        if (focused == id) focused = null
    }

    /** 换页时清掉上一页留下的一格，免得透镜停在已经看不见的控件上。 */
    internal fun reset() {
        focused = null
    }
}

internal val LocalSlidingLens = staticCompositionLocalOf<SlidingLensState?> { null }

/**
 * 把控件登记成透镜的目标：位置由布局回报（根坐标），焦点由 onFocusChanged 回报。
 * 离开组合时自动注销，滚出 LazyRow 视口的卡片也就不会再被当成目标。
 */
internal fun Modifier.slidingLensTarget(corner: Dp): Modifier = composed {
    val lens = LocalSlidingLens.current
    if (lens == null || AerialSettings.focusStyle != FocusStyle.LiquidLens) return@composed this
    val id = remember { Any() }
    val density = LocalDensity.current
    DisposableEffect(lens, id) { onDispose { lens.forget(id) } }
    this
        .onGloballyPositioned {
            val cornerPx = with(density) { corner.toPx() }
            lens.report(id, Rect(it.positionInRoot(), it.size.toSize()), cornerPx)
        }
        .onFocusChanged { if (it.isFocused) lens.take(id) else lens.drop(id) }
}

/**
 * 透镜本体：画在容器最上层，只画当前焦点那一格，位置和尺寸都做动画。
 * 玻璃高光、扫光和 [liquidFocusLens] 完全一致，只是这一片会滑。
 */
@Composable
internal fun SlidingLensLayer(state: SlidingLensState, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val key = state.focused
    val rect = key?.let { state.bounds[it] }
    val cornerPx = key?.let { state.corners[it] } ?: 0f
    val spec = if (reduced) snap<Float>() else tween(200, easing = Motion.EaseOut)
    val x by animateFloatAsState(rect?.left ?: 0f, spec, label = "lens-x")
    val y by animateFloatAsState(rect?.top ?: 0f, spec, label = "lens-y")
    val w by animateFloatAsState(rect?.width ?: 0f, spec, label = "lens-w")
    val h by animateFloatAsState(rect?.height ?: 0f, spec, label = "lens-h")
    val radius by animateFloatAsState(cornerPx, spec, label = "lens-radius")
    val gleam = remember { Animatable(0f) }
    LaunchedEffect(key, reduced) {
        if (key == null || reduced) gleam.snapTo(0f) else {
            gleam.snapTo(1f)
            gleam.animateTo(0f, tween(300, easing = Motion.EaseOut))
        }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val show = key != null && AerialSettings.focusStyle == FocusStyle.LiquidLens && w > 0.5f && h > 0.5f
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .drawBehind {
                if (!show) return@drawBehind
                val left = x - origin.x
                val top = y - origin.y
                if (left + w < 0f || top + h < 0f || left > size.width || top > size.height) return@drawBehind
                val mask = BitmapShader(
                    smoothMask(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1), radius),
                    Shader.TileMode.CLAMP, Shader.TileMode.CLAMP,
                )
                mask.setLocalMatrix(Matrix().apply { setTranslate(left, top) })
                fun masked(shader: Shader) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.shader = ComposeShader(shader, mask, PorterDuff.Mode.DST_IN)
                }
                val upperLight = masked(
                    RadialGradient(
                        left + w * .12f, top - h * .20f, w * .52f,
                        0x22ffffff, 0x00ffffff, Shader.TileMode.CLAMP,
                    ),
                )
                val lowerLight = masked(
                    RadialGradient(
                        left + w * .96f, top + h * 1.08f, w * .42f,
                        0x0effffff, 0x00ffffff, Shader.TileMode.CLAMP,
                    ),
                )
                val sweepShader = LinearGradient(
                    left - w * .13f, top, left + w * .13f, top + h,
                    intArrayOf(0x00ffffff, 0x30ffffff, 0x00ffffff), floatArrayOf(0f, .5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                val sweep = masked(sweepShader)
                val progress = gleam.value.coerceIn(0f, 1f)
                val shift = Matrix()
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.drawRect(left, top, left + w, top + h, upperLight)
                    native.drawRect(left, top, left + w, top + h, lowerLight)
                    if (progress > .001f) {
                        shift.setTranslate(w * (1.4f * (1f - progress) - .2f), 0f)
                        sweepShader.setLocalMatrix(shift)
                        sweep.alpha = (progress * 150f).toInt()
                        native.drawRect(left, top, left + w, top + h, sweep)
                    }
                }
            },
    )
}
