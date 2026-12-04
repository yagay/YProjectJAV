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

    private fun validName(raw: String): String? {
        val value = raw.replace(Regex("[\\p{Cntrl}]"), " ").trim().take(400)
        if (value.isBlank() || value.startsWith("magnet:", true) || value.startsWith("urn:", true)) return null
        if (value.lowercase() in setOf("magnet", "magnet link", "copy", "copy magnet", "copy link", "download", "open", "link", "复制", "打开", "下载", "磁力", "磁力链接")) return null
        if (Regex("(?i)^[a-f0-9]{12,}$").matches(value) || Regex("(?i)^[a-z2-7]{32}$").matches(value)) return null
        if (sizePattern.matches(value) || datePattern.matches(value) || value.all { it.isDigit() || it.isWhitespace() || it in ".-/" }) return null
        return value
    }

    private fun explicitName(row: Element, node: Element): String? {
        val fields = ".torrent-name, .torrent-title, .magnet-name, .file-name, .filename, [data-torrent-name], [data-filename]"
        val unrelated = ".category, .categories, .tag, .tags, .badge, .genre, .actress, .maker, [rel=tag]"
        fun isUnrelated(element: Element): Boolean {
            if (element.closest(unrelated) != null) return true
            return element.select("a[href]").any { link ->
                val href = link.attr("href").lowercase()
                listOf("/tag/", "/category/", "/actress/", "/maker/").any { it in href }
            }
        }
        val direct = sequenceOf(node.attr("data-torrent-name"), node.attr("data-filename"))
            .mapNotNull(::validName).firstOrNull()
        if (direct != null) return direct
        // Never guess a name from generic table cells, link labels or data-name.
        return row.select(fields).asSequence().filterNot(::isUnrelated).flatMap { e ->
            sequenceOf(e.attr("data-torrent-name"), e.attr("data-filename"), e.text())
        }.mapNotNull(::validName).firstOrNull()
    }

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
        val name = params.firstOrNull { it.first.equals("dn", true) }?.second?.let(::validName).orEmpty()
        return MagnetItem(value, identity, name)
    }

    fun parse(root: Element, accept: (Element) -> Boolean = { true }): List<MagnetItem> {
        val result = linkedMapOf<String, MagnetItem>()
        val namePriorities = mutableMapOf<String, Int>()
        root.select("[href], [data-magnet], [data-magnet-url], [data-clipboard-text]").filter(accept).forEach { node ->
            val magnet = listOf("href", "data-magnet", "data-magnet-url", "data-clipboard-text").firstNotNullOfOrNull { parseUri(node.attr(it)) } ?: return@forEach
            val row = node.closest("tr, .torrent-row, .magnet-row") ?: node
            val text = row.text()
            val size = sizePattern.find(text)?.value.orEmpty()
            val date = datePattern.find(text)?.value.orEmpty()
            val name = magnet.name.ifBlank { explicitName(row, node).orEmpty() }
            val priority = when { magnet.name.isNotBlank() -> 2; name.isNotBlank() -> 1; else -> 0 }
            val item = magnet.copy(name = name, size = size, date = date)
            val old = result[item.identity]
            val oldPriority = namePriorities[item.identity] ?: -1
            result[item.identity] = if (old == null) item else {
                val preferred = if (priority > oldPriority) item else old
                preferred.copy(size = old.size.ifBlank { item.size }, date = old.date.ifBlank { item.date })
            }
            namePriorities[item.identity] = maxOf(priority, oldPriority)
        }
        return result.values.toList()
    }
}
