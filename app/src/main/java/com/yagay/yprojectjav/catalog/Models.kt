package com.yagay.yprojectjav.catalog

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class Entry(val url: String, val title: String, val image: String = "", val summary: String = "", val facts: List<String> = emptyList(), val related: List<NavLink> = emptyList(), val magnets: List<MagnetItem> = emptyList())
data class MagnetItem(val uri: String, val identity: String, val name: String, val size: String = "", val date: String = "", val seeds: Int? = null, val peers: Int? = null, val variant: String = "")
data class NavLink(val label: String, val url: String)
data class NavGroup(val label: String, val links: List<NavLink>)
data class Option(val label: String, val value: String, val group: String = "")
data class Filter(val key: String, val label: String, val options: List<Option>, val multiple: Boolean, val selected: Set<String> = emptySet(), val text: Boolean = false, val defaults: Set<String> = selected, val inputType: String = "text", val placeholder: String = "")
data class FilterForm(val action: String, val fields: List<Filter>, val hidden: Map<String, String>, val label: String = "", val contextUrl: String = action, val preserveKeys: Set<String> = emptySet())
data class CatalogPage(val url: String, val entries: List<Entry>, val navigation: List<NavLink>, val next: String?, val pages: List<NavLink>, val form: FilterForm?, val detail: Entry? = null, val description: String = "", val forms: List<FilterForm> = listOfNotNull(form), val unmapped: List<String> = emptyList(), val groups: List<NavGroup> = emptyList(), val heading: String = "", val currentPage: Int = 1, val lastPage: Int? = null, val popularTags: List<NavLink> = emptyList(), val resultCount: String = "", val featured: NavLink? = null, val linkFilters: List<LinkFilter> = emptyList(), val controlDiagnostics: List<ControlDiagnostic> = emptyList(), val inspection: String = "", val scriptUrls: List<String> = emptyList(), val inlineFindings: List<String> = emptyList())
interface CatalogSource {
    val home: String
    fun search(query: String): String
    fun apply(form: FilterForm, selected: Map<String, Set<String>>): String
    suspend fun load(url: String): CatalogPage
}

enum class FilterKind(val display: String) {
    SEARCH("搜索关键词"), SORT("排序方式"), UPDATED("更新时间"), RATING("编辑评分"),
    PERSON("演员"), MAKER("制作商"), TAG("标签"), OTHER("其他选项")
}
fun Filter.kind(): FilterKind {
    val name = (key + " " + label).lowercase()
    return when {
        listOf("actress", "actor", "performer", "演员").any { it in name } -> if ("searchterm" in key.lowercase()) FilterKind.SEARCH else FilterKind.PERSON
        listOf("maker", "studio", "制作商").any { it in name } -> FilterKind.MAKER
        listOf("tag", "genre", "category", "标签").any { it in name } -> FilterKind.TAG
        listOf("sort", "order", "排序").any { it in name } -> FilterKind.SORT
        listOf("updated", "update", "更新时间").any { it in name } -> FilterKind.UPDATED
        listOf("rate", "rating", "score", "评分").any { it in name } -> FilterKind.RATING
        listOf("search", "keyword", "query", "搜索").any { it in name } -> FilterKind.SEARCH
        else -> FilterKind.OTHER
    }
}
fun Filter.displayLabel(): String = if (kind() == FilterKind.OTHER) label else kind().display
fun CatalogPage.sortControl(): Pair<FilterForm, Filter>? =
    forms.firstNotNullOfOrNull { form -> form.fields.firstOrNull { it.kind() == FilterKind.SORT && !it.text && !it.multiple && it.options.isNotEmpty() }?.let { form to it } }
fun CatalogPage.orderedForms(): List<FilterForm> =
    forms.sortedByDescending { form -> form.fields.map { it.kind() }.filter { it != FilterKind.OTHER && it != FilterKind.SEARCH }.distinct().size }

