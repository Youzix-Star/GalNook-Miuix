package top.youzix.gal.data

import android.content.Context
import androidx.core.content.edit

/**
 * 设置项。动态取色（莫奈取色）默认开启，Android 12 以下回落到抹茶绿 seed 生成的方案。
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("galnook.settings", Context.MODE_PRIVATE)

    /** 显示名，默认「本地用户」；只存在本机，不会上传。 */
    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "本地用户") ?: "本地用户"
        set(value) = prefs.edit { putString(KEY_USER_NAME, value.trim().ifBlank { "本地用户" }) }

    var dynamicColor: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC, true)
        set(value) = prefs.edit { putBoolean(KEY_DYNAMIC, value) }

    /** Supabase 自建反代端点（https://…），留空直连官方地址。 */
    var supabaseEndpoint: String
        get() = prefs.getString("supabase_endpoint", "") ?: ""
        set(value) = prefs.edit { putString("supabase_endpoint", value.trim().trimEnd('/')) }

    /** Supabase 专用 HTTP 代理主机（如 Clash 的 127.0.0.1），留空不走代理。 */
    var supabaseProxyHost: String
        get() = prefs.getString("supabase_proxy_host", "") ?: ""
        set(value) = prefs.edit { putString("supabase_proxy_host", value.trim()) }

    /** Supabase 专用 HTTP 代理端口，0 表示不启用。 */
    var supabaseProxyPort: Int
        get() = prefs.getInt("supabase_proxy_port", 0)
        set(value) = prefs.edit { putInt("supabase_proxy_port", value) }

    /** 上次停留在哪个一级页面：home / local。用来实现「下次打开自动进入本地模式」。 */
    var lastMode: String
        get() = prefs.getString("last_mode", "home") ?: "home"
        set(value) = prefs.edit { putString("last_mode", value) }

    /** 预测性返回（Android 13+ 系统返回动画）。 */
    var predictiveBack: Boolean
        get() = prefs.getBoolean("predictive_back", true)
        set(value) = prefs.edit { putBoolean("predictive_back", value) }

    /** 本地模式网格每行列数：0 表示自动。 */
    var localColumns: Int
        get() = prefs.getInt("local_columns", 0)
        set(value) = prefs.edit { putInt("local_columns", value) }

    /** 「全部」列表优先加载：mix（混排）/ nextmoe / vndb。 */
    var loadPriority: String
        get() = prefs.getString("load_priority", "mix") ?: "mix"
        set(value) = prefs.edit { putString("load_priority", value) }

    /** 仅加载 SearchGal 显示的线路：开启后下载弹窗不再显示站内直达入口。 */
    var onlySearchGal: Boolean
        get() = prefs.getBoolean("only_searchgal", true)
        set(value) = prefs.edit { putBoolean("only_searchgal", value) }

    /** 默认软件内访问：开启后点链接直接应用内打开，不再询问。 */
    var openInApp: Boolean
        get() = prefs.getBoolean("open_in_app", false)
        set(value) = prefs.edit { putBoolean("open_in_app", value) }

    /** 大文件仅 Wi-Fi 提示：移动流量下超过 100MB 的下载自动暂停并通知，默认开。 */
    var wifiGuard: Boolean
        get() = prefs.getBoolean("wifi_guard", true)
        set(value) = prefs.edit { putBoolean("wifi_guard", value) }

    /** 多线程分片下载：默认关闭（全部单线程），开启后支持 Range 的直链按 8 分片并发。 */
    var multiThreadDownload: Boolean
        get() = prefs.getBoolean("multi_thread_download", false)
        set(value) = prefs.edit { putBoolean("multi_thread_download", value) }

    /** 分片并发数：多线程下载开启时每个任务的分片数量，2–16，默认 8。 */
    var downloadSegments: Int
        get() = prefs.getInt("download_segments", 8)
        set(value) = prefs.edit { putInt("download_segments", value) }

    /** 下载保存目录：默认公共 Download/GalNook；创建失败会自动回退应用私有目录。 */
    var downloadDir: String
        get() = prefs.getString("download_dir", "") ?: ""
        set(value) = prefs.edit { putString("download_dir", value.trim()) }

    /** 网盘解析总开关：应用内浏览器遇到受支持的网盘分享链接时弹窗询问。 */
    var panParse: Boolean
        get() = prefs.getBoolean("pan_parse", true)
        set(value) = prefs.edit { putBoolean("pan_parse", value) }

    /** 自定义解析接口地址，留空则只用内置的蓝奏云解析。 */
    var panApiBase: String
        get() = prefs.getString("pan_api_base", "") ?: ""
        set(value) = prefs.edit { putString("pan_api_base", value.trim()) }

    /** 解析接口的密钥，附在 url 之后以 key= 传过去。 */
    var panApiKey: String
        get() = prefs.getString("pan_api_key", "") ?: ""
        set(value) = prefs.edit { putString("pan_api_key", value.trim()) }

    /** 自动检查更新：默认开启。 */
    var autoCheckUpdate: Boolean
        get() = prefs.getBoolean("auto_check_update", true)
        set(value) = prefs.edit { putBoolean("auto_check_update", value) }

    /** 用户点过「跳过这个版本」的 tag，之后不再为它弹窗（换新版本仍会提示）。 */
    var skippedUpdateVersion: String?
        get() = prefs.getString("skipped_update_version", null)
        set(value) = prefs.edit { putString("skipped_update_version", value) }

    /** 内置配色序号（关闭莫奈取色时生效）。 */
    var paletteIndex: Int
        get() = prefs.getInt("palette_index", 0)
        set(value) = prefs.edit { putInt("palette_index", value.coerceIn(0, 4)) }

    var darkMode: String
        get() = prefs.getString(KEY_DARK, "system") ?: "system"
        set(value) = prefs.edit { putString(KEY_DARK, value) }

    /** R18 内容默认关闭，只有用户在弹窗里等满 3 秒确认后才会打开。 */
    var nsfw: Boolean
        get() = prefs.getBoolean(KEY_NSFW, false)
        set(value) = prefs.edit { putBoolean(KEY_NSFW, value) }

    /** 全局隐藏状态栏（沉浸式全屏）。现在默认开启且不提供关闭入口，保留字段兼容旧数据。 */
    /** 线路检测失败后是否按设定次数重试。 */
    var downloadRetry: Boolean
        get() = prefs.getBoolean("download_retry", false)
        set(value) = prefs.edit { putBoolean("download_retry", value) }

    /** 失败后重试次数（1..5）。 */
    var downloadRetryCount: Int
        get() = prefs.getInt("download_retry_count", 2)
        set(value) = prefs.edit { putInt("download_retry_count", value.coerceIn(1, 5)) }

    var hideStatusBar: Boolean
        get() = prefs.getBoolean(KEY_HIDE_STATUS_BAR, true)
        set(value) = prefs.edit { putBoolean(KEY_HIDE_STATUS_BAR, value) }

    /** 自定义 API 后端（Cloudflare Workers）；为空时全部数据只落本地。 */
    var apiBaseUrl: String
        get() = prefs.getString(KEY_API, "") ?: ""
        set(value) = prefs.edit { putString(KEY_API, value.trim()) }

    /** 月幕 appid / secret；未填时月幕补充源直接跳过，不算错误。 */
    var ymgalClientId: String
        get() = prefs.getString(KEY_YM_ID, "") ?: ""
        set(value) = prefs.edit { putString(KEY_YM_ID, value.trim()) }

    /** 本地头像（相册选图后复制到 filesDir 的路径）。 */
    var avatarPath: String?
        get() = prefs.getString(KEY_AVATAR, null)
        set(value) = prefs.edit { putString(KEY_AVATAR, value) }

    /** 是否已同意免责声明（首次启动必须同意，否则退出）。 */
    var disclaimerAccepted: Boolean
        get() = prefs.getBoolean(KEY_DISCLAIMER, false)
        set(value) = prefs.edit { putBoolean(KEY_DISCLAIMER, value) }

    /** 加速线路：用户在设置页测速后选中的那一条（空 = 官方直连）。 */
    var apiBase: String
        get() = prefs.getString(KEY_API_BASE, "") ?: ""
        set(value) = prefs.edit { putString(KEY_API_BASE, value.trim()) }

    /** SearchGal 聚合实例地址（公共实例在本机出口不可达，可换成自己的部署）。 */
    var searchGalBaseUrl: String
        get() {
            val v = prefs.getString(KEY_SEARCHGAL, SearchGalClient.DEFAULT_BASE) ?: SearchGalClient.DEFAULT_BASE
            // 开源版不内置默认实例：旧版迁移逻辑已移除，地址由设置页自填
            return v
        }
        set(value) = prefs.edit { putString(KEY_SEARCHGAL, value.trim().ifBlank { SearchGalClient.DEFAULT_BASE }) }

    var ymgalClientSecret: String
        get() = prefs.getString(KEY_YM_SECRET, "") ?: ""
        set(value) = prefs.edit { putString(KEY_YM_SECRET, value.trim()) }

    companion object {
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_DYNAMIC = "dynamic_color"
        private const val KEY_DARK = "dark_mode"
        private const val KEY_NSFW = "nsfw"
        private const val KEY_HIDE_STATUS_BAR = "hide_status_bar"
        private const val KEY_API = "api_base"
        private const val KEY_AVATAR = "avatar_path"
        private const val KEY_DISCLAIMER = "disclaimer_accepted"
        private const val KEY_API_BASE = "api_base_host"
        private const val KEY_SEARCHGAL = "searchgal_base"
        private const val KEY_YM_ID = "ymgal_id"
        private const val KEY_YM_SECRET = "ymgal_secret"
    }
}
