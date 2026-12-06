package top.youzix.gal.data

import android.util.LruCache
import top.youzix.gal.core.Http
import top.youzix.gal.core.Character
import top.youzix.gal.core.CnGalEntry
import top.youzix.gal.core.ResourceSource
import top.youzix.gal.core.YmgalGame
import top.youzix.gal.core.PlayState
import top.youzix.gal.core.Review
import top.youzix.gal.core.Route
import top.youzix.gal.core.RouteNode
import top.youzix.gal.core.RouteSourceStatus
import top.youzix.gal.core.WalkthroughChart
import top.youzix.gal.core.WalkthroughSummary
import top.youzix.gal.core.Source
import top.youzix.gal.core.Tag
import top.youzix.gal.core.UserRecord
import top.youzix.gal.core.WorkDetail
import top.youzix.gal.core.WorkSummary

/**
 * 数据聚合层。
 *
 * 策略（对应规格里的信息获取段）：
 *  1. NextMoe 为主选；VNDB 为次选，主选抛错时自动降级，并把实际来源随数据一起返回。
 *  2. 匿名额度只有 30 次/分钟，所以列表与详情都先进内存/磁盘缓存，TTL 内不发请求。
 *  3. 详情先读本地库（离线可看），网络成功后再覆盖。
 *  4. 评分保留原始刻度与来源，不做跨源平均。
 */
