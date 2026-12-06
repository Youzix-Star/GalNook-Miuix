package top.youzix.gal.data

import android.content.Context
import androidx.core.content.edit
import top.youzix.gal.core.ResourceItem
import top.youzix.gal.core.ResourceSource
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本机缓存：只存「上次查询到的资源站结果」这类可以先用后刷新的数据。
 * 打开页面先渲染缓存，再在后台请求新数据替换，避免每次都干等十几秒。
 */
class LocalCache(context: Context) {
    private val prefs = context.getSharedPreferences("galnook.cache", Context.MODE_PRIVATE)

    fun resources(workId: String): List<ResourceSource> {
        val raw = prefs.getString("sg_$workId", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val items = o.optJSONArray("items") ?: JSONArray()
                ResourceSource(
                    platform = o.optString("platform"),
                    tags = emptyList(),
                    items = (0 until items.length()).map { j ->
                        val item = items.getJSONObject(j)
                        ResourceItem(item.optString("name"), item.optString("url"))
                    },
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveResources(workId: String, list: List<ResourceSource>) {
        if (workId.isBlank() || list.isEmpty()) return
        val arr = JSONArray()
        list.forEach { src ->
            val items = JSONArray()
            src.items.forEach { items.put(JSONObject().put("name", it.name).put("url", it.url)) }
            arr.put(JSONObject().put("platform", src.platform).put("items", items))
        }
        prefs.edit { putString("sg_$workId", arr.toString()) }
    }
}
