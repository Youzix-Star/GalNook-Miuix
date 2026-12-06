package top.youzix.gal.data

import top.youzix.gal.core.Http
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** 网盘里的一个文件（或分享项）。 */
data class PanFile(
    val name: String,
    val url: String,
    val size: String = "",
    /** 直链防盗链要求的 Referer；网盘 CDN 不带它会 403。 */
    val referer: String = "",
    /** 直链要带的登录 Cookie（115/百度/夸克族等），应用内下载器原样透传。 */
    val cookie: String = "",
)

/** 一个网盘站点的元信息。builtIn 表示不登录也能解析。 */
data class PanSite(
    val id: String,
    val name: String,
    val hosts: List<String>,
    val builtIn: Boolean = false,
)

sealed interface PanResult {
    data class Success(val site: String, val files: List<PanFile>, val note: String = "") : PanResult
    data class NeedLogin(val site: String, val message: String) : PanResult
    data class Failure(val site: String, val message: String) : PanResult
}

/**
 * 网盘解析：全部在应用内完成，不依赖任何外部解析接口。
 *
 * 已内置客户端：
 *   蓝奏云 / 蓝奏云优享版 —— 分享页本身不需要登录，直接读页面参数换直链；
 *   夸克网盘 / UC 网盘 —— 同一套 sharepage 接口：token → detail 列文件 → file/download 换直链。
 *     登录过（[PanAccounts] 里有 __pus/__puus）走账号态，没有登录就走游客态（__pugs，单文件约 50MB 上限）。
 *
 * 其余网盘（百度 / 115 / 139 / 迅雷 / 123）还没有内置客户端，会明确告诉用户当前不支持，
 * 而不是假装成功。
 */
object PanResolver {

    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    val sites: List<PanSite> = listOf(
        PanSite("lanzou", "蓝奏云", listOf("lanzou.com", "lanzoui.com", "lanzoux.com", "lanzouy.com", "lanzouj.com", "lanzouw.com", "lanzn.com"), builtIn = true),
        PanSite("ilanzou", "蓝奏云优享版", listOf("ilanzou.com"), builtIn = true),
        PanSite("pan123", "123 云盘", listOf("123pan.com", "123684.com", "123865.com", "123912.com", "123592.com", "123pan.cn")),
        PanSite("quark", "夸克网盘", listOf("pan.quark.cn", "quark.cn"), builtIn = true),
        PanSite("uc", "UC 网盘", listOf("drive.uc.cn"), builtIn = true),
        PanSite("baidu", "百度网盘", listOf("pan.baidu.com", "eyun.baidu.com")),
        PanSite("pan115", "115 网盘", listOf("115.com", "115cdn.com")),
        PanSite("xunlei", "迅雷云盘", listOf("pan.xunlei.com")),
        PanSite("caiyun", "139 网盘", listOf("caiyun.139.com", "yun.139.com")),
    )

    /** 命中网盘域名就返回站点；不是分享页（比如网盘首页）返回 null。 */
    fun match(url: String): PanSite? {
        val raw = url.trim()
        if (!raw.startsWith("http", ignoreCase = true)) return null
        val host = runCatching { java.net.URI(raw).host?.lowercase() }.getOrNull() ?: return null
        val site = sites.firstOrNull { s -> s.hosts.any { host == it || host.endsWith(".$it") } } ?: return null
        // 只拦分享/下载页，网盘首页、登录页、帮助页不弹。
        val lower = raw.lowercase()
        val looksShare = site.hosts.any { h ->
            lower.contains("/s/") || lower.contains("/share/") || lower.contains("sharelink") ||
                lower.contains("/f/") || lower.contains("?pwd=") || lower.contains("/t/") ||
                Regex("""[?&](fid|shareid|surl|fileid|id)=""").containsMatchIn(lower)
        }
        return if (looksShare) site else null
    }

