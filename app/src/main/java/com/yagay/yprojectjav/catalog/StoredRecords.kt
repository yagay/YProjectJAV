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

    private fun encodeLinks(links: List<NavLink>): JSONArray = JSONArray().apply {
        links.filter { ProjectSource.isAllowed(it.url) && it.label.isNotBlank() }.forEach {
            put(JSONObject().put("label", it.label).put("url", it.url))
        }
    }

    fun encodeEntries(entries: List<Entry>): String = JSONArray().apply {
        entries.filter { ProjectSource.isAllowed(it.url) && it.title.isNotBlank() }.distinctBy { it.url }.take(1000).forEach {
            put(JSONObject().put("url", it.url).put("title", it.title).put("image", it.image)
                .put("summary", it.summary).put("facts", JSONArray(it.facts.filter { fact -> fact.isNotBlank() }))
                .put("related", encodeLinks(it.related)))
        }
    }.toString()

    fun encodeStrings(items: List<String>, limit: Int): String =
        JSONArray(items.filter { it.isNotBlank() }.distinct().take(limit)).toString()

    fun encodeDirectory(items: List<NavLink>): String = encodeLinks(directoryLinks(items).take(3000)).toString()
}