/** Merge only forms whose GET actions, context, and hidden controls agree. */
fun CatalogPage.filterPanels(): List<FilterForm> {
    val panels = mutableListOf<FilterForm>()
    orderedForms().forEach { form ->
        val index = panels.indexOfFirst { other ->
            other.action == form.action && other.contextUrl == form.contextUrl &&
                other.hidden == form.hidden && other.fields.none { field ->
                    form.fields.any { it.key == field.key && it != field }
                }
        }
        if (index == -1) panels += form else {
            val old = panels[index]
            panels[index] = old.copy(fields = (old.fields + form.fields).distinctBy { it.key }, preserveKeys = old.preserveKeys + form.preserveKeys)
        }
    }
    return panels
}
fun Filter.matchingOptions(query: String): List<Option> {
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return options.filter { option -> terms.all { term -> option.label.contains(term, true) || option.group.contains(term, true) || option.value.contains(term, true) } }
}
fun parseDateField(value: String): java.time.LocalDate? {
    if (!Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(value)) return null
    return runCatching { java.time.LocalDate.parse(value) }.getOrNull()?.takeIf { it.year in 1..9999 }
}

fun FilterForm.appliedValues(): Map<String, Set<String>> = fields.associate { it.key to it.selected }
fun FilterForm.defaultValues(): Map<String, Set<String>> = fields.associate { it.key to it.defaults }
fun FilterForm.changedFields(draft: Map<String, Set<String>>): Int = fields.count { field ->
    val value = draft[field.key] ?: field.selected
    value.filter { it.isNotEmpty() }.toSet() != field.selected.filter { it.isNotEmpty() }.toSet()
}

fun Filter.active(): Boolean = selected != defaults && selected.any { it.isNotBlank() }
fun NavLink.isDirectory(): Boolean = ProjectSource.groupOf(url) in setOf("演员", "制作商", "标签与分类")
fun CatalogPage.isRanking(): Boolean = ProjectSource.groupOf(url) == "排行榜"

fun CatalogPage.numberedPages(): List<NavLink> = pages.filter { it.label.trim().toIntOrNull() != null }.distinctBy { it.label.trim() }.sortedBy { it.label.trim().toIntOrNull() }

private val paginationKeys = setOf("page", "p", "pageNumber")
fun pageNumber(url: String): Int? = url.toHttpUrlOrNull()?.let { address -> paginationKeys.firstNotNullOfOrNull { address.queryParameter(it)?.toIntOrNull()?.takeIf { n -> n > 0 } } }
fun sameListing(a: String, b: String): Boolean {
    if (!ProjectSource.isAllowed(a) || !ProjectSource.isAllowed(b)) return false
    val x = a.toHttpUrlOrNull() ?: return false
    val y = b.toHttpUrlOrNull() ?: return false
    fun filters(url: okhttp3.HttpUrl) = url.queryParameterNames.filterNot { it in paginationKeys }.associateWith { url.queryParameterValues(it).map { value -> value.orEmpty() }.sorted() }
    return x.host.removePrefix("www.") == y.host.removePrefix("www.") && x.encodedPath == y.encodedPath && filters(x) == filters(y)
}
fun CatalogPage.jumpAddress(number: Int): String? {
    if (number <= 0) return null
    if (number == currentPage) return url
    numberedPages().firstOrNull { it.label.trim().toIntOrNull() == number }?.let { return it.url }
    if (lastPage == null || number > lastPage) return null
    val sample = pages.firstOrNull { pageNumber(it.url) != null && sameListing(url, it.url) }?.url?.toHttpUrlOrNull() ?: return null
    val key = paginationKeys.firstOrNull { it in sample.queryParameterNames } ?: return null
    val builder = url.toHttpUrlOrNull()?.newBuilder() ?: return null
    paginationKeys.forEach { builder.removeAllQueryParameters(it) }
    return builder.addQueryParameter(key, number.toString()).build().toString()
}

