package top.youzix.gal.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.Intent
import android.os.Environment
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** 任务状态：与 UI 无关的纯整数，statusLabel 负责翻译。 */
private const val ST_PENDING = 0
private const val ST_RUNNING = 1
private const val ST_PAUSED = 2
private const val ST_DONE = 3
private const val NOTIF_CHANNEL = "galnook_downloads"
/** 移动流量自动暂停的文件大小阈值：100MB。 */
private const val WIFI_GUARD_LIMIT = 100L * 1024L * 1024L
private const val ST_FAILED = 4

/** 单个分片的下载区间：[start, end]，done 是这段已经写进文件的字节数。 */
private class Seg(val start: Long, val end: Long, var done: Long) {
    val remain: Long get() = end - start - done + 1
    val finished: Boolean get() = remain <= 0
}

class DownloadTask(
    val id: Long,
    val title: String,
    val url: String,
    val bytes: Long,
    val total: Long,
    val status: Int,
    val segments: Int = 1,
    /** 移动流量下被自动暂停的大文件任务，列表里要给提示行。 */
    val wifiPaused: Boolean = false,
) {
    val finished: Boolean get() = status == ST_DONE
    val failed: Boolean get() = status == ST_FAILED
    val paused: Boolean get() = status == ST_PAUSED
    val progress: Float get() = if (total <= 0) 0f else (bytes.toFloat() / total).coerceIn(0f, 1f)
    val statusLabel: String
        get() = when (status) {
            ST_DONE -> "已完成"
            ST_FAILED -> "下载失败"
            ST_PAUSED -> "已暂停"
            ST_PENDING -> "连接中"
            else -> "下载中"
        }
}

/**
 * 应用内下载引擎：Range 分片并发 + 断点续传，参考 YunX 的做法（粘贴直链后多线程分段拉）。
 *
 * 每个任务默认 8 个分片（可在设置 2–16 自定义），各自开 HttpURLConnection 带 Range 头往同一个文件的不同偏移写；
 * 分片进度定期落盘，应用被杀或暂停后能从断点继续。服务器不支持 Range 时自动退成单线程整包。
 */
class DownloadCenter(private val context: Context) {

    companion object {
        /** 默认下载目录：公共 Download/GalNook。 */
        const val DEFAULT_DIR = "/storage/emulated/0/Download/GalNook"
    }
    // 兜底：任何没接住的异常只记日志，不许把应用整个带崩。
    private val crashGuard = kotlinx.coroutines.CoroutineExceptionHandler { _, t ->
        android.util.Log.w("DownloadCenter", "unhandled download error", t)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + crashGuard)
    private val prefs = context.getSharedPreferences("galnook.downloads.v2", Context.MODE_PRIVATE)
    private val lock = Any()
    private val tasks = LinkedHashMap<Long, Rec>()
    private val jobs = ConcurrentHashMap<Long, Job>()
    private val speeds = ConcurrentHashMap<Long, Long>()
    private val samples = ConcurrentHashMap<Long, Pair<Long, Long>>()
    /** 下载目录按设置解析；公共目录创建失败自动回退应用私有目录。 */
    @Volatile
    private var dirCache: Pair<String, File>? = null

