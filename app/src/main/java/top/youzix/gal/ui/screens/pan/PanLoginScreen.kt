package top.youzix.gal.ui.screens.pan

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import top.youzix.gal.data.PanAccounts
import top.youzix.gal.data.PanResolver
import top.youzix.gal.ui.components.GalEmptyState
import top.youzix.gal.ui.components.GalPageScaffold
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.TextButton

/** 网盘登录页统一按桌面端访问：手机版页面经常登录不完整，拿到的 Cookie 也不全。 */
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

/**
 * 网盘登录页：在应用内的 WebView 里登录，点「保存登录状态」把 Cookie（123 云盘另加
 * localStorage 里的 authorToken）取出来存好。
 *
 * 为什么不用系统浏览器：Chrome / Custom Tabs 的登录态属于浏览器自己的 Cookie 存储，
 * 应用读不到，在浏览器里登录完回来解析仍然会提示「需要登录」。只有应用自己的 WebView
 * 才能把登录态读出来交给网盘接口用。
 *
 * @param siteId [PanResolver.sites] 里的站点 id，登录地址取 [PanAccounts.loginUrls]。
 * @param onSaved 登录态成功落盘后调用；应负责关掉或返回上一页（成功时本页不再调 onBack，
 *   免得接线方在 onSaved 里 pop 之后又被多弹一次）。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PanLoginScreen(
    siteId: String,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val siteName = remember(siteId) {
        PanResolver.sites.firstOrNull { it.id == siteId }?.name ?: siteId
    }
    val loginUrl = remember(siteId) { PanAccounts.loginUrls[siteId].orEmpty() }

    var progress by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    // AndroidView 的 factory / update 都会写这个引用，保存按钮和销毁逻辑都从它取 WebView。
    val webViewHolder = remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewHolder.value?.let { webView ->
                runCatching {
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
                    webView.clearHistory()
                    // 先摘掉父容器再 destroy，避免销毁仍挂在界面上的 WebView。
                    (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                    webView.removeAllViews()
                    webView.destroy()
                }
            }
            webViewHolder.value = null
        }
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun saveSession() {
        val webView = webViewHolder.value
        if (webView == null || saving) return
        saving = true
        if (siteId == "pan123") {
            // 123 云盘的登录态在 localStorage 里，Cookie 只拿不到 token。
            webView.evaluateJavascript(
                "(function(){try{return localStorage.getItem('authorToken')||''}catch(e){return ''}})()",
            ) { raw ->
                val token = raw?.trim()?.trim('"').orEmpty()
                if (token.isNotEmpty()) PanAccounts.saveToken(siteId, token)
                val cookie = PanAccounts.readCookieFromWebView(siteId)
                if (cookie.isNotBlank()) PanAccounts.save(siteId, cookie)
                saving = false
                if (token.isNotEmpty() || cookie.isNotBlank()) {
                    toast("登录状态已保存")
                    onSaved()
                } else {
                    toast("还没读到登录状态，先在页面里完成登录")
                }
            }
        } else {
            val cookie = PanAccounts.readCookieFromWebView(siteId)
            saving = false
            if (cookie.isBlank()) {
                toast("还没读到登录状态，先在页面里完成登录")
            } else {
                PanAccounts.save(siteId, cookie)
                toast("登录状态已保存")
                onSaved()
            }
        }
    }

    GalPageScaffold(
        title = "登录$siteName",
        onBack = onBack,
        actions = {
            TextButton(
                text = if (saving) "保存中…" else "保存登录状态",
                onClick = { saveSession() },
                enabled = !saving,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (loginUrl.isBlank()) {
                GalEmptyState(
                    title = "这个网盘还没有内置登录地址",
                    description = "可以先在网盘网页版登录，或者换一个支持的站点再试。",
                )
            } else {
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.userAgentString = DESKTOP_UA
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.setSupportZoom(true)
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = WebViewClient()
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress
                                    }
                                }
                                loadUrl(loginUrl)
                                webViewHolder.value = this
                            }
                        },
                        update = { webViewHolder.value = it },
                    )
                }
            }
        }
    }
}
