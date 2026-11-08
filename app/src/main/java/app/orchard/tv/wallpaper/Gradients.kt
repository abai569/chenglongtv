package app.orchard.tv.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.createBitmap

/**
 * 内置渐变壁纸。现在只留一张「海 · 晴空」——户主说其余的不要了，以后要加再加。
 * 画在电视真实分辨率上，不打包图片；所有形状按画面比例算，缩略图和全尺寸一致。
 */
class GradientPreset(
    val key: String,
    val nameZh: String,
    val nameEn: String,
    internal val draw: Canvas.(w: Float, h: Float) -> Unit,
)

object Gradients {
    val presets = listOf(
        GradientPreset("sea_clear", "海 · 晴空", "Sea, Clear Sky") { w, h ->
            sea(w, h, sky(0xFF2F6FD6, 0xFF78AEE8, 0xFFD9ECF7), 0xFFFFFFFF, 0.55f, sky(0xFF2D7FC2, 0xFF155A9A, 0xFF0A3566), 0xFFFFFFFA, 0xFFFFFFFF)
        },
    )

    /**
     * 老版本用过的键：那些壁纸已经删掉，统一指向现在唯一的一张贴图，
     * 免得升级后选中的壁纸变成空白。
     */
    private val renamed = mapOf(
        "sea_sunset" to "sea_clear", "waves_blue" to "sea_clear", "waves_coral" to "sea_clear",
        "waves_violet" to "sea_clear", "hills_dawn" to "sea_clear", "hills_dusk" to "sea_clear",
        "hills_mist" to "sea_clear", "hills_night" to "sea_clear", "dunes_gold" to "sea_clear",
        "dunes_moon" to "sea_clear", "glow_pink" to "sea_clear", "aurora" to "sea_clear",
        "glow_lime" to "sea_clear", "sunset" to "sea_sunset", "ocean" to "waves_blue",
        "violet" to "waves_violet", "forest" to "hills_mist", "dune" to "dunes_gold",
        "rose" to "glow_pink", "graphite" to "hills_night",
    )

    fun byKey(key: String) = presets.firstOrNull { it.key == (renamed[key] ?: key) }

    /** The key a stored choice resolves to today. */
    fun currentKey(key: String) = renamed[key] ?: key

    /** 「跟随应用」在选图器里的缩略图。 */
    val autoThumb get() = presets.first()

    /** Renders a preset at [width]×[height], dithered so the long gradients do not band. */
    fun render(preset: GradientPreset, width: Int, height: Int): Bitmap {
        val out = createBitmap(width, height)
        Canvas(out).apply { preset.draw(this, width.toFloat(), height.toFloat()) }
        Images.dither(out)
        return out
    }

    private fun sky(vararg c: Long) = c.map { it.toInt() }.toIntArray()

    private fun paint(shader: Shader) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }

    private fun vertical(y0: Float, y1: Float, colors: IntArray) =
        LinearGradient(0f, y0, 0f, y1, colors, null, Shader.TileMode.CLAMP)

    private fun Canvas.glowAt(w: Float, h: Float, x: Float, y: Float, r: Float, color: Long, alpha: Float) {
        val c = color.toInt()
        val a = (alpha * 255).toInt() shl 24
        drawRect(0f, 0f, w, h, paint(RadialGradient(x, y, r, (c and 0xFFFFFF) or a, c and 0xFFFFFF, Shader.TileMode.CLAMP)))
    }

    /** 海面：上半天空、地平线一轮光、下半水面和太阳的倒影。 */
    private fun Canvas.sea(w: Float, h: Float, sky: IntArray, glow: Long, glowA: Float, water: IntArray, sun: Long, glint: Long) {
        val horizon = h * 0.58f
        drawRect(0f, 0f, w, horizon, paint(vertical(0f, horizon, sky)))
        save(); clipRect(0f, 0f, w, horizon)
        glowAt(w, h, w * 0.5f, horizon, w * 0.5f, glow, glowA)
        glowAt(w, h, w * 0.5f, horizon, w * 0.06f, sun, 1f)
        restore()
        drawRect(0f, horizon, w, h, paint(vertical(horizon, h, water)))
        // The sun's path on the water: lines that widen and fade toward the viewer.
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val unit = h / 270f
        for (i in 0 until 26) {
            val y = horizon + (3 + i * i * 0.18f) * unit
            val half = w * (0.05f + i * 0.008f) / 2
            p.color = (glint.toInt() and 0xFFFFFF) or (((0.55f - i * 0.02f) * 255).toInt() shl 24)
            drawRect(w * 0.5f - half, y, w * 0.5f + half, y + 1.2f * unit, p)
        }
    }
}
