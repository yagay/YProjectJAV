package com.yagay.yprojectjav.catalog

import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLDecoder

/** Parse explicit magnet links only; never synthesize links or execute page scripts. */
object MagnetParser {
    private val hashV1 = Regex("(?i)urn:btih:([0-9a-f]{40}|[a-z2-7]{32})")
    private val hashV2 = Regex("(?i)urn:btmh:(1220[0-9a-f]{64})")
    private val sizePattern = Regex("(?i)\\b\\d+(?:[.,]\\d+)?\\s*(?:TiB|GiB|MiB|KiB|TB|GB|MB|KB|bytes)\\b")
    private val datePattern = Regex("\\b(?:\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}/\\d{1,2}/\\d{2,4})\\b")

    private fun decode(value: String) = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    fun parseUri(raw: String): MagnetItem? {
        val value = raw.trim()
        if (value.length !in 1..16384 || !value.startsWith("magnet:?", true)) return null
        if (value.any { it.isISOControl() }) return null
        val parsed = runCatching { URI(value) }.getOrNull() ?: return null
        if (!parsed.scheme.equals("magnet", true)) return null
        val params = value.substringAfter('?').split('&').map { decode(it.substringBefore('=')) to decode(it.substringAfter('=', "")) }
        val hashes = params.filter { it.first.equals("xt", true) }.map { it.second }
        val identity = hashes.firstOrNull { hashV1.matches(it) }?.lowercase()
            ?: hashes.firstOrNull { hashV2.matches(it) }?.lowercase() ?: return null
        val name = params.firstOrNull { it.first.equals("dn", true) }?.second.orEmpty().replace(Regex("[\\p{Cntrl}]"), " ").trim().take(400)
        return MagnetItem(value, identity, name)
    }

    fun parse(root: Element, accept: (Element) -> Boolean = { true }): List<MagnetItem> {
        val result = linkedMapOf<String, MagnetItem>()
        root.select("[href], [data-magnet], [data-magnet-url], [data-clipboard-text]").filter(accept).forEach { node ->
            val magnet = listOf("href", "data-magnet", "data-magnet-url", "data-clipboard-text").firstNotNullOfOrNull { parseUri(node.attr(it)) } ?: return@forEach
            val row = node.closest("tr, .torrent-row, .magnet-row") ?: node
            val text = row.text()
            val size = sizePattern.find(text)?.value.orEmpty()
            val date = datePattern.find(text)?.value.orEmpty()
            val label = node.text().trim().take(400).takeUnless { it.equals("magnet", true) || it.equals("copy", true) || it.startsWith("magnet:", true) }.orEmpty()
            val item = magnet.copy(name = magnet.name.ifBlank { label }, size = size, date = date)
            val old = result[item.identity]
            result[item.identity] = if (old == null) item else old.copy(name = old.name.ifBlank { item.name }, size = old.size.ifBlank { item.size }, date = old.date.ifBlank { item.date })
        }
        return result.values.toList()
    }
}
