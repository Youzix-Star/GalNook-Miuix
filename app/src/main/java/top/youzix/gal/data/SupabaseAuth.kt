package top.youzix.gal.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import top.youzix.gal.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.storage.storage
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Supabase 云账号（登录/注册）。
 * 配置来自 local.properties → BuildConfig：galnook.supabase.url / galnook.supabase.key。
 * publishable key 本就是公开值；service/secret key 只放服务端，绝不进 APK。
 *
 * 国内直连 supabase.co 常见 TLS 握手被重置（Connection reset by peer），因此支持两条出路，
 * 都在 设置 → Supabase 连接 里配置、改完立即重建客户端：
 * 1. HTTP 代理端口（如 Clash 7890）：Supabase 流量单独走代理，不影响作品数据源的直连请求；
 * 2. 自建反代端点（完整 Supabase 反代域名 https://…）：留空则直连官方地址。
 */
object SupabaseAuth {

    @Volatile
    private var contextRef: Context? = null

    @Volatile
    private var settingsRef: SettingsStore? = null

    @Volatile
    private var clientCache: SupabaseClient? = null

    /** 客户端重建计数：UI 读它以便设置变更后刷新登录状态。 */
    var revision: Int by mutableStateOf(0)
        private set

    /** GalNookApp.onCreate 里调用，提供上下文与设置存储。 */
    fun init(context: Context, settings: SettingsStore) {
        contextRef = context.applicationContext
        settingsRef = settings
    }

    internal fun appContext(): Context =
        contextRef ?: error("SupabaseAuth.init 未调用（应在 GalNookApp.onCreate 中初始化）")

    val configured: Boolean =
        BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()

    /** Worker 地址（开源版默认为空，构建期经 local.properties 的 galnook.worker.url 注入）：反代 supabase + 云文件网关，设置页可覆盖。 */
    private fun bakedWorker(): String = BuildConfig.GALNOOK_WORKER_URL.trim()

    // ── 线路自动切换：反代域名在国内 DNS 可能被污染，直连 supabase.co 时通时断。
    // 候选顺序：设置自填 > 内置 Worker > 官方直连；当前线路网络故障就自动切下一条并记住（本机 prefs）。
    private val linePrefs by lazy {
        appContext().getSharedPreferences("galnook.line", android.content.Context.MODE_PRIVATE)
    }

    private fun lineCandidates(): List<String> = listOf(
        settingsRef?.supabaseEndpoint?.takeIf { it.isNotBlank() },
        bakedWorker().takeIf { it.isNotBlank() },
        BuildConfig.SUPABASE_URL.trim().takeIf { it.isNotBlank() },
    ).filterNotNull().map { it.trim().trimEnd('/') }

    /** 当前生效端点：优先用记住的可用线路，没记住就用候选第一条。 */
    fun effectiveEndpoint(): String {
        val cands = lineCandidates()
        val saved = linePrefs.getString("current", null)?.trimEnd('/')
        return saved?.takeIf { it in cands } ?: cands.firstOrNull()
            ?: error("没有任何可用 Supabase 端点")
    }

    fun hasAlternativeLine(): Boolean = lineCandidates().size > 1

