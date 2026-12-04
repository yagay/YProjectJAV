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
            val facts = item.optJSONArray("facts") ?: JSONArray()
            val related = item.optJSONArray("related") ?: JSONArray()
            Entry(item.getString("url"), item.getString("title"), item.optString("image"), item.optString("summary"), List(facts.length()) { facts.getString(it) }, List(related.length()) { i -> related.getJSONObject(i).let { NavLink(it.getString("label"), it.getString("url")) } }.filter { ProjectSource.isAllowed(it.url) })
        }.filter { ProjectSource.isAllowed(it.url) }
    }.getOrDefault(emptyList())

    fun save(key: String, entries: List<Entry>) {
        val array = JSONArray()
        entries.distinctBy { it.url }.take(1000).forEach {
            array.put(JSONObject().put("url", it.url).put("title", it.title).put("image", it.image).put("summary", it.summary).put("facts", JSONArray(it.facts)).put("related", JSONArray(it.related.map { link -> JSONObject().put("label", link.label).put("url", link.url) })))
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    fun searchHistory(): List<String> = runCatching { val a = JSONArray(prefs.getString("searchHistory", "[]") ?: "[]"); List(a.length()) { a.getString(it) } }.getOrDefault(emptyList())
    fun saveSearchHistory(items: List<String>) { prefs.edit().putString("searchHistory", JSONArray(items.distinct().take(30)).toString()).apply() }

    fun directory(): List<NavLink> = runCatching {
        val a = JSONArray(prefs.getString("directory", "[]") ?: "[]")
        List(a.length()) { i -> a.getJSONObject(i).let { NavLink(it.getString("label"), it.getString("url")) } }.let(::directoryLinks)
    }.getOrDefault(emptyList())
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
