package com.yagay.yprojectjav.catalog

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)
    fun read(key: String): List<Entry> = runCatching {
        val array = JSONArray(prefs.getString(key, "[]") ?: "[]")
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            Entry(item.getString("url"), item.getString("title"), item.optString("image"), item.optString("summary"))
        }.filter { ProjectSource.isAllowed(it.url) }
    }.getOrDefault(emptyList())

    fun save(key: String, entries: List<Entry>) {
        val array = JSONArray()
        entries.distinctBy { it.url }.take(1000).forEach {
            array.put(JSONObject().put("url", it.url).put("title", it.title).put("image", it.image).put("summary", it.summary))
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    fun columns(): Int = prefs.getInt("columns", 2).coerceIn(1, 3)
    fun columns(value: Int) { prefs.edit().putInt("columns", value.coerceIn(1, 3)).apply() }
}