    private fun switchToNextLine(): Boolean {
        val cands = lineCandidates()
        if (cands.size < 2) return false
        val idx = cands.indexOf(effectiveEndpoint())
        val next = cands[(idx + 1).mod(cands.size)]
        linePrefs.edit().putString("current", next).apply()
        rebuild()
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching {
                android.widget.Toast.makeText(
                    appContext(), "网络不通，已自动切换备用线路重试", android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
        return true
    }

    /** 用户在设置页改了端点后调用：丢弃记住的线路，候选从头开始。 */
    fun resetLine() {
        linePrefs.edit().remove("current").apply()
    }

    /** 判定异常是否网络层故障（DNS/连接/超时/TLS 重置），值得换线重试。 */
    private fun isNetworkFailure(e: Throwable): Boolean {
        var t: Throwable? = e
        var hops = 0
        while (t != null && hops < 10) {
            if (t is java.io.IOException) return true
            if (t is java.util.concurrent.TimeoutException) return true
            val cn = t.javaClass.name
            if (cn.contains("UnknownHost") || cn.contains("ConnectTimeout") ||
                cn.contains("SocketTimeout") || cn.contains("HttpRequestTimeout") ||
                cn.contains("UnresolvedAddress") || cn.contains("NoRouteToHost")
            ) return true
            t = t.cause
            hops++
        }
        return false
    }

    /**
     * 判定异常是否为上游服务故障页（Cloudflare 5xx 错误页 / 源站 DNS 故障）。
     * 此类故障是 HTTP 层的正常响应，不算网络层异常，但换一条线路重试同样有意义：
     * Worker 反代链路上游挂了时，直连官方端点往往仍然可用（2026-11-25 实测）。
     */
    private fun isServiceDown(e: Throwable): Boolean {
        var t: Throwable? = e
        var hops = 0
        while (t != null && hops < 10) {
            val s = (t.toString() + "\n" + (t.message ?: ""))
            if (s.contains("cloudflare_error") || s.contains("origin_dns_error") ||
                s.contains("Error 1016") || s.contains("error code: 5") ||
                Regex("\\b(520|521|522|523|525|526|530|527)\\b").containsMatchIn(s)
            ) return true
            t = t.cause
            hops++
        }
        return false
    }

    /**
     * 登录前主动探活：GET /auth/v1/health，返回当前线路是否可用。
     * 不依赖请求异常的形态——上游挂掉时哪怕抛的是解析类异常，探活也能在发正式请求前把坏线路跳过。
     */
    private suspend fun probeLine(): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val url = effectiveEndpoint().trimEnd('/') + "/auth/v1/health"
            val cli = okhttp3.OkHttpClient.Builder()
                .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .dns(SmartDns)
                .build()
            val req = okhttp3.Request.Builder().url(url)
                .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                .get().build()
            cli.newCall(req).execute().use { r -> r.code == 200 }
        } catch (e: Exception) {
            false
        }
    }

    /** 网络故障时自动换下一条线路重试：先探活跳过坏线路，再试请求；请求失败按异常判定换线。 */
    private suspend fun <T> withLineFallback(block: suspend () -> T): T {
        var last: Exception? = null
        for (attempt in 0 until lineCandidates().size) {
            if (!probeLine()) {
                if (!switchToNextLine()) {
                    throw IllegalStateException("当前线路不可达，且没有其他备用线路可切换；请检查网络或到设置页检查线路")
                }
                continue
            }
            try {
                return block()
            } catch (e: Exception) {
                if ((!isNetworkFailure(e) && !isServiceDown(e)) || !switchToNextLine()) throw e
                last = e
            }
        }
        throw last ?: IllegalStateException("线路重试耗尽：所有候选线路均不可达")
    }

    val client: SupabaseClient?
        get() {
            if (!configured) return null
            clientCache?.let { return it }
            return synchronized(this) {
                clientCache ?: createClient().also { clientCache = it }
            }
        }

    /** 设置变更后调用：丢弃旧客户端（旧会话仍加密存着，重建后自动恢复）。 */
    fun rebuild() {
        synchronized(this) { clientCache = null }
        revision += 1
    }