    /** 解析入口：全部走应用内实现。 */
    fun resolve(url: String): PanResult {
        val site = match(url) ?: return PanResult.Failure("未识别", "没有识别到网盘站点")
        return when (site.id) {
            "lanzou" -> resolveLanzou(site, url)
            "ilanzou" -> resolveIlanzou(site, url)
            "quark" -> resolveQuarkFamily(site, url, QUARK)
            "uc" -> resolveQuarkFamily(site, url, UC)
            "pan115" -> resolvePan115(site, url)
            "baidu" -> resolveBaidu(site, url)
            "pan123" -> resolvePan123(site, url)
            else -> PanResult.NeedLogin(
                site.name,
                "${site.name}还没有内置解析客户端。应用内解析目前支持蓝奏云、蓝奏云优享版、夸克网盘、UC 网盘，" +
                    "其它网盘要用的话可以先用浏览器打开分享页手动下载。",
            )
        }
    }

    // ---------- 蓝奏云 / 优享版 ----------

    private fun resolveLanzou(site: PanSite, shareUrl: String): PanResult = runCatching {
        val headers = mapOf(
            "User-Agent" to DESKTOP_UA,
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Referer" to shareUrl,
        )
        var page = Http.get(shareUrl, headers = headers)
        // 部分分享页是 iframe 套壳，真实参数在内层页面。
        Regex("""<iframe[^>]+src="([^"]+)"""").find(page)?.groupValues?.get(1)?.let { src ->
            val inner = if (src.startsWith("http")) src else shareUrl.substringBefore('/', "https://") + "//" + shareUrl.substringAfter("//").substringBefore('/') + (if (src.startsWith("/")) src else "/$src")
            runCatching { page = Http.get(inner, headers = headers) }
        }
        val fileId = Regex("""ajaxm?\.php\?file=(\d+)""").find(page)?.groupValues?.get(1)
            ?: Regex("""['"]?file['"]?\s*[:=]\s*['"]?(\d{6,})""").find(page)?.groupValues?.get(1)
            ?: return PanResult.Failure(site.name, "没在页面里找到文件 ID，可能是新版本页面结构")
        val sign = Regex("""['"]sign['"]\s*[:=]\s*['"]([0-9a-fA-F]+)['"]""").find(page)?.groupValues?.get(1).orEmpty()
        val websignkey = Regex("""['"]websignkey['"]\s*[:=]\s*['"]([^'"]+)['"]""").find(page)?.groupValues?.get(1).orEmpty()
        val kd = Regex("""['"]kd['"]\s*[:=]\s*['"]?(\d)""").find(page)?.groupValues?.get(1) ?: "1"
        val origin = shareUrl.substringBefore("/", "https://") + "//" + shareUrl.substringAfter("//").substringBefore('/')
        val form = "action=downprocess&websign=&websignkey=" + URLEncoder.encode(websignkey, "UTF-8") +
            "&sign=" + URLEncoder.encode(sign, "UTF-8") + "&kd=" + kd
        val resp = Http.postForm("$origin/ajaxm.php?file=$fileId", form, headers, timeoutMs = 25_000)
        val json = JSONObject(resp)
        if (json.optInt("zt") != 1) {
            return PanResult.Failure(site.name, "蓝奏云拒绝了请求：${json.optString("inf").ifBlank { "未知原因" }}")
        }
        val dom = json.optString("dom")
        val path = json.optString("url")
        if (dom.isBlank() || path.isBlank()) {
            return PanResult.Failure(site.name, "蓝奏云没有返回直链，可能需要验证码")
        }
        val name = Regex("""<title>([^<]+)</title>""").find(page)?.groupValues?.get(1)
            ?.substringBefore(" - ")?.trim().orEmpty().ifBlank { "蓝奏云文件" }
        PanResult.Success(
            site.name,
            listOf(PanFile(name, "$dom/file/$path")),
            note = "来源：蓝奏云内置解析",
        )
    }.getOrElse { e ->
        PanResult.Failure(site.name, "解析失败：${e.message ?: e.javaClass.simpleName}")
    }

