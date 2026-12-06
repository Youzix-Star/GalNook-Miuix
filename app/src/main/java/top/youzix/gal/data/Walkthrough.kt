package top.youzix.gal.data

import top.youzix.gal.core.EndingType
import top.youzix.gal.core.Http
import top.youzix.gal.core.RouteSourceStatus
import top.youzix.gal.core.WalkthroughChart
import top.youzix.gal.core.WalkthroughSummary
import top.youzix.gal.core.WtCharacter
import top.youzix.gal.core.WtEnding
import top.youzix.gal.core.WtSection
import top.youzix.gal.core.WtSegment
import top.youzix.gal.core.WtStep
import org.json.JSONArray
import org.json.JSONObject

/**
 * 攻略路线数据源。
 *
 * 主力：NextMoe `/v2/catalog/walkthroughs`（实测可用，返回结构化 chart：章节/结局/选项段）。
 * 副源 CnGal：中文条目站，匿名读文章接口返回 401，没有可用的结构化路线数据，只作为中文补充提示。
 * 副源 2DFan：本环境出口被拦截（CONNECT 403），请求一次都发不出去。
 *
 * 副源的状态通过 [sourceStatuses] 暴露给 UI，不静默假装成功。
 */
class WalkthroughClient(private val baseUrl: String = "") {

    /**
     * 攻略列表。
     *
     * 这个接口很慢（实测 4–30 秒），R18 作品在 nsfw=false 时会一直挂到超时，
     * 所以先按当前设置请求，失败或为空时再用 nsfw=true 重试一次。
     * 重试成功会通过 [lastNsfwFallback] 告诉调用方「这是被 R18 过滤掉的」。
     */
    @Volatile
    var lastNsfwFallback: Boolean = false
        private set

    fun list(workId: String, nsfw: Boolean = true): List<WalkthroughSummary> {
        lastNsfwFallback = false
        val primary = if (nsfw) true else false
        val first = runCatching { fetch(workId, primary) }
        first.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        if (!nsfw) {
            val retry = runCatching { fetch(workId, true) }.getOrNull()
            if (!retry.isNullOrEmpty()) {
                lastNsfwFallback = true
                return retry
            }
        }
        first.exceptionOrNull()?.let { throw it }
        return first.getOrDefault(emptyList())
    }

