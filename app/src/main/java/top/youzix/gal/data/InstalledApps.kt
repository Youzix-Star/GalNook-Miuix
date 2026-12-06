package top.youzix.gal.data

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit

/** 本机已安装的一个应用（只取包名与应用显示名）。 */
data class InstalledGame(
    val packageName: String,
    val label: String,
    val score: Double = 0.0,
    val system: Boolean = false,
)

/**
 * 本机应用检测。
 *
 * 只读取应用显示名做模糊比对，不读取应用内容、不上传任何信息。
 * Android 11+ 需要 QUERY_ALL_PACKAGES 才能列出全部应用；没授权时返回空列表，界面会提示去授权。
 */
class InstalledApps(private val context: Context) {
    private val prefs = context.getSharedPreferences("galnook.installed", Context.MODE_PRIVATE)

    @Volatile
    private var cached: List<InstalledGame>? = null

    @Volatile
    private var cachedAt = 0L

    /** 3 秒缓存：装/卸载应用后重新检测一定拿到最新列表。 */
    fun installed(force: Boolean = false): List<InstalledGame> {
        val now = System.currentTimeMillis()
        if (!force) cached?.let { if (now - cachedAt < 3_000L) return it }
        val pm = context.packageManager
        val self = context.packageName
        val list = runCatching {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .asSequence()
                .filter { it.packageName != self }
                // 系统应用不算用户装的游戏，直接排除。
                .filter { (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0 }
                .mapNotNull { info ->
                    val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrNull()
                    if (label.isNullOrBlank()) {
                        null
                    } else {
                        InstalledGame(
                            packageName = info.packageName,
                            label = label.trim(),
                            system = (info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                        )
                    }
                }
                .distinctBy { it.packageName }
                .toList()
        }.getOrDefault(emptyList())
        cached = list
        cachedAt = now
        return list
    }

    /** 取消缓存，下次重新扫（用户改完权限回来时用）。 */
    fun invalidate() {
        cached = null
        cachedAt = 0L
    }

    /** 是否真的能列出第三方应用；只能看到系统应用时说明没拿到应用列表权限。 */
    fun hasFullList(): Boolean = installed(force = true).isNotEmpty()

    /** 在已安装应用里找与作品名最像的一个，相似度必须 >= 0.6。 */
    fun bestMatch(title: String): InstalledGame? {
        val target = normalize(title)
        if (target.length < 3) return null
        return installed()
            .map { app -> app.copy(score = similarity(target, normalize(app.label))) }
            .filter { it.score >= 0.6 && !dismissed(it.packageName) }
            .maxByOrNull { it.score }
    }

    fun confirmedTitle(packageName: String): String? = prefs.getString("ok_$packageName", null)

    fun confirm(packageName: String, workTitle: String) {
        prefs.edit { putString("ok_$packageName", workTitle) }
    }

    fun dismissed(packageName: String): Boolean = prefs.getBoolean("no_$packageName", false)

    fun dismiss(packageName: String) {
        prefs.edit { putBoolean("no_$packageName", true) }
    }

    fun launchIntent(packageName: String) =
        context.packageManager.getLaunchIntentForPackage(packageName)

    /** 直接打开本机应用；找不到入口时返回 false，由界面提示。 */
    fun launch(packageName: String): Boolean {
        val intent = launchIntent(packageName) ?: return false
        return runCatching {
            context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    companion object {
        /** 只保留中日韩文字与字母数字，去掉版本号、括号、空格等噪声。 */
        /**
         * 只保留字母、数字与汉字：标点、空格、星号、括号、版本号全部丢掉。
         * 这样《千恋 * 万花》和桌面上的「千恋万花」会归一化成同一个字符串。
         */
        fun normalize(raw: String): String = raw.lowercase().filter { it.isLetterOrDigit() }

        /** 归一化后的编辑距离相似度（0..1）。 */
        fun similarity(a: String, b: String): Double {
            if (a.isBlank() || b.isBlank()) return 0.0
            if (a == b) return 1.0
            val short = if (a.length <= b.length) a else b
            val long = if (a.length <= b.length) b else a
            // 一个名字完整出现在另一个里面时，按长度占比给分（>=3 个字才认，避免短词误判）。
            if (short.length >= 3 && long.contains(short)) {
                return 0.6 + 0.4 * short.length.toDouble() / long.length
            }
            val distance = levenshtein(a, b)
            return (1.0 - distance.toDouble() / maxOf(a.length, b.length)).coerceIn(0.0, 1.0)
        }

        private fun levenshtein(a: String, b: String): Int {
            var previous = IntArray(b.length + 1) { it }
            var current = IntArray(b.length + 1)
            for (i in 1..a.length) {
                current[0] = i
                for (j in 1..b.length) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
                }
                val swap = previous
                previous = current
                current = swap
            }
            return previous[b.length]
        }
    }
}
