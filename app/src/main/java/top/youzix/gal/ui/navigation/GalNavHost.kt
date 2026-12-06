package top.youzix.gal.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Navigation host with Android predictive-back wiring.
 *
 * `miuix-nav` drives all transitions from a single float, so the system's predictive-back
 * gesture hands its progress stream straight to the same driver used by taps and swipes.
 * The page-level [NavigationEventDispatcher] is enabled only while there is something to pop
 * and the user kept predictive back on; otherwise the platform falls back to the Activity
 * default (exit the app).
 */
@Composable
fun GalNavHost(
    backStack: NavBackStack,
    predictiveBackEnabled: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    content: NavEntryBuilder.() -> Unit,
) {
    val hasPrevious = backStack.size > 1
    val parentOwner = LocalNavigationEventDispatcherOwner.current
    val pageOwner = remember(parentOwner) {
        val parentDispatcher = parentOwner?.navigationEventDispatcher
        val dispatcher = if (parentDispatcher != null) {
            NavigationEventDispatcher(parentDispatcher)
        } else {
            NavigationEventDispatcher()
        }
        dispatcher.isEnabled = false
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = dispatcher
        }
    }
    val dispatcher = pageOwner.navigationEventDispatcher
    val backEnabled = hasPrevious && predictiveBackEnabled
    SideEffect {
        runCatching { dispatcher.isEnabled = backEnabled }
    }
    DisposableEffect(pageOwner) {
        onDispose {
            runCatching { dispatcher.dispose() }
        }
    }
    // Non-predictive fallback for devices/gesture modes that do not stream back progress.
    BackHandler(enabled = hasPrevious && !predictiveBackEnabled) { onBack() }

    val cornerRadius = rememberNavSystemCornerRadius()
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides pageOwner) {
        NavDisplay(
            backStack = backStack,
            modifier = modifier,
            onBack = onBack,
            transition = NavTransitions.MiuixDefault,
            effects = NavDisplayEffects(
                cornerClipRadius = cornerRadius,
                cornerClipMode = NavCornerClipMode.Leading,
                dimAmount = 0.5f,
                backdropColor = MiuixTheme.colorScheme.surface,
            ),
            content = content,
        )
    }
}