    private fun createClient(): SupabaseClient {
        return createSupabaseClient(
            supabaseUrl = effectiveEndpoint(),
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        ) {
            install(Auth) {
                // 登录态加密持久化：重启后仍保持登录，token 自动刷新。
                sessionManager = EncryptedSessionManager()
            }
            // 头像上传要用 storage 插件；没装的话 client.storage 一调用就抛
            // 「Plugin storage not installed or not configured」。
            install(io.github.jan.supabase.storage.Storage)
            // 配了代理端口就让 Supabase 流量单独走 HTTP 代理（ktor okhttp 引擎支持 per-client 代理）。
            val s = settingsRef
            if (s != null) {
                val host = s.supabaseProxyHost.trim()
                val port = s.supabaseProxyPort
                if (host.isNotBlank() && port in 1..65535) {
                    val ok = OkHttpClient.Builder()
                        .connectTimeout(20, TimeUnit.SECONDS)
                        .readTimeout(40, TimeUnit.SECONDS)
                        .dns(SmartDns)
                        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port)))
                        .build()
                    httpEngine = io.ktor.client.engine.okhttp.OkHttpEngine(
                        io.ktor.client.engine.okhttp.OkHttpConfig().apply { preconfigured = ok }
                    )
                } else {
                    val ok = OkHttpClient.Builder()
                        .connectTimeout(20, TimeUnit.SECONDS)
                        .readTimeout(40, TimeUnit.SECONDS)
                        .dns(SmartDns)
                        .build()
                    httpEngine = io.ktor.client.engine.okhttp.OkHttpEngine(
                        io.ktor.client.engine.okhttp.OkHttpConfig().apply { preconfigured = ok }
                    )
                }
            }
        }
    }

    /** 当前登录状态流（未登录/已登录/刷新失败），UI 直接订阅。 */
    val statusFlow: kotlinx.coroutines.flow.StateFlow<SessionStatus>?
        get() = client?.auth?.sessionStatus

    /** 用户昵称：注册时写进 user_metadata.nickname，读不到则回退邮箱。 */
    fun displayName(): String? {
        val user = client?.auth?.currentUserOrNull() ?: return null
        val meta = user.userMetadata
        val nick = meta?.get("nickname") as? kotlinx.serialization.json.JsonPrimitive
        val text = if (nick != null && nick.isString) nick.content else null
        return text?.takeIf { it.isNotBlank() } ?: user.email
    }

    fun email(): String? = client?.auth?.currentUserOrNull()?.email

    suspend fun signIn(email: String, password: String) = withLineFallback {
        val c = client ?: error("Supabase 未配置")
        c.auth.signInWith(io.github.jan.supabase.auth.providers.builtin.Email) {
            this.email = email
            this.password = password
        }
    }

    /**
     * 注册。返回 null 表示注册后已有会话（Confirm email 关闭）；返回非 null 表示需要去邮箱点验证链接。
     */
    suspend fun signUp(email: String, password: String, nickname: String): Any? = withLineFallback {
        val c = client ?: error("Supabase 未配置")
        c.auth.signUpWith(io.github.jan.supabase.auth.providers.builtin.Email) {
            this.email = email
            this.password = password
            if (nickname.isNotBlank()) {
                data = kotlinx.serialization.json.buildJsonObject {
                    put("nickname", kotlinx.serialization.json.JsonPrimitive(nickname))
                }
            }
        }
    }

    /** 是否已登录（读当前会话缓存，不发网络请求）。 */
    fun isSignedIn(): Boolean = client?.auth?.currentUserOrNull() != null

    /** 云文件功能用的 Worker 地址：设置里的自建反代优先，留空用内置 Worker。 */
    fun cloudBase(): String? =
        (settingsRef?.supabaseEndpoint?.takeIf { it.isNotBlank() } ?: bakedWorker().takeIf { it.isNotBlank() })
            ?.trimEnd('/')

    /** 当前登录用户的访问令牌（调 Worker 云文件接口要用）。 */
    fun accessToken(): String? = client?.auth?.currentAccessTokenOrNull()

    /**
     * 云文件链路的会话保活：CloudFiles 直连 Worker 时，Worker 会拿这个 token 去
     * 问 supabase /auth/v1/user，token 过期整条云文件链路就全部 401（列表/上传/
     * 分享/重命名都会挂，只有免登录的直下码下载不受影响）。登录页的 supabase-kt
     * 自动续期覆盖不到这条链路，所以云文件请求前主动检查，临期（<3 分钟）就刷新。
     */
    suspend fun ensureFreshAccessToken(force: Boolean = false): String? {
        val c = client ?: return "云账号客户端未初始化，请重启 App；仍不行就退出登录重新登录"
        val session = runCatching { c.auth.currentSessionOrNull() }.getOrNull()
            ?: return "本地没有有效会话，请退出登录后重新登录"
        val left = runCatching {
            (session.expiresAt.toEpochMilliseconds() - System.currentTimeMillis()) / 1000
        }.getOrNull()
        if (left != null && !force && left > 180) return null
        val first = runCatching { c.auth.refreshCurrentSession() }
        if (first.isSuccess) return null
        // 兜底：直接拿 refresh_token 再换一次
        val second = runCatching { c.auth.refreshSession(session.refreshToken) }
        if (second.isSuccess) return null
        val reason = first.exceptionOrNull()?.message
            ?: second.exceptionOrNull()?.message
            ?: "未知原因"
        return "自动续期失败：$reason"
    }

    /** 当前登录用户的邮箱（用户中心展示用）。 */
    fun userEmail(): String? = client?.auth?.currentUserOrNull()?.email?.takeIf { it.isNotBlank() }

    /** 云端头像地址（user_metadata.avatar_url）。 */
    fun avatarUrl(): String? {
        val meta = client?.auth?.currentUserOrNull()?.userMetadata
        val v = meta?.get("avatar_url") as? kotlinx.serialization.json.JsonPrimitive
        return if (v != null && v.isString && v.content.isNotBlank()) v.content else null
    }

    /**
     * 更新云端昵称 / 头像地址（user_metadata）。任一参数为 null 表示保持原值不变。
     * 这里把两个键都写一遍，避免 GoTrue 覆盖语义下丢字段。
     */
    private suspend fun updateMetadata(nickname: String? = null, avatarUrl: String? = null) {
        val c = client ?: error("Supabase 未配置")
        val cur = c.auth.currentUserOrNull()?.userMetadata
        fun curStr(key: String): String? =
            (cur?.get(key) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
        val nn = nickname ?: curStr("nickname") ?: ""
        val aa = avatarUrl ?: curStr("avatar_url")
        c.auth.updateUser {
            data = kotlinx.serialization.json.buildJsonObject {
                put("nickname", kotlinx.serialization.json.JsonPrimitive(nn))
                if (aa != null) put("avatar_url", kotlinx.serialization.json.JsonPrimitive(aa))
            }
        }
    }

    suspend fun updateNickname(name: String) = withLineFallback { updateMetadata(nickname = name) }

    suspend fun setCloudAvatarUrl(url: String) = withLineFallback { updateMetadata(avatarUrl = url) }

    /**
     * 上传头像到 Supabase Storage 的 avatars 桶（users/{uid}/avatar.jpg，upsert 覆盖），
     * 返回公开访问地址。桶和策略要先在 SQL Editor 执行交付说明里的 SQL。
     */
    suspend fun uploadAvatar(file: java.io.File): String = withLineFallback {
        val c = client ?: error("Supabase 未配置")
        val uid = c.auth.currentUserOrNull()?.id ?: error("未登录")
        val path = "users/$uid/avatar.jpg"
        val bucket = c.storage.from("avatars")
        bucket.upload(path, file.readBytes()) { upsert = true }
        bucket.publicUrl(path)
    }

    suspend fun signOut() {
        client?.auth?.signOut()
    }

    /** 清掉本地加密会话：退出登录的兜底，服务端撤销失败也要能退干净（deleteSession 只清 prefs 键，独立实例即可）。 */
    suspend fun clearLocalSession() {
        runCatching { EncryptedSessionManager().deleteSession() }
    }

    suspend fun resendConfirmation(email: String) = withLineFallback {
        client?.auth?.resendEmail(io.github.jan.supabase.auth.OtpType.Email.SIGNUP, email)
    }
}

