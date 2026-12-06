package top.youzix.gal.data

import top.youzix.gal.core.Http
import org.json.JSONObject

/** 一条 GitHub Release。 */
data class ReleaseInfo(
    val tag: String,
    val name: String,
    val body: String,
    val pageUrl: String,
    val apkUrl: String?,
    val publishedAt: String,
) {
    /** 去掉前缀 v 的版本号，用来和本地 versionName 比较。 */
    val version: String get() = tag.removePrefix("v").removePrefix("V")
}

/**
 * 从 GitHub 项目仓库读最新 Release。
 * 只读公开接口，不上传任何数据；接口不可达时把原因原样交给界面提示。
 */
class UpdateChecker(private val repo: String = DEFAULT_REPO) {

    fun latest(): ReleaseInfo {
        val json = Http.get(
            "$API_BASE/repos/$repo/releases/latest",
            headers = mapOf("Accept" to "application/vnd.github+json"),
            timeoutMs = 20_000,
        )
        val root = JSONObject(json)
        val assets = root.optJSONArray("assets")
        var apk: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apk = a.optString("browser_download_url").ifBlank { null }
                    break
                }
            }
        }
        return ReleaseInfo(
            tag = root.optString("tag_name"),
            name = root.optString("name").ifBlank { root.optString("tag_name") },
            body = root.optString("body"),
            pageUrl = root.optString("html_url"),
            apkUrl = apk,
            publishedAt = root.optString("published_at"),
        )
    }

    companion object {
        /**
         * 按数字段比较版本号：远端必须严格大于本地才算更新。
         * 之前用的是字符串不等判断，本地 1.1.12、远端 1.1.10 也会被当成「有新版本」，天天弹窗。
         */
        fun isNewer(remote: String, local: String): Boolean {
            val r = remote.trim().removePrefix("v").removePrefix("V")
                .split('.', '-', '_', '+', ' ').mapNotNull { it.toIntOrNull() }
            val l = local.trim().removePrefix("v").removePrefix("V")
                .split('.', '-', '_', '+', ' ').mapNotNull { it.toIntOrNull() }
            if (r.isEmpty()) return false
            for (i in 0 until maxOf(r.size, l.size)) {
                val a = r.getOrElse(i) { 0 }
                val b = l.getOrElse(i) { 0 }
                if (a != b) return a > b
            }
            return false
        }

        const val DEFAULT_REPO = "Xiao-youyu/GalNook"
        private const val API_BASE = "https://api.github.com"
    }
}
