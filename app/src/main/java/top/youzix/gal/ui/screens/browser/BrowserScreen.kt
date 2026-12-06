package top.youzix.gal.ui.screens.browser

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import top.youzix.gal.core.InAppBrowser
import top.youzix.gal.data.PanAccounts
import top.youzix.gal.data.PanResolver
import top.youzix.gal.data.PanSite
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.OpenWithOtherApp
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 网盘页面一律按桌面端访问：手机版登录页经常缺功能，桌面版才是完整页面。 */
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

/**
 * 页面里动态视口单位（dvh/svh/lvh）的兜底：老 WebView 不认这些单位，
 * 整条 height 声明会被丢掉，贴底弹层就跑出屏幕。
 */
private const val DVH_FALLBACK_JS = """(function(){
  try {
    if (window.CSS && CSS.supports && CSS.supports('height', '1dvh')) { return; }
    var apply = function(){
      var nodes = document.querySelectorAll('style');
      var css = '';
      for (var i = 0; i < nodes.length; i++) { css += nodes[i].textContent || ''; }
      if (css.indexOf("dvh") < 0 && css.indexOf("svh") < 0 && css.indexOf("lvh") < 0) { return; }
      var fixed = css.replace(/(\d+(?:\.\d+)?)(dvh|svh|lvh)/g, function(m, n){ return n + 'vh'; });
      var style = document.getElementById('galnook-vh-fallback');
      if (!style) {
        style = document.createElement('style');
        style.id = 'galnook-vh-fallback';
        document.head.appendChild(style);
      }
      style.textContent = fixed;
    };
    apply();
    var n = 0;
    var timer = setInterval(function(){ apply(); if (++n >= 12) { clearInterval(timer); } }, 1000);
    if (window.MutationObserver && document.head) {
      var mo = new MutationObserver(function(){ apply(); });
      mo.observe(document.head, { childList: true, subtree: true });
      setTimeout(function(){ mo.disconnect(); }, 15000);
    }
  } catch (e) { }
})();"""

/**
 * Tailwind v4 把 -translate-x/y 编译成 CSS 的 translate 独立属性（Chrome 104+）。
 * 老 WebView 丢掉声明后，弹层停在 top:50%/left:50%，看上去就是「偏到屏幕下方、底部溢出」。
 * 只修真的溢出的 [role=dialog]，正常弹层一点不动。
 */
private const val TRANSFORM_FALLBACK_JS = """(function(){
  try {
    if (window.CSS && CSS.supports && CSS.supports('translate', '1px')) { return; }
    if (window.__galnookTransformHooked) { return; }
    window.__galnookTransformHooked = true;
    var fix = function(){
      var list = document.querySelectorAll('[role="dialog"],[role="alertdialog"]');
      for (var i = 0; i < list.length; i++) {
        var el = list[i];
        var r = el.getBoundingClientRect();
        if (r.height < 80) { continue; }
        if (r.bottom <= window.innerHeight + 4 && r.top >= 0) { continue; }
        el.style.setProperty('transform', 'translate(-50%,-50%)', 'important');
        el.style.setProperty('top', '50%', 'important');
        el.style.setProperty('left', '50%', 'important');
        el.style.setProperty('max-height', '86vh', 'important');
        el.style.setProperty('overflow-y', 'auto', 'important');
      }
    };
    fix();
    var n = 0;
    var timer = setInterval(function(){ fix(); if (++n >= 10) { clearInterval(timer); } }, 800);
    if (window.MutationObserver && document.body) {
      var mo = new MutationObserver(function(){ fix(); });
      mo.observe(document.body, { childList: true, subtree: true });
      setTimeout(function(){ mo.disconnect(); }, 12000);
    }
  } catch (e) { }
})();"""

/** 数一下正文去空白后的长度，判断是不是整页空白。 */
private const val BLANK_CHECK_JS = """(function(){
  try { return (document.body && document.body.innerText || '').replace(/\s/g, '').length; }
  catch (e) { return -1; }
})()"""

/** 命中网盘域名（不限分享页）就切桌面 UA，登录页也要完整版。 */
private fun isPanUrl(rawUrl: String): Boolean {
    val host = runCatching { Uri.parse(rawUrl).host?.lowercase() }.getOrNull()
    if (host != null) {
        val panHost = PanResolver.sites.any { site ->
            site.hosts.any { h -> host == h || host.endsWith(".$h") }
        }
        if (panHost) return true
    }
    return PanAccounts.loginUrls.values.any { rawUrl.startsWith(it, ignoreCase = true) }
}

private fun applyDesktop(view: WebView) {
    view.settings.userAgentString = DESKTOP_UA
    view.settings.useWideViewPort = true
    view.settings.loadWithOverviewMode = true
    view.settings.setSupportZoom(true)
    view.settings.builtInZoomControls = true
    view.settings.displayZoomControls = false
}