/**
 * 登录态加密存储：EncryptedSharedPreferences + kotlinx.serialization。
 * 保存 UserSession（access/refresh token），冷启动时 auth 自动恢复并刷新 token。
 */
class EncryptedSessionManager : SessionManager {

    private val json = Json { ignoreUnknownKeys = true }

    private val prefs by lazy {
        val ctx = SupabaseAuth.appContext()
        val masterKey = MasterKey.Builder(ctx)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            ctx,
            "galnook_session",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override suspend fun saveSession(session: UserSession) {
        prefs.edit().putString(KEY, json.encodeToString(UserSession.serializer(), session)).apply()
    }

    override suspend fun loadSession(): UserSession {
        val raw = prefs.getString(KEY, null) ?: throw io.github.jan.supabase.auth.exception.NoSessionFoundException()
        return runCatching { json.decodeFromString(UserSession.serializer(), raw) }
            .getOrElse { throw io.github.jan.supabase.auth.exception.NoSessionFoundException() }
    }

    override suspend fun deleteSession() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "session_json"
    }
}

/**
 * SmartDns：系统 DNS 解析失败或被污染时改用 DoH（DNS over HTTPS）。
 * 自托管反代与 supabase.co 在国内公共 DNS（含加密 DoH）都可能被污染或 NXDOMAIN，
 * 因此依次尝试国内 DoH 与国外 DoH，命中后缓存 5 分钟；全部失败才抛 UnknownHostException。
 */
