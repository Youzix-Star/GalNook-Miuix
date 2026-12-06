package top.youzix.gal.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 把表情包原图存进系统相册：Android 10+ 走 MediaStore（Pictures/GalNook，无需额外权限），
 * Android 9 直接写公共 Pictures 目录（依赖应用启动时申请的存储权限）。
 * 返回 null 表示成功，否则是给用户看的错误文案。
 */
object GallerySaver {
    fun save(context: Context, url: String): String? = try {
        val bytes = download(url)
        if (bytes.isEmpty()) {
            "下载失败：图片内容为空"
        } else {
            val name = "galnook_sticker_" + System.currentTimeMillis() + ext(url)
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, mime(url))
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GalNook")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return "保存失败：无法写入相册"
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: return "保存失败：无法写入相册"
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                context.contentResolver.update(uri, done, null, null)
                null
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "GalNook")
                if (!dir.isDirectory && !dir.mkdirs()) {
                    "保存失败：无法创建相册目录（请确认已授予存储权限）"
                } else {
                    val f = File(dir, name)
                    f.writeBytes(bytes)
                    MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), arrayOf(mime(url)), null)
                    null
                }
            }
        }
    } catch (e: Exception) {
        "保存失败（${e.javaClass.simpleName}）：${e.message ?: "未知错误"}"
    }

    private fun download(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "GalNook/" + top.youzix.gal.BuildConfig.VERSION_NAME)
            conn.connect()
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun ext(url: String): String =
        url.substringBefore('?').substringAfterLast('.', "").let {
            if (it.length in 2..5 && it.all { c -> c.isLetterOrDigit() }) ".$it" else ".webp"
        }

    private fun mime(url: String): String = when (ext(url).trimStart('.')) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        else -> "image/webp"
    }
}