/** 顶栏标题的兜底：去掉协议头，单行省略。 */
private fun displayUrl(rawUrl: String): String =
    rawUrl.removePrefix("https://").removePrefix("http://")

/** 一次待确认/待提示的网盘分享。url 固定为命中时的地址，避免按钮回调时页面已经换了。 */
private data class PanPrompt(val site: PanSite, val url: String)

/** 一次等待用户确认的网页 JS 弹窗。JsResult 必须留着，确认/取消后才会解除 JS 阻塞。 */
private class JsPrompt(
    val message: String,
    val confirm: Boolean,
    val result: JsResult,
)

/**
 * 应用内浏览器（整屏 WebView 层，不在 NavHost 里）。
 *
 * 用 WebView 而不是系统浏览器，是因为网盘解析要拿登录态：只有应用自己的 Cookie 存储
 * 才能被解析逻辑读到。站点渲染差异靠 dvh / translate 两段兜底 + 桌面版 UA 解决。
 *
 * @param url 首次打开的地址；同一实例内该参数变化时会直接导航到新地址。
 * @param onBack 关闭整个浏览器层（Lead 负责把层收起来）。
 * @param onDownload 下载拦截回调：url、猜测的文件名、当前页面地址（Referer）、Cookie。
 * @param onResolvePan 命中网盘分享且 panEnabled 时交给网盘解析页；Lead 负责关闭浏览器层。
 * @param panEnabled 网盘解析总开关。
 */
