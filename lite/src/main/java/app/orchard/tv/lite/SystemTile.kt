package app.orchard.tv.lite

/**
 * 固件自带应用里，Lite 自己画图标的那些（各自一个颜色）。
 * 主程序把它放在 apps/TileArt.kt；Lite 只留这个枚举，不引入 TileArtFactory。
 */
enum class SystemTile(top: Long, bottom: Long, val glyph: Glyph) {
    Settings(0xFF8E8E93, 0xFF48484A, Glyph.Gear),
    Photos(0xFFFFB340, 0xFFFF5E3A, Glyph.Photo),
    Media(0xFF3A3A3C, 0xFF111113, Glyph.Play),
    Store(0xFF40B0FF, 0xFF0A5FD8, Glyph.Bag),
    Weather(0xFF5AC8FA, 0xFF1C6FD6, Glyph.CloudSun),
    Calendar(0xFFFF6B5E, 0xFFD02A1E, Glyph.Calendar),
    Cast(0xFF8E8CFF, 0xFF4744D0, Glyph.Cast),
    Security(0xFF3ED97A, 0xFF138A47, Glyph.Shield),
    Browser(0xFF64D2FF, 0xFF0A7BEA, Glyph.Globe),
    Home(0xFF7D7AFF, 0xFF3634A3, Glyph.Home),
    Kids(0xFFFF8FB1, 0xFFE0457B, Glyph.Kids);

    val top = top.toInt()
    val bottom = bottom.toInt()
}