    private fun fetch(workId: String, nsfw: Boolean): List<WalkthroughSummary> {
        if (baseUrl.isBlank()) return emptyList() // 开源版不内置线路：未配置 NextMoe 地址时直接返回空
        val url = "$baseUrl/catalog/walkthroughs?work_id=$workId&limit=20" + if (nsfw) "&nsfw=true" else ""
        // 重试一次，覆盖偶发的连接被重置。
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            try {
                val root = JSONObject(Http.get(url, timeoutMs = 45_000))
                val items = root.optJSONArray("items") ?: return emptyList()
                return (0 until items.length()).mapNotNull { i ->
                    items.optJSONObject(i)?.let(::parseSummary)
                }
            } catch (t: Throwable) {
                lastError = t
                if (attempt == 0) Thread.sleep(800)
            }
        }
        throw lastError ?: IllegalStateException("walkthrough 请求失败")
    }

    fun chart(id: String, nsfw: Boolean = true): WalkthroughChart {
        val url = "$baseUrl/catalog/walkthroughs/$id?view=full" + if (nsfw) "&nsfw=true" else ""
        val o = JSONObject(Http.get(url))
        val chart = o.optJSONObject("chart") ?: JSONObject()
        val sections = chart.optJSONArray("sections").objects().map { s ->
            WtSection(
                key = s.optString("key"),
                title = localized(s, "title") ?: s.optString("title"),
                characterKeys = s.optJSONArray("character_keys").strings(),
            )
        }
        val endings = chart.optJSONArray("endings").objects().map { e ->
            WtEnding(
                key = e.optString("key"),
                name = localized(e, "name") ?: e.optString("name"),
                type = EndingType.of(e.optString("ending_type")),
                characterKeys = e.optJSONArray("character_keys").strings(),
            )
        }
        val segments = chart.optJSONArray("segments").objects().map { g ->
            val from = g.optJSONObject("from_node")
            val to = g.optJSONObject("to_node")
            val steps = g.optJSONArray("steps").objects().mapNotNull { st ->
                val text = localized(st, "text") ?: st.optString("text")
                // 标题为空或字面量 "null" 的步骤直接丢掉。
                if (text.isBlank() || text.equals("null", ignoreCase = true)) return@mapNotNull null
                WtStep(
                    type = st.optString("step_type"),
                    text = text,
                    alternatives = st.optJSONArray("alternatives").objects()
                        .map { a -> localized(a, "text") ?: a.optString("text") }
                        .filter { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
                    remark = (localized(st, "remark") ?: st.optString("remark"))
                        .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
                    saveKey = st.optString("save_key").ifBlank { null },
                )
            }
            // 条件优先取机翻字段 condition_localized（NextMoe 把中文放在这里），
            // 再回退 localized.condition 与原始 condition；没有条件就保持 null，
            // 不再用「其他选项 / 备注」冒充条件（那是另外两项信息）。
            val condition = localizedValue(g, "condition_localized")
                ?: localized(g, "condition")
                ?: g.optString("condition").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            WtSegment(
                key = g.optString("key"),
                sectionKey = g.optString("section_key").ifBlank { null },
                fromNodeType = from?.optString("node_type"),
                fromNodeKey = from?.optString("key"),
                toNodeType = to?.optString("node_type"),
                toNodeKey = to?.optString("key"),
                condition = condition,
                requiresEndingKeys = g.optJSONArray("requires_ending_keys").strings(),
                steps = steps,
            )
        }
        val entry = chart.optJSONArray("entries").objects().firstOrNull()
        return WalkthroughChart(
            summary = parseSummary(o),
            sections = sections,
            endings = endings,
            segments = segments,
            entryLabel = entry?.let { localized(it, "label") ?: it.optString("label") },
        )
    }

    /** 优选中文本地化（含机翻），没有就回原文。 */
    /** 读取形如 {"zh-Hans": {"value": "..."}} 的本地化对象。 */
    private fun localizedValue(o: JSONObject, key: String): String? {
        val loc = o.optJSONObject(key) ?: return null
        for (lang in listOf("zh-Hans", "zh-Hant", "zh")) {
            val entry = loc.optJSONObject(lang) ?: continue
            val value = entry.optString("value")
            if (value.isNotBlank() && !value.equals("null", ignoreCase = true)) return value
        }
        return null
    }

    private fun localized(o: JSONObject, key: String): String? {
        val loc = o.optJSONObject("localized") ?: return null
        for (lang in listOf("zh-Hans", "zh-Hant", "zh")) {
            val entry = loc.optJSONObject(lang) ?: continue
            val value = entry.optString("value")
            if (value.isNotBlank()) return value
        }
        return null
    }

    private fun parseSummary(o: JSONObject): WalkthroughSummary = WalkthroughSummary(
        id = o.optString("id"),
        workId = o.optString("work_id"),
        source = o.optString("source"),
        sourceUrl = o.optString("source_url").ifBlank { null },
        sourceAuthor = o.optString("source_author").ifBlank { null },
        sourceUpdatedOn = o.optString("source_updated_on").ifBlank { null },
        lang = o.optString("lang"),
        endingCount = o.optInt("ending_count"),
        saveCount = o.optInt("save_count"),
        segmentCount = o.optInt("segment_count"),
        characters = o.optJSONArray("characters").objects().map { c ->
            WtCharacter(
                key = c.optString("key"),
                name = localized(c, "display_name") ?: c.optString("display_name").ifBlank { c.optString("name") },
                characterId = c.optString("character_id").ifBlank { null },
            )
        },
    )

    companion object {
        /**
         * 三个源当前的真实状态。CnGal 与 2DFan 的结论来自本机实际请求：
         * CnGal 文章接口 401、词条接口匿名可读但无结构化路线；2DFan 出口被拦。
         */
        fun sourceStatuses(): List<RouteSourceStatus> = listOf(
            RouteSourceStatus("NextMoe", true, ""),
            RouteSourceStatus("CnGal", false, "词条可匿名查询，但没有结构化路线"),
            RouteSourceStatus("2DFan", false, "当前网络无法访问该站（连接被拒绝）"),
        )
    }
}

private fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}

private fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optString(it).ifBlank { null } }
}
