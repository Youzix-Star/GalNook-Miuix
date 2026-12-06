package top.youzix.gal.core

/** 月幕（ymgal）档案：中文名与发行信息的补充来源。 */
data class YmgalGame(
    val gid: Long,
    val name: String,
    val chineseName: String?,
    val orgName: String?,
    val releaseDate: String?,
    val coverUrl: String?,
    val intro: String? = null,
)

/** CnGal 中文条目：只做中文名/简介补充，不提供路线图。 */
data class CnGalEntry(
    val id: Int,
    val name: String,
    val anotherName: String?,
    val intro: String?,
)

/** SearchGal 聚合出来的一个资源站结果。 */
data class ResourceSource(
    val platform: String,
    val tags: List<String>,
    val items: List<ResourceItem>,
)

data class ResourceItem(val name: String, val url: String)

/** 补充源的实时可用性，直接展示给用户，不静默失败。 */
data class SupplementStatus(
    val name: String,
    val state: String,
    val detail: String,
)
