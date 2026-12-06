package top.youzix.gal.core

import android.util.Log
import org.json.JSONObject
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Small HTTP helper built on HttpURLConnection.
 *
 * Everything the app talks to is plain JSON over TLS, so we do not pull a
 * networking framework in for it. Connections are cached by the platform and
 * every call has an explicit timeout so a hung source cannot block the UI.
 */
object Http {
    private const val TAG = "GalNook/Http"
    val UA = "GalNook/" + top.youzix.gal.BuildConfig.VERSION_NAME + " (Android; +https://galnook.app)"

    class HttpFailure(val status: Int, val body: String, cause: Throwable? = null) :
        Exception("HTTP $status: ${body.take(200)}", cause)

    fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 15_000): String =
        request(url, "GET", null, headers, timeoutMs)

    fun postJson(url: String, body: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 15_000): String =
        request(url, "POST", body, headers + mapOf("Content-Type" to "application/json"), timeoutMs)

    /** application/x-www-form-urlencoded，SearchGal 的 /gal 只吃这种或 multipart。 */
    fun postForm(url: String, body: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 20_000): String =
        request(url, "POST", body, headers + mapOf("Content-Type" to "application/x-www-form-urlencoded"), timeoutMs)

    /**
     * SSE 流式 POST：响应体逐行回调（vc117 资源站渐进显示用）。
     * readTimeout 管的是两次数据之间的间隔，正常流不会触发；卡死线路按超时收尾。
     */
    fun postFormLines(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 20_000,
        onLine: (String) -> Unit,
    ) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("Accept-Encoding", "gzip")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                doOutput = true
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.let { s ->
                    val dec = if (conn.contentEncoding == "gzip") GZIPInputStream(BufferedInputStream(s)) else BufferedInputStream(s)
                    dec.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.orEmpty()
                throw HttpFailure(code, err)
            }
            val stream = conn.inputStream
            val dec = if (conn.contentEncoding == "gzip") GZIPInputStream(BufferedInputStream(stream)) else BufferedInputStream(stream)
            dec.bufferedReader(Charsets.UTF_8).useLines { lines -> lines.forEach(onLine) }
        } catch (e: Exception) {
            Log.w(TAG, "stream failed: $url", e)
            if (e is HttpFailure) throw e
            throw HttpFailure(-1, e.javaClass.simpleName + ": " + (e.message ?: "network error"), e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun request(
        url: String,
        method: String,
        body: String?,
        headers: Map<String, String>,
        timeoutMs: Int,
    ): String {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Accept-Encoding", "gzip")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null) {
                    doOutput = true
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val raw = stream?.let { s ->
                val dec = if (conn.contentEncoding == "gzip") GZIPInputStream(BufferedInputStream(s)) else BufferedInputStream(s)
                dec.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } ?: ""
            if (code !in 200..299) throw HttpFailure(code, raw)
            return raw
        } catch (e: Exception) {
            Log.w(TAG, "request failed: $url", e)
            if (e is HttpFailure) throw e
            throw HttpFailure(-1, e.javaClass.simpleName + ": " + (e.message ?: "network error"), e)
        } finally {
            conn?.disconnect()
        }
    }

    fun obj(json: String): JSONObject = JSONObject(json)
}
