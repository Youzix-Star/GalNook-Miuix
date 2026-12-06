package top.youzix.gal.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 本地模式里的一个视觉小说。 */
data class LocalGame(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    /** SAF 目录或文件 URI，Windows 游戏则是 exe 路径。 */
    val path: String = "",
    /** 识别到的引擎：Kirikiri / ONScripter / Tyrano / Artemis / Android / PC。 */
    val engine: String = "Kirikiri",
    /** 启动方式，默认与 engine 相同。 */
    val launchMode: String = "Kirikiri",
    /** 启动目标：Android 是包名，PC 是 exe 文件名。 */
    val launchTarget: String = "",
    val coverUrl: String? = null,
    val favorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    val playSeconds: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val note: String = "",
    /** 启动次数。 */
    val launchCount: Int = 0,
    /** 按天累计的游玩时长，key 是 yyyy-MM-dd，value 是秒。 */
    val playLog: Map<String, Long> = emptyMap(),
) {
    val playText: String
        get() {
            if (playSeconds <= 0) return "未游玩"
            val h = playSeconds / 3600
            val m = (playSeconds % 3600) / 60
            return if (h > 0) "${h} 小时 ${m} 分" else "${m} 分"
        }
}

/**
 * 本地库存储：一个 JSON 文件，启动时读一次、改动即写。
 * 只保存用户自己添加的条目，不上传、不联网。
 */
class LocalGameStore(context: Context) {
    private val file = java.io.File(context.filesDir, "local_games.json")

    fun all(): List<LocalGame> {
        if (!file.exists()) return emptyList()
        val text = runCatching { file.readText() }.getOrNull() ?: return emptyList()
        return parseText(text).orEmpty().sortedByDescending { it.addedAt }
    }

    private fun fromJson(o: JSONObject): LocalGame =
            LocalGame(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                title = o.optString("title"),
                path = o.optString("path"),
                engine = o.optString("engine", "Kirikiri"),
                launchMode = o.optString("launchMode", o.optString("engine", "Kirikiri")),
                launchTarget = o.optString("launchTarget"),
                coverUrl = o.optString("coverUrl").ifBlank { null },
                favorite = o.optBoolean("favorite"),
                addedAt = o.optLong("addedAt"),
                playSeconds = o.optLong("playSeconds"),
                lastPlayedAt = o.optLong("lastPlayedAt"),
                note = o.optString("note"),
                launchCount = o.optInt("launchCount"),
                playLog = o.optJSONObject("playLog")?.let { log ->
                    log.keys().asSequence().associateWith { key -> log.optLong(key) }
                } ?: emptyMap(),
            )

    /** 导出成 JSON 文本，用于备份到用户选的文件。 */
    fun exportText(): String = toJson(all()).toString()

    /** 解析备份文本，返回条目；格式不对返回 null。 */
    fun parseText(text: String): List<LocalGame>? {
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return null
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::fromJson) }
    }

    fun save(games: List<LocalGame>) {
        runCatching { file.writeText(toJson(games).toString()) }
    }

    private fun toJson(games: List<LocalGame>): JSONArray {
        val arr = JSONArray()
        games.forEach { g ->
            arr.put(
                JSONObject().apply {
                    put("id", g.id)
                    put("title", g.title)
                    put("path", g.path)
                    put("engine", g.engine)
                    put("launchMode", g.launchMode)
                    put("launchTarget", g.launchTarget)
                    put("coverUrl", g.coverUrl ?: "")
                    put("favorite", g.favorite)
                    put("addedAt", g.addedAt)
                    put("playSeconds", g.playSeconds)
                    put("lastPlayedAt", g.lastPlayedAt)
                    put("note", g.note)
                    put("launchCount", g.launchCount)
                    put("playLog", JSONObject(g.playLog as Map<*, *>))
                },
            )
        }
        return arr
    }
}

/** 扫描结果里的一个候选项。 */
data class ScanCandidate(
    val title: String,
    val path: String,
    val engine: String,
)
