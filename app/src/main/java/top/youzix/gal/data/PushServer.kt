package top.youzix.gal.data

import android.content.Context
import android.content.SharedPreferences
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.net.NetworkInterface
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

/**
 * 局域网推送：手机上把作品「推」过来，电脑或其他设备访问
 * http://<手机局域网IP>:8787 就能看到推上去的作品和它们的下载线路。
 * 设备打开页面后会保持一条长轮询连接，手机弹窗里能看到已连接的设备，
 * 点设备右侧的「推送」还能让那台设备直接跳到对应作品。
 * 不引入第三方 HTTP 库，直接用 ServerSocket 手写一个极简 Web 服务。
 */
object PushServer {
    const val PORT = 8787
    private const val DEVICE_TTL_MS = 30_000L

    data class PushedResource(val site: String, val name: String, val url: String)
    data class PushedWork(
        val id: String,
        val title: String,
        val company: String?,
        val releaseDate: String?,
        val cover: String?,
        val rating: String?,
        val resources: List<PushedResource>,
        val pushedAt: Long,
    )
    data class DeviceInfo(val did: String, val name: String, val lastSeen: Long)

    private val works = CopyOnWriteArrayList<PushedWork>()
    private val clients = ConcurrentHashMap<String, DeviceInfo>()
    private val pending = ConcurrentHashMap<String, String>()
    private var serverSocket: ServerSocket? = null
    private var serverThread: Thread? = null
    private val running = AtomicBoolean(false)
    private var prefs: SharedPreferences? = null
    @Volatile private var iconPng: ByteArray? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences("galnook.push", Context.MODE_PRIVATE)
        // 图标位图编码和推送记录 JSON 解析都在后台线程做：这两步原本卡在
        // MainActivity.onCreate 的主线程上，冷启动能感觉到几百毫秒的顿挫。
        Thread {
            runCatching {
                val d = context.applicationInfo.loadIcon(context.packageManager)
                val bmp = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                d.setBounds(0, 0, 128, 128)
                d.draw(canvas)
                val out = java.io.ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                iconPng = out.toByteArray()
            }
            loadWorks()
        }.start()
    }

    private fun loadWorks() {
        val raw = prefs?.getString("works", null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val res = mutableListOf<PushedResource>()
                val ra = o.optJSONArray("resources") ?: JSONArray()
                for (j in 0 until ra.length()) {
                    val r = ra.getJSONObject(j)
                    res.add(PushedResource(r.optString("site"), r.optString("name"), r.optString("url")))
                }
                works.add(
                    PushedWork(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        company = o.optString("company").takeIf { it.isNotEmpty() },
                        releaseDate = o.optString("releaseDate").takeIf { it.isNotEmpty() },
                        cover = o.optString("cover").takeIf { it.isNotEmpty() },
                        rating = o.optString("rating").takeIf { it.isNotEmpty() },
                        resources = res,
                        pushedAt = o.optLong("pushedAt", 0L),
                    )
                )
            }
        }
    }

    fun isRunning(): Boolean = running.get()

    fun count(): Int = works.size

    /** 推一个作品；重复推同一 id 会覆盖（保留最新资源线路）。 */
    fun push(work: PushedWork): Boolean {
        works.removeAll { it.id == work.id }
        works.add(0, work)
        if (works.size > 50) works.removeAt(works.size - 1)
        persist()
        ensureStarted()
        return true
    }

    fun remove(id: String) {
        works.removeAll { it.id == id }
        persist()
    }

    /** 让指定设备下一次轮询跳到这部作品。 */
    fun pushTo(did: String, workId: String) {
        if (did.isNotBlank() && workId.isNotBlank()) pending[did] = workId
    }

    /** 最近 30 秒内访问过页面的设备。 */
    fun devices(): List<DeviceInfo> {
        val now = System.currentTimeMillis()
        val keys = clients.keys.toList()
        keys.forEach { k ->
            val info = clients[k] ?: return@forEach
            if (now - info.lastSeen > DEVICE_TTL_MS) clients.remove(k, info)
        }
        return clients.values.filter { now - it.lastSeen <= DEVICE_TTL_MS }.sortedByDescending { it.lastSeen }
    }

    fun addresses(): List<String> {
        val out = mutableListOf<String>()
        runCatching {
            val nis = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (ni in nis) {
                if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                for (ia in ni.inetAddresses) {
                    val host = ia.hostAddress ?: continue
                    if (ia.isSiteLocalAddress && host.contains('.')) {
                        if (!out.contains(host)) out.add(host)
                    }
                }
            }
        }
        return out.sortedByDescending { it.startsWith("192.168.") }
    }

    fun ensureStarted() {
        if (running.get()) return
        if (!running.compareAndSet(false, true)) return
        serverThread = Thread {
            try {
                val ss = ServerSocket(PORT)
                serverSocket = ss
                while (running.get()) {
                    val socket = ss.accept()
                    handle(socket)
                }
            } catch (_: Throwable) {
            } finally {
                running.set(false)
            }
        }.apply { name = "galnook-push-server"; isDaemon = true; start() }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        clients.clear()
        pending.clear()
    }

    private fun persist() {
        val arr = JSONArray()
        works.forEach { w ->
            val o = JSONObject()
            o.put("id", w.id)
            o.put("title", w.title)
            o.put("company", w.company ?: "")
            o.put("releaseDate", w.releaseDate ?: "")
            o.put("cover", w.cover ?: "")
            o.put("rating", w.rating ?: "")
            o.put("pushedAt", w.pushedAt)
            val ra = JSONArray()
            w.resources.forEach { r ->
                val ro = JSONObject()
                ro.put("site", r.site)
                ro.put("name", r.name)
                ro.put("url", r.url)
                ra.put(ro)
            }
            o.put("resources", ra)
            arr.put(o)
        }
        prefs?.edit()?.putString("works", arr.toString())?.apply()
    }

    private fun deviceName(ua: String): String {
        val u = ua.lowercase()
        val device = when {
            u.contains("ipad") -> "iPad"
            u.contains("iphone") -> "iPhone"
            u.contains("android") -> "Android 手机"
            u.contains("macintosh") || u.contains("mac os") -> "Mac"
            u.contains("windows") -> "Windows 电脑"
            u.contains("linux") -> "Linux 电脑"
            else -> "未知设备"
        }
        val browser = when {
            u.contains("edg/") -> "Edge"
            u.contains("firefox/") -> "Firefox"
            u.contains("chrome/") -> "Chrome"
            u.contains("safari/") -> "Safari"
            else -> "浏览器"
        }
        return "$device · $browser"
    }

    private fun query(path: String, key: String): String {
        val q = path.substringAfter('?', "")
        return q.split('&').firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.trim().orEmpty()
    }

    private fun handle(socket: Socket) {
        Thread {
            runCatching {
                socket.soTimeout = 35000
                val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                val requestLine = reader.readLine() ?: return@Thread
                val parts = requestLine.split(" ")
                val rawPath = if (parts.size >= 2) parts[1] else "/"
                var ua = ""
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    if (line.isNullOrBlank()) break
                    if (line!!.startsWith("User-Agent:", ignoreCase = true)) ua = line!!.substringAfter(':').trim()
                }
                val isIcon = rawPath.startsWith("/icon.png")
                when {
                    isIcon -> {
                        val bytes = iconPng
                        if (bytes == null) {
                            socket.close()
                        } else {
                            respond(socket, bytes, "image/png")
                        }
                    }
                    rawPath.startsWith("/poll") -> handlePoll(socket, query(rawPath, "did"), ua)
                    rawPath.startsWith("/work") -> {
                        val id = query(rawPath, "id")
                        respond(socket, workPage(id).toByteArray(Charsets.UTF_8), "text/html; charset=utf-8")
                    }
                    rawPath.startsWith("/api/devices") -> {
                        val arr = devices().joinToString(",") {
                            val esc = fun(v: String) = v.replace("\\", "\\\\").replace("\"", "\\\"")
                            "{\"did\":\"${esc(it.did)}\",\"name\":\"${esc(it.name)}\",\"lastSeen\":${it.lastSeen}}"
                        }
                        respond(socket, "[$arr]".toByteArray(Charsets.UTF_8), "application/json; charset=utf-8")
                    }
                    rawPath.startsWith("/api/push") -> {
                        val did = query(rawPath, "did")
                        val wid = query(rawPath, "id")
                        val title = query(rawPath, "title")
                        val company = query(rawPath, "company")
                        val date = query(rawPath, "date")
                        val cover = query(rawPath, "cover")
                        val body = if (did.isNotBlank() && wid.isNotBlank()) {
                            pushTo(did, wid)
                            if (works.none { it.id == wid }) {
                                works.add(PushedWork(
                                    id = wid,
                                    title = if (title.isBlank()) wid else title,
                                    company = company.ifBlank { null },
                                    releaseDate = date.ifBlank { null },
                                    cover = cover.ifBlank { null },
                                    rating = null,
                                    resources = emptyList(),
                                    pushedAt = System.currentTimeMillis(),
                                ))
                                persist()
                            }
                            "{\"ok\":true}"
                        } else "{\"ok\":false,\"error\":\"did or id missing\"}"
                        respond(socket, body.toByteArray(Charsets.UTF_8), "application/json; charset=utf-8")
                    }
                    rawPath.startsWith("/remove") -> {
                        val id = query(rawPath, "id")
                        if (id.isNotEmpty()) remove(id)
                        respond(socket, page().toByteArray(Charsets.UTF_8), "text/html; charset=utf-8")
                    }
                    else -> respond(socket, page().toByteArray(Charsets.UTF_8), "text/html; charset=utf-8")
                }
            }
            runCatching { socket.close() }
        }.apply { name = "galnook-push-conn"; isDaemon = true; start() }
    }

    /** 长轮询：挂着等手机端的推送指令，最多 25 秒。 */
    private fun handlePoll(socket: Socket, did: String, ua: String) {
        if (did.isBlank()) {
            respond(socket, "{}".toByteArray(Charsets.UTF_8), "application/json")
            return
        }
        val name = deviceName(ua)
        val deadline = System.currentTimeMillis() + 25_000L
        var workId: String? = null
        clients[did] = DeviceInfo(did, name, System.currentTimeMillis())
        while (running.get() && System.currentTimeMillis() < deadline) {
            workId = pending.remove(did)
            if (workId != null) break
            clients[did] = DeviceInfo(did, name, System.currentTimeMillis())
            runCatching { Thread.sleep(300) }
        }
        if (workId == null) workId = pending.remove(did)
        val json = JSONObject()
        json.put("work", workId ?: "")
        respond(socket, json.toString().toByteArray(Charsets.UTF_8), "application/json")
    }

    private fun respond(socket: Socket, bytes: ByteArray, contentType: String) {
        val writer = PrintWriter(socket.getOutputStream(), false)
        writer.print("HTTP/1.1 200 OK\r\n")
        writer.print("Content-Type: $contentType\r\n")
        writer.print("Content-Length: ${bytes.size}\r\n")
        writer.print("Cache-Control: no-store\r\n")
        writer.print("Connection: close\r\n\r\n")
        // 关键：PrintWriter 有自己的缓冲区，不先 flush 头部，body 字节会先于响应头到达浏览器，
        // Chrome 因此报 ERR_INVALID_HTTP_RESPONSE。
        writer.flush()
        socket.getOutputStream().write(bytes)
        socket.getOutputStream().flush()
        socket.close()
    }

    /** 线路按资源站分组：默认整站折叠，点站名展开该站全部线路（和手机 App 的下载弹窗一致）。 */
    private fun resGroupsHtml(res: List<PushedResource>): String {
        if (res.isEmpty()) return ""
        val sb = StringBuilder()
        res.groupBy { it.site }.forEach { (site, items) ->
            sb.append("<details class=\"grp\"><summary>")
            sb.append("<span class=\"site\">").append(esc(site)).append("</span>")
            sb.append("<span class=\"cnt\">").append(items.size).append(" 条线路</span>")
            sb.append("</summary><div class=\"lines\">")
            items.forEach { r ->
                sb.append("<div><a href=\"").append(esc(r.url)).append("\" target=\"_blank\" rel=\"noopener\">")
                    .append(esc(r.name)).append("</a></div>")
            }
            sb.append("</div></details>")
        }
        return sb.toString()
    }

    private fun esc(s: String?): String =
        (s ?: "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun css(): String {
        val sb = StringBuilder()
        sb.append("*{box-sizing:border-box}")
        sb.append("body{margin:0;background:#f5f5f0;color:#21261e;")
        sb.append("font-family:system-ui,-apple-system,\"Segoe UI\",Roboto,\"PingFang SC\",\"Microsoft YaHei\",sans-serif;")
        sb.append("-webkit-font-smoothing:antialiased}")
        sb.append("a{color:#2f6b1f;text-decoration:none}a:hover{text-decoration:underline}")
        sb.append(".head{border-bottom:1px solid #e3e3da}")
        sb.append(".headin{max-width:900px;margin:0 auto;padding:26px 20px 20px;display:flex;align-items:center;gap:14px}")
        sb.append(".headin img{width:44px;height:44px;border-radius:10px;display:block}")
        sb.append("h1{font-size:19px;margin:0;font-weight:700;letter-spacing:.2px}")
        sb.append(".sub{font-size:13px;color:#75796e;margin-top:3px}")
        sb.append(".main{max-width:900px;margin:0 auto;padding:8px 20px 72px}")
        sb.append(".count{font-size:12px;color:#75796e;padding:18px 0 2px}")
        sb.append("@media(min-width:760px){.grid{column-count:2;column-gap:44px}}")
        sb.append("article{break-inside:avoid;padding:20px 0;border-bottom:1px solid #e6e6de;position:relative}")
        sb.append(".row{display:flex;gap:14px}")
        sb.append("img.cover{width:92px;height:129px;object-fit:cover;border-radius:6px;background:#e8e8e0;flex:none}")
        sb.append(".info{min-width:0;flex:1}")
        sb.append(".info h2{font-size:15px;margin:0 0 6px;font-weight:600;line-height:1.45}")
        sb.append(".meta{font-size:12px;color:#75796e;line-height:1.7}")
        sb.append(".rm{position:absolute;top:20px;right:0;font-size:12px;color:#9a5048}")
        sb.append(".res{margin:10px 0 0;padding-left:106px}")
        sb.append("details.grp{margin:8px 0 0;border:1px solid #e6e6de;border-radius:8px;background:#fbfbf8;overflow:hidden}")
        sb.append("details.grp summary{cursor:pointer;font-size:13px;padding:10px 12px;display:flex;align-items:center;gap:8px;list-style:none}")
        sb.append("details.grp summary::-webkit-details-marker{display:none}")
        sb.append("details.grp summary::after{content:\"+\";margin-left:auto;color:#9a9d92;font-size:15px}")
        sb.append("details.grp[open] summary::after{content:\"\u2212\"}")
        sb.append(".cnt{color:#75796e;font-size:12px;margin-left:auto}")
        sb.append("details.grp summary::after{margin-left:0}")
        sb.append(".lines{margin:0;padding:2px 12px 10px 14px}")
        sb.append(".lines div{margin:6px 0;font-size:13px;line-height:1.6;overflow-wrap:anywhere}")
        sb.append(".site{font-size:11px;color:#54733e;letter-spacing:.3px}")
        sb.append(".site::before{content:\"▪\";margin-right:5px;color:#9db884}")
        sb.append(".empty{padding:72px 0;text-align:center;color:#75796e;font-size:14px}")
        sb.append(".empty b{display:block;font-size:15px;color:#21261e;margin-bottom:6px;font-weight:600}")
        sb.append(".foot{max-width:900px;margin:0 auto;padding:0 20px 40px;font-size:12px;color:#9a9d92}")
        return sb.toString()
    }

    private fun head(): String {
        val sb = StringBuilder()
        sb.append("<!doctype html><html lang=\"zh\"><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        sb.append("<title>GalNook推送页</title>")
        sb.append("<link rel=\"icon\" type=\"image/png\" href=\"/icon.png\">")
        sb.append("<style>").append(css()).append("</style></head><body>")
        sb.append("<header class=\"head\"><div class=\"headin\">")
        sb.append("<img src=\"/icon.png\" alt=\"\">")
        sb.append("<div><h1>GalNook推送页</h1><div class=\"sub\">来自手机 GalNook 的作品与下载线路</div></div>")
        sb.append("</div></header>")
        return sb.toString()
    }

    private fun page(): String {
        val sb = StringBuilder(head())
        sb.append("<div class=\"main\"><div class=\"count\">")
        sb.append(if (works.isEmpty()) "" else "已推送 ${works.size} 部作品")
        sb.append("</div><div class=\"grid\">")
        if (works.isEmpty()) {
            sb.append("<div class=\"empty\"><b>这里还没有作品</b>在手机上打开作品详情页，点右上角「推送」即可把它发到这个页面。</div>")
        }
        works.forEach { w ->
            sb.append("<article>")
            sb.append("<a class=\"rm\" href=\"/remove?id=${esc(w.id)}\" onclick=\"return confirm('从推送列表移除这部作品？')\">移除</a>")
            sb.append("<div class=\"row\">")
            if (w.cover != null) {
                sb.append("<img class=\"cover\" src=\"${esc(w.cover)}\" loading=\"lazy\" alt=\"\" onerror=\"this.style.display='none'\">")
            }
            sb.append("<div class=\"info\"><h2><a href=\"/work?id=${esc(w.id)}\">${esc(w.title)}</a></h2>")
            val meta = mutableListOf<String>()
            w.company?.let { meta.add(esc(it)) }
            w.releaseDate?.let { meta.add(esc(it)) }
            w.rating?.let { meta.add("评分 $it") }
            if (meta.isNotEmpty()) sb.append("<div class=\"meta\">${meta.joinToString(" · ")}</div>")
            sb.append("</div></div>")
            sb.append("<div class=\"res\">")
            if (w.resources.isEmpty()) {
                sb.append("<div class=\"meta\">推送时还没查到下载线路，在手机上打开这部作品的下载弹窗，再点一次「推送」就会更新。</div>")
            } else {
                sb.append(resGroupsHtml(w.resources))
            }
            sb.append("</div></article>")
        }
        sb.append("</div></div>")
        sb.append("<div class=\"foot\">手机与访问设备需在同一局域网；线路链接来自资源站，有效性以站点为准。</div>")
        sb.append("<script>")
        sb.append("var did=localStorage.getItem('gn_did');")
        sb.append("if(!did){did=Math.random().toString(36).slice(2)+Date.now().toString(36);localStorage.setItem('gn_did',did);}")
        sb.append("function poll(){fetch('/poll?did='+encodeURIComponent(did)).then(function(r){return r.json();}).then(function(j){")
        sb.append("if(j&&j.work){location.href='/work?id='+encodeURIComponent(j.work);return;}")
        sb.append("poll();}).catch(function(){setTimeout(poll,2000);});}")
        sb.append("poll();")
        sb.append("</script>")
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun workPage(id: String): String {
        val w = works.firstOrNull { it.id == id }
        val sb = StringBuilder(head())
        sb.append("<div class=\"main\">")
        sb.append("<div class=\"count\"><a href=\"/\">← 返回推送列表</a></div>")
        if (w == null) {
            sb.append("<div class=\"empty\"><b>作品不存在</b>它可能已被手机端移除，或推送后应用退出了共享。</div>")
        } else {
            sb.append("<article>")
            sb.append("<div class=\"row\">")
            if (w.cover != null) {
                sb.append("<img class=\"cover\" src=\"${esc(w.cover)}\" loading=\"lazy\" alt=\"\" onerror=\"this.style.display='none'\">")
            }
            sb.append("<div class=\"info\"><h2>${esc(w.title)}</h2>")
            val meta = mutableListOf<String>()
            w.company?.let { meta.add(esc(it)) }
            w.releaseDate?.let { meta.add(esc(it)) }
            w.rating?.let { meta.add("评分 $it") }
            if (meta.isNotEmpty()) sb.append("<div class=\"meta\">${meta.joinToString(" · ")}</div>")
            sb.append("</div></div>")
            sb.append("<div class=\"res\">")
            if (w.resources.isEmpty()) {
                sb.append("<div class=\"meta\">这部作品还没有下载线路，在手机上打开下载弹窗后重新推送即可更新。</div>")
            } else {
                sb.append(resGroupsHtml(w.resources))
            }
            sb.append("</div></article>")
        }
        sb.append("</div><div class=\"foot\">手机与访问设备需在同一局域网；线路链接来自资源站，有效性以站点为准。</div>")
        sb.append("</body></html>")
        return sb.toString()
    }
}
