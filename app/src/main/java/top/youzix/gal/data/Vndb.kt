package top.youzix.gal.data

import top.youzix.gal.core.Http
import top.youzix.gal.core.Source
import top.youzix.gal.core.WorkRating
import top.youzix.gal.core.WorkSummary
import org.json.JSONArray
import org.json.JSONObject

/**
 * VNDB Kana API —— 次选数据源。
 *
 * NextMoe 不可用时自动降级到这里；字段与 NextMoe 不同（title/alttitle/image.url/rating），
 * 所以单独解析。评分是 10-100 的 100 分制，votecount 单独给出。
 */
class VndbClient(private val endpoint: String = top.youzix.gal.BuildConfig.VNDB_URL) { // 开源版默认为空：构建期经 local.properties（galnook.vndb.url）注入

    private val fields = "id,title,alttitle,image.url,image.thumbnail,released,rating,votecount,developers.name,titles.lang,titles.title,titles.latin"

    fun search(query: String, limit: Int = 24): List<WorkSummary> {
        if (endpoint.isBlank()) return emptyList()
        val q = query.trim()
        val body = JSONObject().apply {
            // 空关键词时 VNDB 不认这是有效 search 过滤，searchrank 排序会被拒（HTTP 400），改按评分排序。
            put("filters", JSONArray().put("search").put("=").put(q))
            put("fields", fields)
            put("results", limit)
            put("sort", if (q.isEmpty()) "rating" else "searchrank")
        }.toString()
        return parse(Http.postJson(endpoint, body))
    }

    /** 全量浏览：空 filters + 按评分排序，page 从 1 开始。 */
    fun page(page: Int, limit: Int = 24): List<WorkSummary> {
        if (endpoint.isBlank()) return emptyList()
        val body = JSONObject().apply {
            put("filters", JSONArray())
            put("fields", fields)
            put("results", limit)
            put("sort", "rating")
            put("page", page)
        }.toString()
        return parse(Http.postJson(endpoint, body))
    }

    fun byId(vndbId: String): WorkSummary? {
        if (endpoint.isBlank()) return null
        val body = JSONObject().apply {
            put("filters", JSONArray().put("id").put("=").put(vndbId))
            put("fields", fields)
            put("results", 1)
        }.toString()
        return parse(Http.postJson(endpoint, body)).firstOrNull()
    }

    private fun parse(json: String): List<WorkSummary> {
        val root = JSONObject(json)
        val results = root.optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val o = results.optJSONObject(i) ?: return@mapNotNull null
            val rating = o.optDouble("rating", Double.NaN)
            WorkSummary(
                id = "vndb:" + o.optString("id"),
                title = o.optString("title"),
                titleZh = zhTitle(o),
                company = o.optJSONArray("developers")?.let { d ->
                    if (d.length() == 0) null else d.getJSONObject(0).optString("name").ifBlank { null }
                },
                releaseDate = o.optString("released").ifBlank { null },
                coverUrl = o.optJSONObject("image")?.optString("url")?.ifBlank { null },
                ratings = if (rating.isNaN()) emptyList() else listOf(
                    WorkRating(Source.VNDB, "vndb", rating, 100.0, o.optInt("votecount", 0)),
                ),
                source = Source.VNDB,
            )
        }
    }

    private fun zhTitle(o: JSONObject): String? {
        val titles = o.optJSONArray("titles") ?: return null
        for (i in 0 until titles.length()) {
            val t = titles.getJSONObject(i)
            if (t.optString("lang") == "zh-Hans" || t.optString("lang") == "zh") {
                return t.optString("title").ifBlank { null }
            }
        }
        return null
    }
}
