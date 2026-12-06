package top.youzix.gal.data

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager

/**
 * 网盘账号：在应用内的 WebView 里登录各网盘网页版，登录后把该域名下的 Cookie 存下来，
 * 解析分享链接时直接带着这份 Cookie 发请求——不走任何外部解析接口。
 *
 * 只存 Cookie 字符串，不存账号密码；退出登录就是清掉对应站点的 Cookie。
 */
object PanAccounts {

    private const val PREFS = "galnook.pan_accounts"

    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            synchronized(this) {
                if (prefs == null) {
                    prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                }
            }
        }
    }

    fun cookie(siteId: String): String = prefs?.getString(siteId, "").orEmpty()

    fun save(siteId: String, cookie: String) {
        prefs?.edit()?.putString(siteId, cookie)?.apply()
    }

    /** 123 云盘的登录态在 localStorage 里（authorToken），单独存一份。 */
    fun token(siteId: String): String = prefs?.getString("$siteId.token", "").orEmpty()

    fun saveToken(siteId: String, token: String) {
        prefs?.edit()?.putString("$siteId.token", token)?.apply()
    }

    fun clear(siteId: String) {
        prefs?.edit()?.remove(siteId)?.remove("$siteId.token")?.apply()
    }

    /** 登录态判定：夸克/UC 的会话靠 __pus / __puus 两个字段，其它站点有 Cookie 就算登录过。 */
    fun isLoggedIn(siteId: String): Boolean {
        val c = cookie(siteId)
        return when (siteId) {
            "quark", "uc" -> c.contains("__pus=") || c.contains("__puus=")
            "pan123" -> token(siteId).isNotBlank()
            else -> c.isNotBlank()
        }
    }

    /** 各网盘网页版的登录地址。 */
    val loginUrls: Map<String, String> = mapOf(
        "quark" to "https://pan.quark.cn/",
        "uc" to "https://drive.uc.cn/",
        "pan123" to "https://www.123pan.com/",
        "baidu" to "https://pan.baidu.com/",
        "pan115" to "https://115.com/",
        "xunlei" to "https://pan.xunlei.com/",
        "caiyun" to "https://yun.139.com/",
        "guangya" to "https://www.guangyapan.com/",
        "ilanzou" to "https://www.ilanzou.com/",
    )

    /** 取 Cookie 用的域名，必须和请求接口的域名对得上，否则服务端不认。 */
    private val cookieDomains: Map<String, String> = mapOf(
        "quark" to "https://pan.quark.cn",
        "uc" to "https://drive.uc.cn",
        "pan123" to "https://www.123pan.com",
        "baidu" to "https://pan.baidu.com",
        "pan115" to "https://115.com",
        "xunlei" to "https://pan.xunlei.com",
        "caiyun" to "https://yun.139.com",
        "guangya" to "https://www.guangyapan.com",
        "ilanzou" to "https://www.ilanzou.com",
    )

    /** 从 WebView 的 CookieManager 里把该站点的 Cookie 拼成可直接当请求头用的字符串。 */
    fun readCookieFromWebView(siteId: String): String {
        val domain = cookieDomains[siteId] ?: return ""
        val raw = runCatching { CookieManager.getInstance().getCookie(domain) }.getOrNull().orEmpty()
        if (raw.isBlank()) return ""
        return raw.split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.contains('=') }
            .joinToString("; ")
    }

    /** 退出登录时把 WebView 里的 Cookie 一起清掉，避免下次打开网页还是登录态。 */
    fun clearWebViewCookie(siteId: String) {
        val domain = cookieDomains[siteId] ?: return
        runCatching {
            val manager = CookieManager.getInstance()
            manager.getCookie(domain)?.split(';')?.forEach { pair ->
                val name = pair.substringBefore('=').trim()
                if (name.isNotEmpty()) manager.setCookie("$domain/", "$name=; Max-Age=0")
            }
            manager.flush()
        }
    }
}
