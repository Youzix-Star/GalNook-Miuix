package top.youzix.gal.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import top.youzix.gal.GalNookApp
import top.youzix.gal.R
import top.youzix.gal.data.DownloadCenter
import top.youzix.gal.data.InstalledApps
import top.youzix.gal.data.LocalCache
import top.youzix.gal.ui.components.GalGlassBottomBar
import top.youzix.gal.ui.components.GalGlassNavItem
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.galGlassAvailable
import top.youzix.gal.ui.components.GalNoticeDialog
import top.youzix.gal.ui.icons.GalIcons
import top.youzix.gal.ui.navigation.GalNavHost
import top.youzix.gal.ui.navigation.GalRoute
import top.youzix.gal.ui.navigation.GalTabs
import top.youzix.gal.ui.navigation.GalTopLevelRoutes
import top.youzix.gal.ui.screens.GalPlaceholderScreen
import top.youzix.gal.data.PanResolver
import top.youzix.gal.ui.screens.browser.BrowserScreen
import top.youzix.gal.ui.screens.detail.DetailScreen
import top.youzix.gal.ui.screens.downloads.DownloadsScreen
import top.youzix.gal.ui.screens.pan.PanAccountsScreen
import top.youzix.gal.ui.screens.pan.PanLoginScreen
import top.youzix.gal.ui.screens.pan.PanResolveScreen
import top.youzix.gal.ui.screens.settings.AboutSettingsScreen
import top.youzix.gal.ui.screens.settings.AppearanceSettingsScreen
import top.youzix.gal.ui.screens.settings.ContentSettingsScreen
import top.youzix.gal.ui.screens.settings.GeneralSettingsScreen
import top.youzix.gal.ui.screens.settings.PanParseSettingsScreen
import top.youzix.gal.ui.screens.settings.PermissionsScreen
import top.youzix.gal.ui.screens.settings.ProxySettingsScreen
import top.youzix.gal.ui.screens.settings.SettingsHomeScreen
import top.youzix.gal.ui.screens.settings.ThanksSettingsScreen
import top.youzix.gal.ui.screens.profile.AuthScreen
import top.youzix.gal.ui.screens.profile.MyFilesScreen
import top.youzix.gal.ui.screens.profile.ProfileScreen
import top.youzix.gal.ui.screens.profile.RedeemScreen
import top.youzix.gal.ui.screens.profile.ShareClipboardHost
import top.youzix.gal.ui.screens.profile.UploadScreen
import top.youzix.gal.ui.screens.profile.UserCenterScreen
import top.youzix.gal.ui.screens.routes.RoutesScreen
import top.youzix.gal.ui.screens.home.HomeScreen
import top.youzix.gal.ui.screens.works.TagWorksScreen
import top.youzix.gal.ui.screens.works.WorksScreen
import top.youzix.gal.ui.theme.GalNookTheme
import top.youzix.gal.ui.theme.LocalGalDarkTheme
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
在适用法律允许的最大范围内，本应用及其开发者不对因使用或无法使用本应用而导致的任何直接、间接、附带、特殊或惩罚性损害承担赔偿责任，包括但不限于数据丢失、设备损坏、利润损失。

