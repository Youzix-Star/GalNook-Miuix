package top.youzix.gal.data

import top.youzix.gal.core.Http
import top.youzix.gal.core.YmgalGame
import org.json.JSONObject

/**
 * 月幕 Galgame 开放 API（OAuth2.0 client_credentials）。
 *
 * 端点与参数按 https://www.ymgal.games/developer 的公开文档实现：
 *  - GET /oauth/token?grant_type=client_credentials&client_id=&client_secret=&scope=public
 *  - GET /open/archive/search-game?mode=list&keyword=&pageNum=1&pageSize=10
 *  - 请求头需要 Authorization: Bearer <token>、version: 1
 * 文档给了公共 client（ymgal / luna0327），没有配置时就用它；拿不到 token 或超时就静默跳过。
 */
class YmgalClient(
    private val baseUrl: String = top.youzix.gal.BuildConfig.YMGAL_URL, // 开源版默认为空：构建期经 local.properties（galnook.ymgal.url）注入
    private val clientId: String = "ymgal",
    private val clientSecret: String = "luna0327",
) {
    private var token: String? = null
    private var tokenExpireAt: Long = 0

    @Synchronized
    private fun token(): String {
        if (baseUrl.isBlank()) throw IllegalStateException("月幕端点未配置")
        val cached = token
        if (cached != null && System.currentTimeMillis() < tokenExpireAt) return cached
        val url = "$baseUrl/oauth/token?grant_type=client_credentials" +
            "&client_id=" + enc(clientId) + "&client_secret=" + enc(clientSecret) + "&scope=public"
        val o = JSONObject(Http.get(url))
        val t = o.optString("access_token")
        if (t.isBlank()) throw IllegalStateException("月幕未返回 access_token")
        val ttl = o.optInt("expires_in", 3600).coerceAtLeast(60)
        token = t
        tokenExpireAt = System.currentTimeMillis() + (ttl - 60) * 1000L
        return t
    }

    /** 档案详情里的中文简介（/open/archive?gid=）。取不到就 null。 */
    fun intro(gid: Long): String? = runCatching {
        val root = JSONObject(Http.get("$baseUrl/open/archive?gid=$gid", headers(), timeoutMs = 20_000))
        val game = root.optJSONObject("data")?.optJSONObject("game") ?: return@runCatching null
        val direct = game.optString("introduction").ifBlank { game.optString("intro") }
        if (direct.isNotBlank()) return@runCatching direct
        val intros = game.optJSONArray("intros") ?: return@runCatching null
        (0 until intros.length()).mapNotNull { i ->
            intros.optJSONObject(i)?.let { o -> o.optString("lang") to o.optString("value") }
        }.firstOrNull { it.first == "zh-Hans" }?.second
    }.getOrNull()

    private fun headers() = mapOf(
        "Accept" to "application/json;charset=utf-8",
        "Authorization" to "Bearer " + token(),
        "version" to "1",
    )

    fun search(keyword: String, pageSize: Int = 10): List<YmgalGame> {
        if (keyword.isBlank()) return emptyList()
        val url = "$baseUrl/open/archive/search-game?mode=list&keyword=" + enc(keyword) +
            "&pageNum=1&pageSize=" + pageSize.coerceIn(1, 20)
        val root = JSONObject(Http.get(url, headers()))
        if (!root.optBoolean("success", true)) return emptyList()
        val result = root.optJSONObject("data")?.optJSONArray("result") ?: return emptyList()
        return (0 until result.length()).mapNotNull { i ->
            val o = result.optJSONObject(i) ?: return@mapNotNull null
            YmgalGame(
                gid = o.optLong("id"),
                name = o.optString("name"),
                chineseName = o.optString("chineseName").ifBlank { null },
                orgName = o.optString("orgName").ifBlank { null },
                releaseDate = o.optString("releaseDate").ifBlank { null },
                coverUrl = o.optString("mainImg").ifBlank { null },
            )
        }
    }

    private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}
