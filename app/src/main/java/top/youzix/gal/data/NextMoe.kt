package top.youzix.gal.data

import top.youzix.gal.core.Character
import top.youzix.gal.core.Company
import top.youzix.gal.core.Http
import top.youzix.gal.core.Source
import top.youzix.gal.core.Tag
import top.youzix.gal.core.IntroText
import top.youzix.gal.core.Relation
import top.youzix.gal.core.WorkDetail
import top.youzix.gal.core.WorkRating
import top.youzix.gal.core.WorkSummary
import org.json.JSONArray
import org.json.JSONObject

/**
 * NextMoe·未萌 开放 API (v2) —— 主选数据源。
 *
 * 文档: https://developer.nextmoe.dev/docs/v2
 * 匿名额度按 IP 计: 30 次/分、1000 次/日，所以上层必须走缓存（见 [top.youzix.gal.data.GalRepository]）。
 * 集合响应没有 {code,data} 外壳，`items` 就是数组本身；翻页只有 `next_cursor` 一种。
 */
class NextMoeClient(var baseUrl: String = DEFAULT_BASE) {

    /**
     * 应用密钥：带 Bearer 调用走 60 次/分 · 50,000 次/日 的应用额度，
     * 不带就只有匿名 30 次/分 · 1,000 次/日（按 IP）。密钥由用户在 NextMoe 控制台铸造。
     */
    private fun authGet(url: String, timeoutMs: Int = 15_000): String =
        if (API_KEY.isBlank()) Http.get(url, timeoutMs = timeoutMs)
        else Http.get(url, headers = mapOf("Authorization" to "Bearer $API_KEY"), timeoutMs = timeoutMs)

    data class Page(val items: List<WorkSummary>, val nextCursor: String?)

    /** 列表只需要标题/封面/评分；include 越多服务端越慢（实测 titles+covers 就比全量快一倍）。 */
    private val includeList = "titles,covers,ratings"

    fun listWorks(
        query: String? = null,
        sort: String = "popularity",
        cursor: String? = null,
        limit: Int = 24,
        tagId: String? = null,
        companyId: String? = null,
        olang: String? = null,
        contentRating: String? = null,
        platform: String? = null,
        year: Int? = null,
        minScore: Double? = null,
        nsfw: Boolean = false,
    ): Page {
        val params = mutableListOf(
            "limit" to limit.toString(),
            "include" to includeList,
            "nsfw" to nsfw.toString(),
        )
        if (!query.isNullOrBlank()) {
            params += "q" to query
            if (sort != "all") params += "sort" to if (sort == "popularity") "relevance" else sort
        } else if (sort != "all") {
            // all = 服务端默认排序（官方推荐），不传 sort 字段。
            params += "sort" to sort
        }
        cursor?.let { params += "cursor" to it }
        tagId?.let { params += "tag_id" to it }
        companyId?.let { params += "company_id" to it }
        olang?.let { params += "olang" to it }
        contentRating?.let { params += "content_rating" to it }
        platform?.let { params += "platform" to it }
        year?.let { params += "year" to it.toString() }
        minScore?.let { params += "score_min" to it.toString() }

        val json = authGet(baseUrl + "/v2/catalog/works?" + encode(params))
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: JSONArray()
        return Page((0 until items.length()).map { parseSummary(items.getJSONObject(it)) }, root.optString("next_cursor").ifBlank { null })
    }

