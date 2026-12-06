package top.youzix.gal.data

import top.youzix.gal.core.Http
import top.youzix.gal.core.ResourceItem
import top.youzix.gal.core.ResourceSource
import org.json.JSONObject
import java.net.URLEncoder

/**
 * SearchGal 聚合搜索（2DFan 等资源站不再直连，改由它聚合）。
 *
 * 实测协议（实例地址自配）：POST /gal，form 字段 game=<关键词>，
 * 响应体是多行 JSON：{total} / {progress,result{name,tags,items[{name,url}]}} / {done}，
 * 每行 result 是一个资源站；tags 里 NoReq = 免登录直链，Login/LoginPay/LoginRep = 需登录，
 * magic = 需魔法，SuDrive/NoSplDrive/SplDrive/MixDrive = 网盘类型。
 *
 * 产品只要「免登录直链」：丢掉 magic 源（国内直连不通）、只留 NoReq 源、
 * 每源截断并全局去重。任何失败返回空列表 + lastError，不伪造结果。
 */
class SearchGalClient(private val baseUrl: String = DEFAULT_BASE) {
    var lastError: String? = null
        private set


    fun search(
        keyword: String,
        onlyPrimary: Boolean = false,
        onPartial: ((List<ResourceSource>) -> Unit)? = null,
    ): List<ResourceSource> {
        if (keyword.isBlank()) return emptyList()
        lastError = null
        // 三条线路并发查询；同名站取条目多的那份：自建实例（最新版）部分站点适配器失效、
        // 同站条目也常少于官方旧版部署，netlify/0721 旧版用于补缺与兜底。
        val lines = (if (onlyPrimary) listOf(baseUrl) else listOf(baseUrl) + EXTRA_LINES)
            .map { it.trimEnd('/') }
            .filter { it.isNotBlank() }
            .distinct()
        // 流式渐进（vc117）：三线路并发，SSE 每完成一个站就并入共享结果表并回调
        // onPartial；同名站取条目多的那份。各线 SSE 自然结束收尾（单线 20 秒截断），
        // 不再有固定的补全窗口，最坏等待从「首线 + 补全窗」缩到单线上限。
        val best = java.util.concurrent.ConcurrentHashMap<String, ResourceSource>()
        val order = java.util.concurrent.CopyOnWriteArrayList<String>()
        val lock = Any()
        fun publish(source: ResourceSource): Boolean = synchronized(lock) {
            val cur = best[source.platform]
            val improved = cur == null || source.items.size > cur.items.size
            if (improved) {
                best[source.platform] = source
                if (!order.contains(source.platform)) order.add(source.platform)
            }
            improved
        }
        fun snapshot(): List<ResourceSource> = synchronized(lock) { order.mapNotNull { best[it] } }
        val threads = lines.map { line ->
            Thread {
                try {
                    fetchStream(line, keyword) { src -> if (publish(src)) onPartial?.invoke(snapshot()) }
                } catch (t: Throwable) {
                    lastError = t.message ?: t.javaClass.simpleName
                }
            }.apply { isDaemon = true; start() }
        }
        threads.forEach { it.join() }
        return snapshot()
    }

    /** 单线 SSE 流式：一个站的 result 块完成即回调，不等整条流读完。 */
    private fun fetchStream(line: String, keyword: String, onSource: (ResourceSource) -> Unit) {
        val body = "game=" + URLEncoder.encode(keyword, "UTF-8")
        // 实测：站点 SSE 流正常 10–31 秒完成；20 秒截断（vc115 收紧），挂死线路不再拖慢整体。
        val seenUrls = mutableSetOf<String>()
        Http.postFormLines("$line/gal", body, timeoutMs = FIRST_WINDOW_MS) { raw ->
            val text = raw.trim().removePrefix("data:").trim()
            if (!text.startsWith("{")) return@postFormLines
            val o = runCatching { JSONObject(text) }.getOrNull() ?: return@postFormLines
            val result = o.optJSONObject("result") ?: return@postFormLines
            val tags = result.optJSONArray("tags")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).ifBlank { null } }
            } ?: emptyList()
            // 站点一律保留（包括需要登录、需要魔法、没有 tags 的），点开走浏览器/应用内打开。
            val items = result.optJSONArray("items")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val it = arr.optJSONObject(i) ?: return@mapNotNull null
                    val url = it.optString("url")
                    if (url.isBlank() || !seenUrls.add(url)) return@mapNotNull null
                    ResourceItem(it.optString("name"), url)
                }
            } ?: emptyList()
            if (items.isEmpty()) return@postFormLines
            onSource(
                ResourceSource(
                    platform = result.optString("name").ifBlank { "资源站" },
                    tags = tags,
                    items = items.take(MAX_PER_PLATFORM),
                ),
            )
        }
    }

    companion object {
        /** 单线/总体预算（毫秒）：fetch 20 秒截断，search 第一窗口同值。 */
        const val FIRST_WINDOW_MS = 20_000
        /** 首线出结果后，其余线路的补全窗口（毫秒）。 */
        const val TAIL_WINDOW_MS = 10_000L

        /** 实例地址：开源版不内置任何线路，设置页可自填，或构建期经 local.properties（galnook.searchgal.url，自行接线）。 */
        const val DEFAULT_BASE = ""

        /** 补充线路：开源版不内置，用户可在设置页或自行接线添加。 */
        private val EXTRA_LINES = listOf<String>()

        /** 单个源最多展示 20 条（实测有源一次返回 200 条）。 */
        private const val MAX_PER_PLATFORM = 40
    }
}
