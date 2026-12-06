package top.youzix.gal.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 云文件客户端：对接 GalNook Worker（R2 云文件网关）。
 * Worker 地址是构建期内置的（vc95 起免配置）——
 * Worker 同时承担 Supabase 反代和云文件两个职责，APP 只填一个地址。
 * 所有请求用 Bearer 令牌鉴权（登录用户）；Worker 地址没填时明确报中文错误。
 */
object CloudFiles {

    class CloudException(message: String) : Exception(message)

    data class CloudFile(val id: String, val name: String, val size: Long, val createdAt: Long)
    data class ShareInfo(val token: String, val kind: String, val expiresInSeconds: Long)
    data class ResolvedDownload(val name: String, val size: Long, val url: String)

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(SmartDns)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(300, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun base(): String {
        val b = SupabaseAuth.cloudBase()
            ?: throw CloudException("云文件不可用：当前网络访问不了云服务，请检查网络或开启 VPN 后重试")
        if (SupabaseAuth.accessToken().isNullOrBlank()) {
            throw CloudException("云文件需要先登录：进「我的」页登录或注册一个云账号")
        }
        // 会话保活：token 临期先刷新，避免整条云文件链路 401。
        runCatching { SupabaseAuth.ensureFreshAccessToken() }
        return b
    }

    /**
     * 统一错误：状态码 + 服务端 message + 可复制 URL，APP 界面直接展示。
     * text 必须传调用方已经读出来的响应体——ResponseBody 只能读一次，
     * 在这里再读第二遍永远拿空，这就是以前所有错误弹窗「响应:」后面一片空白的原因。
     */
    private fun readError(r: Response, url: String, text: String): CloudException {
        val body = text.take(2000)
        val serverMsg = runCatching { JSONObject(body).optString("error") }.getOrNull().orEmpty()
        val head = if (serverMsg.isNotBlank()) serverMsg else "HTTP ${r.code}"
        return CloudException("$head\nURL: $url\n响应: ${body.take(300)}")
    }

    private suspend fun post(path: String, payload: JSONObject, allowRetry: Boolean = true): JSONObject = withContext(Dispatchers.IO) {
        val url = base() + path
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${SupabaseAuth.accessToken()}")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (r.code == 401 && allowRetry) {
                // 本地以为没过期但服务端拒了：强制刷新一次再试，仍 401 才把错误抛给界面。
                val reason = runCatching { SupabaseAuth.ensureFreshAccessToken(force = true) }
                    .getOrElse { it.message ?: "续期出错" }
                if (reason == null) {
                    return@withContext post(path, payload, allowRetry = false)
                }
                throw CloudException("登录状态已过期（$reason）。\n请到「我的」页退出登录后重新登录。\nURL: $url")
            }
            if (!r.isSuccessful) throw readError(r, url, text)
            JSONObject(text)
        }
    }

    private suspend fun getJson(path: String, withAuth: Boolean): JSONObject = withContext(Dispatchers.IO) {
        val url = base() + path
        val b = Request.Builder().url(url)
        if (withAuth) b.header("Authorization", "Bearer ${SupabaseAuth.accessToken()}")
        http.newCall(b.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (r.code == 401 && withAuth) {
                val reason = runCatching { SupabaseAuth.ensureFreshAccessToken(force = true) }
                    .getOrElse { it.message ?: "续期出错" }
                if (reason == null) {
                    return@withContext getJson(path, withAuth, allowRetry = false)
                }
                throw CloudException("登录状态已过期（$reason）。\n请到「我的」页退出登录后重新登录。\nURL: $url")
            }
            if (!r.isSuccessful) throw readError(r, url, text)
            JSONObject(text)
        }
    }

    private suspend fun getJson(path: String, withAuth: Boolean, allowRetry: Boolean): JSONObject = withContext(Dispatchers.IO) {
        val url = base() + path
        val b = Request.Builder().url(url)
        if (withAuth) b.header("Authorization", "Bearer ${SupabaseAuth.accessToken()}")
        http.newCall(b.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw readError(r, url, text)
            JSONObject(text)
        }
    }

    /** 常见 MIME → 后缀（只覆盖资源分享常用的类型，够用且不引入依赖）。 */
    private fun mimeExtension(mime: String?): String? = when (mime?.substringBefore('/')) {
        "image" -> when (mime) {
            "image/jpeg" -> ".jpg"
            "image/png" -> ".png"
            "image/gif" -> ".gif"
            "image/webp" -> ".webp"
            else -> ".jpg"
        }
        "video" -> ".mp4"
        "audio" -> when (mime) {
            "audio/mpeg" -> ".mp3"
            "audio/flac" -> ".flac"
            "audio/ogg" -> ".ogg"
            "audio/wav", "audio/x-wav" -> ".wav"
            else -> ".mp3"
        }
        "text" -> when (mime) {
            "text/plain" -> ".txt"
            "text/html" -> ".html"
            else -> ".txt"
        }
        "application" -> when (mime) {
            "application/pdf" -> ".pdf"
            "application/zip" -> ".zip"
            "application/x-rar-compressed", "application/vnd.rar" -> ".rar"
            "application/x-7z-compressed" -> ".7z"
            "application/gzip" -> ".gz"
            "application/json" -> ".json"
            "application/epub+zip" -> ".epub"
            "application/vnd.android.package-archive" -> ".apk"
            else -> null
        }
        else -> null
    }

    fun parseFile(o: JSONObject): CloudFile =
        CloudFile(o.getString("id"), o.getString("name"), o.optLong("size"), o.optLong("created_at"))

    // ---------------- 查询 ----------------

    suspend fun list(): List<CloudFile> = withContext(Dispatchers.IO) {
        val o = getJson("/files/list", true)
        val arr = o.optJSONArray("files") ?: return@withContext emptyList()
        (0 until arr.length()).map { parseFile(arr.getJSONObject(it)) }
    }

    // ---------------- 上传 ----------------

    /**
     * 分片上传本地文件：先申请任务，再按 16MB 分片 PUT（免费档 Worker 请求体上限 100MB，
     * 分片绕开），最后合并。onProgress 参数是已完成比例 0f..1f。
     */
    suspend fun upload(
        context: Context,
        uri: Uri,
        onProgress: (Float) -> Unit,
    ): CloudFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var display = "未命名文件"
        var totalSize = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { display = it }
                if (!c.isNull(1)) totalSize = c.getLong(1)
            }
        }
        if (totalSize <= 0) {
            totalSize = runCatching { resolver.openAssetFileDescriptor(uri, "r")!!.length }.getOrDefault(-1L)
        }
        if (totalSize <= 0) throw CloudException("无法确定文件大小，上传取消")

        // 部分来源（相册、微信等）给的文件名不带后缀：按 MIME 类型补一个，否则下载方拿到的文件没后缀。
        if (!display.contains('.')) {
            val ext = mimeExtension(resolver.getType(uri))
            if (ext != null) display += ext
        }

        val apply = post("/files/upload-url", JSONObject().put("name", display).put("size", totalSize))
        val fileId = apply.getString("fileId")
        val partSize = apply.optLong("partSize", 16L * 1024 * 1024)

        try {
            var partNumber = 0
            var sent = 0L
            resolver.openInputStream(uri)!!.use { input ->
                while (sent < totalSize) {
                    partNumber += 1
                    val want = minOf(partSize, totalSize - sent)
                    val buf = ByteArray(want.toInt())
                    var filled = 0
                    while (filled < want) {
                        val n = input.read(buf, filled, (want - filled).toInt())
                        if (n < 0) break
                        filled += n
                    }
                    if (filled <= 0) break
                    val url = "${base()}/files/upload/$fileId/part/$partNumber"
                    onProgress((sent + filled).toFloat() / totalSize)
                    val raw = buf.copyOf(filled).toRequestBody("application/octet-stream".toMediaType())
                    val req = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer ${SupabaseAuth.accessToken()}")
                        .put(raw)
                        .build()
                    http.newCall(req).execute().use { r ->
                        val text = if (r.isSuccessful) "" else r.body?.string().orEmpty()
                        if (!r.isSuccessful) throw readError(r, url, text)
                    }
                    sent += filled
                    onProgress(sent.toFloat() / totalSize)
                }
            }
            post("/files/upload/$fileId/complete", JSONObject())
            parseFile(getJson("/files/list", true).optJSONArray("files")!!.let { arr ->
                (0 until arr.length()).first { arr.getJSONObject(it).getString("id") == fileId }.let { arr.getJSONObject(it) }
            })
        } catch (e: Exception) {
            // 上传失败把任务删掉，列表里不留垃圾半成品。
            runCatching { post("/files/delete", JSONObject().put("fileId", fileId)) }
            throw if (e is CloudException) e else CloudException("上传失败：${e.message}")
        }
    }

    // ---------------- 分享 ----------------

    /** kind = "code"（口令，24 小时）或 "link"（复制内容分享，7 天）。 */
    suspend fun share(fileId: String, kind: String): ShareInfo = withContext(Dispatchers.IO) {
        val o = post("/files/share", JSONObject().put("fileId", fileId).put("kind", kind))
        ShareInfo(o.getString("token"), o.getString("kind"), o.optLong("expiresInSeconds"))
    }

    /** 所有者下载：要一个 1 小时有效的直下地址，返回 (文件名, url)。 */
    suspend fun ownerDownload(fileId: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val o = post("/files/get", JSONObject().put("fileId", fileId))
        o.getString("name") to o.getString("url")
    }

    /** 口令兑换：返回 1 小时有效的直下地址。 */
    suspend fun redeem(code: String): ResolvedDownload = withContext(Dispatchers.IO) {
        val o = post("/files/redeem", JSONObject().put("code", code))
        val token = o.getString("dlToken")
        ResolvedDownload(o.getString("name"), o.optLong("size"), "${base()}/files/dl/$token")
    }

    /** 复制内容分享码解析（免登录）：只用于弹确认框时查名字。 */
    suspend fun clipboardInfo(token: String): Pair<String, Long> = withContext(Dispatchers.IO) {
        val o = getJson("/files/info/$token", false)
        o.getString("name") to o.optLong("size")
    }

    /** 重命名：只改元数据名字，R2 对象键不动。 */
    suspend fun rename(fileId: String, newName: String) = withContext(Dispatchers.IO) {
        post("/files/rename", JSONObject().put("fileId", fileId).put("name", newName))
        Unit
    }

    suspend fun delete(fileId: String) = withContext(Dispatchers.IO) {
        post("/files/delete", JSONObject().put("fileId", fileId))
        Unit
    }

    /** 分享文本模板：剪贴板识别只认这一段里的 GNSHARE- 令牌。 */
    fun shareText(name: String, token: String): String =
        "【GalNook】有人分享了一个资源「$name」，打开 GalNook 即可下载：$token"

    fun extractToken(text: String?): String? {
        val m = Regex("GNSHARE-[A-Z0-9]{12}").find(text ?: return null)
        return m?.value
    }
}