@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
@Composable
fun BrowserScreen(
    url: String,
    onBack: () -> Unit,
    onDownload: (url: String, name: String, referer: String, cookie: String) -> Unit,
    onResolvePan: (url: String) -> Unit,
    panEnabled: Boolean,
) {
    val context = LocalContext.current
    val latestOnDownload by rememberUpdatedState(onDownload)
    val latestOnResolvePan by rememberUpdatedState(onResolvePan)
    val latestPanEnabled by rememberUpdatedState(panEnabled)

    var webView by remember { mutableStateOf<WebView?>(null) }
    var title by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf(url) }
    var progress by remember { mutableStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var blankPage by remember { mutableStateOf(false) }
    var panPrompt by remember { mutableStateOf<PanPrompt?>(null) }
    var jsPrompt by remember { mutableStateOf<JsPrompt?>(null) }

    // 同一实例内换了地址时重新导航；首次进入由 AndroidView 的 factory 负责加载。
    val initialUrl = remember { url }
    // window.open 的临时 WebView 不在 Compose 树里，关闭本层时统一销毁。
    val popupWebViews = remember { mutableListOf<WebView>() }

    LaunchedEffect(url) {
        if (url != initialUrl) {
            title = ""
            progress = 0
            loadError = null
            blankPage = false
            currentUrl = url
            webView?.let { wv ->
                if (isPanUrl(url)) applyDesktop(wv)
                wv.loadUrl(url)
            }
        }
    }

    // 进入时先判一次：从资源列表直接点网盘分享链接时，页面还没开始导航，
    // shouldOverrideUrlLoading 不会触发。
    LaunchedEffect(url, panEnabled) {
        panPrompt = if (panEnabled) {
            PanResolver.match(url)?.let { site -> PanPrompt(site, url) }
        } else {
            null
        }
    }

    val handleBack: () -> Unit = {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }
    BackHandler(onBack = handleBack)

    DisposableEffect(Unit) {
        onDispose {
            // 这里读当前值而不是把它当 key：WebView 是 AndroidView factory 里才创建的，
            // 用 key 的话首次组合时拿到的还是 null。
            val view = webView
            // JS 弹窗还挂着时先取消，否则页面脚本会一直卡在 alert/confirm 上。
            runCatching { jsPrompt?.result?.cancel() }
            popupWebViews.forEach { popup -> runCatching { popup.destroy() } }
            popupWebViews.clear()
            runCatching {
                view?.stopLoading()
                view?.destroy()
            }
        }
    }

    // 网页 alert / confirm 的确认：先摘掉弹窗状态，再解除 JS 阻塞。
    fun finishJsPrompt(prompt: JsPrompt, confirmed: Boolean) {
        if (jsPrompt !== prompt) return
        jsPrompt = null
        runCatching {
            if (confirmed) prompt.result.confirm() else prompt.result.cancel()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Column(modifier = Modifier.fillMaxSize()) {
            BrowserToolbar(
                title = title.ifBlank { displayUrl(currentUrl) },
                progress = progress,
                onBack = handleBack,
                onReload = { webView?.reload() },
                onOpenExternal = { InAppBrowser.open(context, currentUrl) },
                onClose = onBack,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.setSupportMultipleWindows(true)
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            setDownloadListener { downloadUrl, _, contentDisposition, mimetype, _ ->
                                val name = URLUtil.guessFileName(downloadUrl, contentDisposition, mimetype)
                                // 直链防盗链通常同时校验 Referer 和会话 Cookie：
                                // Referer 取当前页面（不是进入时的初始地址），Cookie 取目标域名的会话。
                                latestOnDownload(
                                    downloadUrl,
                                    name,
                                    currentUrl,
                                    CookieManager.getInstance().getCookie(downloadUrl).orEmpty(),
                                )
                                Toast.makeText(context, "已加入下载：$name", Toast.LENGTH_SHORT).show()
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }

                                // window.open / target=_blank：用临时 WebView 接住目标地址。
                                // 资源站的「下载」按钮大量用这种方式，不接住就点了没反应。
                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?,
                                ): Boolean {
                                    val main = view ?: return false
                                    val msg = resultMsg ?: return false
                                    val transport = msg.obj as? WebView.WebViewTransport ?: return false
                                    val popup = WebView(main.context)
                                    popup.webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            v: WebView?,
                                            request: WebResourceRequest?,
                                        ): Boolean {
                                            val target = request?.url?.toString() ?: return false
                                            if (!target.startsWith("http://") &&
                                                !target.startsWith("https://")
                                            ) {
                                                return false
                                            }
                                            // 弹窗本来就是用户的明确动作：命中网盘分享直接交给解析页。
                                            if (latestPanEnabled && PanResolver.match(target) != null) {
                                                latestOnResolvePan(target)
                                                return true
                                            }
                                            if (isPanUrl(target)) applyDesktop(main)
                                            main.loadUrl(target)
                                            return true
                                        }
                                    }
                                    popupWebViews += popup
                                    transport.webView = popup
                                    msg.sendToTarget()
                                    return true
                                }

                                // 不接住 alert/confirm 的话页面 JS 弹窗会被吞掉，看起来像点了没反应。
                                override fun onJsAlert(
                                    view: WebView?,
                                    url: String?,
                                    message: String?,
                                    result: JsResult?,
                                ): Boolean {
                                    val jsResult = result ?: return false
                                    jsPrompt = JsPrompt(message.orEmpty(), confirm = false, result = jsResult)
                                    return true
                                }

                                override fun onJsConfirm(
                                    view: WebView?,
                                    url: String?,
                                    message: String?,
                                    result: JsResult?,
                                ): Boolean {
                                    val jsResult = result ?: return false
                                    jsPrompt = JsPrompt(message.orEmpty(), confirm = true, result = jsResult)
                                    return true
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true) {
                                        blankPage = false
                                        loadError = "加载失败：${error?.description ?: "网络错误"}"
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    response: WebResourceResponse?,
                                ) {
                                    super.onReceivedHttpError(view, request, response)
                                    if (request?.isForMainFrame == true) {
                                        blankPage = false
                                        loadError = "站点返回 HTTP ${response?.statusCode ?: 0}，可能需要切换网络或稍后重试。"
                                    }
                                }

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: Bitmap?,
                                ) {
                                    super.onPageStarted(view, url, favicon)
                                    if (url != null) currentUrl = url
                                    loadError = null
                                    blankPage = false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    title = view?.title.orEmpty()
                                    if (view != null) {
                                        view.evaluateJavascript(DVH_FALLBACK_JS, null)
                                        view.evaluateJavascript(TRANSFORM_FALLBACK_JS, null)
                                        view.evaluateJavascript(BLANK_CHECK_JS) { value ->
                                            val length = value?.trim()?.trim('"')?.toIntOrNull() ?: -1
                                            blankPage = (length in 0..4) && loadError == null
                                        }
                                    }
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url?.toString() ?: return false
                                    if (!target.startsWith("http://") &&
                                        !target.startsWith("https://")
                                    ) {
                                        return false
                                    }
                                    // 页面内每次导航命中分享页都先问一次；返回 true 先把这次导航挡住，
                                    // 用户点「用浏览器打开」后再 loadUrl。
                                    if (latestPanEnabled) {
                                        val site = PanResolver.match(target)
                                        if (site != null) {
                                            panPrompt = PanPrompt(site, target)
                                            return true
                                        }
                                    }
                                    // 网盘域名（含登录页）切桌面 UA，再交给 WebView 正常加载。
                                    if (view != null && isPanUrl(target)) applyDesktop(view)
                                    return false
                                }
                            }

                            if (isPanUrl(url)) applyDesktop(this)
                            loadUrl(url)
                            webView = this
                        }
                    },
                    update = { webView = it },
                )

                val error = loadError
                if (error != null) {
                    BrowserNoticeCard(
                        title = error,
                        message = "",
                        titleStyle = MiuixTheme.textStyles.body2,
                        containerColor = MiuixTheme.colorScheme.errorContainer,
                        contentColor = MiuixTheme.colorScheme.onErrorContainer,
                        onRetry = {
                            loadError = null
                            webView?.reload()
                        },
                        onOpenExternal = { InAppBrowser.open(context, currentUrl) },
                        onDismiss = { loadError = null },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                } else if (blankPage) {
                    BrowserNoticeCard(
                        title = "这一页几乎是空白",
                        message = "有的网盘整页空白 = 系统 WebView 太旧，单页应用跑不起来；" +
                            "蓝奏云这类传统页面照常显示下载页。",
                        titleStyle = MiuixTheme.textStyles.title4,
                        containerColor = MiuixTheme.colorScheme.secondaryContainer,
                        contentColor = MiuixTheme.colorScheme.onSecondaryContainer,
                        onRetry = {
                            blankPage = false
                            webView?.reload()
                        },
                        onOpenExternal = { InAppBrowser.open(context, currentUrl) },
                        onDismiss = { blankPage = false },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }

        // ---- 网盘解析提示 ----------------------------------------------------
        panPrompt?.let { prompt ->
            OverlayDialog(
                show = true,
                title = "解析网盘分享",
                summary = "识别到${prompt.site.name}分享链接，可以在应用内直接解析出直链，" +
                    "不用打开网盘网页版。需要登录的网盘先在「设置 → 网盘解析 → 管理网盘账号」里登录一次。",
                onDismissRequest = { panPrompt = null },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(
                        text = "用浏览器打开",
                        onClick = {
                            panPrompt = null
                            currentUrl = prompt.url
                            loadError = null
                            blankPage = false
                            webView?.let { wv ->
                                if (isPanUrl(prompt.url)) applyDesktop(wv)
                                wv.loadUrl(prompt.url)
                            }
                        },
                    )
                    Button(
                        onClick = {
                            panPrompt = null
                            onResolvePan(prompt.url)
                        },
                    ) {
                        Text("去解析")
                    }
                }
            }
        }

        // ---- 网页 JS 弹窗 ----------------------------------------------------
        jsPrompt?.let { prompt ->
            OverlayDialog(
                show = true,
                title = if (prompt.confirm) "网页确认" else "网页提示",
                onDismissRequest = { finishJsPrompt(prompt, confirmed = false) },
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = prompt.message.ifBlank { "网页没有提供文字内容。" },
                        style = MiuixTheme.textStyles.body2,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (prompt.confirm) {
                        TextButton(
                            text = "取消",
                            onClick = { finishJsPrompt(prompt, confirmed = false) },
                        )
                    }
                    Button(onClick = { finishJsPrompt(prompt, confirmed = true) }) {
                        Text("确定")
                    }
                }
            }
        }
    }
}

