package top.youzix.gal.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import top.youzix.gal.GalNookApp
import top.youzix.gal.data.DownloadCenter
import top.youzix.gal.data.InstalledApps
import top.youzix.gal.data.LocalCache
import top.youzix.gal.ui.home.GalHomeScreen
import top.youzix.gal.ui.icons.GalIcons
import top.youzix.gal.ui.navigation.GalNavHost
import top.youzix.gal.ui.navigation.GalRoute
import top.youzix.gal.ui.settings.GalSettingsScreen
import top.youzix.gal.ui.theme.GalNookTheme
import top.youzix.gal.ui.theme.LocalGalDarkTheme
import top.youzix.gal.ui.welcome.GalWelcomeScreen
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The sampled background every glass chrome in the app draws from.
 * Screens record their scrollable content with `Modifier.layerBackdrop(...)` on this object.
 */
val LocalGalBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

private const val DISCLAIMER = """GalNook 免责声明与使用协议

一、服务性质
本应用是面向 Galgame 的信息索引与个人记录工具，仅提供作品元数据（标题、会社、发售日、标签、角色、简介、评分、攻略文本）的检索与展示，不存储、不托管、不传播任何游戏本体、破解补丁或汉化补丁文件。

二、数据来源与准确性
作品数据来自 NextMoe、VNDB、月幕（Ymgal）、CnGal、SearchGal 等第三方公开接口，版权归各自权利人所有。第三方数据可能延迟、缺失、机翻或错误，本应用不对其完整性、准确性、时效性作任何明示或默示担保。

三、第三方链接
应用内的下载、商店、词条等链接均指向第三方站点。您与第三方之间的访问、下载、支付等行为仅受该第三方条款约束，本应用不参与、不担保、不承担由此产生的任何责任。

四、合法使用
您承诺仅在所在国家或地区法律允许的范围内使用本应用，不利用本应用从事侵犯著作权、传播违法信息或其他违反法律法规的行为。因您自身行为导致的一切法律后果由您自行承担。

五、年龄与内容分级
本应用默认过滤成人内容。开启后可能展示成人向、性描写或暴力题材的作品信息，可能影响身心健康。未满 18 周岁者不得开启；已满 18 周岁者应自行判断并承担后果。

六、责任限制
在适用法律最大允许的范围内，本应用及其开发者不对因使用或无法使用本应用而导致的任何直接、间接、附带、特殊或惩罚性损害承担赔偿责任。

七、协议变更与接受
继续使用即视为您已阅读、理解并同意本声明全部条款。若不同意，请点击「拒绝并退出」停止使用并卸载本应用。"""

/**
 * New Melox-style app root: single Compose hierarchy, glass chrome, a two-tab shell
 * (home / settings) and the OS4 transition system from `miuix-nav`.
 */
@Composable
fun GalNookRoot(app: GalNookApp) {
    val vm: GalViewModel = viewModel(
        factory = GalViewModel.Factory(
            app.repository,
            app.settings,
            InstalledApps(app),
            DownloadCenter(app),
            LocalCache(app),
        ),
    )
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    var crashText by remember { mutableStateOf(top.youzix.gal.data.CrashHandler.take(context)) }
    var accepted by remember { mutableStateOf(app.settings.disclaimerAccepted) }
    var welcomeVisible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(1500)
        welcomeVisible = false
    }

    GalNookTheme(
        darkMode = settings.darkMode,
        dynamicColor = settings.dynamicColor,
        paletteIndex = settings.paletteIndex,
    ) {
        SystemBarsEffect(settings.hideStatusBar, LocalGalDarkTheme.current)
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { _ ->
            val backStack = rememberNavBackStack<GalRoute>(GalRoute.Home)
            val backdrop = rememberLayerBackdrop()
            val current = backStack.lastOrNull() as? GalRoute
            val selectedTab = if (current == GalRoute.Settings) 1 else 0

            fun switchTab(route: GalRoute) {
                while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                if (backStack.isEmpty()) backStack.add(route) else if (backStack[0] != route) backStack[0] = route
            }

            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalGalBackdrop provides backdrop) {
                    GalNavHost(
                        backStack = backStack,
                        predictiveBackEnabled = settings.predictiveBack,
                        modifier = Modifier.fillMaxSize(),
                        onBack = {
                            if (backStack.size > 1) backStack.removeLastOrNull()
                        },
                    ) {
                        entry<GalRoute.Home>(transition = NavTransitions.None) {
                            GalHomeScreen(
                                vm = vm,
                                onRefresh = { vm.refreshHome() },
                            )
                        }
                        entry<GalRoute.Settings>(transition = NavTransitions.None) {
                            GalSettingsScreen(
                                vm = vm,
                                onOpenAbout = {},
                            )
                        }
                    }
                }

                // Floating OS4 glass tab capsule, sampled from the page behind it.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    GlassNavigationBar(
                        items = listOf(
                            GlassNavigationItem(icon = GalIcons.Vectors.home, label = "首页"),
                            GlassNavigationItem(icon = GalIcons.Vectors.settings, label = "设置"),
                        ),
                        selectedIndex = selectedTab,
                        onSelect = { index ->
                            switchTab(if (index == 0) GalRoute.Home else GalRoute.Settings)
                        },
                        backdrop = backdrop,
                        style = GlassDefaults.style(LocalGalDarkTheme.current),
                        shadow = null,
                    )
                }

                AnimatedVisibility(
                    visible = welcomeVisible,
                    enter = fadeIn(tween(100)),
                    exit = fadeOut(tween(500)),
                ) {
                    GalWelcomeScreen()
                }
            }

            // First-run disclaimer + crash report share the root popup host.
            if (crashText != null) {
                val crash = crashText ?: ""
                OverlayDialog(
                    show = true,
                    title = "上次运行出错了",
                    summary = "应用上次闪退了，下面是系统记录的信息，复制后可以直接反馈。",
                    onDismissRequest = { crashText = null },
                ) {
                    Text(
                        text = crash.take(3000),
                        style = MiuixTheme.textStyles.footnote2,
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                    TextButton(
                        text = "复制报错信息",
                        onClick = {
                            copyToClipboard(context, crash)
                            crashText = null
                        },
                    )
                    Button(onClick = { crashText = null }) { Text("关闭") }
                }
            }
            if (!accepted) {
                OverlayDialog(
                    show = true,
                    title = "免责声明与使用协议",
                    onDismissRequest = {},
                ) {
                    Text(
                        text = DISCLAIMER,
                        style = MiuixTheme.textStyles.footnote2,
                        modifier = Modifier
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                    TextButton(
                        text = "拒绝并退出",
                        onClick = { activity?.finishAffinity() },
                    )
                    Button(
                        onClick = {
                            vm.acceptDisclaimer()
                            accepted = true
                        },
                    ) { Text("同意并继续") }
                }
            }
        }
    }
}

@Composable
private fun SystemBarsEffect(hideStatusBar: Boolean, dark: Boolean) {
    val view = LocalView.current
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity, hideStatusBar, dark) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
        if (hideStatusBar) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {}
    }
}

private fun copyToClipboard(context: Context, text: String) {
    runCatching {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("GalNook", text))
    }
}
