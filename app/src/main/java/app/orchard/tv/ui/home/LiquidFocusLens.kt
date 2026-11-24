package app.orchard.tv.ui.home

import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.ui.components.smoothMask
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import kotlin.math.roundToInt

/**
 * 液态玻璃透镜（照 Halo 3.5 的 LiquidFocusLens）：焦点不靠白框和白色填充，而是在图标上盖一层
 * 光学效果——左上、右下两处高光把画面提亮，按下时还有一道斜向扫光。图标本身的颜色和 logo 不动，
 * 所以看起来是「隔着一层玻璃」，比纯白描边清楚。
 */
internal fun Modifier.liquidFocusLens(corner: Dp, onTop: Boolean = false, pulse: () -> Float): Modifier = drawWithCache {
    val width = size.width
    val height = size.height
    val mask = BitmapShader(
        smoothMask(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1), corner.toPx()),
        Shader.TileMode.CLAMP, Shader.TileMode.CLAMP,
    )
    fun masked(shader: Shader) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.shader = ComposeShader(shader, mask, PorterDuff.Mode.DST_IN)
    }
    // Localized specular reflections leave the logo and its colours unchanged in the centre.
    val upperLight = masked(
        RadialGradient(
            width * .12f, -height * .20f, width * .52f,
            0x22ffffff, 0x00ffffff, Shader.TileMode.CLAMP,
        ),
    )
    val lowerLight = masked(
        RadialGradient(
            width * .96f, height * 1.08f, width * .42f,
            0x0effffff, 0x00ffffff, Shader.TileMode.CLAMP,
        ),
    )
    val sweepShader = LinearGradient(
        -width * .13f, 0f, width * .13f, height,
        intArrayOf(0x00ffffff, 0x30ffffff, 0x00ffffff), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP,
    )
    val sweep = masked(sweepShader)
    val shift = Matrix()
    // 图标那样盖在内容上（onTop），还是垫在内容下面（chips、按钮这种半透明底）。
    val paint: DrawScope.() -> Unit = {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, width, height, upperLight)
            canvas.nativeCanvas.drawRect(0f, 0f, width, height, lowerLight)
            val progress = pulse().coerceIn(0f, 1f)
            if (progress > .001f) {
                shift.setTranslate(width * (1.4f * (1f - progress) - .2f), 0f)
                sweepShader.setLocalMatrix(shift)
                sweep.alpha = (progress * 150f).toInt()
                canvas.nativeCanvas.drawRect(0f, 0f, width, height, sweep)
            }
        }
    }
    if (onTop) onDrawWithContent { drawContent(); paint() } else onDrawBehind { paint() }
}

/**
 * 液态透镜在任意控件上的入口：控制中心的 chip、卡片、选项行都走这里，桌面的图标另有自己的缩放透镜。
 * 只有选了「液态透镜」焦点样式、且控件正聚焦时才叠这一层，其它样式下原样返回。
 */
internal fun Modifier.focusLens(focused: Boolean, corner: Dp, pulse: () -> Float = { 0f }, onTop: Boolean = false): Modifier =
    if (focused && AerialSettings.focusStyle == FocusStyle.LiquidLens) liquidFocusLens(corner, onTop, pulse) else this

/** 选了液态透镜时，白描边按这个比例淡掉（和桌面图标的 0.72 一致）；其它样式下是 1。 */
internal val liquidRingScale: Float
    get() = if (AerialSettings.focusStyle == FocusStyle.LiquidLens) 0.72f else 1f

/** 换焦点时扫一次 300ms 的光，和桌面图标同一个节奏；减弱动态时不动。 */
@Composable
internal fun rememberFocusGleam(focused: Boolean): () -> Float {
    val reduced = LocalReducedMotion.current
    val gleam = remember { Animatable(0f) }
    LaunchedEffect(focused, reduced) {
        if (!focused || reduced) gleam.snapTo(0f) else {
            gleam.snapTo(1f)
            gleam.animateTo(0f, tween(300, easing = Motion.EaseOut))
        }
    }
    return { gleam.value }
}
