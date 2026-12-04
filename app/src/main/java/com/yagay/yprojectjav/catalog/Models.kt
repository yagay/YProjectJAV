package com.yagay.yprojectjav.catalog

data class Entry(val url: String, val title: String, val image: String = "", val summary: String = "", val facts: List<String> = emptyList(), val related: List<NavLink> = emptyList(), val magnets: List<MagnetItem> = emptyList())
data class MagnetItem(val uri: String, val identity: String, val name: String, val size: String = "", val date: String = "", val seeds: Int? = null, val peers: Int? = null, val variant: String = "")
data class NavLink(val label: String, val url: String)
data class NavGroup(val label: String, val links: List<NavLink>)
data class Option(val label: String, val value: String, val group: String = "")
data class Filter(val key: String, val label: String, val options: List<Option>, val multiple: Boolean, val selected: Set<String> = emptySet(), val text: Boolean = false, val defaults: Set<String> = selected, val inputType: String = "text", val placeholder: String = "")
data class FilterForm(val action: String, val fields: List<Filter>, val hidden: Map<String, String>, val label: String = "", val contextUrl: String = action, val preserveKeys: Set<String> = emptySet())
data class CatalogPage(val url: String, val entries: List<Entry>, val navigation: List<NavLink>, val next: String?, val pages: List<NavLink>, val form: FilterForm?, val detail: Entry? = null, val description: String = "", val forms: List<FilterForm> = listOfNotNull(form), val unmapped: List<String> = emptyList(), val groups: List<NavGroup> = emptyList(), val heading: String = "", val currentPage: Int = 1, val lastPage: Int? = null, val popularTags: List<NavLink> = emptyList(), val resultCount: String = "", val featured: NavLink? = null)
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
fun NavLink.isDirectory(): Boolean = ProjectSource.groupOf(url) in setOf("演员", "制作商", "标签与分类")
fun CatalogPage.isRanking(): Boolean = ProjectSource.groupOf(url) == "排行榜"

fun CatalogPage.numberedPages(): List<NavLink> = pages.filter { it.label.trim().toIntOrNull() != null }.distinctBy { it.label.trim() }.sortedBy { it.label.trim().toIntOrNull() }