/** 自绘顶栏：返回、标题、刷新、系统浏览器、关闭；加载中在下方加一条进度条。 */
@Composable
private fun BrowserToolbar(
    title: String,
    progress: Int,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MiuixTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    GalIcon(GalIcons.back, contentDescription = "返回")
                }
                Text(
                    text = title,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    style = MiuixTheme.textStyles.title4,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onReload) {
                    GalIcon(GalIcons.refresh, contentDescription = "刷新")
                }
                IconButton(onClick = onOpenExternal) {
                    GalIcon(MiuixIcons.Symbol.OpenWithOtherApp, contentDescription = "用系统浏览器打开")
                }
                IconButton(onClick = onClose) {
                    GalIcon(GalIcons.close, contentDescription = "关闭")
                }
            }
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * 顶部悬浮的错误/空白提示卡。它不是 Dialog，点卡片外面不会关，只有三个按钮能处理。
 */
@Composable
private fun BrowserNoticeCard(
    title: String,
    message: String,
    titleStyle: TextStyle,
    containerColor: Color,
    contentColor: Color,
    onRetry: () -> Unit,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(14.dp),
        colors = CardDefaults.defaultColors(
            color = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Text(text = title, style = titleStyle)
        if (message.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(text = message, style = MiuixTheme.textStyles.body2)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrowserCardButton(text = "重试", onClick = onRetry)
            BrowserCardButton(text = "用浏览器打开", onClick = onOpenExternal)
            BrowserCardButton(text = "知道了", onClick = onDismiss)
        }
    }
}

/** 卡片里三个并排按钮：缩小内边距，窄屏也能一行放下。 */
@Composable
private fun BrowserCardButton(text: String, onClick: () -> Unit) {
    TextButton(
        text = text,
        onClick = onClick,
        minWidth = 44.dp,
        minHeight = 36.dp,
        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    )
}
