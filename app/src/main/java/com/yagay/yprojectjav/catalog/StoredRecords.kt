package com.yagay.yprojectjav.catalog

import org.json.JSONArray
import org.json.JSONObject

/** Keep valid local records even when individual stored objects are malformed. */
internal object StoredRecords {
    private fun array(raw: String): JSONArray = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
    private fun JSONObject.string(key: String): String = (opt(key) as? String).orEmpty()
    private fun strings(items: JSONArray): List<String> =
        (0 until items.length()).mapNotNull { items.opt(it) as? String }.filter { it.isNotBlank() }

    fun strings(raw: String, limit: Int): List<String> = strings(array(raw)).distinct().take(limit)

    fun links(items: JSONArray): List<NavLink> = (0 until items.length()).mapNotNull { i ->
        val item = items.optJSONObject(i) ?: return@mapNotNull null
        val url = item.string("url")
        val label = item.string("label")
        if (!ProjectSource.isAllowed(url) || label.isBlank()) null else NavLink(label, url)
    }

    fun entries(raw: String): List<Entry> {
        val items = array(raw)
        return (0 until items.length()).mapNotNull { i ->
            val item = items.optJSONObject(i) ?: return@mapNotNull null
            val url = item.string("url")
            val title = item.string("title")
            if (!ProjectSource.isAllowed(url) || title.isBlank()) return@mapNotNull null
            Entry(url, title, item.string("image"), item.string("summary"),
                strings(item.optJSONArray("facts") ?: JSONArray()),
                links(item.optJSONArray("related") ?: JSONArray()))
        }.distinctBy { it.url }.take(1000)
    }

    fun directory(raw: String): List<NavLink> = directoryLinks(links(array(raw))).take(3000)
}
