package top.youzix.gal.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/** Matcha green seed color from the original GalNook design tokens (#7C9A5B). */
val GalNookSeedColor = Color(0xFF7C9A5B)

val LocalGalDarkTheme = staticCompositionLocalOf { false }

/**
 * Resolves the effective dark flag for the app theme.
 * Mirrors the original settings semantics: `"light" | "dark" | "system"`.
 */
@Composable
fun galDarkTheme(darkMode: String): Boolean = when (darkMode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
}

/**
 * Root Miuix theme for GalNook-Miuix.
 *
 * - Dynamic (Monet) color on Android 12+ is the default, matching the original app.
 * - When the user disables dynamic color, the selected palette seed drives the whole Miuix
 *   color scheme instead.
 */
@Composable
fun GalNookTheme(
    darkMode: String = "system",
    dynamicColor: Boolean = true,
    paletteIndex: Int = 0,
    content: @Composable () -> Unit,
) {
    val dark = galDarkTheme(darkMode)
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val seed = GalPalettes.seedColorOr(paletteIndex)

    val mode = when {
        useDynamic && dark -> ColorSchemeMode.MonetDark
        useDynamic -> ColorSchemeMode.MonetLight
        dark -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.Light
    }
    val controller = remember(mode, useDynamic, seed) {
        ThemeController(
            colorSchemeMode = mode,
            keyColor = if (useDynamic) null else seed,
        )
    }
    MiuixTheme(controller = controller) {
        CompositionLocalProvider(LocalGalDarkTheme provides dark) {
            content()
        }
    }
}

/** Convenience model so screens can be previewed without the ViewModel. */
data class GalSettingsUi(
    val darkMode: String = "system",
    val dynamicColor: Boolean = true,
    val paletteIndex: Int = 0,
)