    /** 官方/商店链接（NextMoe 的 works/{id}/links 子资源）。拿不到就返回空列表。 */
    fun links(workId: String): List<Pair<String, String>> = runCatching {
        val root = JSONObject(authGet("$baseUrl/v2/catalog/works/$workId/links", timeoutMs = 20_000))
        val arr = root.optJSONArray("items") ?: root.optJSONArray("links") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url")
            if (url.isBlank()) null else (o.optString("label").ifBlank { o.optString("site", "链接") }) to url
        }
    }.getOrDefault(emptyList())

    /**
     * 角色列表。NextMoe 的 characters 接口首次经常超时/空返回，这里连取两次；
     * 立绘取 figure，头像取 image，CV 取 voices 里的名字。
     */
    fun characters(workId: String, nsfw: Boolean = false): List<Character> {
        if (workId.isBlank() || workId.startsWith("vndb:")) return emptyList()
        repeat(2) { attempt ->
            val list = runCatching {
                val cj = JSONObject(
                    authGet(
                        "$baseUrl/v2/catalog/works/$workId/characters?limit=40&nsfw=$nsfw",
                        timeoutMs = 30_000,
                    ),
                )
                val arr = cj.optJSONArray("items") ?: JSONArray()
                (0 until arr.length()).mapNotNull { index ->
                    val o = arr.optJSONObject(index) ?: return@mapNotNull null
                    val image = o.optJSONObject("image")?.optString("url")?.ifBlank { null }
                    val figure = o.optJSONObject("figure")?.optString("url")?.ifBlank { null }
                    Character(
                        id = o.optString("id"),
                        name = zhName(o) ?: o.optString("display_name"),
                        displayName = o.optString("display_name").ifBlank { null },
                        // 作品详情页的角色网格用头像图（image）优先，回到前几版的展示；
                        // 立绘 figure 只给角色详情页的大图（bustUrl）用。
                        imageUrl = image ?: figure,
                        intro = o.optString("description").ifBlank { o.optString("intro") }.ifBlank { null },
                        cvs = o.optJSONArray("voices")?.let { voices ->
                            (0 until voices.length()).mapNotNull { i ->
                                val v = voices.optJSONObject(i) ?: return@mapNotNull null
                                v.optString("name")
                                    .ifBlank { v.optString("display_name") }
                                    .ifBlank { v.optString("label") }
                                    .ifBlank { null }
                            }
                        }.orEmpty(),
                        bustUrl = figure,
                    )
                }
            }.getOrDefault(emptyList())
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    fun workDetail(id: String, nsfw: Boolean = false): WorkDetail {
        // 部分条目在 nsfw=true 口径下直接 404（work not found），换 false 再试一次，别把 404 当崩溃抛给用户。
        val root = try {
            fetchWork(id, nsfw)
        } catch (e: top.youzix.gal.core.Http.HttpFailure) {
            if (e.status == 404 && nsfw) fetchWork(id, false) else throw e
        }
        val chars = characters(id, nsfw)
        val ratings = parseRatings(root.optJSONArray("ratings"))
        val tags = (root.optJSONArray("tags") ?: JSONArray()).let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Tag(o.optString("id"), o.optString("display_name"), o.optBoolean("is_sexual"))
            }
        }
        val companies = (root.optJSONArray("companies") ?: JSONArray()).let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Company(
                    id = o.optString("id"),
                    name = zhName(o) ?: o.optString("display_name"),
                    kind = o.optString("company_kind").ifBlank { null },
                    role = o.optString("attribution_role").ifBlank { null },
                )
            }
        }
        val intros = root.optJSONArray("intros") ?: JSONArray()
        val introList = (0 until intros.length()).mapNotNull { i ->
            val o = intros.optJSONObject(i) ?: return@mapNotNull null
            val value = o.optString("value")
            if (value.isBlank()) null else IntroText(
                lang = o.optString("lang"),
                text = value,
                source = o.optString("source").ifBlank { null },
                isMachine = o.optBoolean("is_machine", false),
            )
        }
        val intro = (introList.firstOrNull { it.lang == "zh-Hans" } ?: introList.firstOrNull())?.text
        val refs = (root.optJSONArray("refs") ?: JSONArray()).let { arr ->
            (0 until arr.length()).associate { i ->
                val o = arr.getJSONObject(i)
                o.optString("source") to o.optString("external_id")
            }
        }
        val relationArray = root.optJSONArray("relations") ?: JSONArray()
        val relations = (0 until relationArray.length()).mapNotNull { index ->
            val o = relationArray.optJSONObject(index) ?: return@mapNotNull null
            val work = o.optJSONObject("work") ?: return@mapNotNull null
            Relation(
                relationType = o.optString("relation_type"),
                phrase = o.optString("phrase").ifBlank { o.optString("relation_type") },
                workId = work.optString("id"),
                title = zhName(work) ?: work.optString("display_name"),
                coverUrl = work.optJSONObject("cover")?.optString("url")?.ifBlank { null },
            )
        }
        val banner = root.optJSONObject("banner")?.optString("url")?.ifBlank { null }
        val seriesName = root.optJSONObject("series")?.optString("display_name")?.ifBlank { null }
        val playtimes = root.optJSONArray("playtimes")
        val minutes = if (playtimes != null && playtimes.length() > 0) playtimes.getJSONObject(0).optInt("minutes", 0) else 0

        return WorkDetail(
            summary = parseSummary(root).copy(ratings = ratings),
            latin = root.optString("latin").ifBlank { null },
            olang = root.optString("olang").ifBlank { null },
            contentRating = root.optString("content_rating").ifBlank { null },
            intro = intro,
            tags = tags,
            companies = companies,
            characters = chars,
            playMinutes = minutes.takeIf { it > 0 },
            refs = refs,
            cachedAt = System.currentTimeMillis(),
            intros = introList,
            relations = relations,
            bannerUrl = banner,
            seriesName = seriesName,
        )
    }

    /** 详情请求本体：标签/简介/关联都要显式 include，否则返回空数组。 */
    private fun fetchWork(id: String, nsfw: Boolean): JSONObject = JSONObject(
        authGet(
            "$baseUrl/v2/catalog/works/$id?view=full&include=tags,intros,relations,covers,playtimes&nsfw=$nsfw",
            timeoutMs = 45_000,
        ),
    )

    fun listTags(limit: Int = 60, cursor: String? = null): Pair<List<Tag>, String?> {
        val url = buildString {
            append("$baseUrl/v2/catalog/tags?limit=$limit")
            if (cursor != null) append("&cursor=").append(cursor)
        }
        val root = JSONObject(authGet(url))
        val arr = root.optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Tag(o.optString("id"), o.optString("display_name"), o.optBoolean("is_sexual"))
        } to root.optString("next_cursor").ifBlank { null }
    }

    fun searchTags(q: String, limit: Int = 20): List<Tag> {
        val root = JSONObject(authGet("$baseUrl/v2/catalog/search?object=tag&q=" + enc(q) + "&limit=$limit"))
        val arr = root.optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Tag(o.optString("id"), o.optString("display_name"), o.optBoolean("is_sexual"))
        }
    }

    fun listCompanies(limit: Int = 60, cursor: String? = null): Pair<List<Company>, String?> {
        val url = buildString {
            append("$baseUrl/v2/catalog/companies?limit=$limit")
            if (cursor != null) append("&cursor=").append(cursor)
        }
        val root = JSONObject(authGet(url))
        val arr = root.optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Company(o.optString("id"), zhName(o) ?: o.optString("display_name"), o.optString("company_kind").ifBlank { null })
        } to root.optString("next_cursor").ifBlank { null }
    }

    private fun parseSummary(o: JSONObject): WorkSummary {
        val companies = o.optJSONArray("companies") ?: JSONArray()
        val company = if (companies.length() > 0) {
            val c = companies.getJSONObject(0)
            zhName(c) ?: c.optString("display_name")
        } else null
        return WorkSummary(
            id = o.optString("id"),
            title = o.optString("display_name"),
            titleZh = zhName(o),
            company = company,
            releaseDate = o.optString("release_date").ifBlank { null },
            coverUrl = o.optJSONObject("cover")?.optString("url")?.ifBlank { null },
            ratings = parseRatings(o.optJSONArray("ratings")),
            source = Source.NEXTMOE,
        )
    }

    private fun zhName(o: JSONObject): String? {
        val loc = o.optJSONObject("localized") ?: return null
        return loc.optJSONObject("zh-Hans")?.optString("value")?.ifBlank { null }
    }

    /** 会社搜索命中（/v2/catalog/search?object=company）。 */
    data class CompanyHit(
        val id: String,
        val name: String,
        val latin: String?,
        val kind: String?,
    )

    /** 角色表情包（/v2/sticker/characters/{id}/stickers）。 */
    data class Sticker(val id: String, val url: String, val thumbUrl: String)

    /** 作品截图/CG（/v2/catalog/works/{id}/screenshots）。source 取值：getchu / vndb / dlsite / … */
    data class WorkScreenshot(
        val url: String,
        val width: Int,
        val height: Int,
        val sexual: Int,
        val source: String,
    )

    /** 游标分页：nextCursor 为 null 表示已到末页（契约：末页不带 next_cursor 键）。 */
    data class ScreenshotPage(val items: List<WorkScreenshot>, val nextCursor: String?)

    /** 拉一页作品截图。limit 默认 50；排序：Getchu 优先，其次 VNDB，其余在后。 */
    fun screenshots(workId: String, nsfw: Boolean, cursor: String?, limit: Int = 50): ScreenshotPage {
        val url = buildString {
            append("$baseUrl/v2/catalog/works/").append(enc(workId)).append("/screenshots?limit=").append(limit)
            if (nsfw) append("&nsfw=true")
            if (!cursor.isNullOrBlank()) append("&cursor=").append(enc(cursor))
        }
        val root = JSONObject(authGet(url, timeoutMs = 20_000))
        val arr = root.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val u = o.optString("url").ifBlank { null } ?: return@mapNotNull null
            WorkScreenshot(
                url = u,
                width = o.optInt("width", 0),
                height = o.optInt("height", 0),
                sexual = o.optInt("sexual", 0),
                source = o.optString("source"),
            )
        }
        fun rank(src: String): Int = when {
            src.equals("getchu", ignoreCase = true) -> 0
            src.equals("vndb", ignoreCase = true) -> 1
            else -> 2
        }
        return ScreenshotPage(items.sortedWith(compareBy { rank(it.source) }), root.optString("next_cursor").ifBlank { null })
    }

    /** 按会社/发行商/开发商名字搜会社，返回 catalog 会社 id，点进去用 company_id 反查作品。 */
    fun searchCompanies(q: String, limit: Int = 20): List<CompanyHit> {
        if (q.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(
                authGet("$baseUrl/v2/catalog/search?object=company&q=" + enc(q) + "&limit=$limit&nsfw=true", timeoutMs = 20_000),
            )
            val arr = root.optJSONArray("items") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                if (o.optString("target_object") != "company") return@mapNotNull null
                CompanyHit(
                    id = o.optString("id"),
                    name = zhName(o) ?: o.optString("display_name"),
                    latin = o.optString("latin").ifBlank { null },
                    kind = o.optString("tier").ifBlank { null },
                )
            }
        }.getOrDefault(emptyList())
    }

    /** 一个角色的全部已发布表情包（thumb 320px 列表用，url 原图查看/下载用）。 */
    fun stickers(characterId: String): List<Sticker> {
        if (characterId.isBlank() || characterId.startsWith("vndb:")) return emptyList()
        repeat(2) { attempt ->
            val list = runCatching {
                val root = JSONObject(
                    authGet("$baseUrl/v2/sticker/characters/$characterId/stickers?limit=100", timeoutMs = 30_000),
                )
                val arr = root.optJSONArray("items") ?: JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val img = o.optJSONObject("image") ?: return@mapNotNull null
                    val url = img.optString("url").ifBlank { null } ?: return@mapNotNull null
                    Sticker(
                        id = o.optString("id"),
                        url = url,
                        thumbUrl = img.optString("thumb_url").ifBlank { url },
                    )
                }
            }.getOrDefault(emptyList())
            if (list.isNotEmpty() || attempt == 1) return list
        }
        return emptyList()
    }

    companion object {
        const val DEFAULT_BASE = ""

        /** NextMoe 应用密钥：开源版不内置，可在 NextMoe 控制台铸造后填入此常量（留空走匿名额度）。 */
        const val API_KEY = ""
    }

    private fun parseRatings(arr: JSONArray?): List<WorkRating> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val source = o.optString("source")
            val score = o.optDouble("score", Double.NaN)
            if (score.isNaN()) return@mapNotNull null
            WorkRating(
                source = Source.of(source),
                sourceKey = source,
                score = score,
                scale = scaleFor(source, score),
                votes = o.optInt("vote_count", 0),
            )
        }
    }

    private fun encode(params: List<Pair<String, String>>): String =
        params.joinToString("&") { (k, v) -> k + "=" + enc(v) }

    private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}

/**
 * 各来源的评分刻度并不统一（DLsite 是 5 分制、批评空间是 100 分制），
 * 所以这里保留原始分值 + 刻度，UI 必须同时显示来源。
 */
internal fun scaleFor(source: String, score: Double): Double = when (source.lowercase()) {
    "dlsite" -> 5.0
    "erogamescape", "vndb", "steam" -> 100.0
    "bangumi", "nextmoe" -> 10.0
    else -> when {
        score <= 5.0 -> 5.0
        score <= 10.0 -> 10.0
        else -> 100.0
    }
}
