package top.youzix.gal.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import top.youzix.gal.core.Character
import top.youzix.gal.core.IntroText
import top.youzix.gal.core.Relation
import top.youzix.gal.core.PlayState
import top.youzix.gal.core.Review
import top.youzix.gal.core.Route
import top.youzix.gal.core.RouteNode
import top.youzix.gal.core.Source
import top.youzix.gal.core.Tag
import top.youzix.gal.core.UserRecord
import top.youzix.gal.core.WorkDetail
import top.youzix.gal.core.WorkRating
import top.youzix.gal.core.WorkSummary
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地库：作品缓存、用户记录、评论、路线全部落在 SQLite。
 * 没有用 Room —— 这个工程不需要注解处理器，少一层 KSP 就少一类版本冲突。
 */
class GalDatabase(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE works(
            id TEXT PRIMARY KEY, title TEXT NOT NULL, title_zh TEXT, company TEXT,
            release_date TEXT, cover_url TEXT, olang TEXT, content_rating TEXT,
            intro TEXT, latin TEXT, play_minutes INTEGER, refs TEXT, source TEXT,
            extras TEXT, cached_at INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE work_tags(work_id TEXT NOT NULL, tag_id TEXT, name TEXT NOT NULL,
            is_sexual INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(work_id, name))""")
        db.execSQL("""CREATE TABLE work_ratings(work_id TEXT NOT NULL, source TEXT NOT NULL,
            score REAL NOT NULL, scale REAL NOT NULL, votes INTEGER NOT NULL,
            PRIMARY KEY(work_id, source))""")
        db.execSQL("""CREATE TABLE work_characters(work_id TEXT NOT NULL, char_id TEXT NOT NULL,
            name TEXT NOT NULL, image_url TEXT, display_name TEXT, intro TEXT, bust_url TEXT, PRIMARY KEY(work_id, char_id))""")
        db.execSQL("""CREATE TABLE records(work_id TEXT PRIMARY KEY, state TEXT NOT NULL DEFAULT 'none',
            favorite INTEGER NOT NULL DEFAULT 0, score REAL, updated_at INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE recent(work_id TEXT PRIMARY KEY, viewed_at INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE reviews(id INTEGER PRIMARY KEY AUTOINCREMENT, work_id TEXT NOT NULL,
            score REAL, content TEXT NOT NULL, spoiler INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE routes(id INTEGER PRIMARY KEY AUTOINCREMENT, work_id TEXT NOT NULL,
            character_id TEXT, character_name TEXT NOT NULL, title TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT 'none', updated_at INTEGER NOT NULL,
            source TEXT NOT NULL DEFAULT 'local', source_url TEXT, walkthrough_id TEXT)""")
        db.execSQL("""CREATE TABLE route_nodes(id INTEGER PRIMARY KEY AUTOINCREMENT, route_id INTEGER NOT NULL,
            label TEXT NOT NULL, kind TEXT NOT NULL, condition TEXT NOT NULL DEFAULT '',
            order_index INTEGER NOT NULL, notes TEXT NOT NULL DEFAULT '',
            step_type TEXT NOT NULL DEFAULT 'note', alternatives TEXT)""")
        db.execSQL("CREATE TABLE speed_cache(work_id TEXT PRIMARY KEY, at INTEGER NOT NULL, data TEXT NOT NULL)")
        db.execSQL("CREATE INDEX idx_reviews_work ON reviews(work_id)")
        db.execSQL("CREATE INDEX idx_nodes_route ON route_nodes(route_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 只清「作品缓存」，收藏 / 游玩记录 / 自建路线 / 最近浏览一律保留。
        if (oldVersion < 2) {
            listOf("work_tags", "work_ratings", "work_characters", "works").forEach {
                db.execSQL("DELETE FROM $it")
            }
        }
        // v3：详情缓存新增 extras（intros / relations / banner / series），旧行没有这一列，清空重拉。
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE works ADD COLUMN extras TEXT") }
            db.execSQL("DELETE FROM works")
        }
        // v6：旧版把 JSON 的 null 读成字符串 "null" 写进攻略节点，这里清掉。
        if (oldVersion < 6) {
            db.execSQL("DELETE FROM route_nodes WHERE trim(label) = '' OR lower(trim(label)) = 'null'")
            db.execSQL("UPDATE route_nodes SET condition = '' WHERE lower(trim(condition)) = 'null'")
        }
        // v5：下载测速结果按作品持久化，下次打开弹窗直接显示。
        if (oldVersion < 5) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS speed_cache(work_id TEXT PRIMARY KEY, at INTEGER NOT NULL, data TEXT NOT NULL)""")
        }
        // v7：work_characters 补存 display_name / intro / bust_url（vc116 加 displayName 字段后
        // 缓存读回按位置参数赋值错位，头像全空；这次顺手把角色简介和立绘也持久化，
        // 第二次进详情不再丢 Bangumi 补充数据）。
        if (oldVersion < 7) {
            listOf("display_name", "intro", "bust_url").forEach { col ->
                runCatching { db.execSQL("ALTER TABLE work_characters ADD COLUMN $col TEXT") }
            }
        }
        // v4：此前列表摘要把 cached_at 写成当前时间，详情被误判为已缓存，四个 tab 全空，清掉重拉。
        if (oldVersion < 4) {
            listOf("work_tags", "work_ratings", "work_characters", "works").forEach {
                db.execSQL("DELETE FROM $it")
            }
        }
    }

    // ---------------- works cache ----------------

    fun saveDetail(detail: WorkDetail) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val s = detail.summary
            db.insertWithOnConflict("works", null, ContentValues().apply {
                put("id", s.id); put("title", s.title); put("title_zh", s.titleZh)
                put("company", s.company); put("release_date", s.releaseDate)
                put("cover_url", s.coverUrl); put("olang", detail.olang)
                put("content_rating", detail.contentRating); put("intro", detail.intro)
                put("latin", detail.latin); put("play_minutes", detail.playMinutes)
                put("refs", JSONObject(detail.refs).toString())
                put("source", s.source.name.lowercase()); put("cached_at", detail.cachedAt)
                put("extras", extrasJson(detail))
            }, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("work_tags", "work_id=?", arrayOf(s.id))
            detail.tags.forEach { t ->
                db.insertWithOnConflict("work_tags", null, ContentValues().apply {
                    put("work_id", s.id); put("tag_id", t.id); put("name", t.name); put("is_sexual", if (t.isSexual) 1 else 0)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.delete("work_ratings", "work_id=?", arrayOf(s.id))
            detail.summary.ratings.forEach { r ->
                db.insertWithOnConflict("work_ratings", null, ContentValues().apply {
                    put("work_id", s.id); put("source", r.sourceKey)
                    put("score", r.score); put("scale", r.scale); put("votes", r.votes)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.delete("work_characters", "work_id=?", arrayOf(s.id))
            detail.characters.forEach { c ->
                db.insertWithOnConflict("work_characters", null, ContentValues().apply {
                    put("work_id", s.id); put("char_id", c.id); put("name", c.name); put("image_url", c.imageUrl)
                    put("display_name", c.displayName); put("intro", c.intro); put("bust_url", c.bustUrl)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun cachedDetail(id: String): WorkDetail? {
        val db = readableDatabase
        db.query("works", null, "id=?", arrayOf(id), null, null, null).use { c ->
            if (!c.moveToFirst()) return null
            val summary = WorkSummary(
                id = c.str("id") ?: "", title = c.str("title") ?: "", titleZh = c.str("title_zh"),
                company = c.str("company"), releaseDate = c.str("release_date"),
                coverUrl = c.str("cover_url"),
                ratings = ratingsOf(db, id),
                source = Source.of(c.str("source")),
            )
            val refs = mutableMapOf<String, String>()
            c.str("refs")?.let { raw ->
                runCatching {
                    val o = JSONObject(raw)
                    o.keys().forEach { k -> refs[k] = o.optString(k) }
                }
            }
            val tags = mutableListOf<Tag>()
            db.query("work_tags", null, "work_id=?", arrayOf(id), null, null, null).use { t ->
                while (t.moveToNext()) tags += Tag(t.str("tag_id") ?: "", t.str("name") ?: "", (t.getInt(t.getColumnIndexOrThrow("is_sexual")) == 1))
            }
            val chars = mutableListOf<Character>()
            db.query("work_characters", null, "work_id=?", arrayOf(id), null, null, null).use { t ->
                while (t.moveToNext()) chars += Character(
                    id = t.str("char_id") ?: "",
                    name = t.str("name") ?: "",
                    displayName = t.str("display_name"),
                    imageUrl = t.str("image_url"),
                    intro = t.str("intro"),
                    bustUrl = t.str("bust_url"),
                )
            }
            val extras = runCatching { JSONObject(c.str("extras") ?: "{}") }.getOrDefault(JSONObject())
            val intros = (extras.optJSONArray("intros") ?: JSONArray()).let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    IntroText(
                        lang = o.optString("lang"),
                        text = o.optString("text"),
                        source = o.optString("source").ifBlank { null },
                        isMachine = o.optBoolean("is_machine", false),
                    )
                }
            }
            val relations = (extras.optJSONArray("relations") ?: JSONArray()).let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    Relation(
                        relationType = o.optString("relation_type"),
                        phrase = o.optString("phrase"),
                        workId = o.optString("work_id"),
                        title = o.optString("title"),
                        coverUrl = o.optString("cover_url").ifBlank { null },
                    )
                }
            }
            return WorkDetail(
                summary = summary, latin = c.str("latin"), olang = c.str("olang"),
                contentRating = c.str("content_rating"), intro = c.str("intro"),
                tags = tags, companies = summary.company?.let { listOf(top.youzix.gal.core.Company(id = "", name = it)) } ?: emptyList(),
                characters = chars, playMinutes = c.int("play_minutes"),
                refs = refs, cachedAt = c.long("cached_at") ?: 0L,
                intros = intros.distinctBy { it.text.filterNot(Char::isWhitespace).take(120) },
                relations = relations,
                bannerUrl = extras.optString("banner_url").ifBlank { null },
                seriesName = extras.optString("series_name").ifBlank { null },
            )
        }
    }

    /** 把「不需要单独建表」的详情字段打成 JSON，避免缓存回读时评论 / 关联变空。 */
    private fun extrasJson(detail: WorkDetail): String {
        val intros = JSONArray()
        detail.intros.forEach { i ->
            intros.put(
                JSONObject()
                    .put("lang", i.lang)
                    .put("text", i.text)
                    .put("source", i.source)
                    .put("is_machine", i.isMachine),
            )
        }
        val relations = JSONArray()
        detail.relations.forEach { r ->
            relations.put(
                JSONObject()
                    .put("relation_type", r.relationType)
                    .put("phrase", r.phrase)
                    .put("work_id", r.workId)
                    .put("title", r.title)
                    .put("cover_url", r.coverUrl),
            )
        }
        return JSONObject()
            .put("intros", intros)
            .put("relations", relations)
            .put("banner_url", detail.bannerUrl)
            .put("series_name", detail.seriesName)
            .toString()
    }

    private fun ratingsOf(db: SQLiteDatabase, workId: String): List<WorkRating> {
        val out = mutableListOf<WorkRating>()
        db.query("work_ratings", null, "work_id=?", arrayOf(workId), null, null, null).use { c ->
            while (c.moveToNext()) {
                out += WorkRating(
                    source = Source.of(c.str("source")),
                    sourceKey = c.str("source") ?: "",
                    score = c.getDouble(c.getColumnIndexOrThrow("score")),
                    scale = c.getDouble(c.getColumnIndexOrThrow("scale")),
                    votes = c.getInt(c.getColumnIndexOrThrow("votes")),
                )
            }
        }
        return out
    }

    fun saveSummaries(items: List<WorkSummary>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            items.forEach { s ->
                db.insertWithOnConflict("works", null, ContentValues().apply {
                    put("id", s.id); put("title", s.title); put("title_zh", s.titleZh)
                    put("company", s.company); put("release_date", s.releaseDate)
                    put("cover_url", s.coverUrl); put("source", s.source.name.lowercase())
                    // 摘要不是详情：cached_at 写 0，避免被 detail() 当成「详情已缓存」直接返回空列表。
                    put("cached_at", 0L)
                }, SQLiteDatabase.CONFLICT_REPLACE)
                // 列表摘要里带回的评分也落库：之前只存 works 行，最近游玩/收藏列表会显示「暂无评分」。
                s.ratings.forEach { r ->
                    db.insertWithOnConflict("work_ratings", null, ContentValues().apply {
                        put("work_id", s.id)
                        put("source", r.sourceKey)
                        put("score", r.score)
                        put("scale", r.scale)
                        put("votes", r.votes)
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ---------------- user data ----------------

    fun record(workId: String): UserRecord? = readableDatabase.query(
        "records", null, "work_id=?", arrayOf(workId), null, null, null,
    ).use { c ->
        if (!c.moveToFirst()) null else UserRecord(
            workId = workId,
            state = PlayState.of(c.str("state")),
            favorite = c.getInt(c.getColumnIndexOrThrow("favorite")) == 1,
            score = c.isNull(c.getColumnIndexOrThrow("score")).let { if (it) null else c.getDouble(c.getColumnIndexOrThrow("score")) },
        )
    }

    fun saveRecord(record: UserRecord) {
        writableDatabase.insertWithOnConflict("records", null, ContentValues().apply {
            put("work_id", record.workId)
            put("state", record.state.key)
            put("favorite", if (record.favorite) 1 else 0)
            record.score?.let { put("score", it) } ?: putNull("score")
            put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun records(state: PlayState? = null, favoriteOnly: Boolean = false): List<Pair<WorkSummary, UserRecord>> {
        val where = buildString {
            val clauses = mutableListOf<String>()
            if (state != null && state != PlayState.NONE) clauses += "r.state=?"
            if (favoriteOnly) clauses += "r.favorite=1"
            if (clauses.isNotEmpty()) append(clauses.joinToString(" AND "))
        }
        val args = if (state != null && state != PlayState.NONE) arrayOf(state.key) else null
        val out = mutableListOf<Pair<WorkSummary, UserRecord>>()
        val sql = buildString {
            append("SELECT w.*, r.state AS r_state, r.favorite AS r_fav, r.score AS r_score FROM records r ")
            append("JOIN works w ON w.id = r.work_id ")
            if (where.isNotBlank()) append("WHERE ").append(where).append(" ")
            append("ORDER BY r.updated_at DESC LIMIT 200")
        }
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val id = c.str("id") ?: continue
                out += WorkSummary(
                    id = id, title = c.str("title") ?: "", titleZh = c.str("title_zh"),
                    company = c.str("company"), releaseDate = c.str("release_date"),
                    coverUrl = c.str("cover_url"), ratings = ratingsOf(readableDatabase, id),
                    source = Source.of(c.str("source")),
                ) to UserRecord(
                    workId = id,
                    state = PlayState.of(c.str("r_state")),
                    favorite = c.getInt(c.getColumnIndexOrThrow("r_fav")) == 1,
                    score = if (c.isNull(c.getColumnIndexOrThrow("r_score"))) null else c.getDouble(c.getColumnIndexOrThrow("r_score")),
                )
            }
        }
        return out
    }

    fun markRecent(workId: String) {
        writableDatabase.insertWithOnConflict("recent", null, ContentValues().apply {
            put("work_id", workId); put("viewed_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun recentWorks(limit: Int = 5): List<WorkSummary> {
        val out = mutableListOf<WorkSummary>()
        readableDatabase.rawQuery(
            "SELECT w.* FROM recent r JOIN works w ON w.id = r.work_id ORDER BY r.viewed_at DESC LIMIT $limit", null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.str("id") ?: continue
                out += WorkSummary(
                    id = id, title = c.str("title") ?: "", titleZh = c.str("title_zh"),
                    company = c.str("company"), releaseDate = c.str("release_date"),
                    coverUrl = c.str("cover_url"), ratings = ratingsOf(readableDatabase, id),
                    source = Source.of(c.str("source")),
                )
            }
        }
        return out
    }

    fun reviews(workId: String): List<Review> {
        val out = mutableListOf<Review>()
        readableDatabase.query("reviews", null, "work_id=?", arrayOf(workId), null, null, "created_at DESC").use { c ->
            while (c.moveToNext()) {
                out += Review(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    workId = workId,
                    score = if (c.isNull(c.getColumnIndexOrThrow("score"))) null else c.getDouble(c.getColumnIndexOrThrow("score")),
                    content = c.str("content") ?: "",
                    spoiler = c.getInt(c.getColumnIndexOrThrow("spoiler")) == 1,
                    createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                )
            }
        }
        return out
    }

    fun addReview(workId: String, score: Double?, content: String, spoiler: Boolean): Long =
        writableDatabase.insert("reviews", null, ContentValues().apply {
            put("work_id", workId); score?.let { put("score", it) } ?: putNull("score")
            put("content", content); put("spoiler", if (spoiler) 1 else 0)
            put("created_at", System.currentTimeMillis())
        })

    fun deleteReview(id: Long) {
        writableDatabase.delete("reviews", "id=?", arrayOf(id.toString()))
    }

    fun stats(): Triple<Int, Int, Int> {
        val db = readableDatabase
        fun count(sql: String): Int = db.rawQuery(sql, null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        return Triple(
            count("SELECT COUNT(*) FROM records WHERE favorite=1"),
            count("SELECT COUNT(*) FROM records WHERE state='played'"),
            count("SELECT COUNT(*) FROM reviews"),
        )
    }

    // ---------------- routes ----------------

    fun routes(workId: String): List<Route> {
        val out = mutableListOf<Route>()
        // 按 id 升序：同一份攻略导入出来的线，创建顺序就是攻略里的顺序。
        // 之前按 updated_at 倒序，同一次导入的时间戳只差几毫秒，线的先后就乱了。
        readableDatabase.query("routes", null, "work_id=?", arrayOf(workId), null, null, "id ASC").use { c ->
            while (c.moveToNext()) {
                out += Route(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    workId = workId,
                    characterId = c.str("character_id"),
                    characterName = c.str("character_name") ?: "",
                    title = c.str("title") ?: "",
                    status = PlayState.of(c.str("status")),
                    updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
                    source = c.str("source") ?: "local",
                    sourceUrl = c.str("source_url"),
                    walkthroughId = c.str("walkthrough_id"),
                )
            }
        }
        return out
    }

    /** 保存某部作品的测速结果：label|url → 毫秒（-1 表示不可用）。 */
    fun saveSpeed(workId: String, results: List<Pair<String, Long>>) {
        val arr = JSONArray()
        results.forEach { (label, ms) -> arr.put(JSONArray().put(label).put(ms)) }
        writableDatabase.insertWithOnConflict(
            "speed_cache", null,
            ContentValues().apply {
                put("work_id", workId); put("at", System.currentTimeMillis()); put("data", arr.toString())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun speed(workId: String): Pair<Long, List<Pair<String, Long>>>? =
        readableDatabase.query("speed_cache", null, "work_id=?", arrayOf(workId), null, null, null).use { c ->
            if (!c.moveToFirst()) return null
            val at = c.getLong(c.getColumnIndexOrThrow("at"))
            val raw = c.str("data") ?: return null
            val list = runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val pair = arr.optJSONArray(i) ?: return@mapNotNull null
                    pair.optString(0) to pair.optLong(1, -1L)
                }
            }.getOrDefault(emptyList())
            at to list
        }

    /** works 表里的标题（优先中文），给「我的 → 攻略」列表显示作品名。 */
    fun workTitles(): Map<String, String> {
        val out = mutableMapOf<String, String>()
        readableDatabase.query("works", arrayOf("id", "title", "title_zh"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val id = c.str("id") ?: continue
                out[id] = c.str("title_zh") ?: c.str("title") ?: id
            }
        }
        return out
    }

    fun allRoutes(): List<Route> {
        val out = mutableListOf<Route>()
        readableDatabase.query("routes", null, null, null, null, null, "updated_at DESC").use { c ->
            while (c.moveToNext()) {
                out += Route(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    workId = c.str("work_id") ?: "",
                    characterId = c.str("character_id"),
                    characterName = c.str("character_name") ?: "",
                    title = c.str("title") ?: "",
                    status = PlayState.of(c.str("status")),
                    updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
                    source = c.str("source") ?: "local",
                    sourceUrl = c.str("source_url"),
                    walkthroughId = c.str("walkthrough_id"),
                )
            }
        }
        return out
    }

    fun upsertRoute(route: Route): Long {
        val values = ContentValues().apply {
            put("work_id", route.workId)
            put("character_id", route.characterId)
            put("character_name", route.characterName)
            put("title", route.title)
            put("status", route.status.key)
            put("updated_at", System.currentTimeMillis())
            put("source", route.source)
            put("source_url", route.sourceUrl)
            put("walkthrough_id", route.walkthroughId)
        }
        return if (route.id == 0L) writableDatabase.insert("routes", null, values)
        else {
            writableDatabase.update("routes", values, "id=?", arrayOf(route.id.toString())); route.id
        }
    }

    fun deleteRoute(id: Long) {
        writableDatabase.delete("route_nodes", "route_id=?", arrayOf(id.toString()))
        writableDatabase.delete("routes", "id=?", arrayOf(id.toString()))
    }

    /** R18 开关切换后详情口径会变：清掉作品缓存（不动收藏、游玩记录、自建路线）。 */
    fun clearDetailCache() {
        writableDatabase.apply {
            delete("work_tags", null, null)
            delete("work_ratings", null, null)
            delete("work_characters", null, null)
            delete("works", null, null)
        }
    }

    fun nodes(routeId: Long): List<RouteNode> {
        val out = mutableListOf<RouteNode>()
        readableDatabase.query("route_nodes", null, "route_id=?", arrayOf(routeId.toString()), null, null, "order_index ASC").use { c ->
            while (c.moveToNext()) {
                out += RouteNode(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    routeId = routeId,
                    label = c.str("label") ?: "",
                    kind = c.str("kind") ?: "note",
                    condition = c.str("condition") ?: "",
                    orderIndex = c.getInt(c.getColumnIndexOrThrow("order_index")),
                    notes = c.str("notes") ?: "",
                    stepType = c.str("step_type") ?: "note",
                    alternatives = (c.str("alternatives") ?: "").split("\u001f").filter { it.isNotBlank() },
                )
            }
        }
        return out
    }

    fun addNode(node: RouteNode): Long = writableDatabase.insert("route_nodes", null, ContentValues().apply {
        put("route_id", node.routeId); put("label", node.label); put("kind", node.kind)
        put("condition", node.condition); put("order_index", node.orderIndex); put("notes", node.notes)
        put("step_type", node.stepType); put("alternatives", node.alternatives.joinToString("\u001f"))
    })

    fun deleteNode(id: Long) {
        writableDatabase.delete("route_nodes", "id=?", arrayOf(id.toString()))
    }

    companion object {
        private const val NAME = "galnook.db"
        private const val VERSION = 7
    }
}

internal fun Cursor.str(column: String): String? {
    val i = getColumnIndexOrThrow(column)
    return if (isNull(i)) null else getString(i)
}

internal fun Cursor.long(column: String): Long? {
    val i = getColumnIndexOrThrow(column)
    return if (isNull(i)) null else getLong(i)
}

internal fun Cursor.int(column: String): Int? {
    val i = getColumnIndexOrThrow(column)
    return if (isNull(i)) null else getInt(i)
}

internal fun JSONArray.toStringList(): List<String> = (0 until length()).map { optString(it) }