class GalRepository(
    private val db: GalDatabase,
    private val nextMoe: NextMoeClient = NextMoeClient(),
    private val vndb: VndbClient = VndbClient(),
    private val walkthroughClient: WalkthroughClient = WalkthroughClient(),
) {
    private val ymgal = YmgalClient()
    private val cngal = CnGalClient()

    /** SearchGal 实例地址可配（公共实例在本机出口不可达）。 */
    var searchGalBaseUrl: String = SearchGalClient.DEFAULT_BASE

    /** 与设置页开关同步；R18 默认关闭，关着时所有请求带 nsfw=false。 */
    var nsfw: Boolean = false

    /** 「全部」列表优先加载哪个源：mix（混排）/ nextmoe / vndb。 */
    var loadPriority: String = "mix"

    private data class Cached<T>(val value: T, val at: Long)

    private val listCache = LruCache<String, Cached<List<WorkSummary>>>(32)
    private val detailCache = LruCache<String, Cached<WorkDetail>>(16)

    /** 记录最近一次成功的数据来源，用于 UI 上的来源提示。 */
    var lastSource: Source = Source.NEXTMOE
        private set
    var lastFallbackReason: String? = null
        private set

    fun recommend(sort: String = "popularity", limit: Int = 24): List<WorkSummary> {
        val key = "list:$sort:$limit:$nsfw"
        listCache.get(key)?.let { if (fresh(it.at, LIST_TTL)) return it.value }
        return try {
            val page = nextMoe.listWorks(sort = sort, limit = limit, nsfw = nsfw)
            lastSource = Source.NEXTMOE
            lastFallbackReason = null
            db.saveSummaries(page.items)
            listCache.put(key, Cached(page.items, System.currentTimeMillis()))
            page.items
        } catch (t: Throwable) {
            lastFallbackReason = t.message
            lastSource = Source.VNDB
            // VNDB 对空关键词 + searchrank 排序直接回 400（issue 反馈的启动弹窗），空查询一律搜 galgame。
            val fallback = vndb.search("galgame", limit)
            db.saveSummaries(fallback)
            listCache.put(key, Cached(fallback, System.currentTimeMillis()))
            fallback
        }
    }

    fun search(
        query: String?,
        sort: String,
        cursor: String?,
        tagId: String? = null,
        companyId: String? = null,
        olang: String? = null,
        contentRating: String? = null,
        platform: String? = null,
        year: Int? = null,
        minScore: Double? = null,
    ): Pair<List<WorkSummary>, String?> {
        val key = "search:$query|$sort|$cursor|$tagId|$companyId|$olang|$contentRating|$platform|$year|$minScore|$nsfw"
        listCache.get(key)?.let { if (fresh(it.at, LIST_TTL)) return it.value to cursor }
        return try {
            val page = nextMoe.listWorks(
                query = query, sort = sort, cursor = cursor, tagId = tagId, companyId = companyId,
                olang = olang, contentRating = contentRating, platform = platform, year = year, minScore = minScore,
                nsfw = nsfw,
            )
            lastSource = Source.NEXTMOE
            lastFallbackReason = null
            db.saveSummaries(page.items)
            listCache.put(key, Cached(page.items, System.currentTimeMillis()))
            page.items to page.nextCursor
        } catch (t: Throwable) {
            lastFallbackReason = t.message
            lastSource = Source.VNDB
            val fallback = if (query.isNullOrBlank()) vndb.search("galgame") else vndb.search(query)
            db.saveSummaries(fallback)
            fallback to null
        }
    }

    /** 切换 API 线路（代理加速）。空值回到官方直连。 */
    fun setApiBase(url: String) {
        nextMoe.baseUrl = url.trim().ifBlank { NextMoeClient.DEFAULT_BASE }
    }

    /** 官方/商店链接（下载页用）。 */
    fun links(workId: String): List<Pair<String, String>> =
        if (workId.startsWith("vndb:")) emptyList() else nextMoe.links(workId)

    /** 角色列表：详情走缓存时可能拿不到，单独补拉。 */
    fun characters(id: String): List<top.youzix.gal.core.Character> =
        if (id.startsWith("vndb:")) emptyList() else nextMoe.characters(id, nsfw = nsfw)

    /**
     * vc117：Bangumi 互补回填（角色简介/立绘 + 中文社区标签）。详情页先显示
     * NextMoe 数据，这里在后台补 Bangumi 再回填；成功后写回缓存，下次命中
     * 缓存的详情也带全。失败静默（客户端内有 5 分钟冷却）。
     */
    fun enrichBangumi(d: top.youzix.gal.core.WorkDetail, workerBase: String?): top.youzix.gal.core.WorkDetail {
        if (d.summary.id.startsWith("vndb:")) return d
        val en = runCatching { BangumiClient.enrich(d, workerBase) }.getOrDefault(d)
        if (en !== d) {
            db.saveDetail(en)
            detailCache.put(d.summary.id, Cached(en, System.currentTimeMillis()))
        }
        return en
    }

    /** 标签搜索（搜索页「标签」模式用）：NextMoe 跨实体搜索 object=tag。 */
    fun searchTags(q: String): List<Tag> =
        if (q.isBlank()) emptyList() else runCatching { nextMoe.searchTags(q) }.getOrDefault(emptyList())

    fun detail(id: String, forceRefresh: Boolean = false): WorkDetail {
        detailCache.get(id)?.let { if (!forceRefresh && fresh(it.at, DETAIL_TTL)) return it.value }
        val cached = db.cachedDetail(id)
        if (!forceRefresh && cached != null && cached.cachedAt > 0 && fresh(cached.cachedAt, DETAIL_TTL)) return cached
        return try {
            val remote = if (id.startsWith("vndb:")) {
                vndb.byId(id.removePrefix("vndb:"))?.let { summary ->
                    WorkDetail(summary, null, null, null, null, emptyList(), emptyList(), emptyList(), null, emptyMap(), System.currentTimeMillis())
                }
            } else nextMoe.workDetail(id, nsfw = nsfw)
            var detail = remote ?: cached ?: throw IllegalStateException("作品 $id 无数据")
            // 主源没有评分时，用 refs 里的 VNDB id 兜底，保证「优先 NextMoe，取不到才 VNDB」。
            val vndbId = detail.refs["vndb"]
            if (detail.summary.ratings.isEmpty() && !vndbId.isNullOrBlank()) {
                val fb = runCatching { vndb.byId(vndbId) }.getOrNull()
                if (fb != null && fb.ratings.isNotEmpty()) {
                    detail = detail.copy(summary = detail.summary.copy(ratings = fb.ratings))
                }
            }
            lastSource = Source.NEXTMOE
            lastFallbackReason = null
            db.saveDetail(detail)
            db.markRecent(id)
            detailCache.put(id, Cached(detail, System.currentTimeMillis()))
            detail
        } catch (t: Throwable) {
            lastFallbackReason = t.message
            lastSource = Source.VNDB
            if (cached != null) {
                db.markRecent(id)
                cached
            } else if (t is top.youzix.gal.core.Http.HttpFailure && t.status == 404) {
                throw IllegalStateException("这个条目在数据源里不存在（HTTP 404），可能已被合并或删除。")
            } else {
                throw t
            }
        }
    }

    fun cachedDetailOrNull(id: String): WorkDetail? = detailCache.get(id)?.value ?: db.cachedDetail(id)

    fun tags(): List<Tag> = nextMoe.listTags(80).first

    fun companies(): List<top.youzix.gal.core.Company> = nextMoe.listCompanies(80).first

    /** 会社搜索（/v2/catalog/search?object=company）：按会社/发行商/开发商名找 catalog 会社。 */
    fun searchCompanies(q: String): List<NextMoeClient.CompanyHit> = nextMoe.searchCompanies(q)

    /** 会社名下的作品列表：catalog company_id 反查 works（含子公司不展开，一次拿完）。 */
    fun worksByCompany(companyId: String, nsfw: Boolean = false): List<WorkSummary> =
        runCatching { nextMoe.listWorks(companyId = companyId, limit = 60, nsfw = nsfw).items }.getOrDefault(emptyList())

    /** 角色表情包（/v2/sticker）：thumb 列表 + 原图查看/下载。 */
    fun characterStickers(characterId: String): List<NextMoeClient.Sticker> =
        runCatching { nextMoe.stickers(characterId) }.getOrDefault(emptyList())

    /** 作品截图/CG：直传 NextMoe，异常上抛由 ViewModel 捕获显示。 */
    fun screenshots(workId: String, nsfw: Boolean, cursor: String?): NextMoeClient.ScreenshotPage =
        nextMoe.screenshots(workId, nsfw, cursor)

    // ---------- user data ----------

    fun record(workId: String): UserRecord = db.record(workId) ?: UserRecord(workId)

    fun setState(workId: String, state: PlayState): UserRecord {
        val current = record(workId)
        val updated = current.copy(workId = workId, state = state)
        db.saveRecord(updated)
        return updated
    }

    fun toggleFavorite(workId: String): UserRecord {
        val current = record(workId)
        val updated = current.copy(favorite = !current.favorite)
        db.saveRecord(updated)
        return updated
    }

    fun setScore(workId: String, score: Double?): UserRecord {
        val current = record(workId)
        val updated = current.copy(score = score)
        db.saveRecord(updated)
        return updated
    }

    fun reviews(workId: String): List<Review> = db.reviews(workId)

    fun addReview(workId: String, score: Double?, content: String, spoiler: Boolean): List<Review> {
        db.addReview(workId, score, content, spoiler)
        return db.reviews(workId)
    }

    fun deleteReview(id: Long, workId: String): List<Review> {
        db.deleteReview(id)
        return db.reviews(workId)
    }

    fun stats() = db.stats()

    fun collection(state: PlayState?, favoriteOnly: Boolean = false) = db.records(state, favoriteOnly)

    fun recent(limit: Int = 5) = db.recentWorks(limit)

    // ---------- routes ----------

    fun routes(workId: String): List<Route> = db.routes(workId)

    fun allRoutes(): List<Route> = db.allRoutes()

    fun workTitles(): Map<String, String> = db.workTitles()

    fun saveSpeed(workId: String, results: List<Pair<String, Long>>) = db.saveSpeed(workId, results)

    fun speed(workId: String): Pair<Long, List<Pair<String, Long>>>? = db.speed(workId)

    /** R18 开关会改变列表口径，列表缓存必须整体作废。 */
    fun clearListCache() = listCache.evictAll()

    fun saveRoute(route: Route): Long = db.upsertRoute(route)

    fun deleteRoute(id: Long) = db.deleteRoute(id)

    fun nodes(routeId: Long): List<RouteNode> = db.nodes(routeId)

    fun clearDetailCache() = db.clearDetailCache()

    fun addNode(node: RouteNode): List<RouteNode> {
        db.addNode(node)
        return db.nodes(node.routeId)
    }

    fun deleteNode(id: Long, routeId: Long): List<RouteNode> {
        db.deleteNode(id)
        return db.nodes(routeId)
    }

    // ---------- 攻略路线（NextMoe 主力，CnGal / 2DFan 副源状态） ----------

    // ---------- 中文补充源 ----------

    /** 月幕：中文名 / 发行商 / 发售日。拿不到就返回 null，由 UI 说明。 */
    fun ymgalSupplement(title: String): YmgalGame? = runCatching {
        val hit = ymgal.search(title, 5).firstOrNull { it.chineseName != null } ?: ymgal.search(title, 1).firstOrNull()
        hit?.copy(intro = ymgal.intro(hit.gid))
    }.getOrNull()

    /** CnGal：中文条目简介（匿名 GET 实测可用）。 */
    fun cngalSupplement(title: String): CnGalEntry? = runCatching { cngal.match(title) }.getOrNull()

    /**
     * 封面匹配：按 Bangumi → NextMoe → VNDB 的顺序找，返回（封面地址, 来源）。
     * Hikarinagi 没有公开接口，跳过并如实返回说明。
     */
    fun matchCover(title: String): Pair<String?, String> {
        if (title.isBlank()) return null to "标题为空"
        val bangumi = runCatching {
            val body = org.json.JSONObject().put("keyword", title).put("limit", 1).toString()
            val json = Http.postJson(
                "https://api.bgm.tv/v0/search/subjects?limit=1",
                body,
                headers = mapOf("User-Agent" to "GalNook/1.0.7 (Android)"),
                timeoutMs = 20_000,
            )
            org.json.JSONObject(json).optJSONArray("data")
                ?.optJSONObject(0)?.optJSONObject("images")?.optString("large")
        }.getOrNull()
        if (!bangumi.isNullOrBlank()) return bangumi to "Bangumi"
        val next = runCatching {
            nextMoe.listWorks(query = title, limit = 1, nsfw = nsfw).items.firstOrNull()?.coverUrl
        }.getOrNull()
        if (!next.isNullOrBlank()) return next to "NextMoe"
        val vndb = runCatching { vndb.search(title, 1).firstOrNull()?.coverUrl }.getOrNull()
        if (!vndb.isNullOrBlank()) return vndb to "VNDB"
        return null to "都没有找到，Hikarinagi 没有公开接口"
    }

    suspend fun resources(
        title: String,
        onlyPrimary: Boolean = false,
        onPartial: ((List<ResourceSource>) -> Unit)? = null,
    ): List<ResourceSource> = SearchGalClient(searchGalBaseUrl).search(title, onlyPrimary, onPartial)

    fun routeSources(): List<RouteSourceStatus> = WalkthroughClient.sourceStatuses()

    /** 上一次 walkthrough 请求是否是「R18 回退」拿到的。 */
    val walkthroughNsFwFallback: Boolean get() = walkthroughClient.lastNsfwFallback

    fun walkthroughs(workId: String): List<WalkthroughSummary> =
        if (workId.startsWith("vndb:")) emptyList() else walkthroughClient.list(workId, nsfw = nsfw)

    /** 忽略 R18 过滤再取一次（用于区分「作品是 R18 被过滤」和「真的没有」）。 */
    fun walkthroughsIncludingR18(workId: String): List<WalkthroughSummary> =
        if (workId.startsWith("vndb:")) emptyList() else walkthroughClient.list(workId, nsfw = true)

    fun walkthroughChart(id: String): WalkthroughChart = walkthroughClient.chart(id, nsfw = nsfw)

    /**
     * 把一份 NextMoe 攻略的 chart 落成本地路线：每个章节一条路线，
     * 选项段按顺序拆成节点，结局挂到对应角色线上。
     * 重复导入同一个 walkthrough 时先清掉旧的那份，避免堆叠。
     */
    /**
     * 「全部」：NextMoe 默认排序 + VNDB 全量，两源按页拼接。
     * 返回（本页作品, NextMoe 下一页 cursor, 下一个 VNDB 页号）。
     */
    fun worksAll(cursor: String?, vndbPage: Int, limit: Int = 24): Triple<List<WorkSummary>, String?, Int> {
        // 「全部」的第一屏（前 16 行 = 48 个）整块给用户选中的来源，第 17 行开始才两源混排。
        // 之前是按每页 24 个各掺一半，第一屏就已经在交替，看起来不像「优先加载」。
        if (loadPriority != "mix" && cursor == null) {
            return if (loadPriority == "vndb") {
                val vndbItems = runCatching { vndb.page(vndbPage.coerceAtLeast(1), PRIORITY_ROWS) }.getOrDefault(emptyList())
                val nextItems = if (vndbItems.size >= PRIORITY_ROWS) {
                    emptyList()
                } else {
                    runCatching { nextMoe.listWorks(cursor = null, limit = PRIORITY_ROWS, nsfw = nsfw) }
                        .getOrNull()?.items ?: emptyList()
                }
                Triple(
                    (vndbItems + nextItems).distinctBy { it.id },
                    runCatching { nextMoe.listWorks(cursor = null, limit = limit, nsfw = nsfw) }.getOrNull()?.nextCursor,
                    if (vndbItems.isEmpty()) vndbPage else vndbPage + 1,
                )
            } else {
                val first = runCatching { nextMoe.listWorks(cursor = null, limit = PRIORITY_ROWS, nsfw = nsfw) }.getOrNull()
                val items = first?.items ?: emptyList()
                if (items.size >= PRIORITY_ROWS) {
                    // 首选源自己就够 48 个，这一屏完全不给 VNDB，页号也不往前推。
                    return Triple(items.distinctBy { it.id }, first?.nextCursor, vndbPage)
                }
                val vndbItems = runCatching { vndb.page(vndbPage.coerceAtLeast(1), PRIORITY_ROWS) }.getOrDefault(emptyList())
                Triple(
                    (items + vndbItems).distinctBy { it.id },
                    first?.nextCursor,
                    if (vndbItems.isEmpty()) vndbPage else vndbPage + 1,
                )
            }
        }
        val next = runCatching { nextMoe.listWorks(cursor = cursor, limit = limit, nsfw = nsfw) }.getOrNull()
        val vndbItems = runCatching { vndb.page(vndbPage, limit) }.getOrDefault(emptyList())
        val nextItems = next?.items ?: emptyList()
        val items = (nextItems + vndbItems).distinctBy { it.id }
        return Triple(items, next?.nextCursor, if (vndbItems.isEmpty()) vndbPage else vndbPage + 1)
    }


    /** 这个关键词是不是 R18 作品：关掉 nsfw 的结果里没有、打开后才有，就算命中。 */
    fun probeR18(query: String): Boolean {
        if (query.isBlank()) return false
        val safe = runCatching {
            nextMoe.listWorks(query = query, limit = 10, nsfw = false).items.map { it.id }.toSet()
        }.getOrDefault(emptySet())
        val all = runCatching {
            nextMoe.listWorks(query = query, limit = 10, nsfw = true).items
        }.getOrDefault(emptyList())
        return all.any { it.id !in safe }
    }

    /** 某个标签下的作品（NextMoe tag_id 过滤）。 */
    fun worksByTag(tagId: String, limit: Int = 60): List<WorkSummary> =
        nextMoe.listWorks(tagId = tagId, limit = limit).items

    fun importWalkthrough(
        workId: String,
        chart: WalkthroughChart,
        onlyCharacters: Set<String> = emptySet(),
    ): List<Route> {
        db.routes(workId)
            .filter { it.walkthroughId == chart.summary.id }
            .forEach { db.deleteRoute(it.id) }

        val sections = if (onlyCharacters.isEmpty()) {
            chart.sections
        } else {
            chart.sections.filter { section -> section.characterKeys.any { it in onlyCharacters } }
        }
        val usedEndings = mutableSetOf<String>()
        sections.forEachIndexed { index, section ->
            val charName = chart.summary.characters
                .firstOrNull { it.key in section.characterKeys }?.name
                ?: section.title
            val routeId = db.upsertRoute(
                Route(
                    workId = workId,
                    characterId = chart.summary.characters.firstOrNull { it.key in section.characterKeys }?.characterId,
                    characterName = charName,
                    title = section.title + " 线",
                    status = PlayState.NONE,
                    updatedAt = System.currentTimeMillis(),
                    source = "nextmoe",
                    sourceUrl = chart.summary.sourceUrl,
                    walkthroughId = chart.summary.id,
                ),
            )
            var order = 0
            // 结局跟着「这一段通向哪个结局」走：一个结局只挂在自己的那条线上，
            // 不再按角色重叠去匹配（美弥子线以前会同时出现在マリー线上）。
            // 没有 section_key（或指向了不存在的章节）的段落属于共通线，挂在第一条线最前面，
            // 之前这些段落被整段丢掉，看起来就是「某些线没有对应选项」。
            val orphanSegments = if (index == 0) {
                chart.segments.filter { seg ->
                    val key = seg.sectionKey
                    key.isNullOrBlank() || chart.sections.none { it.key == key }
                }
            } else {
                emptyList()
            }
            val sectionSegments = orphanSegments + chart.segments.filter { it.sectionKey == section.key }
            sectionSegments.forEach { segment ->
                // 每段先给一个段落头：从哪个存档/开头进入、这一段有什么条件。
                // 之前只有密密麻麻的步骤，结局又全堆在末尾，看不出哪几步属于同一条支线。
                val fromLabel = when (segment.fromNodeType) {
                    "entry" -> "从开头开始"
                    "save" -> "从存档 ${segment.fromNodeKey.orEmpty()} 开始"
                    else -> segment.fromNodeKey?.let { "从 $it 开始" } ?: "段落 ${order + 1}"
                }
                db.addNode(
                    RouteNode(
                        routeId = routeId,
                        label = fromLabel,
                        kind = "segment",
                        condition = segment.condition.orEmpty(),
                        orderIndex = order++,
                        notes = "",
                        stepType = "segment",
                    ),
                )
                segment.steps.forEach { step ->
                    // 标题为空的步骤直接丢弃，不再生成「段落」这类空节点。
                    val label = step.text.trim()
                    if (label.isEmpty()) return@forEach
                    db.addNode(
                        RouteNode(
                            routeId = routeId,
                            label = label,
                            kind = if (step.type == "choice") "choice" else "note",
                            // 段落条件已经放在段落头上，这里只留「需先完成」这种针对单步的要求。
                            condition = segment.requiresEndingKeys.takeIf { it.isNotEmpty() }
                                ?.joinToString("、", prefix = "需先完成：")
                                ?: "",
                            orderIndex = order++,
                            notes = step.remark ?: "",
                            stepType = step.type,
                            alternatives = step.alternatives,
                        ),
                    )
                }
                // 段落结束：这一段通向的结局，紧接着自己的选项后面显示。
                if (segment.toNodeType == "ending") {
                    val ending = chart.endings.firstOrNull { it.key == segment.toNodeKey }
                    if (ending != null && usedEndings.add(ending.key)) {
                        db.addNode(
                            RouteNode(
                                routeId = routeId,
                                label = ending.name.ifBlank { ending.type.label },
                                kind = "ending",
                                condition = "",
                                orderIndex = order++,
                                notes = ending.type.label,
                                stepType = "ending",
                            ),
                        )
                    }
                }
            }
            // 没被任何段落引用的结局（比如共通结局）挂到第一条线末尾，避免整条丢掉。
            if (index == 0) {
                chart.endings.filter { it.key !in usedEndings }.forEach { ending ->
                    if (!usedEndings.add(ending.key)) return@forEach
                    db.addNode(
                        RouteNode(
                            routeId = routeId,
                            label = ending.name.ifBlank { ending.type.label },
                            kind = "ending",
                            condition = "",
                            orderIndex = order++,
                            notes = ending.type.label,
                            stepType = "ending",
                        ),
                    )
                }
            }
        }
        return db.routes(workId)
    }

    /** 从 NextMoe 角色列表生成一条空路线骨架，条件留给用户自己填。 */
    fun createRouteFromCharacter(workId: String, character: Character): List<Route> {
        db.upsertRoute(
            Route(
                workId = workId,
                characterId = character.id,
                characterName = character.name,
                title = character.name + " 线",
                status = PlayState.PLAYING,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        return db.routes(workId)
    }

    /** 本地库导入：把外部工具导出的作品行写进缓存表，返回写入条数。 */
    fun importWorks(items: List<WorkSummary>): Int {
        if (items.isEmpty()) return 0
        db.saveSummaries(items)
        return items.size
    }

    private fun fresh(at: Long, ttlMs: Long) = System.currentTimeMillis() - at < ttlMs

    companion object {
        /** 优先加载的行数：首屏给选中的源。 */
        // 工作页是 3 列网格，16 行 = 48 个作品。前 16 行固定给用户选中的来源，
        // 第 17 行开始才让 NextMoe 与 VNDB 混排。
        private const val PRIORITY_ROWS = 48
        private const val LIST_TTL = 10 * 60 * 1000L
        private const val DETAIL_TTL = 60 * 60 * 1000L
    }
}