object SmartDns : okhttp3.Dns {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<java.net.InetAddress>>>()
    private val dohClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }
    // JSON 风格 DoH（GET ?name=&type=A 返回 JSON）
    private val jsonDoh = listOf(
        "https://223.5.5.5/resolve",
        "https://120.53.53.53/dns-query",
        "https://doh.360.cn/resolve",
        "https://9.9.9.9:5053/dns-query",
        "https://dns.google/resolve",
    )
    // RFC 8484 风格 DoH（GET ?dns=base64url 返回二进制报文）
    private val rfc8484Doh = listOf("https://1.1.1.1/dns-query", "https://doh.pub/dns-query")

    override fun lookup(hostname: String): List<java.net.InetAddress> {
        cache[hostname]?.let { (exp, ips) ->
            if (exp > System.currentTimeMillis() && ips.isNotEmpty()) return ips
        }
        try {
            val sys = okhttp3.Dns.SYSTEM.lookup(hostname)
            if (sys.isNotEmpty()) return sys
        } catch (_: Exception) {
        }
        jsonDoh.forEach { endpoint ->
            runCatching { resolveJson(endpoint, hostname) }
                .getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                    cache[hostname] = System.currentTimeMillis() + 5 * 60_000L to it
                    return it
                }
        }
        rfc8484Doh.forEach { endpoint ->
            runCatching { resolveRfc8484(endpoint, hostname) }
                .getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                    cache[hostname] = System.currentTimeMillis() + 5 * 60_000L to it
                    return it
                }
        }
        throw java.net.UnknownHostException("SmartDns: $hostname")
    }

    private fun resolveJson(endpoint: String, host: String): List<java.net.InetAddress> {
        val req = okhttp3.Request.Builder()
            .url("$endpoint?name=$host&type=A")
            .header("accept", "application/dns-json")
            .build()
        dohClient.newCall(req).execute().use { r ->
            val body = r.body?.string() ?: return emptyList()
            val obj = org.json.JSONObject(body)
            if (obj.optInt("Status", -1) != 0) return emptyList()
            val arr = obj.optJSONArray("Answer") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val a = arr.getJSONObject(i)
                if (a.optInt("type") == 1) {
                    runCatching { java.net.InetAddress.getByName(a.getString("data")) }.getOrNull()
                } else null
            }
        }
    }

    private fun resolveRfc8484(endpoint: String, host: String): List<java.net.InetAddress> {
        val labels = host.split('.').filter { it.isNotBlank() }
        val buf = java.io.ByteArrayOutputStream()
        buf.write(byteArrayOf(0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        labels.forEach { label ->
            val b = label.toByteArray(Charsets.US_ASCII)
            buf.write(b.size)
            buf.write(b)
        }
        buf.write(0)
        buf.write(byteArrayOf(0, 1, 0, 1)) // QTYPE=A QCLASS=IN
        val q = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(buf.toByteArray())
        val req = okhttp3.Request.Builder()
            .url("$endpoint?dns=$q")
            .header("accept", "application/dns-message")
            .build()
        dohClient.newCall(req).execute().use { r ->
            val msg = r.body?.bytes() ?: return emptyList()
            return parseARecords(msg, labels.size)
        }
    }

    /** 极简 DNS 报文解析：只取 Answer 段的 A 记录（名字字段按压缩指针 2 字节处理）。 */
    private fun parseARecords(msg: ByteArray, labels: Int): List<java.net.InetAddress> {
        val out = mutableListOf<java.net.InetAddress>()
        var o = 12
        repeat(labels) {
            val len = msg[o].toInt() and 0xFF
            o += 1 + len
        }
        o += 5 // root + qtype + qclass
        val answers = ((msg[6].toInt() and 0xFF) shl 8) or (msg[7].toInt() and 0xFF)
        repeat(answers) {
            if (o + 12 > msg.size) return out
            val type = ((msg[o + 2].toInt() and 0xFF) shl 8) or (msg[o + 3].toInt() and 0xFF)
            val rdlen = ((msg[o + 8].toInt() and 0xFF) shl 8) or (msg[o + 9].toInt() and 0xFF)
            val rdStart = o + 10
            if (rdStart + rdlen > msg.size) return out
            if (type == 1 && rdlen == 4) {
                runCatching {
                    out.add(java.net.InetAddress.getByAddress(msg.copyOfRange(rdStart, rdStart + 4)))
                }
            }
            o = rdStart + rdlen
        }
        return out
    }
}
