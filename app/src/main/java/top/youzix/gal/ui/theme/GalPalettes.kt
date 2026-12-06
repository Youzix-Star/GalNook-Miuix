package top.youzix.gal.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * A built-in palette seed. The original GalNook design used one OKLCH generator for all
 * five seeds; Miuix owns color-scheme generation here, so we only keep the seeds.
 */
data class GalPalette(val name: String, val seed: Long, val hint: String)

/** Built-in palettes, used when dynamic (Monet) color is disabled. */
val GalPalettes: List<GalPalette> = listOf(
    GalPalette("抹茶绿", 0xFF7C9A5B, "默认"),
    GalPalette("樱花粉", 0xFFD986A6, "柔和"),
    GalPalette("天青蓝", 0xFF6B9BD1, "清爽"),
    GalPalette("柊木紫", 0xFF9B7BC4, "内敛"),
    GalPalette("暖咖", 0xFFC08A5B, "复古"),
)

fun galPaletteSeed(index: Int): Color =
    Color(GalPalettes.getOrElse(index) { GalPalettes.first() }.seed)
