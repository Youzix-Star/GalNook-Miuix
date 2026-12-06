package top.youzix.gal.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/** Matcha green seed color from the original GalNook design tokens (#7C9A5B). */
val GalNookSeedColor = Color(0xFF7C9A5B)

/** Light / dark / follow-system preference, mirroring the original settings. */
enum class GalThemeMode { System, Light, Dark }

/**
 * Root Miuix theme for GalNook-Miuix.
 *
 * - [dynamicColor] = true uses the platform Monet wallpaper colors (Android 12+),
 *   the same default the original app exposed.
 * - When a fixed palette is preferred, pass [seedColor] and toggle [dynamicColor]
 *   off to derive the whole Miuix color scheme from that single seed.
 */
@Composable
fun GalNookTheme(
    mode: GalThemeMode = GalThemeMode.System,
    dynamicColor: Boolean = true,
    seedColor: Color = GalNookSeedColor,
    content: @Composable () -> Unit,
) {
    val colorSchemeMode = when {
        dynamicColor && mode == GalThemeMode.System -> ColorSchemeMode.MonetSystem
        dynamicColor && mode == GalThemeMode.Light -> ColorSchemeMode.MonetLight
        dynamicColor && mode == GalThemeMode.Dark -> ColorSchemeMode.MonetDark
        mode == GalThemeMode.Light -> ColorSchemeMode.Light
        mode == GalThemeMode.Dark -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.System
    }
    val controller = remember(colorSchemeMode, dynamicColor, seedColor) {
        ThemeController(
            colorSchemeMode = colorSchemeMode,
            keyColor = if (!dynamicColor) seedColor else null,
        )
    }
    MiuixTheme(controller = controller) {
        content()
    }
}