data class DetailField(val label: String, val value: String)

/** Structured labels are recognized only in the source's explicit metadata. */
fun Entry.detailFields(): List<DetailField> = facts.mapNotNull { fact ->
    val separator = fact.indexOfAny(charArrayOf(':', '：'))
    if (separator !in 1..45) return@mapNotNull null
    val label = fact.substring(0, separator).trim()
    val value = fact.substring(separator + 1).trim()
    if (label.none { it.isLetter() } || value.isBlank() || label.contains('/')) null else DetailField(label, value)
}.distinct()

fun directoryLinks(links: List<NavLink>): List<NavLink> =
    links.filter { ProjectSource.isAllowed(it.url) && it.isDirectory() && it.label.isNotBlank() }
        .distinctBy { link ->
            val address = link.url.toHttpUrlOrNull()!!
            val params = address.queryParameterNames.sorted().map { key -> key to address.queryParameterValues(key).sortedBy { it.orEmpty() } }
            Triple(address.host.removePrefix("www."), address.encodedPath, params)
        }

fun Entry.withFallbackMetadata(previous: Entry?): Entry {
    if (previous == null || previous.url != url) return this
    return copy(
        image = image.ifBlank { previous.image },
        summary = summary.ifBlank { previous.summary },
        facts = facts.ifEmpty { previous.facts },
        related = directoryLinks(related + previous.related)
    )
}

fun hasNewCatalogueItems(previous: CatalogPage, next: CatalogPage): Boolean {
    val entries = previous.entries.map { it.url }.toHashSet()
    if (next.entries.any { it.url !in entries }) return true
    if (previous.entries.isNotEmpty() || next.entries.isNotEmpty()) return false
    val links = directoryLinks(previous.navigation).map { it.url }.toHashSet()
    return directoryLinks(next.navigation).any { it.url !in links }
}

data class LinkFilter(val kind: FilterKind, val links: List<NavLink>)
data class ControlDiagnostic(val label: String, val kind: String, val reason: String)
fun CatalogPage.linkFilter(kind: FilterKind): LinkFilter? = linkFilters.firstOrNull { it.kind == kind }

/** Recognize only links changing one observed filter family on the current path. */
fun observedLinkFilters(url: String, links: List<NavLink>): List<LinkFilter> {
    val current = url.toHttpUrlOrNull() ?: return emptyList()
    fun fields(address: okhttp3.HttpUrl) = address.queryParameterNames.filterNot { it in paginationKeys }.associateWith { address.queryParameterValues(it).map { v -> v.orEmpty() }.sorted() }
    val before = fields(current)
    return links.mapNotNull { link ->
        if (!ProjectSource.isAllowed(link.url)) return@mapNotNull null
        val target = link.url.toHttpUrlOrNull() ?: return@mapNotNull null
        if (target.host.removePrefix("www.") != current.host.removePrefix("www.") || target.encodedPath != current.encodedPath) return@mapNotNull null
        val after = fields(target)
        val changed = (before.keys + after.keys).filter { before[it] != after[it] }
        if (changed.isEmpty()) return@mapNotNull null
        val kinds = changed.map { key -> Filter(key, key, emptyList(), false).kind() }.distinct()
        val kind = kinds.singleOrNull()?.takeIf { it in setOf(FilterKind.SORT, FilterKind.UPDATED, FilterKind.RATING) } ?: return@mapNotNull null
        kind to link
    }.groupBy({ it.first }, { it.second }).map { (kind, options) -> LinkFilter(kind, options.distinctBy { it.url }) }
}

fun CatalogPage.rankingLinks(): List<NavLink> {
    val links = navigation.filter { ProjectSource.groupOf(it.url) == "排行榜" && pageNumber(it.url) == null }
    val current = NavLink(heading.ifBlank { "当前排行" }, url)
    return (listOf(current) + links).distinctBy { it.url }
}
