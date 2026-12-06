package top.youzix.gal.data

import top.youzix.gal.core.CnGalEntry
import top.youzix.gal.core.Http
import org.json.JSONArray
import org.json.JSONObject

/**
 * CnGal 中文条目（匿名 GET 可用，实测 200）。
 *
 * 只用于补中文名与简介，不提供攻略路线：文章列表接口匿名返回 401，
 * 且 CnGal 本身没有结构化路线图。用 GetAllEntriesIdName 做本地名称索引，
 * 命中后再用 GetEntryView/{id} 取简介。
 */
class CnGalClient(private val baseUrl: String = top.youzix.gal.BuildConfig.CNGAL_URL) { // 开源版默认为空：构建期经 local.properties（galnook.cngal.url）注入
    private var index: List<Pair<Int, String>>? = null
    private var indexAt: Long = 0

    private fun index(): List<Pair<Int, String>> {
        val cached = index
        if (cached != null && System.currentTimeMillis() - indexAt < 24 * 3600_000L) return cached
        val arr = JSONArray(Http.get("$baseUrl/api/entries/GetAllEntriesIdName", timeoutMs = 25_000))
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optInt("id", -1)
            val name = o.optString("name")
            if (id <= 0 || name.isBlank()) null else id to name
        }
        index = list
        indexAt = System.currentTimeMillis()
        return list
    }

    /** 按标题精确/包含匹配条目，找不到就返回 null（不抛给它调用方）。 */
    fun match(title: String): CnGalEntry? {
        if (baseUrl.isBlank()) return null
        val normalized = title.trim().lowercase()
        if (normalized.isBlank()) return null
        val list = index()
        val id = list.firstOrNull { it.second.lowercase() == normalized }?.first
            ?: list.firstOrNull { it.second.lowercase().contains(normalized) || normalized.contains(it.second.lowercase()) }?.first
            ?: return null
        return entry(id)
    }

    fun entry(id: Int): CnGalEntry? {
        val o = JSONObject(Http.get("$baseUrl/api/entries/GetEntryView/$id?renderMarkdown=false", timeoutMs = 25_000))
        if (o.optInt("id", 0) <= 0) return null
        return CnGalEntry(
            id = o.optInt("id"),
            name = o.optString("name"),
            anotherName = o.optString("anotherName").ifBlank { null },
            intro = o.optString("briefIntroduction").ifBlank { null },
        )
    }
}