    private val dir: File
        get() {
            val base = prefs.getString("download_dir", "").orEmpty().ifBlank { DEFAULT_DIR }
            dirCache?.let { (path, file) -> if (path == base) return file }
            val target = File(base)
            val writable = runCatching { target.mkdirs(); target.isDirectory && target.canWrite() }.getOrDefault(false)
            val resolved = if (writable) target else context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "downloads").apply { mkdirs() }
            dirCache = base to resolved
            return resolved
        }

    fun resetDir() {
        dirCache = null
    }

    private class Rec(
        val id: Long,
        @Volatile var title: String,
        /** 探测重定向后会改写成最终直链，分片直接用最终地址。 */
        @Volatile var url: String,
        val referer: String,
        var file: File,
        @Volatile var total: Long,
        val done: AtomicLong,
        @Volatile var status: Int,
        val segs: MutableList<Seg>,
        @Volatile var rangeOk: Boolean,
        /** 每次启动/续传/暂停都会自增，用来让旧 worker 自动作废，避免双写。 */
        @Volatile var runId: Long,
        /** 用户开关：false 时即使服务器支持 Range 也只走单线程。 */
        val multiThread: Boolean,
        /** 分片并发数：2–16，默认 8；单线程任务忽略。 */
        val segCount: Int = 8,
        /** 直链需要的 Cookie（资源站/网盘登录态），缺了会 403 或跳登录页。 */
        val cookie: String = "",
        /** 移动流量下被自动暂停的大文件任务；用户点「继续」后清除。 */
        @Volatile var wifiPaused: Boolean = false,
        /** 用户已确认用流量继续：之后即使重探测也不会再自动暂停。 */
        @Volatile var wifiAcked: Boolean = false,
        /** 失败自动重试：每个任务只自动补一次，避免死循环。 */
        @Volatile var autoRetried: Boolean = false,
        /** 云文件任务：走 OkHttp+SmartDns 通道，和登录/云文件接口同一条 DoH 解析链。 */
        @Volatile var cloud: Boolean = false,
    )

    init {
        // 把上次没跑完的任务读回来：RUNNING 一律视作 PAUSED，然后自动续传。
        prefs.all.keys.sorted().forEach { key ->
            val id = key.toLongOrNull() ?: return@forEach
            val obj = runCatching { JSONObject(prefs.getString(key, "").orEmpty()) }.getOrNull() ?: return@forEach
            val segs = mutableListOf<Seg>()
            val arr = obj.optJSONArray("segs") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                segs.add(Seg(s.optLong("s"), s.optLong("e"), s.optLong("d")))
            }
            if (segs.isEmpty()) return@forEach
            val status = if (obj.optInt("status") == ST_RUNNING) ST_PAUSED else obj.optInt("status")
            val rec = Rec(
                id = id,
                title = obj.optString("title"),
                url = obj.optString("url"),
                referer = obj.optString("referer"),
                file = File(obj.optString("path")),
                total = obj.optLong("total"),
                done = AtomicLong(obj.optLong("done")),
                status = status,
                segs = segs,
                rangeOk = obj.optBoolean("rangeOk", true),
                runId = 0,
                multiThread = obj.optBoolean("multiThread", false),
                segCount = obj.optInt("segCount", 8),
                cookie = obj.optString("cookie"),
                wifiPaused = obj.optBoolean("wifiPaused", false),
                wifiAcked = obj.optBoolean("wifiAcked", false),
                autoRetried = obj.optBoolean("autoRetried", false),
                cloud = obj.optBoolean("cloud", false),
            )
            synchronized(lock) { tasks[id] = rec }
            if (status == ST_PAUSED && rec.total > 0) resume(id)
        }
        scope.launch {
            while (isActive) {
                delay(1000)
                tickSpeeds()
                persistAll()
            }
        }
    }

    /** 下载通知渠道（完成 / 移动流量暂停），用户没给通知权限就静默跳过。 */
    private fun ensureChannel() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(NOTIF_CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(NOTIF_CHANNEL, "下载", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    private fun notify(context: Context, id: Int, title: String, text: String) {
        runCatching {
            if (androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return
            ensureChannel()
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val pi = if (launch != null) android.app.PendingIntent.getActivity(
                context, 0, launch, android.app.PendingIntent.FLAG_IMMUTABLE,
            ) else null
            val n = NotificationCompat.Builder(context, NOTIF_CHANNEL)
                .setSmallIcon(context.applicationInfo.icon)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .apply { if (pi != null) setContentIntent(pi) }
                .setAutoCancel(true)
                .build()
            androidx.core.app.NotificationManagerCompat.from(context).notify(id, n)
        }
    }

    private fun notifyDone(rec: Rec) {
        notify(context, (rec.id % Int.MAX_VALUE).toInt(), "下载完成", rec.title + " 已保存到下载目录")
    }

    private fun notifyWifiPaused(rec: Rec, total: Long) {
        val mb = total / (1024L * 1024L)
        notify(context, (rec.id % Int.MAX_VALUE).toInt(), "下载已暂停", rec.title + "（" + mb + " MB）超过 100MB，当前是移动流量；连接 Wi-Fi 或在下载页点「继续」以流量下载")
    }

    /** 「大文件仅 Wi-Fi 提示」开关（默认开），与设置页共用 galnook.settings。 */
    private fun wifiGuardEnabled(): Boolean =
        context.getSharedPreferences("galnook.settings", Context.MODE_PRIVATE).getBoolean("wifi_guard", true)

    /** 当前默认网络是否按流量计费（移动数据等）；拿不到就当非流量。 */
    private fun onMetered(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    /** 云文件（Worker /files/dl）专用客户端：系统 DNS 对反代域名时好时坏（污染池假 IP），
     *  统一走 SmartDns（DoH 兜底），和登录、云文件接口保持同一条解析链路。 */
    private val cloudHttp: okhttp3.OkHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .dns(SmartDns)
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    private fun desktopUa(): String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private fun open(url: String, referer: String, range: String?, cookie: String = ""): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        // 重定向手动跟：HttpURLConnection 的自动跟随不处理 http↔https 跨协议跳转，
        // 很多网盘/资源站直链第一步就跨协议，自动跟会静默停在 30x 上。
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", desktopUa())
        if (referer.isNotBlank()) conn.setRequestProperty("Referer", referer)
        if (cookie.isNotBlank()) conn.setRequestProperty("Cookie", cookie)
        if (range != null) conn.setRequestProperty("Range", range)
        return conn
    }

    /** 手动跟随重定向（跨协议/跨域都处理），返回最终非 3xx 的连接。 */
    private fun openFollowing(url: String, referer: String, range: String?, cookie: String): HttpURLConnection {
        var cur = url
        repeat(6) {
            val conn = open(cur, referer, range, cookie)
            val code = runCatching { conn.responseCode }.getOrElse {
                conn.disconnect(); return conn
            }
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) return conn
                cur = runCatching { java.net.URI(cur).resolve(java.net.URI(loc)).toString() }.getOrDefault(loc)
                return@repeat
            }
            return conn
        }
        return open(cur, referer, range, cookie)
    }

    /** 解析 Content-Disposition 里的文件名（优先 filename*=UTF-8''，其次 filename="…"）。 */
    private fun dispositionFileName(cd: String?): String? {
        if (cd.isNullOrBlank()) return null
        val star = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(cd)?.groupValues?.get(1)
        val plain = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(cd)?.groupValues?.get(1)
        val raw = (star ?: plain)?.trim() ?: return null
        return runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrNull() ?: raw
    }

    /** 常见 Content-Type → 扩展名映射（octet-stream/text/html 等无法判断的不映射）。 */
    private fun contentTypeExt(ct: String?): String? {
        if (ct.isNullOrBlank()) return null
        val mime = ct.substringBefore(';').trim().lowercase()
        val map = mapOf(
            "application/zip" to "zip", "application/x-zip-compressed" to "zip",
            "application/vnd.android.package-archive" to "apk",
            "application/x-rar-compressed" to "rar", "application/vnd.rar" to "rar",
            "application/x-7z-compressed" to "7z", "application/gzip" to "gz",
            "application/x-tar" to "tar", "application/pdf" to "pdf",
            "video/mp4" to "mp4", "audio/mpeg" to "mp3", "image/png" to "png",
            "image/jpeg" to "jpg", "image/webp" to "webp", "text/plain" to "txt",
        )
        return map[mime]
    }

    /** 从最终 URL 的路径段取带合法扩展名的文件名（去掉 query/编码）。 */
    private fun urlPathName(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val seg = runCatching { java.net.URLDecoder.decode(url.substringBefore('?').substringAfterLast('/'), "UTF-8") }.getOrNull() ?: return null
        val dot = seg.lastIndexOf('.')
        if (dot <= 0) return null
        val ext = seg.substring(dot + 1)
        if (!Regex("^[A-Za-z0-9]{1,5}$").matches(ext)) return null
        val base = seg.substring(0, dot).take(60)
        if (base.isBlank()) return null
        return seg
    }

    /**
     * 探测响应后决定最终文件名：rec.title 没有扩展名时依次尝试
     * Content-Disposition 文件名 → 最终 URL 路径段 → Content-Type 映射扩展名。
     * 命中即重命名（uniqueName 防重），title/落盘路径同步更新。
     */
    private fun renameIfBare(rec: Rec, dn: String?, finalUrl: String?, contentType: String?): Boolean {
        if (rec.title.substringAfterLast('.', "").isNotEmpty()) return false
        val fromUrl = urlPathName(finalUrl)
        val base = dn?.takeIf { it.isNotBlank() } ?: fromUrl?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: return false
        val ext = base.substringAfterLast('.', "")
            .ifBlank { fromUrl?.substringAfterLast('.', "")?.ifBlank { null } }
            ?: contentTypeExt(contentType)
            ?: return false
        if (!Regex("^[A-Za-z0-9]{1,5}$").matches(ext)) return false
        val candidate = (base.substringBeforeLast('.') + "." + ext).take(80)
        val newName = uniqueName(candidate)
        rec.title = newName
        rec.file = File(dir, newName)
        persist(rec)
        return true
    }

    /**
     * 下载完成后最后一层兜底：文件名没有后缀时，按文件头魔数判断真实类型补上扩展名
     * （jpg/png/zip/rar/7z/pdf/mp4/mp3/gif/bmp/webp/wav）。与 probe 阶段的
     * Content-Disposition / URL 路径 / Content-Type 三层互为补充，覆盖
     * 服务器不给头、URL 不带后缀、Content-Type 为 octet-stream 的全部场景。
     */
    private fun ensureExtensionByMagic(rec: Rec) {
        runCatching {
            if (rec.title.substringAfterLast('.', "").isNotEmpty()) return
            val head = ByteArray(16)
            java.io.RandomAccessFile(rec.file, "r").use { raf ->
                var n = 0
                while (n < 16) {
                    val r = raf.read(head, n, 16 - n)
                    if (r < 0) break
                    n += r
                }
            }
            val ext = magicExt(head) ?: return
            val base = rec.title.substringBeforeLast('.').replace(Regex("[\\/:*?\"<>|]"), "_").take(60).ifBlank { "galnook-download" }
            val newName = uniqueName("$base.$ext")
            rec.title = newName
            rec.file = File(dir, newName)
            persist(rec)
        }
    }

    private fun magicExt(h: ByteArray): String? {
        fun at(i: Int) = h.getOrNull(i)?.toInt()?.and(0xFF) ?: -1
        fun s(i: Int, len: Int) = if (h.size >= i + len) String(h, i, len, Charsets.US_ASCII) else ""
        return when {
            at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF -> "jpg"
            s(0, 4) == "\u0089PNG" -> "png"
            at(0) == 0x50 && at(1) == 0x4B && at(2) == 0x03 && at(3) == 0x04 -> "zip"
            s(0, 4) == "Rar!" -> "rar"
            at(0) == 0x37 && at(1) == 0x7A && at(2) == 0xBC && at(3) == 0xAF -> "7z"
            s(0, 4) == "%PDF" -> "pdf"
            s(4, 4) == "ftyp" -> "mp4"
            s(0, 3) == "GIF" -> "gif"
            s(8, 4) == "WEBP" -> "webp"
            at(0) == 0x42 && at(1) == 0x4D -> "bmp"
            s(0, 3) == "ID3" -> "mp3"
            at(0) == 0xFF && (at(1) == 0xFB || at(1) == 0xF3 || at(1) == 0xF2) -> "mp3"
            s(0, 4) == "RIFF" -> "wav"
            else -> null
        }
    }

    private fun uniqueName(title: String): String {
        val base = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "galnook-download" }
        var name = base
        var n = 1
        while (File(dir, name).exists()) {
            val dot = base.lastIndexOf('.')
            name = if (dot > 0) base.substring(0, dot) + " (${n})" + base.substring(dot) else "$base ($n)"
            n++
        }
        return name
    }

    fun enqueue(title: String, url: String, referer: String = "", multiThread: Boolean = false, segCount: Int = 8, cookie: String = ""): Result<Long> = runCatching {
        val id = System.currentTimeMillis()
        val name = uniqueName(title)
        val file = File(dir, name)
        val cloud = runCatching { SupabaseAuth.cloudBase() }.getOrNull()?.let { url.startsWith(it) } == true
        val rec = Rec(id, name, url, referer, file, 0, AtomicLong(0), ST_PENDING, mutableListOf(), true, 0, multiThread, segCount.coerceIn(2, 16), cookie, cloud = cloud)
        synchronized(lock) { tasks[id] = rec }
        persist(rec)
        start(rec)
        id
    }

    private fun start(rec: Rec) {
        pauseQuiet(rec)
        rec.status = ST_PENDING
        rec.segs.clear()
        rec.done.set(0)
        rec.runId += 1
        val myRun = rec.runId
        jobs[rec.id] = scope.launch { probeAndRun(rec, myRun) }
    }

    /** 探测总大小与是否支持 Range，然后按用户设定的分片数（默认 8，2–16）并发下载。 */
    private suspend fun probeAndRun(rec: Rec, myRun: Long) {
        try {
            var total = -1L
            var rangeOk = false
            var finalUrl = rec.url
            var probeCode = 0
            if (rec.cloud) {
                // 云文件直链：不走 HttpURLConnection（系统 DNS 被污染时连不上），
                // 直接用 SmartDns 客户端探测；/files/dl 永远支持 Range，也不会重定向。
                runCatching {
                    val req = okhttp3.Request.Builder().url(rec.url)
                        .header("User-Agent", desktopUa())
                        .header("Range", "bytes=0-0")
                        .build()
                    cloudHttp.newCall(req).execute().use { r ->
                        probeCode = r.code
                        when (r.code) {
                            206 -> {
                                total = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1L
                                rangeOk = total > 0
                            }
                            200 -> { total = r.body?.contentLength()?.takeIf { it > 0 } ?: -1L }
                        }
                        renameIfBare(rec, dispositionFileName(r.header("Content-Disposition")), rec.url, r.header("Content-Type"))
                    }
                }
            }
            runCatching {
                val conn = openFollowing(rec.url, rec.referer, "bytes=0-0", rec.cookie)
                try {
                    when (conn.responseCode) {
                        206 -> {
                            total = conn.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1L
                            rangeOk = total > 0
                            finalUrl = conn.url.toString()
                        }
                        200 -> {
                            total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
                            finalUrl = conn.url.toString()
                        }
                    }
                    // URL 不带后缀的直链：依次用响应头文件名、最终 URL 路径、Content-Type 补全扩展名。
                    renameIfBare(rec, dispositionFileName(conn.getHeaderField("Content-Disposition")), finalUrl, conn.contentType)
                } finally {
                    conn.disconnect()
                }
            }
            if (total <= 0 && !rec.cloud) {
                // 兜底：有的服务器对 Range 请求直接拒绝（403/416），不带 Range 再探一次。
                runCatching {
                    val conn = openFollowing(rec.url, rec.referer, null, rec.cookie)
                    try {
                        if (conn.responseCode == 200) {
                            total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
                            finalUrl = conn.url.toString()
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
            }
            if (total > 0) {
                // 探测解析出的最终直链给分片直接用，省得每片再跟一遍重定向。
                rec.url = finalUrl
            }
            if (total <= 0) {
                if (rec.cloud && probeCode in 400..599) {
                    fail(rec, "云直链无效或已过期（HTTP $probeCode），请重新分享/兑换一次")
                } else {
                    fail(rec, "拿不到文件大小（服务器没有返回 Content-Length，HTTP $probeCode）")
                }
                return
            }
            rec.total = total
            rec.rangeOk = rangeOk
            // 大文件仅 Wi-Fi 提示：设置开着 + 当前流量计费 + 文件超阈值时自动暂停并通知，
            // 用户连回 Wi-Fi 后点继续，或直接点「继续」选择用流量下。
            if (rangeOk && total > WIFI_GUARD_LIMIT && !rec.wifiAcked &&
                wifiGuardEnabled() && onMetered() && rec.status == ST_PENDING && rec.runId == myRun
            ) {
                pauseQuiet(rec)
                rec.wifiPaused = true
                persist(rec)
                notifyWifiPaused(rec, total)
                return
            }
            if (rec.status == ST_PAUSED || rec.runId != myRun) {
                // 探测期间被用户按了暂停：分片区间已经算好，保留状态等「继续」。
                persist(rec)
                return
            }
            if (rangeOk && rec.multiThread) {
                val segs = rec.segCount.coerceIn(2, 16)
                val chunk = total / segs
                var start = 0L
                for (i in 0 until segs) {
                    val end = if (i == segs - 1) total - 1 else start + chunk - 1
                    if (end < start) break
                    rec.segs.add(Seg(start, end, 0))
                    start = end + 1
                }
            } else {
                rec.segs.add(Seg(0, total - 1, 0))
            }
            RandomAccessFile(rec.file, "rw").use { it.setLength(total) }
            rec.status = ST_RUNNING
            persist(rec)
            runSegments(rec, myRun)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            fail(rec, t.message ?: "网络错误")
        }
    }

    private suspend fun runSegments(rec: Rec, myRun: Long) {
        kotlinx.coroutines.coroutineScope {
            rec.segs.filter { !it.finished }.forEach { seg ->
                launch { downloadSegment(rec, seg, myRun) }
            }
        }
        if (rec.segs.all { it.finished } && rec.status == ST_RUNNING && rec.runId == myRun) {
            ensureExtensionByMagic(rec)
            rec.status = ST_DONE
            speeds.remove(rec.id)
            samples.remove(rec.id)
            persist(rec)
            notifyDone(rec)
        } else if (rec.status == ST_RUNNING && rec.runId == myRun && rec.segs.any { !it.finished }) {
            fail(rec, "部分分片下载失败")
        }
    }

    private suspend fun downloadSegment(rec: Rec, seg: Seg, myRun: Long) {
        var attempts = 0
        while (!seg.finished && attempts < 6) {
            if (rec.status != ST_RUNNING || rec.runId != myRun) return
            try {
                val offset = seg.start + seg.done
                if (rec.cloud) {
                    val req = okhttp3.Request.Builder().url(rec.url)
                        .header("User-Agent", desktopUa())
                        .header("Range", "bytes=$offset-${seg.end}")
                        .build()
                    cloudHttp.newCall(req).execute().use { r ->
                        val code = r.code
                        if (code == 416) { seg.done = seg.end - seg.start + 1; return }
                        if (code != 206) {
                            if (!rec.rangeOk) { seg.done = 0; rec.done.set(0) }
                            throw java.io.IOException("服务器没有按分片返回（HTTP $code）")
                        }
                        val input = r.body?.byteStream() ?: throw java.io.IOException("响应体为空")
                        input.use {
                            RandomAccessFile(rec.file, "rw").use { raf ->
                                raf.seek(offset)
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    if (rec.status != ST_RUNNING || rec.runId != myRun) return
                                    val n = it.read(buf)
                                    if (n < 0) break
                                    raf.write(buf, 0, n)
                                    seg.done += n
                                    rec.done.addAndGet(n.toLong())
                                }
                            }
                        }
                    }
                } else {
                val conn = openFollowing(rec.url, rec.referer, "bytes=$offset-${seg.end}", rec.cookie)
                try {
                    val code = conn.responseCode
                    if (code == 416) { seg.done = seg.end - seg.start + 1; return }
                    if (code != 206) {
                        // 不支持 Range：整包单线程重来。
                        if (!rec.rangeOk) { seg.done = 0; rec.done.set(0) }
                        throw java.io.IOException("服务器没有按分片返回（HTTP $code）")
                    }
                    conn.inputStream.use { input ->
                        RandomAccessFile(rec.file, "rw").use { raf ->
                            raf.seek(offset)
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                if (rec.status != ST_RUNNING || rec.runId != myRun) return
                                val n = input.read(buf)
                                if (n < 0) break
                                raf.write(buf, 0, n)
                                seg.done += n
                                rec.done.addAndGet(n.toLong())
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                attempts++
                delay(1500L * attempts)
            }
        }
        if (!seg.finished) {
            // 不再抛异常：抛出去会顺着协程一路飞到应用层直接闪退。
            // 标记任务失败并保留分片进度，「继续」按钮会从断点接着拉。
            fail(rec, "分片重试 ${attempts} 次仍未完成（网络中断或直链过期），可点「继续」重试")
        }
    }

    private fun fail(rec: Rec, message: String) {
        rec.status = ST_FAILED
        speeds.remove(rec.id)
        samples.remove(rec.id)
        persist(rec)
        android.util.Log.w("DownloadCenter", "task ${rec.id} failed: $message")
        // 失败自动重试一次：断网恢复、直链抖动这类临时失败先自己救回来，
        // 再失败就保持失败态等用户处理；每个任务只自动补一次，不会死循环。
        if (!rec.autoRetried) {
            rec.autoRetried = true
            persist(rec)
            scope.launch {
                kotlinx.coroutines.delay(3000)
                val cur = synchronized(lock) { tasks[rec.id] } ?: return@launch
                if (cur.status == ST_FAILED) {
                    cur.status = ST_PENDING
                    persist(cur)
                    resume(cur.id)
                }
            }
        }
    }

    private fun tickSpeeds() {
        val now = System.currentTimeMillis()
        synchronized(lock) { tasks.values.toList() }.forEach { rec ->
            if (rec.status != ST_RUNNING) {
                speeds.remove(rec.id)
                return@forEach
            }
            val prev = samples[rec.id]
            if (prev != null) {
                val delta = now - prev.second
                if (delta >= 400) {
                    speeds[rec.id] = ((rec.done.get() - prev.first) * 1000L / delta).coerceAtLeast(0L)
                    samples[rec.id] = rec.done.get() to now
                }
            } else {
                samples[rec.id] = rec.done.get() to now
            }
        }
    }

    fun pause(id: Long) {
        val rec = synchronized(lock) { tasks[id] } ?: return
        pauseQuiet(rec)
        persist(rec)
    }

    /** 置为暂停并作废所有 worker；runId 自增让还在飞的下载循环立刻退出。 */
    private fun pauseQuiet(rec: Rec) {
        rec.runId += 1
        rec.status = ST_PAUSED
        jobs[rec.id]?.cancel()
        jobs.remove(rec.id)
        speeds.remove(rec.id)
        samples.remove(rec.id)
    }

    fun resume(id: Long) {
        val rec = synchronized(lock) { tasks[id] } ?: return
        if (rec.status == ST_RUNNING) return
        // 用户主动点「继续」：视为接受当前网络环境。记住这个确认（wifiAcked），
        // 否则继续会走 start() 重新探测，探测发现还是流量就又暂停一次，循环卡死。
        if (rec.wifiPaused) {
            rec.wifiPaused = false
            rec.wifiAcked = true
            persist(rec)
        }
        if (rec.segs.isEmpty() || rec.total <= 0) {
            start(rec)
            return
        }
        rec.runId += 1
        val myRun = rec.runId
        rec.status = ST_RUNNING
        persist(rec)
        jobs[id] = scope.launch { runSegments(rec, myRun) }
    }

    fun tasks(): List<DownloadTask> = synchronized(lock) {
        tasks.values.sortedByDescending { it.id }.map {
            DownloadTask(
                id = it.id,
                title = it.title,
                url = it.url,
                bytes = it.done.get(),
                total = it.total,
                status = it.status,
                segments = it.segs.size.coerceAtLeast(1),
                wifiPaused = it.wifiPaused,
            )
        }
    }

    fun speeds(): Map<Long, Long> = speeds.toMap()

    fun openIntent(id: Long): Intent? {
        val rec = synchronized(lock) { tasks[id] } ?: return null
        val file = rec.file
        if (!file.exists()) return null
        val contentUri = runCatching {
            androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        }.getOrNull() ?: return null
        val extension = file.name.substringAfterLast('.', "").lowercase()
        val mime = runCatching { context.contentResolver.getType(contentUri) }.getOrNull()
            ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // 让用户选择打开方式：系统弹出「打开方式」选择器（chooser 会带着 URI 授权分发）。
        return Intent.createChooser(view, "选择打开方式")
    }

    fun remove(id: Long) {
        jobs[id]?.cancel()
        jobs.remove(id)
        speeds.remove(id)
        samples.remove(id)
        val rec = synchronized(lock) { tasks.remove(id) }
        rec?.file?.delete()
        prefs.edit { remove(id.toString()) }
    }

    fun clearFinished() {
        tasks().filter { it.finished || it.failed }.forEach { remove(it.id) }
    }

    private fun persist(rec: Rec) {
        val arr = JSONArray()
        rec.segs.forEach { seg -> arr.put(JSONObject().put("s", seg.start).put("e", seg.end).put("d", seg.done)) }
        val obj = JSONObject()
            .put("title", rec.title)
            .put("url", rec.url)
            .put("referer", rec.referer)
            .put("path", rec.file.absolutePath)
            .put("total", rec.total)
            .put("done", rec.done.get())
            .put("status", rec.status)
            .put("rangeOk", rec.rangeOk)
            .put("multiThread", rec.multiThread)
            .put("segCount", rec.segCount)
            .put("cookie", rec.cookie)
            .put("wifiPaused", rec.wifiPaused)
            .put("wifiAcked", rec.wifiAcked)
            .put("autoRetried", rec.autoRetried)
            .put("cloud", rec.cloud)
            .put("segs", arr)
        prefs.edit { putString(rec.id.toString(), obj.toString()) }
    }

    private fun persistAll() {
        synchronized(lock) { tasks.values.toList() }.forEach { persist(it) }
    }

    fun json(): JSONArray = JSONArray().apply { synchronized(lock) { tasks.keys.forEach { put(it) } } }
}
