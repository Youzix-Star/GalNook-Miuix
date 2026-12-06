package top.youzix.gal.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

/**
 * 应用内打开网页：走 Chrome Custom Tabs，也就是用系统默认浏览器在自己的窗口里打开。
 *
 * 和内置 WebView 的区别在于渲染引擎就是用户手机上真正的 Chrome，
 * 站点用的新 CSS（translate 属性、dvh、oklch、color-mix）全都认，
 * 弹层不会再因为 WebView 版本旧而跑到屏幕外，也不会出现整页空白。
 * 用户按返回就回到应用，不会真的跳出应用。
 */
object InAppBrowser {

    fun open(context: Context, url: String) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        val intent = runCatching {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(true)
                .setStartAnimations(context, android.R.anim.fade_in, android.R.anim.fade_out)
                .setExitAnimations(context, android.R.anim.fade_in, android.R.anim.fade_out)
                .build()
                .intent
        }.getOrNull() ?: Intent(Intent.ACTION_VIEW, uri)
        intent.data = uri
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
