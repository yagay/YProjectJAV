package com.yagay.yprojectjav.catalog

data class Entry(val url: String, val title: String, val image: String = "", val summary: String = "", val facts: List<String> = emptyList(), val related: List<NavLink> = emptyList())
data class NavLink(val label: String, val url: String)
data class NavGroup(val label: String, val links: List<NavLink>)
data class Option(val label: String, val value: String, val group: String = "")
data class Filter(val key: String, val label: String, val options: List<Option>, val multiple: Boolean, val selected: Set<String> = emptySet(), val text: Boolean = false, val defaults: Set<String> = selected, val inputType: String = "text", val placeholder: String = "")
data class FilterForm(val action: String, val fields: List<Filter>, val hidden: Map<String, String>, val label: String = "", val contextUrl: String = action)
data class CatalogPage(val url: String, val entries: List<Entry>, val navigation: List<NavLink>, val next: String?, val pages: List<NavLink>, val form: FilterForm?, val detail: Entry? = null, val description: String = "", val forms: List<FilterForm> = listOfNotNull(form), val unmapped: List<String> = emptyList(), val groups: List<NavGroup> = emptyList(), val heading: String = "", val currentPage: Int = 1, val lastPage: Int? = null)
interface CatalogSource {
    val home: String
    fun search(query: String): String
    fun apply(form: FilterForm, selected: Map<String, Set<String>>): String
    suspend fun load(url: String): CatalogPage
}