    /** 优享版（ilanzou）和蓝奏云的分享页结构基本一致，先按同一套逻辑试，失败再报明确原因。 */
    private fun resolveIlanzou(site: PanSite, shareUrl: String): PanResult = runCatching {
        val headers = mapOf("User-Agent" to DESKTOP_UA, "Referer" to shareUrl)
        val page = Http.get(shareUrl, headers = headers)
        val fileId = Regex("""ajaxm?\.php\?file=(\d+)""").find(page)?.groupValues?.get(1)
            ?: return PanResult.NeedLogin(site.name, "优享版页面结构不认，需要先在「网盘账号」里登录优享版再解析。")
        val origin = shareUrl.substringBefore("/", "https://") + "//" + shareUrl.substringAfter("//").substringBefore('/')
        val resp = Http.postForm("$origin/ajaxm.php?file=$fileId", "action=downprocess&websign=&websignkey=&sign=&kd=1", headers, timeoutMs = 25_000)
        val json = JSONObject(resp)
        val dom = json.optString("dom")
        val path = json.optString("url")
        if (dom.isBlank() || path.isBlank()) return PanResult.Failure(site.name, "优享版没有返回直链")
        PanResult.Success(site.name, listOf(PanFile("优享版文件", "$dom/file/$path")), note = "来源：优享版内置解析")
    }.getOrElse { e -> PanResult.Failure(site.name, "解析失败：${e.message ?: e.javaClass.simpleName}") }

    // ---------- 夸克 / UC（同一套 sharepage 接口） ----------

    private class QuarkFamily(
        val tokenUrl: String,
        val detailUrl: String,
        val downloadUrl: String,
        val referer: String,
        val ua: String,
    )

    private val QUARK = QuarkFamily(
        tokenUrl = "https://drive-pc.quark.cn/1/clouddrive/share/sharepage/token?pr=ucpro&fr=pc",
        detailUrl = "https://drive-pc.quark.cn/1/clouddrive/share/sharepage/detail?pr=ucpro&fr=pc",
        downloadUrl = "https://drive-pc.quark.cn/1/clouddrive/file/download?pr=ucpro&fr=pc&sys=win32&ve=3.23.2",
        referer = "https://pan.quark.cn/",
        ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "quark-cloud-drive/2.5.20 Chrome/100.0.4896.160 Electron/18.3.5.12-a038f7b798 Safari/537.36 Channel/pckk_other_ch",
    )

    private val UC = QuarkFamily(
        tokenUrl = "https://pc-api.uc.cn/1/clouddrive/share/sharepage/token?pr=UCBrowser&fr=pc",
        detailUrl = "https://pc-api.uc.cn/1/clouddrive/share/sharepage/v2/detail?pr=UCBrowser&fr=pc",
        downloadUrl = "https://pc-api.uc.cn/1/clouddrive/file/download?entry=ft&fr=pc&pr=UCBrowser",
        referer = "https://drive.uc.cn/",
        ua = DESKTOP_UA,
    )

    private data class RawResponse(val status: Int, val body: String, val cookie: String)

