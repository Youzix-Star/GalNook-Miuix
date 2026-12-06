package top.youzix.gal.ui.components

import android.os.Build
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.youzix.gal.ui.icons.GalIcons
import top.youzix.gal.ui.theme.LocalGalDarkTheme
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Whether the device can render the OS4 glass chrome (RuntimeShader, Android 13+). */
fun galGlassAvailable(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/**
 * OS4 glass top app bar with the floating pill buttons and title animation.
 * Falls back to the standard Miuix bar below Android 13.
 */
@Composable
fun GalGlassTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    scrollBehavior: ScrollBehavior? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    val dark = LocalGalDarkTheme.current
    if (galGlassAvailable()) {
        GlassTopAppBar(
            title = title,
            modifier = modifier,
            subtitle = subtitle,
            scrollBehavior = scrollBehavior,
            style = GlassDefaults.style(dark),
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        GalIcon(GalIcons.back, contentDescription = "返回", modifier = Modifier.size(24.dp))
                    }
                } else {
                    navigationIcon?.invoke()
                }
            },
            actions = actions,
            bottomContent = bottomContent,
        )
    } else {
        TopAppBar(
            title = title,
            modifier = modifier,
            subtitle = subtitle,
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        GalIcon(GalIcons.back, contentDescription = "返回", modifier = Modifier.size(24.dp))
                    }
                } else {
                    navigationIcon?.invoke()
                }
            },
            actions = actions,
            scrollBehavior = scrollBehavior,
            bottomContent = bottomContent,
        )
    }
}

/** Item model for the floating OS4 glass bottom navigation capsule. */
data class GalGlassNavItem(val icon: ImageVector, val label: String)

/** Floating glass bottom navigation; call from a bottomBar slot. */
@Composable
fun GalGlassBottomBar(
    items: List<GalGlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassNavigationBar(
        items = items.map { GlassNavigationItem(icon = it.icon, label = it.label) },
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        backdrop = null,
        modifier = modifier,
        style = GlassDefaults.style(LocalGalDarkTheme.current),
        shadow = null,
    )
}
