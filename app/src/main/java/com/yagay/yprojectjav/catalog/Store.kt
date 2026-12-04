package com.yagay.yprojectjav.catalog

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)
    fun read(key: String): List<Entry> = StoredRecords.entries(raw(key))

    private fun raw(key: String): String = runCatching { prefs.getString(key, "[]") ?: "[]" }.getOrDefault("[]")

    fun save(key: String, entries: List<Entry>) {
        val array = JSONArray()
        entries.distinctBy { it.url }.take(1000).forEach {
            array.put(JSONObject().put("url", it.url).put("title", it.title).put("image", it.image).put("summary", it.summary).put("facts", JSONArray(it.facts)).put("related", JSONArray(it.related.map { link -> JSONObject().put("label", link.label).put("url", link.url) })))
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    fun searchHistory(): List<String> = StoredRecords.strings(raw("searchHistory"), 30)
    fun saveSearchHistory(items: List<String>) { prefs.edit().putString("searchHistory", JSONArray(items.distinct().take(30)).toString()).apply() }

    fun directory(): List<NavLink> = StoredRecords.directory(raw("directory"))
    fun saveDirectory(items: List<NavLink>) {
        prefs.edit().putString("directory", JSONArray(directoryLinks(items).take(3000).map { JSONObject().put("label", it.label).put("url", it.url) }).toString()).apply()
    }
    fun autoPage(): Boolean = prefs.getBoolean("autoPage", true)
    fun autoPage(value: Boolean) { prefs.edit().putBoolean("autoPage", value).apply() }

    fun themeMode(): Int = prefs.getInt("themeMode", 0).coerceIn(0, 2)
    fun themeMode(value: Int) { prefs.edit().putInt("themeMode", value.coerceIn(0, 2)).apply() }

    fun columns(): Int = prefs.getInt("columns", 1).coerceIn(1, 3)
    fun columns(value: Int) { prefs.edit().putInt("columns", value.coerceIn(1, 3)).apply() }
}
