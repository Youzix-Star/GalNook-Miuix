package top.youzix.gal.core

/** Where a piece of data came from. Shown in the UI so ratings are never source-less. */
enum class Source(val label: String) {
    NEXTMOE("NextMoe"),
    VNDB("VNDB"),
    YMGAL("月幕"),
    LOCAL("本地"),

    /** bangumi / dlsite / erogamescape / steam 等，显示上游原始 key。 */
    OTHER("其它"),
    ;

    companion object {
        fun of(key: String?): Source = when (key?.lowercase()) {
            "nextmoe" -> NEXTMOE
            "vndb" -> VNDB
            "ymgal", "ymgal.games" -> YMGAL
            "local" -> LOCAL
            else -> OTHER
        }
    }
}

/** A rating keeps its original scale: 4.54/5 and 70/100 are not the same unit. */
data class WorkRating(
    val source: Source,
    /** 上游原始 source key（nextmoe / vndb / bangumi / dlsite …），显示与排序都用它。 */
    val sourceKey: String,
    val score: Double,
    val scale: Double,
    val votes: Int,
) {
    val normalized10: Double get() = (score / scale) * 10.0
    val display: String get() = if (scale <= 10.0) "%.2f".format(score) else "%.0f".format(score)
    val scaleLabel: String get() = when (scale) {
        5.0 -> "/5"
        10.0 -> "/10"
        else -> "/100"
    }

    /** 界面上的来源名：能识别就用中文名，否则原样显示上游 key。 */
    val sourceLabel: String get() = if (source == Source.OTHER) sourceKey else source.label
}

/**
 * 每个作品只显示一个评分：优先 NextMoe，取不到再回退 VNDB，都没有才用别的源。
 * 不做跨源平均，也不并排显示两个源。
 */
fun primaryRating(ratings: List<WorkRating>): WorkRating? =
    ratings.firstOrNull { it.source == Source.NEXTMOE }
        ?: ratings.firstOrNull { it.source == Source.VNDB }
        ?: ratings.firstOrNull()

data class Tag(val id: String, val name: String, val isSexual: Boolean = false)

data class Company(val id: String, val name: String, val kind: String? = null, val role: String? = null)

data class Character(
    val id: String,
    val name: String,
    /** 数据源里的原始名（NextMoe display_name），跨源匹配用。 */
    val displayName: String? = null,
    val imageUrl: String? = null,
    /** 角色简介（NextMoe 的 description / intro）。 */
    val intro: String? = null,
    /** 配音演员，可能有多个。 */
    val cvs: List<String> = emptyList(),
    /** 立绘（角色详情页大图）。 */
    val bustUrl: String? = null,
)

/** 关联作品（NextMoe relations）：关系类型 + 对方作品。 */
data class Relation(
    val relationType: String,
    val phrase: String,
    val workId: String,
    val title: String,
    val coverUrl: String?,
)

data class WorkSummary(
    val id: String,
    val title: String,
    val titleZh: String?,
    val company: String?,
    val releaseDate: String?,
    val coverUrl: String?,
    val ratings: List<WorkRating>,
    val source: Source,
) {
    val bestRating: WorkRating? get() = primaryRating(ratings)
}

/** NextMoe 的 intros：同一作品的多语言介绍/评价文本，带来源与机翻标记。 */
data class IntroText(
    val lang: String,
    val text: String,
    val source: String?,
    val isMachine: Boolean,
)

data class WorkDetail(
    val summary: WorkSummary,
    val latin: String?,
    val olang: String?,
    val contentRating: String?,
    val intro: String?,
    val tags: List<Tag>,
    val companies: List<Company>,
    val characters: List<Character>,
    val playMinutes: Int?,
    val refs: Map<String, String>,
    val cachedAt: Long,
    val intros: List<IntroText> = emptyList(),
    val relations: List<Relation> = emptyList(),
    val bannerUrl: String? = null,
    val seriesName: String? = null,
)

data class Review(
    val id: Long,
    val workId: String,
    val score: Double?,
    val content: String,
    val spoiler: Boolean,
    val createdAt: Long,
)

/** User-side state for one work. Mirrors the tabs in 我的. */
enum class PlayState(val key: String, val label: String) {
    NONE("none", "未标记"),
    PLAYING("playing", "在玩"),
    PLAYED("played", "已玩"),
    DROPPED("dropped", "弃坑"),
    ;

    companion object {
        fun of(key: String?): PlayState = entries.firstOrNull { it.key == key } ?: NONE
    }
}

data class UserRecord(
    val workId: String,
    val state: PlayState = PlayState.NONE,
    val favorite: Boolean = false,
    val score: Double? = null,
)

data class RouteNode(
    val id: Long = 0,
    val routeId: Long,
    val label: String,
    val kind: String,   // ending / choice / note
    val condition: String,
    val orderIndex: Int,
    val notes: String,
    /** 上游步骤类型：choice / heading / save / ending。 */
    val stepType: String = "note",
    val alternatives: List<String> = emptyList(),
)

data class Route(
    val id: Long = 0,
    val workId: String,
    val characterId: String?,
    val characterName: String,
    val title: String,
    val status: PlayState,
    val updatedAt: Long,
    /** 数据来源：local（自建）/ nextmoe（导入的 NextMoe 攻略路线）。 */
    val source: String = "local",
    val sourceUrl: String? = null,
    val walkthroughId: String? = null,
)

data class AppError(val title: String, val detail: String, val cause: Throwable? = null) {
    /** 报错弹窗的“复制”按钮用的就是这段文本。 */
    fun copyable(): String = buildString {
        appendLine("GalNook 错误报告")
        appendLine("标题: $title")
        appendLine("详情: $detail")
        cause?.let {
            appendLine("异常: ${it::class.java.simpleName}: ${it.message}")
            appendLine(it.stackTraceToString().take(4000))
        }
    }

    companion object {
        fun from(t: Throwable, prefix: String = "请求失败"): AppError = when (t) {
            is Http.HttpFailure -> AppError(
                title = if (t.status > 0) "$prefix (HTTP ${t.status})" else prefix,
                detail = t.body.take(600).ifBlank { t.message ?: "网络不可用" },
                cause = t,
            )
            else -> AppError(prefix, t.message ?: t::class.java.simpleName, t)
        }
    }
}
