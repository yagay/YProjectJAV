package com.yagay.yprojectjav.catalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.ensureActive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.concurrent.TimeUnit
import java.io.File
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.HttpUrl

class ProjectSource(cacheDir: File? = null) : CatalogSource {
    private val httpCache = cacheDir?.let { Cache(it, 24L * 1024 * 1024) }
    fun clearCache() { httpCache?.evictAll() }
    override val home = "https://projectjav.com/"
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS).callTimeout(40, TimeUnit.SECONDS).followRedirects(false).apply { httpCache?.let { cache(it) } }.build()

    override fun search(query: String): String = home.toHttpUrl().newBuilder()
        .addQueryParameter("searchTerm", query.trim()).build().toString()

    fun searchWithin(current: String?, query: String): String {
        val previous = current?.toHttpUrlOrNull()?.takeIf { isAllowed(current) && it.encodedPath == "/" }
        val builder = (previous ?: home.toHttpUrl()).newBuilder()
        previous?.queryParameterNames?.filter(::privateParameter)?.forEach { builder.removeAllQueryParameters(it) }
        listOf("page", "p", "pageNumber", "searchTerm").forEach { builder.removeAllQueryParameters(it) }
        if (query.isNotBlank()) builder.addQueryParameter("searchTerm", query.trim())
        return builder.build().toString()
    }

    override fun apply(form: FilterForm, selected: Map<String, Set<String>>): String {
        require(isAllowed(form.action))
        val action = form.action.toHttpUrl()
        val context = form.contextUrl.toHttpUrlOrNull()?.takeIf { isAllowed(form.contextUrl) && it.host == action.host && it.encodedPath == action.encodedPath }
        val builder = action.newBuilder()
        action.queryParameterNames.filter(::privateParameter).forEach { builder.removeAllQueryParameters(it) }
        context?.queryParameterNames?.filter { name -> !privateParameter(name) && (name == "searchTerm" || name in form.preserveKeys) && name !in action.queryParameterNames }?.forEach { key -> context.queryParameterValues(key).forEach { builder.addQueryParameter(key, it) } }
        (form.hidden.keys + form.fields.map { it.key } + listOf("page", "p", "pageNumber")).forEach { builder.removeAllQueryParameters(it) }
        form.hidden.filterKeys { !privateParameter(it) }.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        form.fields.filterNot { privateParameter(it.key) }.forEach { field ->
            val values = selected[field.key] ?: field.selected
            val safe = if (field.text) {
                values.take(1).filter { field.inputType != "date" || parseDateField(it) != null }
            } else values.filter { value -> field.options.any { it.value == value } }
            (if (field.multiple) safe else safe.take(1)).filter { it.isNotEmpty() || (!field.text && field.options.any { option -> option.value.isEmpty() }) }
                .forEach { builder.addQueryParameter(field.key, it) }
        }
        return builder.build().toString()
    }

    override suspend fun load(url: String): CatalogPage = loadPage(url, false)

    private data class HtmlReply(val code: Int, val location: String?, val html: String?)

    private suspend fun requestHtml(request: Request, maxBytes: Long = 8L * 1024 * 1024, scriptOnly: Boolean = false): HtmlReply = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        if (it.code in 300..399) HtmlReply(it.code, it.header("Location"), null)
                        else {
                            if (!it.isSuccessful) throw HttpFailure(it.code)
                            val body = it.body ?: throw ResponseFailure(FailureKind.INVALID_RESPONSE)
                            if (scriptOnly) {
                                val type = body.contentType()?.toString().orEmpty().lowercase()
                                check("javascript" in type || "ecmascript" in type || type.startsWith("text/plain")) { "Unexpected script content type" }
                            }
                            val stream = body.source()
                            stream.request(maxBytes + 1)
                            if (stream.buffer.size > maxBytes) throw ResponseFailure(FailureKind.INVALID_RESPONSE)
                            HtmlReply(it.code, null, stream.readString(body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8))
                        }
                    }
                }
                continuation.resumeWith(result)
            }
        })
    }

    suspend fun loadPage(url: String, refresh: Boolean): CatalogPage = withContext(Dispatchers.IO) {
        require(isAllowed(url)) { "Unsupported address" }
        var current = url
        val seen = mutableSetOf<String>()
        repeat(5) {
            ensureActive()
            if (!seen.add(current)) throw ResponseFailure(FailureKind.INVALID_RESPONSE)
            val request = Request.Builder().url(current).header("Accept", "text/html,application/xhtml+xml").apply { if (refresh) cacheControl(CacheControl.FORCE_NETWORK) }.build()
            val reply = requestHtml(request)
            ensureActive()
            if (reply.code in 300..399) {
                val redirect = current.toHttpUrl().resolve(reply.location ?: error("Missing redirect"))?.toString() ?: error("Invalid redirect")
                if (!isAllowed(redirect)) throw ResponseFailure(FailureKind.SECURITY)
                current = redirect
            } else {
                val doc = Jsoup.parse(reply.html ?: error("Empty response"), current)
                if (doc.title().contains("Just a moment", true)) throw ResponseFailure(FailureKind.RESTRICTED)
                ensureActive()
                return@withContext parse(doc, current)
            }
        }
        throw ResponseFailure(FailureKind.INVALID_RESPONSE)
    }

    suspend fun inspectScripts(page: CatalogPage): String = withContext(Dispatchers.IO) {
        val report = StringBuilder(page.inspection)
        report.appendLine().appendLine("Static script inspection v3 — candidates only, not verified calls")
        report.appendLine("inlineCandidates=" + page.inlineFindings.size)
        page.inlineFindings.forEach { report.appendLine("inline: " + it) }
        val urls = page.scriptUrls.filter { isAllowed(it) }.distinct().take(ScriptInspector.MAX_FILES)
        report.appendLine("eligibleStaticFiles=" + urls.size)
        for ((index, url) in urls.withIndex()) {
            ensureActive()
            report.appendLine("file " + (index + 1) + ": " + ScriptInspector.resourceLabel(url))
            try {
                val reply = kotlinx.coroutines.withTimeout(8000L) {
                    requestHtml(Request.Builder().url(url).header("Accept", "application/javascript,text/javascript").build(), ScriptInspector.MAX_BYTES, scriptOnly = true)
                }
                check(reply.code in 200..299 && reply.html != null) { "Script redirect or empty response" }
                val findings = ScriptInspector.scan(reply.html, page.url)
                report.appendLine("status=read; bytes=" + reply.html.toByteArray(Charsets.UTF_8).size)
                report.appendLine("candidates=" + findings.size)
                findings.forEach { report.appendLine(it) }
                val evidence = ScriptInspector.syntaxEvidence(reply.html)
                report.appendLine("syntaxEvidence=" + evidence.joinToString(", "))
                report.appendLine("evidenceScope=file-level; not verified runtime behavior")
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                ensureActive()
                report.appendLine("status=timeout")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                report.appendLine("status=unavailable (" + e.javaClass.simpleName + ")")
            }
        }
        report.appendLine("No scripts executed. No candidate endpoints requested. Query values and script bodies omitted.")
        report.appendLine("Syntax evidence does not identify an actual network response schema or prove control-to-request bindings.")
        report.toString().take(48000)
    }

    companion object {
        private fun privateParameter(name: String): Boolean {
            val normalized = name.lowercase().replace(Regex("[^a-z0-9]"), "")
            return normalized in setOf("email", "password", "passwd", "phone", "tel", "message", "feedback", "captcha", "session", "sessionid", "sid", "authorization", "cookie", "apikey", "secret") ||
                normalized.contains("token") || normalized.contains("csrf")
        }

        fun isAllowed(value: String): Boolean {
            val url = value.toHttpUrlOrNull() ?: return false
            return url.isHttps && url.host in setOf("projectjav.com", "www.projectjav.com") &&
                url.port == 443 && url.username.isEmpty() && url.password.isEmpty()
        }

        private fun Element.safeHref(): String? = absUrl("href").takeIf { isAllowed(it) && !attr("href").startsWith("#") }?.toHttpUrl()?.newBuilder()?.fragment(null)?.build()?.toString()
        fun groupOf(url: String): String? {
            val u = url.toHttpUrlOrNull() ?: return null
            val segment = u.pathSegments.firstOrNull().orEmpty().lowercase()
            return when {
                segment in setOf("mostviewed", "ranking", "rankings", "top") -> "排行榜"
                segment in setOf("actress", "actresses", "actor", "actors") -> "演员"
                segment in setOf("maker", "makers", "studio", "studios") -> "制作商"
                segment in setOf("tag", "tags", "category", "categories") -> "标签与分类"
                u.queryParameterNames.any { it.contains("rate", true) } -> "评分"
                u.queryParameterNames.any { it.contains("sort", true) } -> "排序"
                u.queryParameterNames.any { it.contains("updated", true) } -> "更新时间"
                u.queryParameterNames.any { it.contains("actress", true) } -> "演员"
                u.queryParameterNames.any { it.contains("maker", true) } -> "制作商"
                u.queryParameterNames.any { it.contains("tag", true) } -> "标签与分类"
                else -> null
            }
        }
        private fun isDetail(url: String): Boolean = url.toHttpUrlOrNull()?.encodedPath?.startsWith("/movie/") == true
        private fun clean(value: String): String = value.trim().replace(Regex("\\s+"), " ")
        private fun image(element: Element): String {
            return element.select("img[data-src], img[data-original], img[data-lazy-src], img[src], img[srcset], source[srcset]").asSequence().flatMap { img ->
                sequenceOf("data-src", "data-original", "data-lazy-src", "src").map { img.absUrl(it) } +
                    img.attr("srcset").split(',').asSequence().filter { it.isNotBlank() }.mapNotNull { candidate -> img.baseUri().toHttpUrlOrNull()?.resolve(candidate.trim().substringBefore(' '))?.toString() }
            }.firstOrNull { value -> value.isNotBlank() && value.toHttpUrlOrNull()?.let { u -> u.isHttps && (u.host == "projectjav.com" || u.host.endsWith(".projectjav.com")) } == true && !value.contains("placeholder", true) }.orEmpty()
        }

        private fun related(root: Element, self: String): List<NavLink> =
            root.select("a[href]").mapNotNull { a ->
                val address = a.safeHref() ?: return@mapNotNull null
                val title = clean(a.text())
                if (address == self || isDetail(address) || groupOf(address) !in setOf("演员", "制作商", "标签与分类") || title.isBlank() || title.length > 100 || title.equals("Download", true) || title.equals("Magnet", true)) null
                else NavLink(title, address)
            }.distinctBy { it.label to it.url }.take(60)

        private fun facts(root: Element): List<String> {
            val result = mutableListOf<String>()
            root.select("dt").forEach { term ->
                val value = term.nextElementSibling()?.takeIf { it.tagName() == "dd" }?.text().orEmpty()
                if (value.isNotBlank()) result += clean(term.text()) + ": " + clean(value)
            }
            root.select("tr").forEach { row ->
                val key = row.selectFirst("th")?.text().orEmpty()
                val value = row.selectFirst("td")?.text().orEmpty()
                if (key.isNotBlank() && value.isNotBlank() && row.select("a[href^=magnet:], [data-magnet], [data-magnet-url]").isEmpty()) result += clean(key) + ": " + clean(value)
            }
            root.select("time, .date, .release-date, .rating, .score, .movie-info, .metadata, .movie-meta, [itemprop=datePublished], [itemprop=duration], [itemprop=genre], [itemprop=productionCompany], [itemprop=ratingValue]")
                .map { clean(it.text().ifBlank { it.attr("content").ifBlank { it.attr("datetime") } }) }.filter { it.length in 1..220 }.forEach { result += it }
            return result.filter { it.length in 1..350 }.distinct().take(30)
        }

        fun parse(doc: Document, url: String): CatalogPage {
            val cards = doc.select(".video-item")
            val cardRoots = (cards + doc.select("article, .card").filter { node ->
                node.select(".video-item").isEmpty() && node.closest(".video-item") == null && node.select("a[href]").mapNotNull { a -> a.safeHref()?.takeIf(::isDetail) }.distinct().size == 1
            }).distinct()
            val entries = cardRoots.mapNotNull { card ->
                val links = card.select("a[href]").filter { it.safeHref()?.let(::isDetail) == true }
                val link = links.firstOrNull { it.closest("h1,h2,h3,h4,h5,h6") != null && it.text().isNotBlank() }
                    ?: links.filterNot { it.text().contains("more torrents", true) }.maxByOrNull { clean(it.text()).length }
                    ?: return@mapNotNull null
                val address = link.safeHref() ?: return@mapNotNull null
                val title = clean(link.text()).ifEmpty { clean(link.attr("title")) }.ifEmpty { address.substringAfterLast('/') }
                val extra = links.filter { it.safeHref() == address && it != link }.map { clean(it.text()) }.filter { it.isNotBlank() && it != title && !it.contains("more torrents", true) }.distinct()
                val meta = (facts(card) + extra).distinct().take(12)
                Entry(address, title, image(card), meta.firstOrNull().orEmpty(), meta, related(card, address), MagnetParser.parse(card))
            }.distinctBy { it.url }
            val known = entries.map { it.url }.toSet()
            val linkedEntries = doc.select("main a[href], #content a[href], body a[href]").mapNotNull { link ->
                val address = link.safeHref()?.takeIf(::isDetail) ?: return@mapNotNull null
                if (address in known || address == url) return@mapNotNull null
                val title = clean(link.text()).ifBlank { clean(link.attr("title")) }
                if (title.length < 3 || title.contains("more torrents", true) || title.all { it.isDigit() || it in "/- " }) return@mapNotNull null
                Entry(address, title, image(link))
            }.distinctBy { it.url }
            val allEntries = (entries + linkedEntries).distinctBy { it.url }
            val anchors = doc.select("a[href]").mapNotNull { a ->
                val address = a.safeHref() ?: return@mapNotNull null
                val label = clean(a.text())
                if (label.isBlank() || isDetail(address) || address == url || address.endsWith("#")) null
                else NavLink(label, address)
            }.distinctBy { it.label to it.url }
            val currentPage = pageNumber(url) ?: 1
            val pageAnchors = (doc.select(".pagination a[href], a[rel=next], a[rel=prev]") + doc.select("a[href]").filter { a -> a.text().trim().toIntOrNull() != null && a.safeHref()?.let { pageNumber(it) != null && sameListing(url, it) } == true }).distinct()
            val pages = pageAnchors.mapNotNull { a ->
                val address = a.safeHref()?.takeIf { sameListing(url, it) } ?: return@mapNotNull null
                NavLink(clean(a.text()).ifBlank { a.attr("rel").ifBlank { a.attr("aria-label") } }, address)
            }.distinctBy { it.url }
            val next = doc.select("a[rel=next], .pagination .next a[href], .pagination a[aria-label=Next]").firstNotNullOfOrNull { it.safeHref()?.takeIf { address -> sameListing(url, address) && address != url } }
                ?: pages.firstOrNull { it.label.lowercase() in setOf("next", "›", "»", ">") && it.url != url }?.url
                ?: doc.selectFirst(".pagination .active + li a[href]")?.safeHref()?.takeIf { sameListing(url, it) && it != url }
                ?: pages.firstOrNull { pageNumber(it.url) == currentPage + 1 }?.url
            val detail = if (isDetail(url)) {
                val title = doc.selectFirst("h1")?.text()?.let(::clean)?.takeIf { it.isNotBlank() }
                    ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.let(::clean)?.takeIf { it.isNotBlank() }
                    ?: doc.title()
                val content = doc.selectFirst(".movie-detail, .movie-details") ?: doc.selectFirst("main, #content") ?: doc.body()
                val cover = doc.selectFirst("meta[property=og:image]")?.absUrl("content")?.takeIf { it.toHttpUrlOrNull()?.let { u -> u.isHttps && (u.host == "projectjav.com" || u.host.endsWith(".projectjav.com")) } == true }.orEmpty()
                val magnets = MagnetParser.parse(content) { node ->
                    val card = node.closest(".video-item, article, .card")
                    if (card == null || card == content) true else {
                        val owners = card.select("a[href]").mapNotNull { a -> a.safeHref()?.takeIf(::isDetail) }.distinct()
                        owners.isEmpty() || url in owners
                    }
                }
                val ownContent = content.clone()
                ownContent.select(".video-item, article, .card").filter { card -> card.select(".video-item, article, .card").none { it != card } && card.select("a[href]").mapNotNull { it.safeHref()?.takeIf(::isDetail) }.distinct().let { it.isNotEmpty() && url !in it } }.forEach { it.remove() }
                val ownDescription = ownContent.selectFirst(".movie-description, [itemprop=description], .synopsis")?.text()?.let(::clean).orEmpty()
                Entry(url, title, cover.ifBlank { image(ownContent) }, ownDescription, facts(ownContent), related(ownContent, url), magnets)
            } else null
            val description = if (detail != null) detail.summary.ifBlank { doc.selectFirst("meta[name=description], meta[property=og:description]")?.attr("content").orEmpty() } else ""
            val navigation = anchors.filterNot { pages.any { p -> p.url == it.url } }
                .filter { groupOf(it.url) != null }.take(1000)
            val groups = navigation.groupBy { groupOf(it.url) ?: "其他" }.map { (label, links) -> NavGroup(label, links.distinctBy { it.url }) }
            val heading = doc.selectFirst("h1")?.text()?.let(::clean).orEmpty()
            val popular = doc.select("button, [role=button], h2, h3, summary").firstOrNull { clean(it.text()).equals("Popular tags", true) }
            val popularContainer = popular?.let { trigger ->
                val target = trigger.attr("aria-controls").ifBlank { trigger.attr("data-bs-target").removePrefix("#") }.ifBlank { trigger.attr("data-target").removePrefix("#") }
                if (target.isNotBlank()) doc.getElementById(target) else null
            }
            val popularTags = (listOfNotNull(popularContainer, popular?.nextElementSibling(), popular?.parent()?.nextElementSibling())).firstNotNullOfOrNull { section ->
                section.select("a[href]").mapNotNull { a -> a.safeHref()?.takeIf { groupOf(it) == "标签与分类" }?.let { NavLink(clean(a.text()), it) } }.filter { it.label.isNotBlank() }.distinctBy { it.url }.takeIf { it.isNotEmpty() }
            }.orEmpty()
            val lastPage = (pages.mapNotNull { pageNumber(it.url) } + currentPage).maxOrNull()
            val rawForms = doc.select("form").filter { it.attr("method").isBlank() || it.attr("method").equals("get", true) }
                .mapNotNull { element ->
                    val copy = element.clone()
                    val formId = element.id()
                    // Explicit HTML form ownership overrides an ancestor form.
                    copy.select("input[form], select[form], textarea[form]").filter { control ->
                        formId.isBlank() || control.attr("form") != formId
                    }.forEach { it.remove() }
                    if (formId.isNotBlank()) {
                        doc.select("input[form], select[form], textarea[form]").filter { control ->
                            control.attr("form") == formId && control.closest("form") != element &&
                                !control.hasAttr("disabled") && control.closest("fieldset[disabled]") == null
                        }.forEach { copy.appendChild(it.clone()) }
                    }
                    copy.select("input[list]").forEach { input ->
                        val id = input.attr("list")
                        if (id.isNotBlank() && copy.select("datalist").none { it.id() == id }) doc.getElementById(id)?.takeIf { it.tagName() == "datalist" }?.let { copy.appendChild(it.clone()) }
                    }
                    // Feedback, contact and authentication forms are not catalogue navigation.
                    // Exclude before collecting peer keys or merging panels, even for apparent GET forms.
                    val controls = copy.select("input, textarea, select")
                    val hasPrivateField = controls.any { control ->
                        val type = control.attr("type").lowercase()
                        val name = control.attr("name").lowercase()
                        type in setOf("email", "password", "tel", "file") ||
                            name in setOf("email", "password", "message", "feedback", "phone", "captcha", "csrf", "csrf_token")
                    }
                    if (hasPrivateField) null else parseForm(copy, url)
                }.distinctBy { it.action to it.fields.map { f -> f.key } }.sortedByDescending { it.fields.size }
            val forms = rawForms.map { form ->
                val action = form.action.toHttpUrl()
                val peerKeys = rawForms.filter { other -> other.action.toHttpUrl().let { it.host == action.host && it.encodedPath == action.encodedPath } }.flatMap { it.fields.map(Filter::key) }.toSet()
                form.copy(preserveKeys = peerKeys)
            }
            val form = forms.firstOrNull()
            val mappedKeys = forms.flatMap { it.fields }.map { it.key }.toSet()
            val unmapped = doc.select("select, input, textarea, [role=combobox], [role=listbox], [role=slider]").filter { element ->
                (element.attr("name").isBlank() || element.attr("name") !in mappedKeys || (element.tagName() == "select" && element.select("option").isEmpty())) && element.attr("type").lowercase() !in setOf("hidden","button","submit","password")
            }.map { element ->
                clean(element.attr("aria-label").ifBlank { element.attr("placeholder").ifBlank { element.attr("name").ifBlank { element.id() } } })
            }.filter { it.isNotBlank() }.distinct().take(50)
            val diagnostics = doc.select("select, input, textarea, [role=combobox], [role=listbox], [role=slider]").filter { element ->
                element.closest("[disabled]") == null && element.attr("type").lowercase() !in setOf("hidden", "button", "submit", "password")
            }.mapNotNull { element ->
                val name = element.attr("name")
                val title = clean(element.attr("aria-label").ifBlank { element.attr("placeholder").ifBlank { name.ifBlank { element.id() } } }).take(100)
                val reason = when {
                    element.tagName() == "select" && element.select("option").isEmpty() -> "无静态候选项，动态来源未验证"
                    element.closest("form")?.attr("method")?.equals("post", true) == true -> "非 GET 表单，未接入"
                    name.isBlank() || name !in mappedKeys -> "未识别可提交字段"
                    else -> return@mapNotNull null
                }
                if (title.isBlank()) null else ControlDiagnostic(title, element.attr("role").ifBlank { element.tagName() }, reason)
            }.distinct().take(60)
            val linkFilters = observedLinkFilters(url, anchors.filterNot { link -> pages.any { it.url == link.url } })
            val countPattern = Regex("(?i)^[0-9][0-9,]*\\+?\\s+(?:movies|results|items)$")
            val resultCount = doc.select("body *").firstOrNull { it.childrenSize() == 0 && countPattern.matches(clean(it.text())) }?.text()?.let(::clean).orEmpty()
            val featured = if (url.toHttpUrl().encodedPath == "/" && url.toHttpUrl().querySize == 0) {
                doc.select("a[href]").firstNotNullOfOrNull { a ->
                    val address = a.safeHref() ?: return@firstNotNullOfOrNull null
                    val label = clean(a.text())
                    if (a.closest(".video-item") == null && groupOf(address) == "演员" && label.endsWith("Movies >>>", true)) NavLink(label.substringBeforeLast(" Movies", label).trim(), address) else null
                }
            } else null
            return CatalogPage(url, allEntries, navigation, next?.takeUnless { it == url }, pages, form, detail, description, forms, unmapped, groups, heading, currentPage, lastPage, popularTags, resultCount, featured, linkFilters, diagnostics, SourceInspection.inspect(doc, url), ScriptInspector.scriptUrls(doc), ScriptInspector.inlineFindings(doc, url))
        }

        private fun parseForm(root: Element, url: String): FilterForm? {
            val action = if (root.tagName() == "form") root.absUrl("action").ifEmpty { url } else url
            if (!isAllowed(action)) return null
            fun label(e: Element): String {
                val id = e.id()
                val explicit = root.select("label").firstOrNull { id.isNotEmpty() && it.attr("for") == id }?.text() ?: e.closest("label")?.text()
                return clean(explicit?.takeIf { it.isNotBlank() } ?: e.attr("aria-label").ifEmpty { e.attr("placeholder").ifEmpty { e.attr("name") } })
            }
            val fields = mutableListOf<Filter>()
            root.select("select[name]:not([disabled])").filter { it.closest("fieldset[disabled]") == null }.forEach { select ->
                val options = select.select("option:not([disabled])").filter { it.closest("optgroup[disabled]") == null }.map { Option(clean(it.text()), if (it.hasAttr("value")) it.attr("value") else it.text(), it.closest("optgroup")?.attr("label").orEmpty()) }
                val chosen = select.select("option[selected]:not([disabled])").filter { it.closest("optgroup[disabled]") == null }.map { if (it.hasAttr("value")) it.attr("value") else it.text() }.toSet()
                val multiple = select.hasAttr("multiple")
                val defaults = chosen.ifEmpty { if (multiple) emptySet() else options.firstOrNull()?.let { setOf(it.value) }.orEmpty() }
                val current = url.toHttpUrl().queryParameterValues(select.attr("name")).filterNotNull().filter { v -> options.any { it.value == v } }.toSet()
                if (options.isNotEmpty()) fields += Filter(select.attr("name"), label(select), options, multiple, current.ifEmpty { defaults }, defaults = if (multiple) emptySet() else options.firstOrNull()?.let { setOf(it.value) }.orEmpty())
            }
            root.select("input[name]:not([disabled])").filter { it.closest("fieldset[disabled]") == null }.filter { it.attr("type").lowercase() in setOf("", "text", "search", "number", "date", "month", "range") }
                .forEach { input ->
                    val kind = input.attr("type").ifBlank { "text" }
                    val options = root.select("datalist").firstOrNull { it.id().isNotBlank() && it.id() == input.attr("list") }?.select("option")?.map { Option(it.attr("label").ifBlank { it.text().ifBlank { it.attr("value") } }, it.attr("value")) }.orEmpty()
                    fields += Filter(input.attr("name"), label(input), options, false, setOf(url.toHttpUrl().queryParameter(input.attr("name")) ?: input.attr("value")), true, emptySet(), kind, input.attr("placeholder"))
                }
            root.select("input[name]:not([disabled])").filter { it.closest("fieldset[disabled]") == null }.filter { it.attr("type").lowercase() in setOf("checkbox", "radio") }
                .groupBy { it.attr("name") }.forEach { (key, elements) ->
                    fun value(e: Element) = if (e.hasAttr("value")) e.attr("value") else "on"
                    val options = elements.map { Option(label(it), value(it)) }
                    val checked = elements.filter { it.hasAttr("checked") }.map(::value).toSet()
                    val current = url.toHttpUrl().queryParameterValues(key).filterNotNull().filter { v -> options.any { it.value == v } }.toSet()
                    fields += Filter(key, key, options, elements.first().attr("type").equals("checkbox", true), current.ifEmpty { checked }, defaults = emptySet())
                }
            val hidden = root.select("input[type=hidden][name]:not([disabled])").filter { it.closest("fieldset[disabled]") == null }.associate { it.attr("name") to it.attr("value") }
                .filterKeys { !privateParameter(it) }
            root.select("textarea[name]:not([disabled])").filter { it.closest("fieldset[disabled]") == null }.forEach { field -> fields += Filter(field.attr("name"), label(field), emptyList(), false, setOf(url.toHttpUrl().queryParameter(field.attr("name")) ?: field.text()), true, emptySet()) }
            val unique = fields.distinctBy { it.key }
            return if (unique.isEmpty()) null else FilterForm(action, unique, hidden, root.attr("aria-label").ifBlank { root.id() }.ifBlank { unique.joinToString(" / ") { it.label }.take(100) }, contextUrl = url)
        }
    }
}
