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

    private val seedsPattern = Regex("(?i)\\bS(?:eeds?|eeders?)?\\s*:\\s*([0-9][0-9,]*)")
    private val peersPattern = Regex("(?i)\\bL(?:eechers?)?\\s*:\\s*([0-9][0-9,]*)")

    private fun count(pattern: Regex, text: String): Int? = pattern.find(text)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()

    private val magnetAttrs=listOf("href","data-magnet","data-magnet-url","data-clipboard-text")
    private val variantFields=".torrent-type, .torrent-version, .magnet-type, .release-type, [data-torrent-type], [data-variant], [data-release-type]"
    private val identitySelector="[href], [data-magnet], [data-magnet-url], [data-clipboard-text]"
    private fun identity(node:Element):String? = magnetAttrs.firstNotNullOfOrNull{parseUri(node.attr(it))?.identity}
        ?.let{Btih.normalize(it)?:it}

    // Search only the smallest enclosing container belonging to one distinct resource.
    // Do not borrow text from another row, a title, or the enclosing catalogue card.
    private fun rowVariant(root:Element,node:Element,resourceIdentity:String):String {
        val key=Btih.normalize(resourceIdentity)?:resourceIdentity
        var candidate:Element?=node
        var fallback=""
        repeat(7){
            val scope=candidate?:return fallback
            if(scope==root&&scope!=node)return fallback
            if(scope!=node&&scope.`is`(".video-item, article, .card, main, body, html, table, tbody, .torrent-list, .magnet-list"))return fallback
            val resources=scope.select(identitySelector).asSequence().mapNotNull(::identity).distinct().take(2).toList()
            if(resources.any{it!=key})return fallback
            val fields=(listOf(scope)+scope.select(variantFields)).distinct()
            val explicit=fields.flatMap{field->
                listOf(field.attr("data-torrent-type"),field.attr("data-variant"),field.attr("data-release-type"))+
                    (if(field.`is`(variantFields))listOf(field.text())else emptyList())
            }.map{it.trim()}.filter{it.isNotBlank()&&it.length<=120}
            if(explicit.any(VariantMetadata::qualified))return VariantMetadata.LABEL
            fallback=fallback.ifBlank{explicit.firstOrNull().orEmpty().take(80)}
            // Exact standalone label elements and accessible label attributes.
            // Exclude names, headings, links to category pages, and unrelated nested cards.
            val labels=(listOf(scope)+scope.select("span, small, label, b, strong, em, i, td, div, [aria-label], [title]")).distinct()
            for(label in labels){
                if(label.closest(".torrent-name,.torrent-title,.magnet-name,.file-name,.filename,h1,h2,h3,h4,h5,h6,[rel=tag],.category,.categories,.tags,.tag")!=null)continue
                if(label.select("a[href]").any{a->a.attr("href").contains("/tag/")||a.attr("href").contains("/category/")})continue
                if(listOf(label.ownText(),label.attr("aria-label"),label.attr("title"),
                    label.text().takeIf{label.childrenSize()<=3&&label.select(identitySelector).none{identity(it)!=null}}.orEmpty()
                ).any(VariantMetadata::qualified))return VariantMetadata.LABEL
            }
            val cells=scope.select("td")
            val dateIndex=cells.indexOfLast{datePattern.containsMatchIn(it.text())}
            if(dateIndex>=0){
                val notes=cells.drop(dateIndex+1).filter{it.select("a[href], button, input").isEmpty()}
                    .map{it.text().trim().trim('|').trim()}.filter{it.isNotBlank()&&it.length<=80&&!sizePattern.containsMatchIn(it)&&!seedsPattern.containsMatchIn(it)&&!peersPattern.containsMatchIn(it)&&!datePattern.containsMatchIn(it)}
                if(notes.any(VariantMetadata::qualified))return VariantMetadata.LABEL
                fallback=fallback.ifBlank{notes.joinToString(" · ").take(80)}
            }
            if(scope.`is`("tr,.torrent-row,.magnet-row"))return fallback
            candidate=scope.parent()
        }
        return fallback
    }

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
            val item = magnet.copy(name = name, size = size, date = date, seeds = count(seedsPattern, text), peers = count(peersPattern, text), variant = rowVariant(root,node,magnet.identity))
            val old = result[item.identity]
            val oldPriority = namePriorities[item.identity] ?: -1
            result[item.identity] = if (old == null) item else {
                val preferred = if (priority > oldPriority) item else old
                preferred.copy(size = old.size.ifBlank { item.size }, date = old.date.ifBlank { item.date }, seeds = old.seeds ?: item.seeds, peers = old.peers ?: item.peers, variant = VariantMetadata.prefer(old.variant,item.variant))
            }
            namePriorities[item.identity] = maxOf(priority, oldPriority)
        }
        return result.values.toList()
    }
}