    /** 需要读 Set-Cookie（__pugs）的最小 HTTP 封装。 */
    private fun rawRequest(url: String, method: String, body: String?, cookie: String, family: QuarkFamily): RawResponse {
        val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 25_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", family.ua)
            setRequestProperty("Origin", family.referer.trimEnd('/'))
            setRequestProperty("Referer", family.referer)
            if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toByteArray()) }
            }
        }
        val status = conn.responseCode
        val text = runCatching {
            (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }
        }.getOrNull().orEmpty()
        // __pugs 是游客态取直链要带的令牌，缺了 CDN 会回 412。
        val pugs = (conn.headerFields["Set-Cookie"] ?: emptyList())
            .asSequence()
            .map { it.substringBefore(';').trim() }
            .firstOrNull { it.startsWith("__pugs=") }
        conn.disconnect()
        return RawResponse(status, text, pugs ?: cookie)
    }

    private fun resolveQuarkFamily(site: PanSite, shareUrl: String, family: QuarkFamily): PanResult = runCatching {
        val shareId = Regex("""/s/([0-9A-Za-z_-]+)""").find(shareUrl)?.groupValues?.get(1)
            ?: return PanResult.Failure(site.name, "没在链接里找到分享码，请确认是 /s/xxxx 形式的分享页")
        val passcode = Regex("""[?&]pwd=([0-9A-Za-z]+)""").find(shareUrl)?.groupValues?.get(1).orEmpty()
        val accountCookie = PanAccounts.cookie(site.id)
        val loggedIn = PanAccounts.isLoggedIn(site.id)

        val tokenBody = JSONObject()
            .put("pwd_id", shareId)
            .put("passcode", passcode)
            .put("support_visit_limit_private_share", true)
            .toString()
        val tokenResp = rawRequest(family.tokenUrl, "POST", tokenBody, accountCookie, family)
        val tokenJson = runCatching { JSONObject(tokenResp.body) }.getOrNull()
            ?: return PanResult.Failure(site.name, "拿不到分享凭证（HTTP ${tokenResp.status}）")
        if (tokenJson.optInt("status") != 200) {
            val message = tokenJson.optString("message").ifBlank { "分享可能已失效" }
            return if (tokenJson.optInt("code") in listOf(41006, 41004)) {
                PanResult.NeedLogin(site.name, "这个分享需要提取码：$message")
            } else {
                PanResult.Failure(site.name, "拿不到分享凭证：$message")
            }
        }
        val data = tokenJson.optJSONObject("data")
            ?: return PanResult.Failure(site.name, "分享凭证返回为空")
        val stoken = data.optString("stoken")
        val shareTitle = data.optString("title").ifBlank { "${site.name}分享" }
        if (stoken.isBlank()) return PanResult.Failure(site.name, "分享凭证为空，分享可能已失效")

        val detailUrl = buildString {
            append(family.detailUrl)
            append("&pwd_id=").append(shareId)
            append("&stoken=").append(URLEncoder.encode(stoken, "UTF-8"))
            append("&pdir_fid=0&ver=2&force=0&_page=1&_size=100")
            append("&_fetch_banner=0&_fetch_share=0&fetch_relate_conversation=0&_fetch_total=1")
            append("&_sort=file_type:asc,file_name:asc")
        }
        val detailResp = rawRequest(detailUrl, "GET", null, tokenResp.cookie, family)
        val detailJson = runCatching { JSONObject(detailResp.body) }.getOrNull()
            ?: return PanResult.Failure(site.name, "列表返回无法解析（HTTP ${detailResp.status}）")
        val list = detailJson.optJSONObject("data")?.optJSONArray("list")
            ?: return PanResult.Failure(site.name, "列表为空：${detailJson.optString("message").ifBlank { "分享可能已失效" }}")
        if (list.length() == 0) return PanResult.Failure(site.name, "这个分享里没有文件")

        var cookie = detailResp.cookie
        val files = mutableListOf<PanFile>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            if (item.optBoolean("dir", false)) continue
            val fid = item.optString("fid")
            val fidToken = item.optString("share_fid_token")
            val name = item.optString("file_name").ifBlank { "pan-file-$i" }
            val size = item.optLong("size", 0L)
            val body = JSONObject()
                .put("fids", JSONArray().put(fid))
                .put("fids_token", JSONArray().put(fidToken))
                .put("pwd_id", shareId)
                .put("stoken", stoken)
                .put("speedup_session", "")
                .put("token", "")
                .toString()
            val linkResp = rawRequest(family.downloadUrl, "POST", body, cookie, family)
            if (linkResp.cookie.isNotBlank()) cookie = linkResp.cookie
            val linkJson = runCatching { JSONObject(linkResp.body) }.getOrNull() ?: continue
            val code = linkJson.optInt("code")
            if (code == 23018 && !loggedIn) {
                return PanResult.NeedLogin(
                    site.name,
                    "这个文件超出游客上限（单文件约 50MB）。在「设置 → 网盘账号」里登录${site.name}后重试。",
                )
            }
            if (code == 31001 && !loggedIn) {
                return PanResult.NeedLogin(site.name, "${site.name}要求登录后才能取直链，请先在「设置 → 网盘账号」登录。")
            }
            val linkData = linkJson.optJSONArray("data") ?: continue
            if (linkData.length() == 0) continue
            val url = linkData.optJSONObject(0)?.optString("download_url").orEmpty()
            if (url.isBlank()) continue
            files += PanFile(
                name = name,
                url = url,
                size = if (size > 0) formatSize(size) else "",
                referer = family.referer,
                cookie = cookie,
            )
        }
        if (files.isEmpty()) {
            return PanResult.Failure(
                site.name,
                "没取到直链：分享可能需要登录、超出上限或已被风控",
            )
        }
        PanResult.Success(
            site.name,
            files,
            note = "来源：${site.name}内置解析（${if (loggedIn) "账号态" else "游客态"}）· $shareTitle",
        )
    }.getOrElse { e ->
        PanResult.Failure(site.name, "解析失败：${e.message ?: e.javaClass.simpleName}")
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1L shl 30 -> String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
        bytes >= 1L shl 20 -> String.format(Locale.US, "%.2f MB", bytes / 1048576.0)
        bytes >= 1L shl 10 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    // ---------- 115 网盘（分享 snap → share/downurl） ----------

    private fun resolvePan115(site: PanSite, shareUrl: String): PanResult = runCatching {
        val shareCode = Regex("""/s/([0-9a-zA-Z]+)""").find(shareUrl)?.groupValues?.get(1)
            ?: return PanResult.Failure(site.name, "没在链接里找到分享码，请确认是 /s/xxxx 形式的分享页")
        val receiveCode = Regex("""[?&](?:password|pwd)=([0-9a-zA-Z]+)""").find(shareUrl)?.groupValues?.get(1).orEmpty()
        val cookie = PanAccounts.cookie(site.id)
        if (cookie.isBlank()) {
            return PanResult.NeedLogin(site.name, "115 的分享取链要登录态：设置 → 网盘账号 → 115 网盘 → 登录。")
        }
        // 115 按 UA 判定客户端版本，版本过低直接回 50029；版本号从官方接口取，取不到再兜底。
        val version = runCatching {
            val json = JSONObject(Http.get("https://appversion.115.com/1/web/1.0/api/chrome", timeoutMs = 10_000))
            json.optJSONObject("data")?.optJSONObject("win")?.optString("version_code").orEmpty()
        }.getOrDefault("").ifBlank { "36.0.1" }
        val clientUa = "Mozilla/5.0 115Browser/$version"
        val referer = "https://115.com/s/$shareCode" + if (receiveCode.isNotBlank()) "?password=$receiveCode" else ""
        val headers = mapOf(
            "User-Agent" to clientUa,
            "Referer" to referer,
            "Cookie" to cookie,
        )
        val snapUrl = "https://webapi.115.com/share/snap?share_code=$shareCode" +
            "&receive_code=$receiveCode&offset=0&limit=100&asc=0&cid=0&format=json"
        val snap = JSONObject(Http.get(snapUrl, headers, timeoutMs = 20_000))
        val data = snap.optJSONObject("data")
            ?: return PanResult.Failure(site.name, "分享列表为空：${snap.optString("message").ifBlank { "分享可能已失效" }}")
        val userId = data.optJSONObject("userinfo")?.optString("user_id").orEmpty()
        val title = data.optJSONObject("shareinfo")?.optString("share_title").orEmpty()
        val list = data.optJSONArray("list")
            ?: return PanResult.Failure(site.name, "这个分享里没有文件")
        if (userId.isBlank()) return PanResult.Failure(site.name, "拿不到分享者 ID，分享可能已失效")
        val files = mutableListOf<PanFile>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            if (item.optInt("is_dir", 0) == 1) continue
            val fid = item.optString("fid")
            if (fid.isBlank()) continue
            val name = item.optString("n").ifBlank { "115-file-$i" }
            val size = item.optString("s").toLongOrNull() ?: 0L
            val dlUrl = buildString {
                append("https://webapi.115.com/share/downurl?dl=1")
                append("&user_id=").append(URLEncoder.encode(userId, "UTF-8"))
                append("&share_code=").append(URLEncoder.encode(shareCode, "UTF-8"))
                append("&file_id=").append(URLEncoder.encode(fid, "UTF-8"))
                if (receiveCode.isNotBlank()) append("&receive_code=").append(URLEncoder.encode(receiveCode, "UTF-8"))
            }
            val dl = runCatching { JSONObject(Http.get(dlUrl, headers, timeoutMs = 25_000)) }.getOrNull() ?: continue
            val d = dl.optJSONObject("data") ?: continue
            // 网页端 JS 取的是 file_url_302 || url.url，两种形态都兜住。
            val fileUrl = d.optString("file_url_302")
                .ifBlank { d.optString("file_url") }
                .ifBlank { d.optJSONObject("url")?.optString("url").orEmpty() }
            if (fileUrl.isBlank()) continue
            files += PanFile(
                name = d.optString("fn").ifBlank { name },
                url = fileUrl,
                size = if (size > 0) formatSize(size) else "",
                referer = referer,
                cookie = cookie,
            )
        }
        if (files.isEmpty()) {
            return PanResult.Failure(site.name, "没取到直链：可能需要提取码、分享失效或登录态已过期")
        }
        PanResult.Success(site.name, files, note = "来源：115 内置解析 · $title")
    }.getOrElse { e ->
        PanResult.Failure(site.name, "解析失败：${e.message ?: e.javaClass.simpleName}")
    }

    // ---------- 百度网盘（公开分享：yunData 里的 sign/timestamp 换直链） ----------

    private fun resolveBaidu(site: PanSite, shareUrl: String): PanResult = runCatching {
        val surl = Regex("""/s/([0-9A-Za-z_-]+)""").find(shareUrl)?.groupValues?.get(1)
            ?: return PanResult.Failure(site.name, "没在链接里找到分享码，请确认是 /s/xxxx 形式的分享页")
        val pwd = Regex("""[?&]pwd=([0-9A-Za-z]+)""").find(shareUrl)?.groupValues?.get(1).orEmpty()
        val cookie = PanAccounts.cookie(site.id)
        val webUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Safari/537.36"
        val pageHeaders = mapOf("User-Agent" to webUa, "Referer" to "https://pan.baidu.com/")

        // 1) 分享页里的 yunData：sign / timestamp / shareid / uk 都从这里来。
        val page = Http.get("https://pan.baidu.com/s/$surl", pageHeaders, timeoutMs = 20_000)
        if (page.contains("请输入提取码") || page.contains("initMasks") && page.contains("verify")) {
            if (pwd.isBlank()) return PanResult.NeedLogin(site.name, "这个分享需要提取码，请在浏览器里输入提取码后再解析。")
        }
        var sign = Regex(""""sign"\s*:\s*"([0-9a-fA-F]+)"""").find(page)?.groupValues?.get(1).orEmpty()
        var timestamp = Regex(""""timestamp"\s*:\s*(\d{9,})""").find(page)?.groupValues?.get(1).orEmpty()
        val shareId = Regex(""""shareid"\s*:\s*(\d+)""").find(page)?.groupValues?.get(1).orEmpty()
        val uk = Regex(""""uk"\s*:\s*(\d+)""").find(page)?.groupValues?.get(1).orEmpty()

        // 2) 有提取码先换 randsk（BDCLND），换成后再取一次页面拿 sign。
        if (pwd.isNotBlank()) {
            val body = "pwd=" + URLEncoder.encode(pwd, "UTF-8") + "&vcode_str=&vcode="
            val verifyHeaders = pageHeaders + mapOf(
                "Content-Type" to "application/x-www-form-urlencoded",
                "Referer" to "https://pan.baidu.com/s/$surl",
            ) + if (cookie.isNotBlank()) mapOf("Cookie" to cookie) else emptyMap()
            val verify = runCatching {
                JSONObject(Http.postForm("https://pan.baidu.com/share/verify?surl=$surl", body, verifyHeaders, timeoutMs = 20_000))
            }.getOrNull()
            val errno = verify?.optInt("errno", -1) ?: -1
            if (errno != 0) {
                return PanResult.NeedLogin(site.name, "提取码校验没通过（errno=$errno），请确认提取码是否正确。")
            }
            val randsk = verify?.optString("randsk").orEmpty()
            if (randsk.isNotBlank()) {
                val withSk = Http.get(
                    "https://pan.baidu.com/s/$surl",
                    pageHeaders + mapOf("Cookie" to "BDCLND=" + URLEncoder.encode(randsk, "UTF-8")),
                )
                Regex(""""sign"\s*:\s*"([0-9a-fA-F]+)"""").find(withSk)?.groupValues?.get(1)?.let { sign = it }
                Regex(""""timestamp"\s*:\s*(\d{9,})""").find(withSk)?.groupValues?.get(1)?.let { timestamp = it }
            }
        }
        if (shareId.isBlank() || uk.isBlank()) {
            return PanResult.Failure(site.name, "分享页里拿不到 shareid/uk，可能已失效或页面结构变了")
        }
        // 3) 列目录：xpan/share?method=list，顶层 root=1。
        val listHeaders = pageHeaders + mapOf("Referer" to "https://pan.baidu.com/s/$surl") +
            if (cookie.isNotBlank()) mapOf("Cookie" to cookie) else emptyMap()
        val listUrl = "https://pan.baidu.com/rest/2.0/xpan/share?method=list&shorturl=$surl" +
            "&page=1&num=100&root=1&dir=" + URLEncoder.encode("/", "UTF-8")
        val listJson = runCatching { JSONObject(Http.get(listUrl, listHeaders, timeoutMs = 20_000)) }.getOrNull()
            ?: return PanResult.Failure(site.name, "分享列表请求失败")
        val errno = listJson.optInt("errno", -1)
        if (errno != 0) {
            return PanResult.NeedLogin(
                site.name,
                if (errno == -6) "百度要求登录后才能列目录：设置 → 网盘账号 → 百度网盘 登录后重试。"
                else "百度返回 errno=$errno，可能需要在设置 → 网盘账号里登录百度网盘。",
            )
        }
        val list = listJson.optJSONArray("list") ?: return PanResult.Failure(site.name, "这个分享里没有文件")
        val title = listJson.optString("title")
        val files = mutableListOf<PanFile>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            if (item.optString("isdir") == "1") continue
            val fsId = item.optString("fs_id")
            if (fsId.isBlank()) continue
            // 4) 公开分享取直链：/api/sharedownload，带 sign/timestamp 和 Referer。
            val dlUrl = buildString {
                append("https://pan.baidu.com/api/sharedownload?sign=").append(sign)
                append("&timestamp=").append(timestamp)
                append("&fid_list=").append(URLEncoder.encode("[$fsId]", "UTF-8"))
                append("&uk=").append(uk)
                append("&primaryid=").append(shareId)
                append("&channel=chunlei&web=1&app_id=250528&clienttype=0")
            }
            val dl = runCatching { JSONObject(Http.get(dlUrl, listHeaders, timeoutMs = 25_000)) }.getOrNull() ?: continue
            val errNo = dl.optInt("errno", 0)
            if (errNo != 0) continue
            val urlText = dl.optString("dlink").ifBlank {
                dl.optJSONArray("list")?.optJSONObject(0)?.optString("dlink").orEmpty()
            }
            if (urlText.isBlank()) continue
            val size = item.optLong("size", 0L)
            files += PanFile(
                name = item.optString("server_filename").ifBlank { "baidu-file-$i" },
                url = urlText,
                size = if (size > 0) formatSize(size) else "",
                referer = "https://pan.baidu.com/",
                cookie = cookie,
            )
        }
        if (files.isEmpty()) {
            return PanResult.NeedLogin(
                site.name,
                "百度没给直链（多半是分享要求登录或转存）。设置 → 网盘账号 → 百度网盘 登录后再试。",
            )
        }
        PanResult.Success(site.name, files, note = "来源：百度内置解析 · $title")
    }.getOrElse { e ->
        PanResult.Failure(site.name, "解析失败：${e.message ?: e.javaClass.simpleName}")
    }

    // ---------- 123 云盘（签名头 + 分享详情 + 下载信息） ----------

    /** 123 云的签名替换表（文档 §6.2，逐位映射 UTC 的 YYYYMMDDHHmm）。 */
    private const val SIGN_TABLE = "adefghlmyijnopkqrstubcvwsz"

    private fun crc32Hex(text: String): String {
        val crc = java.util.zip.CRC32()
        crc.update(text.toByteArray(Charsets.UTF_8))
        return java.lang.Long.toHexString(crc.value and 0xFFFFFFFFL)
    }

    /** auth-key = crc32(替换表映射后的 UTC 时间)；auth-value = ts-random-crc32(ts|random|path|web|3|auth-key)。 */
    private fun pan123Sign(path: String, ts: Long = System.currentTimeMillis() / 1000): Pair<String, String> {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = (ts + 57_600L) * 1000L
        }
        val minute = String.format(
            Locale.US,
            "%04d%02d%02d%02d%02d",
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH),
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE),
        )
        val substituted = minute.map { SIGN_TABLE[it - '0'] }.joinToString("")
        val authKey = crc32Hex(substituted)
        val random = (0..9_999_999).random()
        val authValue = "$ts-$random-" + crc32Hex("$ts|$random|$path|web|3|$authKey")
        return authKey to authValue
    }

    /** DownloadURL 是 download-v2 包装地址，真实 CDN 链接在 params 的 Base64 JSON 里。 */
    private fun decode123Url(raw: String): String {
        if (raw.isBlank()) return ""
        if (!raw.contains("params=")) return raw
        val params = raw.substringAfter("params=").substringBefore('&')
        return runCatching {
            val decoded = String(
                android.util.Base64.decode(
                    java.net.URLDecoder.decode(params, "UTF-8"),
                    android.util.Base64.DEFAULT,
                ),
                Charsets.UTF_8,
            )
            JSONObject(decoded).optString("url").ifBlank { JSONObject(decoded).optString("downloadUrl") }
        }.getOrDefault(raw)
    }

    private fun resolvePan123(site: PanSite, shareUrl: String): PanResult = runCatching {
        val shareKey = Regex("""/s/([0-9A-Za-z_-]+)""").find(shareUrl)?.groupValues?.get(1)
            ?: return PanResult.Failure(site.name, "没在链接里找到分享码，请确认是 /s/xxxx 形式的分享页")
        val pwd = Regex("""[?&](?:pwd|password)=([0-9A-Za-z]+)""").find(shareUrl)?.groupValues?.get(1).orEmpty()
        val token = PanAccounts.token(site.id)
        if (token.isBlank()) {
            return PanResult.NeedLogin(site.name, "123 云盘要先登录：设置 → 网盘账号 → 123 云盘 → 登录。")
        }
        val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0.0.0 Safari/537.36"
        fun headers(path: String, platform: String = "web", appVersion: String = "3"): Map<String, String> {
            val (ak, av) = pan123Sign(path)
            return mapOf(
                "User-Agent" to ua,
                "Referer" to "https://yun.123pan.cn/",
                "Origin" to "https://yun.123pan.cn",
                "platform" to platform,
                "app-version" to appVersion,
                "auth-key" to ak,
                "auth-value" to av,
                "Authorization" to "Bearer $token",
                "Content-Type" to "application/json",
            )
        }
        val getUrl = buildString {
            append("https://yun.123pan.cn/b/api/share/get?shareKey=").append(URLEncoder.encode(shareKey, "UTF-8"))
            if (pwd.isNotBlank()) append("&SharePwd=").append(URLEncoder.encode(pwd, "UTF-8"))
        }
        val json = JSONObject(Http.get(getUrl, headers("/b/api/share/get"), timeoutMs = 20_000))
        val code = json.optInt("code", -1)
        if (code != 0) {
            return PanResult.Failure(site.name, "123 云盘返回 code=$code ${json.optString("message").ifBlank { "分享可能已失效" }}")
        }
        val data = json.optJSONObject("data") ?: return PanResult.Failure(site.name, "分享内容为空")
        val infoList = data.optJSONArray("InfoList") ?: return PanResult.Failure(site.name, "这个分享里没有文件")
        val title = data.optString("ShareName")
        val files = mutableListOf<PanFile>()
        for (i in 0 until infoList.length()) {
            val item = infoList.optJSONObject(i) ?: continue
            if (item.optInt("Type", 0) == 1) continue
            val body = JSONObject()
                .put("ShareKey", shareKey)
                .put("FileID", item.optString("FileId"))
                .put("S3KeyFlag", item.optString("S3KeyFlag"))
                .put("Size", item.optLong("Size", 0L))
                .put("Etag", item.optString("Etag"))
                .toString()
            val dl = runCatching {
                JSONObject(
                    Http.postJson(
                        "https://www.123865.com/b/api/share/download/info",
                        body,
                        headers("/b/api/share/download/info", platform = "android", appVersion = "39"),
                        timeoutMs = 25_000,
                    ),
                )
            }.getOrNull() ?: continue
            val d = dl.optJSONObject("data") ?: continue
            val url = decode123Url(d.optString("DownloadURL"))
            if (url.isBlank()) continue
            val size = item.optLong("Size", 0L)
            files += PanFile(
                name = item.optString("FileName").ifBlank { "123-file-$i" },
                url = url,
                size = if (size > 0) formatSize(size) else "",
                referer = "https://yun.123pan.cn/",
            )
        }
        if (files.isEmpty()) {
            return PanResult.Failure(site.name, "没取到直链：可能登录态过期、需要提取码或超出限制")
        }
        PanResult.Success(site.name, files, note = "来源：123 云盘内置解析 · $title")
    }.getOrElse { e ->
        PanResult.Failure(site.name, "解析失败：${e.message ?: e.javaClass.simpleName}")
    }
}