七、协议变更与接受
继续使用即视为您已阅读、理解并同意本声明全部条款。若不同意，请点击「拒绝并退出」停止使用并卸载本应用。"""

/**
 * Root composable for GalNook-Miuix.
 *
 * Owns the single ViewModel, the Miuix theme, the splash overlay, the first-run disclaimers
 * and the global update dialog. Navigation lives in [GalRoot].
 */
@Composable
fun GalApp(app: GalNookApp) {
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
    val update by vm.update.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity

    // First-run gates: crash report, then the disclaimer, then a short branded splash.
    var crashText by remember { mutableStateOf(top.youzix.gal.data.CrashHandler.take(context)) }
    var accepted by remember { mutableStateOf(app.settings.disclaimerAccepted) }
    var splashVisible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(1100)
        splashVisible = false
    }
    // Silent update check once per activity recreation.
    LaunchedEffect(Unit) {
        if (vm.settingsState.value.autoCheckUpdate) vm.checkUpdate(silent = true)
    }

    GalNookTheme(
        darkMode = settings.darkMode,
        dynamicColor = settings.dynamicColor,
        paletteIndex = settings.paletteIndex,
    ) {
        SystemBarsEffect(
            hideStatusBar = settings.hideStatusBar,
            dark = LocalGalDarkTheme.current,
        )
        // Root Scaffold: provides the global Miuix popup/dialog host so overlays opened from any
        // screen (and from the app shell itself) are rendered above the whole navigation host.
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { _ ->
            Box(Modifier.fillMaxSize()) {
                GalRoot(vm, settings)
                ShareClipboardHost(vm)
                AnimatedVisibility(
                    visible = splashVisible,
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(420)),
                ) {
                    GalSplashScreen()
                }
            }

        }

        // ---- Global dialogs (they live above navigation, like the original app) ----
        if (crashText != null) {
            val crash = crashText ?: ""
            OverlayDialog(
                show = true,
                title = "上次运行出错了",
                summary = "应用上次闪退了。下面是系统记录的报错信息，复制后可以直接反馈。",
                onDismissRequest = { crashText = null },
            ) {
                Column(
                    Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(text = crash.take(4000), style = MiuixTheme.textStyles.footnote2)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(
                        text = "复制报错信息",
                        onClick = {
                            copyToClipboard(context, "GalNook 崩溃报告", crash)
                            crashText = null
                        },
                    )
                    Button(onClick = { crashText = null }) { Text("关闭") }
                }
            }
        }

        if (!accepted) {
            OverlayDialog(
                show = true,
                title = "免责声明与使用协议",
                onDismissRequest = {},
            ) {
                Column(
                    Modifier
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(text = DISCLAIMER, style = MiuixTheme.textStyles.footnote2)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(
                        text = "拒绝并退出",
                        onClick = { activity?.finishAffinity() },
                    )
                    Button(
                        onClick = {
                            vm.acceptDisclaimer()
                            accepted = true
                        },
                    ) {
                        Text("同意并继续")
                    }
                }
            }
        }

        GalUpdateDialog(vm = vm, state = update)
    }
}

@Composable
private fun GalRoot(vm: GalViewModel, settings: SettingsState) {
    val backStack = rememberNavBackStack<GalRoute>(GalRoute.Home)
    val current = backStack.lastOrNull() as? GalRoute
    val expansionContainerColor = MiuixTheme.colorScheme.surface
    val showTabs = current != null && GalTopLevelRoutes.any { it == current }
    val selectedTabIndex = GalTopLevelRoutes.indexOfFirst { it == current }.coerceAtLeast(0)

    fun push(route: GalRoute) {
        if (backStack.lastOrNull() != route) backStack.add(route)
    }

    fun pop() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }

    val contextOfActivity = LocalContext.current
    var browserUrl by remember { mutableStateOf<String?>(null) }
    var panUrl by remember { mutableStateOf<String?>(null) }
    var pendingThirdPartyUrl by remember { mutableStateOf<String?>(null) }

    fun handleOpenLink(url: String) {
        val panLink = settings.panParse && PanResolver.match(url) != null
        if (settings.openInApp || panLink) {
            browserUrl = url
        } else {
            pendingThirdPartyUrl = url
        }
    }

    fun selectTab(route: GalRoute) {
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (backStack.isEmpty()) backStack.add(route) else if (backStack[0] != route) backStack[0] = route
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showTabs) {
                if (galGlassAvailable()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        GalGlassBottomBar(
                            items = GalTabs.map {
                                GalGlassNavItem(
                                    icon = GalIcons.imageVectorByKey(it.icon),
                                    label = it.label,
                                )
                            },
                            selectedIndex = selectedTabIndex,
                            onSelect = { index ->
                                GalTabs.getOrNull(index)?.let { selectTab(it.route) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    NavigationBar {
                        GalTabs.forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = index == selectedTabIndex,
                                onClick = { selectTab(tab.route) },
                                icon = GalIcons.imageVectorByKey(tab.icon),
                                label = tab.label,
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        GalNavHost(
            backStack = backStack,
            predictiveBackEnabled = settings.predictiveBack && browserUrl == null && panUrl == null,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding()),
            onBack = { pop() },
        ) {
            entry<GalRoute.Home>(transition = NavTransitions.None) {
                HomeScreen(
                    vm = vm,
                    onOpenWork = { id -> push(GalRoute.Detail(id)) },
                    onOpenDownloads = { push(GalRoute.Downloads) },
                )
            }
            entry<GalRoute.Works>(transition = NavTransitions.None) {
                WorksScreen(
                    vm = vm,
                    onOpenWork = { id -> push(GalRoute.Detail(id)) },
                    onOpenContentSettings = { push(GalRoute.SettingsContent) },
                    onOpenTag = { id, name -> push(GalRoute.TagWorks(id, name)) },
                )
            }
            entry<GalRoute.Routes>(transition = NavTransitions.None) {
                RoutesScreen(
                    vm = vm,
                    workId = null,
                    onBack = null,
                    onOpenWork = {},
                )
            }
            entry<GalRoute.Profile>(transition = NavTransitions.None) {
                ProfileScreen(
                    vm = vm,
                    onOpenWork = { id -> push(GalRoute.Detail(id)) },
                    onOpenSettings = { push(GalRoute.Settings) },
                    onOpenAuth = { push(GalRoute.Auth) },
                    onOpenUserCenter = { push(GalRoute.UserCenter) },
                )
            }

            // ---- Browse / detail ----
            entry<GalRoute.Detail>(
                transition = NavTransitions.expansion(containerColor = expansionContainerColor),
            ) { route ->
                DetailScreen(
                    vm = vm,
                    workId = route.workId,
                    onBack = { pop() },
                    onOpenRoutes = { id -> push(GalRoute.WorkRoutes(id)) },
                    onOpenTag = { id, name -> push(GalRoute.TagWorks(id, name)) },
                    onOpenBrowser = { url -> handleOpenLink(url) },
                    onOpenWork = { id -> push(GalRoute.Detail(id)) },
                )
            }
            entry<GalRoute.TagWorks> { route ->
                TagWorksScreen(
                    vm = vm,
                    tagId = route.tagId,
                    tagName = route.tagName,
                    onBack = { pop() },
                    onOpenWork = { id -> push(GalRoute.Detail(id)) },
                )
            }
            entry<GalRoute.WorkRoutes> { route ->
                RoutesScreen(
                    vm = vm,
                    workId = route.workId,
                    onBack = { pop() },
                    onOpenWork = {},
                )
            }
            entry<GalRoute.Downloads> {
                DownloadsScreen(vm = vm, onBack = { pop() })
            }

            // ---- Settings ----
            entry<GalRoute.Settings> {
                SettingsHomeScreen(
                    vm = vm,
                    onBack = { pop() },
                    onOpenAppearance = { push(GalRoute.SettingsAppearance) },
                    onOpenContent = { push(GalRoute.SettingsContent) },
                    onOpenGeneral = { push(GalRoute.SettingsGeneral) },
                    onOpenPermissions = { push(GalRoute.SettingsPermissions) },
                    onOpenPan = { push(GalRoute.SettingsPan) },
                    onOpenProxy = { push(GalRoute.SettingsProxy) },
                    onOpenAbout = { push(GalRoute.SettingsAbout) },
                    onOpenThanks = { push(GalRoute.SettingsThanks) },
                )
            }
            entry<GalRoute.SettingsAppearance> {
                AppearanceSettingsScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.SettingsContent> {
                ContentSettingsScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.SettingsGeneral> {
                GeneralSettingsScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.SettingsPan> {
                PanParseSettingsScreen(
                    vm = vm,
                    onBack = { pop() },
                    onManageAccounts = { push(GalRoute.PanAccounts) },
                )
            }
            entry<GalRoute.SettingsPermissions> {
                PermissionsScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.SettingsProxy> {
                ProxySettingsScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.SettingsAbout> {
                AboutSettingsScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.SettingsThanks> {
                ThanksSettingsScreen(onBack = { pop() })
            }

            // ---- Account / cloud ----
            entry<GalRoute.UserCenter> {
                UserCenterScreen(
                    vm = vm,
                    onBack = { pop() },
                    onSignedOut = {
                        vm.refreshProfile()
                        pop()
                    },
                    onOpenFiles = { push(GalRoute.UserCenterFiles) },
                    onOpenUpload = { push(GalRoute.UserCenterUpload) },
                    onOpenDownload = { push(GalRoute.UserCenterDownload) },
                )
            }
            entry<GalRoute.UserCenterFiles> {
                MyFilesScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.UserCenterUpload> {
                UploadScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.UserCenterDownload> {
                RedeemScreen(vm = vm, onBack = { pop() })
            }
            entry<GalRoute.Auth> {
                AuthScreen(onBack = { pop() })
            }
            entry<GalRoute.PanAccounts> {
                PanAccountsScreen(
                    vm = vm,
                    onBack = { pop() },
                    onLogin = { siteId -> push(GalRoute.PanLogin(siteId)) },
                )
            }
            entry<GalRoute.PanLogin> { route ->
                PanLoginScreen(
                    siteId = route.siteId,
                    onBack = { pop() },
                    onSaved = { pop() },
                )
            }
            entry<GalRoute.PanResolve> { route ->
                PanResolveScreen(
                    vm = vm,
                    url = route.url,
                    onClose = { pop() },
                    onManageAccounts = { push(GalRoute.PanAccounts) },
                )
            }
        }
    }

    val currentBrowserUrl = browserUrl
    if (currentBrowserUrl != null) {
        BrowserScreen(
            url = currentBrowserUrl,
            onBack = { browserUrl = null },
            onDownload = { url, name, referer, cookie ->
                val ok = vm.enqueueDownload(name, url, referer, cookie)
                if (!ok) {
                    Toast.makeText(contextOfActivity, "加入下载管理失败，稍后再试", Toast.LENGTH_SHORT).show()
                }
            },
            onResolvePan = { url ->
                browserUrl = null
                panUrl = url
            },
            panEnabled = settings.panParse,
        )
    }
    val currentPanUrl = panUrl
    if (currentPanUrl != null) {
        PanResolveScreen(
            vm = vm,
            url = currentPanUrl,
            onClose = { panUrl = null },
            onManageAccounts = {
                panUrl = null
                push(GalRoute.PanAccounts)
            },
        )
    }
    }

    val thirdPartyUrl = pendingThirdPartyUrl
    if (thirdPartyUrl != null) {
        OverlayDialog(
            show = true,
            title = "第三方资源站",
            summary = "即将进入第三方资源站，请自行寻找下载区域；应用只做索引，不托管、不传播任何文件。",
            onDismissRequest = { pendingThirdPartyUrl = null },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = { pendingThirdPartyUrl = null })
                Button(onClick = {
                    pendingThirdPartyUrl = null
                    browserUrl = thirdPartyUrl
                }) { Text("继续访问") }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Splash
// ---------------------------------------------------------------------------

@Composable
private fun GalSplashScreen() {
    val context = LocalContext.current
    val icon = remember(context) {
        runCatching {
            val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
                ?: return@runCatching null
            val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, 192, 192)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = null,
                    modifier = Modifier.size(96.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(text = "GalNook", style = MiuixTheme.textStyles.title2)
            Spacer(Modifier.height(6.dp))
            Text(
                text = top.youzix.gal.BuildConfig.VERSION_NAME,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Update dialog
// ---------------------------------------------------------------------------

@Composable
private fun GalUpdateDialog(vm: GalViewModel, state: UpdateState) {
    if (!state.show) return
    val context = LocalContext.current
    val info = state.info

    if (!state.hasUpdate) {
        GalNoticeDialog(
            show = true,
            title = "已是最新版本",
            message = "当前版本 ${top.youzix.gal.BuildConfig.VERSION_NAME}，没有更新的版本可用。",
            onDismiss = { vm.dismissUpdate() },
        )
        return
    }

    val statusText = when {
        state.installing -> "已拉起系统安装器，按提示安装即可覆盖当前版本。"
        state.error != null && !state.downloading -> state.error
        state.downloading -> buildString {
            append(if (state.progress >= 0) "下载中 ${state.progress}%" else "下载中…")
            if (state.totalBytes > 0) {
                append(" · ")
                append("%.1f MB / %.1f MB".format(state.downloadedBytes / 1048576.0, state.totalBytes / 1048576.0))
            }
        }
        state.downloaded -> "安装包已下载完成。"
        else -> null
    }

    OverlayDialog(
        show = true,
        title = "发现新版本 ${info?.tag ?: info?.version ?: ""}",
        onDismissRequest = { vm.dismissUpdate() },
    ) {
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            Text(
                text = "发布时间：" + (info?.publishedAt?.take(10)?.ifBlank { "未知" } ?: "未知"),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = info?.body?.ifBlank { "这个版本没有写更新说明。" } ?: "这个版本没有写更新说明。",
                style = MiuixTheme.textStyles.footnote1,
            )
            if (statusText != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = statusText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (state.error != null && !state.downloading) {
                        MiuixTheme.colorScheme.error
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (info?.pageUrl?.isNotBlank() == true) {
                TextButton(
                    text = "浏览器打开",
                    onClick = {
                        runCatching {
                            val intent = android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(info.pageUrl),
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                        }
                    },
                )
            }
            if (!state.downloading) {
                TextButton(text = "跳过此版本", onClick = { vm.skipUpdateVersion() })
            }
            Button(
                enabled = !state.downloading,
                onClick = {
                    val savedPath = state.savedPath
                    if (savedPath != null && !state.installing) vm.installApk(context, savedPath) else vm.downloadUpdate(context)
                },
            ) {
                Text(
                    text = when {
                        state.downloading -> if (state.progress >= 0) "下载中 ${state.progress}%" else "下载中…"
                        state.savedPath != null && !state.installing -> "安装"
                        else -> "应用内下载"
                    },
                    fontSize = 14.sp,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// System bars
// ---------------------------------------------------------------------------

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

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(url),
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        android.widget.Toast.makeText(context, "没有可用的浏览器", android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    runCatching {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
