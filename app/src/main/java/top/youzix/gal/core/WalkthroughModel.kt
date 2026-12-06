package top.youzix.gal.core

/**
 * 攻略路线（结构化路线图）。
 *
 * 数据来自 NextMoe `GET /v2/catalog/walkthroughs`：一部作品可能有多份攻略，
 * 每份攻略的 `chart` 由 sections（章节/角色线）、endings（结局）、segments（选项段）组成。
 * 字段名保持与上游一致，方便对照排错。
 */
data class WalkthroughSummary(
    val id: String,
    val workId: String,
    val source: String,
    val sourceUrl: String?,
    val sourceAuthor: String?,
    val sourceUpdatedOn: String?,
    val lang: String,
    val endingCount: Int,
    val saveCount: Int,
    val segmentCount: Int,
    val characters: List<WtCharacter>,
)

data class WtCharacter(
    val key: String,
    val name: String,
    val characterId: String?,
)

data class WtSection(
    val key: String,
    val title: String,
    val characterKeys: List<String>,
)

enum class EndingType { BAD, NORMAL, HEROINE, TRUE, OTHER;
    companion object {
        fun of(raw: String?): EndingType = when (raw?.lowercase()) {
            "bad" -> BAD; "normal" -> NORMAL; "heroine" -> HEROINE; "true" -> TRUE; else -> OTHER
        }
    }
    val label: String get() = when (this) {
        BAD -> "BAD END"; NORMAL -> "NORMAL END"; HEROINE -> "角色 END"; TRUE -> "TRUE END"; OTHER -> "END"
    }
}

data class WtEnding(
    val key: String,
    val name: String,
    val type: EndingType,
    val characterKeys: List<String>,
)

data class WtStep(
    val type: String,
    val text: String,
    val alternatives: List<String>,
    val remark: String?,
    val saveKey: String?,
)

data class WtSegment(
    val key: String,
    val sectionKey: String?,
    val fromNodeType: String?,
    val fromNodeKey: String?,
    /** 这一段最后通向哪里；指向结局时就是这段路线的结局。 */
    val toNodeType: String? = null,
    val toNodeKey: String? = null,
    val condition: String?,
    val requiresEndingKeys: List<String>,
    val steps: List<WtStep>,
)

data class WalkthroughChart(
    val summary: WalkthroughSummary,
    val sections: List<WtSection>,
    val endings: List<WtEnding>,
    val segments: List<WtSegment>,
    val entryLabel: String?,
)

/** 三个源的可用状态，UI 上直说哪个通、哪个不通。 */
data class RouteSourceStatus(
    val name: String,
    val available: Boolean,
    val detail: String,
)
