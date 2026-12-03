package com.yagay.yprojectjav.catalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.concurrent.TimeUnit

class ProjectSource : CatalogSource {
    override val home = "https://projectjav.com/"
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS).followRedirects(false).build()

    override fun search(query: String): String = home.toHttpUrl().newBuilder()
        .addQueryParameter("searchTerm", query.trim()).build().toString()

    override fun apply(form: FilterForm, selected: Map<String, Set<String>>): String {
        require(isAllowed(form.action))
        val builder = form.action.toHttpUrl().newBuilder()
        (form.hidden.keys + form.fields.map { it.key }).forEach { builder.removeAllQueryParameters(it) }
        form.hidden.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        form.fields.forEach { field ->
            val values = selected[field.key] ?: field.selected
            val safe = if (field.text) values.take(1) else values.filter { value -> field.options.any { it.value == value } }
            (if (field.multiple) safe else safe.take(1)).filter { it.isNotEmpty() }
                .forEach { builder.addQueryParameter(field.key, it) }
        }
        return builder.build().toString()
    }

    override suspend fun load(url: String): CatalogPage = withContext(Dispatchers.IO) {
        require(isAllowed(url)) { "Unsupported address" }
        var current = url
        repeat(5) {
            val request = Request.Builder().url(current).header("Accept", "text/html,application/xhtml+xml").build()
            client.newCall(request).execute().use { response ->
                if (response.code in 300..399) {
                    val redirect = current.toHttpUrl().resolve(response.header("Location") ?: error("Missing redirect"))
                        ?.toString() ?: error("Invalid redirect")
                    require(isAllowed(redirect)) { "External redirect blocked" }
                    current = redirect
                } else {
                    check(response.isSuccessful) { "HTTP ${response.code}; retry later" }
                    val body = response.body ?: error("Empty response")
                    val source = body.source()
                    source.request(8L * 1024 * 1024 + 1)
                    check(source.buffer.size <= 8L * 1024 * 1024) { "Response exceeds 8 MB" }
                    val doc = Jsoup.parse(source.readUtf8(), current)
                    check(!doc.title().contains("Just a moment", true)) { "Website challenge; no bypass attempted" }
                    return@withContext parse(doc, current)
                }
            }
        }
        error("Too many redirects")
    }

    companion object {
        fun isAllowed(value: String): Boolean {
            val url = value.toHttpUrlOrNull() ?: return false
            return url.isHttps && url.host in setOf("projectjav.com", "www.projectjav.com") &&
                url.port == 443 && url.username.isEmpty() && url.password.isEmpty()
        }

        private fun Element.safeHref(): String? = absUrl("href").takeIf { isAllowed(it) }
        private fun isDetail(url: String): Boolean = url.toHttpUrlOrNull()?.encodedPath?.startsWith("/movie/") == true
        private fun clean(value: String): String = value.trim().replace(Regex("\\s+"), " ")
        private fun image(element: Element): String {
            val img = element.selectFirst("img") ?: return ""
            return listOf("data-src", "data-original", "src").asSequence().map { img.absUrl(it) }
                .firstOrNull { it.toHttpUrlOrNull()?.let { u -> u.isHttps && (u.host == "projectjav.com" || u.host.endsWith(".projectjav.com")) } == true }.orEmpty()
        }

        fun parse(doc: Document, url: String): CatalogPage {
            val cards = doc.select(".video-item").ifEmpty { doc.select("article, .card") }
            val entries = cards.mapNotNull { card ->
                val links = card.select("a[href]").filter { it.safeHref()?.let(::isDetail) == true }
                val link = links.maxByOrNull { clean(it.text()).length } ?: return@mapNotNull null
                val address = link.safeHref() ?: return@mapNotNull null
                val title = clean(link.text()).ifEmpty { clean(link.attr("title")) }.ifEmpty { address.substringAfterLast('/') }
                Entry(address, title, image(card), clean(card.select("time, .date, .release-date").text()))
            }.distinctBy { it.url }
            val anchors = doc.select("a[href]").mapNotNull { a ->
                val address = a.safeHref() ?: return@mapNotNull null
                val label = clean(a.text())
                if (label.isBlank() || isDetail(address) || address == url || address.endsWith("#")) null
                else NavLink(label, address)
            }.distinctBy { it.label to it.url }
            val pages = doc.select(".pagination a[href], a[rel=next], a[rel=prev]").mapNotNull { a ->
                val address = a.safeHref() ?: return@mapNotNull null
                NavLink(clean(a.text()).ifBlank { a.attr("rel") }, address)
            }.distinctBy { it.url }
            val next = doc.selectFirst("a[rel=next], .pagination .next a[href], .pagination a[aria-label=Next]")?.safeHref()
                ?: pages.firstOrNull { it.label.lowercase() in setOf("next", "›", "»", ">") }?.url
                ?: doc.selectFirst(".pagination .active + li a[href]")?.safeHref()
            val detail = if (isDetail(url)) {
                val title = doc.selectFirst("h1")?.text()?.let(::clean)
                    ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.let(::clean)
                    ?: doc.title()
                Entry(url, title, image(doc), "")
            } else null
            val description = if (detail != null) doc.selectFirst("meta[name=description], meta[property=og:description]")?.attr("content").orEmpty() else ""
            val navigation = anchors.filterNot { it.label.toIntOrNull() != null || pages.any { p -> p.url == it.url } }
                .filter { link ->
                    val u = link.url.toHttpUrl()
                    u.encodedPath == "/" || u.encodedPath.split('/').any { it.lowercase() in setOf("tag", "tags", "actress", "actresses", "maker", "makers", "ranking", "rankings", "top", "search", "category", "categories") } ||
                        u.queryParameterNames.any { it.lowercase().contains("tag") || it.lowercase().contains("maker") || it.lowercase().contains("actress") || it.lowercase().contains("rate") || it.lowercase().contains("sort") || it.lowercase().contains("rank") }
                }.take(500)
            val forms = doc.select("form").filter { it.attr("method").isBlank() || it.attr("method").equals("get", true) }
            val form = forms.mapNotNull { parseForm(it, url) }.maxByOrNull { it.fields.size }
                ?: parseForm(doc, url)
            return CatalogPage(url, entries, navigation, next?.takeUnless { it == url }, pages, form, detail, description)
        }

        private fun parseForm(root: Element, url: String): FilterForm? {
            val action = if (root.tagName() == "form") root.absUrl("action").ifEmpty { url } else url
            if (!isAllowed(action)) return null
            fun label(e: Element): String {
                val id = e.id()
                val explicit = root.select("label").firstOrNull { id.isNotEmpty() && it.attr("for") == id }?.text()
                return clean(explicit ?: e.attr("aria-label").ifEmpty { e.attr("placeholder").ifEmpty { e.attr("name") } })
            }
            val fields = mutableListOf<Filter>()
            root.select("select[name]:not([disabled])").forEach { select ->
                val options = select.select("option:not([disabled])").map { Option(clean(it.text()), if (it.hasAttr("value")) it.attr("value") else it.text()) }
                val chosen = select.select("option[selected]").map { if (it.hasAttr("value")) it.attr("value") else it.text() }.toSet()
                val multiple = select.hasAttr("multiple")
                fields += Filter(select.attr("name"), label(select), options, multiple,
                    if (chosen.isEmpty() && !multiple) options.firstOrNull()?.let { setOf(it.value) }.orEmpty() else chosen)
            }
            root.select("input[name]:not([disabled])").filter { it.attr("type").lowercase() in setOf("", "text", "search", "number", "date") }
                .forEach { fields += Filter(it.attr("name"), label(it), emptyList(), false, setOf(it.attr("value")), true) }
            root.select("input[name]:not([disabled])").filter { it.attr("type").lowercase() in setOf("checkbox", "radio") }
                .groupBy { it.attr("name") }.forEach { (key, elements) ->
                    fun value(e: Element) = if (e.hasAttr("value")) e.attr("value") else "on"
                    fields += Filter(key, key, elements.map { Option(label(it), value(it)) },
                        elements.first().attr("type").equals("checkbox", true),
                        elements.filter { it.hasAttr("checked") }.map(::value).toSet())
                }
            val hidden = root.select("input[type=hidden][name]:not([disabled])").associate { it.attr("name") to it.attr("value") }
                .filterKeys { !it.contains("token", true) && !it.contains("csrf", true) }
            val unique = fields.distinctBy { it.key }
            return if (unique.isEmpty()) null else FilterForm(action, unique, hidden)
        }
    }
}
