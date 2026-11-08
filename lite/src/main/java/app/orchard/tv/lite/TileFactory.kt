package app.orchard.tv.lite

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Lite 的应用图标：把 Drawable 或字形直接画成一张位图，交给 Shapes.face 去做圆角和描边。
 * 主程序那套 TileArtFactory 会额外烘焙模糊背景、图标包和尺寸适配，4.4 的机器上没必要。
 */
internal object TileFactory {

    private const val SIDE = 352

    /** 主程序在启动时设置画布密度；Lite 按固定像素画，这里只保留调用点。 */
    fun useScreen() = Unit

    /** 缩略图路径：直接用应用图标。 */
    fun quick(icon: Drawable): Bitmap = fromIcon(icon, null)

    /** 文件夹图标：把里面应用的图标铺成两行。 */
    fun forFolder(tiles: List<Bitmap>): Bitmap {
        val (bitmap, canvas) = blank(SIDE, SIDE * 9 / 16)
        val shown = tiles.take(4)
        if (shown.isEmpty()) return bitmap
        val cell = minOf(bitmap.width, bitmap.height) / 2
        val pad = cell / 6
        shown.forEachIndexed { i, art ->
            val col = i % 2
            val row = i / 2
            val left = (bitmap.width - cell * 2) / 2 + col * cell + pad
            val top = (bitmap.height - cell * 2) / 2 + row * cell + pad
            val dst = android.graphics.Rect(left, top, left + cell - pad * 2, top + cell - pad * 2)
            canvas.drawBitmap(art, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return bitmap
    }

    private fun blank(w: Int, h: Int): Pair<Bitmap, Canvas> {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        return bitmap to Canvas(bitmap)
    }

    /** 把一张图铺满整块。 */
    fun fromBanner(banner: Drawable): Bitmap {
        val (bitmap, canvas) = blank(SIDE, SIDE * 9 / 16)
        banner.setBounds(0, 0, bitmap.width, bitmap.height)
        banner.draw(canvas)
        return bitmap
    }

    /** 应用自带的图标，居中留白。 */
    fun fromIcon(icon: Drawable, recipe: TileRecipe?): Bitmap {
        val (bitmap, canvas) = blank(SIDE, SIDE * 9 / 16)
        val inset = bitmap.height / 6
        val side = bitmap.height - inset * 2
        val left = (bitmap.width - side) / 2
        icon.setBounds(left, inset, left + side, inset + side)
        icon.draw(canvas)
        return bitmap
    }

    /** 固件应用：渐变底板 + 字形。 */
    fun forSystem(kind: SystemTile): Bitmap = glyphTile(kind.top, kind.bottom, kind.glyph)

    fun glyphTile(top: Int, bottom: Int, glyph: Glyph): Bitmap {
        val (bitmap, canvas) = blank(SIDE, SIDE * 9 / 16)
        val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, bitmap.height.toFloat(),
                top or 0xFF000000.toInt(), bottom or 0xFF000000.toInt(), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), plate)
        val size = bitmap.height * 0.34f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        canvas.save()
        canvas.translate((bitmap.width - size) / 2f, (bitmap.height - size) / 2f)
        Glyphs.draw(canvas, glyph, size, paint)
        canvas.restore()
        return bitmap
    }
}
