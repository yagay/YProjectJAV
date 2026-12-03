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

    fun columns(): Int = prefs.getInt("columns", 2).coerceIn(1, 3)
    fun columns(value: Int) { prefs.edit().putInt("columns", value.coerceIn(1, 3)).apply() }
}
