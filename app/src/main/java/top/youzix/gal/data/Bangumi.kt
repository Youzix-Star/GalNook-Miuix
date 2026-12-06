package top.youzix.gal.data

import top.youzix.gal.core.Http
import top.youzix.gal.core.Tag
import top.youzix.gal.core.WorkDetail
import org.json.JSONArray
import org.json.JSONObject

/**
 * Bangumi（bgm.tv）官方 API 客户端，角色信息互补用：
 * NextMoe 的角色接口带 CV、头像和中文译名但没有简介文本；Bangumi 的角色接口带
 * 完整日文简介和代表图。vc117 起走自家 Worker 反代（/bgm/，实测 CF 出口可达
 * Bangumi），直连 api.bgm.tv 只作兜底——不少网络出口直连不上，之前版本因此
 * 全部静默失败。
 * 角色定位不再搜作品条目（标题带符号的作品搜不准），改为按角色名直接搜
 * /v0/search/characters 并做名字精确匹配，撞名不误配；标签走 /v0/search/subjects
 * 定位条目（标题清洗后相关性首位且互含才采用），拿到 tags 去重合并进标签墙。
 * 任何失败都静默返回原数据，绝不影响详情页主流程。
 */
object BangumiClient {
    private const val DIRECT = "https://api.bgm.tv"
    private val UA = mapOf(
        "User-Agent" to "GalNook/" + top.youzix.gal.BuildConfig.VERSION_NAME + " (https://github.com/Xiao-youyu/GalNook)",
        "Accept" to "application/json",
    )

    data class BgChar(val id: String, val name: String, val summary: String?, val imageUrl: String?)

    /** 失败后的冷却：Bangumi 连不通时别在每个详情页都白等一轮超时。 */
    @Volatile private var lastFailureAt: Long = 0
    private const val COOLDOWN_MS = 300_000L

    private fun nameKey(s: String): String =
        s.replace(" ", "").replace("　", "").replace("\u00A0", "")

    /** 搜索关键词清洗：去掉标题里常带的符号（千恋＊万花 → 千恋万花）。 */
    private fun cleanKeyword(s: String): String =
        s.replace(Regex("[*＊×✕。．·・~～!！?？:：：、,，\\s]+"), "").trim()

    private fun bases(workerBase: String?): List<String> {
        val l = mutableListOf<String>()
        if (!workerBase.isNullOrBlank()) l += workerBase.trimEnd('/') + "/bgm"
        l += DIRECT
        return l
    }

    private fun post(path: String, body: String, workerBase: String?, timeoutMs: Int): String {
        var last: Throwable? = null
        for (b in bases(workerBase)) {
            try {
                return Http.postJson(b + path, body, headers = UA, timeoutMs = timeoutMs)
            } catch (t: Throwable) {
                last = t
            }
        }
        throw last ?: IllegalStateException("bangumi unavailable")
    }

    private fun get(path: String, workerBase: String?, timeoutMs: Int): String {
        var last: Throwable? = null
        for (b in bases(workerBase)) {
            try {
                return Http.get(b + path, headers = UA, timeoutMs = timeoutMs)
            } catch (t: Throwable) {
                last = t
            }
        }
        throw last ?: IllegalStateException("bangumi unavailable")
    }

    /** 按角色名搜索并精确匹配（前 10 条里找同名）。 */
    private fun searchCharacter(name: String, workerBase: String?, timeoutMs: Int): BgChar? {
        val body = JSONObject().put("keyword", name).toString()
        val sroot = JSONObject(post("/v0/search/characters", body, workerBase, timeoutMs))
        val arr = sroot.optJSONArray("data") ?: return null
        val key = nameKey(name)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (nameKey(o.optString("name")) != key) continue
            val img = o.optJSONObject("images")?.optString("large")?.ifBlank { null }
            return BgChar(
                id = o.optString("id"),
                name = key,
                summary = o.optString("summary").ifBlank { null },
                imageUrl = img?.takeIf { it.isNotBlank() },
            )
        }
        return null
    }

    /** 作品 Bangumi 标签：subject 定位（清洗标题，首位结果名互含才采用）。 */
    fun subjectTags(title: String, workerBase: String?, timeoutMs: Int = 8000): List<String> {
        val kw = cleanKeyword(title)
        if (kw.isBlank()) return emptyList()
        val body = JSONObject()
            .put("keyword", kw)
            .put("filter", JSONObject().put("type", JSONArray().put(4)))
            .toString()
        val sroot = JSONObject(post("/v0/search/subjects", body, workerBase, timeoutMs))
        val arr = sroot.optJSONArray("data") ?: return emptyList()
        var sid: String? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val nm = nameKey(o.optString("name"))
            if (nm == nameKey(kw) || nm.contains(nameKey(kw)) || nameKey(kw).contains(nm)) {
                sid = o.optString("id")
                break
            }
        }
        sid ?: return emptyList()
        val s = JSONObject(get("/v0/subjects/$sid", workerBase, timeoutMs))
        val tags = s.optJSONArray("tags") ?: return emptyList()
        return (0 until tags.length()).mapNotNull { i ->
            tags.optJSONObject(i)?.optString("name")?.ifBlank { null }
        }
    }

    /** 合并入口：角色简介/立绘逐个补，作品标签去重追加。任何失败静默。 */
    fun enrich(detail: WorkDetail, workerBase: String?): WorkDetail {
        if (System.currentTimeMillis() - lastFailureAt < COOLDOWN_MS) return detail
        try {
            // 角色：NextMoe 已带简介/立绘的不重复查；逐个串行，总预算 15 秒。
            val started = System.currentTimeMillis()
            var chars = detail.characters
            for (idx in chars.indices) {
                val ch = chars[idx]
                if (ch.intro?.isNotBlank() == true && ch.bustUrl != null) continue
                if (System.currentTimeMillis() - started > 15_000) break
                val m = try {
                    searchCharacter(ch.displayName ?: ch.name, workerBase, 8000)
                } catch (t: Throwable) {
                    throw t // 第一个网络失败就交给外层冷却，后续不白试
                }
                if (m == null) continue
                chars = chars.toMutableList().also {
                    it[idx] = ch.copy(
                        intro = ch.intro?.ifBlank { null } ?: m.summary,
                        bustUrl = ch.bustUrl?.ifBlank { null } ?: m.imageUrl,
                    )
                }
            }
            // 标签：Bangumi 中文社区标签，去重追加到标签墙尾部。
            val existing = detail.tags.map { it.name }.toSet()
            val extra = runCatching { subjectTags(detail.summary.title, workerBase, 8000) }
                .getOrDefault(emptyList())
                .filter { it !in existing }
                .take(12)
                .map { Tag(id = "bangumi:$it", name = it, isSexual = false) }
            var detail = if (chars != detail.characters) detail.copy(characters = chars) else detail
            if (extra.isNotEmpty()) detail = detail.copy(tags = detail.tags + extra)
            return detail
        } catch (t: Throwable) {
            lastFailureAt = System.currentTimeMillis()
            return detail
        }
    }
}
