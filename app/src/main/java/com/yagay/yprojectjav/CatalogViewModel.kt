package com.yagay.yprojectjav

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yagay.yprojectjav.catalog.*
import kotlinx.coroutines.Job
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BrowseState(val page: CatalogPage? = null, val loading: Boolean = false, val error: String? = null, val target: String = "", val favorites: List<Entry> = emptyList(), val history: List<Entry> = emptyList(), val columns: Int = 2, val diagnostics: List<String> = emptyList(), val canBack: Boolean = false, val directory: List<NavLink> = emptyList(), val browseRoot: String = "", val searchHistory: List<String> = emptyList(), val autoPage: Boolean = true)
class CatalogViewModel(app: Application) : AndroidViewModel(app) {
    private val source = ProjectSource(java.io.File(app.cacheDir, "catalog-http"))
    private val store = Store(app)
    private data class NavigationSnapshot(val page: CatalogPage, val root: String, val visited: Set<String>)
    private val back = ArrayDeque<NavigationSnapshot>()
    private var request: Job? = null
    private var failedAppend = false
    private var pendingRemember = false
    private val visitedPages = mutableSetOf<String>()
    private val _state = MutableStateFlow(BrowseState(favorites = store.read("favorites"), history = store.read("history"), columns = store.columns(), searchHistory = store.searchHistory(), directory = store.directory(), autoPage = store.autoPage()))
    val state = _state.asStateFlow()
    init { open(source.home, remember = false) }
    private fun log(message: String) { _state.value = _state.value.copy(diagnostics = (_state.value.diagnostics + message).takeLast(100)) }
    fun home() = open(source.home)
    fun ranking() = open("https://projectjav.com/mostviewed")
    fun jump(page: Int) { val current = _state.value.page ?: return; current.pages.firstOrNull { it.label.trim().toIntOrNull() == page }?.let { open(it.url); return }; if (current.lastPage != null && page in 1..current.lastPage && current.url.startsWith(source.home) && current.pages.any { it.url.contains("page=") }) { val url = current.url.toHttpUrl().newBuilder().setQueryParameter("page", page.toString()).build().toString(); open(url) } }
    fun search(query: String) {
        val value = query.trim()
        if (value.isNotBlank()) {
            val history = (listOf(value) + _state.value.searchHistory).distinct().take(30)
            store.saveSearchHistory(history)
            _state.value = _state.value.copy(searchHistory = history)
        }
        open(source.searchWithin(_state.value.page?.url, value))
    }
    fun clearSearchHistory() { store.saveSearchHistory(emptyList()); _state.value = _state.value.copy(searchHistory = emptyList()) }
    fun filter(form: FilterForm, values: Map<String, Set<String>>) = open(source.apply(form, values))
    fun next() { _state.value.page?.next?.let { open(it, append = true) } }
    fun retry() { val s = _state.value; open(if (s.error == null) s.browseRoot.ifBlank { s.target.ifBlank { source.home } } else s.target.ifBlank { source.home }, append = s.error != null && failedAppend, remember = s.error != null && pendingRemember, refresh = true) }
    fun back() {
        if (back.isEmpty()) return
        request?.cancel()
        val snapshot = back.removeLast()
        val page = snapshot.page
        failedAppend = false
        visitedPages.clear()
        visitedPages.addAll(snapshot.visited)
        _state.value = _state.value.copy(page = page, loading = false, error = null, target = page.url, browseRoot = snapshot.root, canBack = back.isNotEmpty())
    }
    fun open(url: String, append: Boolean = false, remember: Boolean = true, refresh: Boolean = false) {
        if (!ProjectSource.isAllowed(url)) return
        val old = _state.value.page
        if (append && (_state.value.loading || url in visitedPages)) return
        failedAppend = append
        pendingRemember = remember
        request?.cancel()
        _state.value = _state.value.copy(loading = true, error = null, target = url)
        log("LOAD ${if (append) "next" else "page"}")
        request = viewModelScope.launch {
            try {
                var result = source.loadPage(url, refresh)
                val priorVisited = visitedPages.toSet()
                if (!append) visitedPages.clear()
                visitedPages.add(url)
                visitedPages.add(result.url)
                if (append && old != null) {
                    val links = (old.navigation + result.navigation).distinctBy { it.url }
                    result = result.copy(entries = (old.entries + result.entries).distinctBy { it.url }, form = result.form ?: old.form, forms = result.forms.ifEmpty { old.forms }, navigation = links, groups = links.groupBy { ProjectSource.groupOf(it.url) ?: "其他" }.map { (label, group) -> NavGroup(label, group) }, unmapped = (old.unmapped + result.unmapped).distinct(), popularTags = result.popularTags.ifEmpty { old.popularTags }, next = result.next?.takeUnless { it in visitedPages })
                }
                else if (remember && old != null && old.url != result.url) { back.addLast(NavigationSnapshot(old, _state.value.browseRoot.ifBlank { old.url }, priorVisited)); if (back.size > 30) back.removeFirst() }
                val detail = result.detail?.let { loaded ->
                    val previous = old?.entries?.firstOrNull { it.url == loaded.url }?.magnets.orEmpty()
                    val merged = (loaded.magnets + previous).distinctBy { it.identity }
                    loaded.copy(magnets = merged)
                }
                if (detail != null) result = result.copy(detail = detail)
                val history = if (detail == null) _state.value.history else (listOf(detail) + _state.value.history).distinctBy { it.url }.take(200)
                if (detail != null) store.save("history", history)
                val favorites = if (detail != null && _state.value.favorites.any { it.url == detail.url }) _state.value.favorites.map { if (it.url == detail.url) detail else it } else _state.value.favorites
                if (favorites != _state.value.favorites) store.save("favorites", favorites)
                _state.value = _state.value.copy(page = result, loading = false, error = null, history = history, favorites = favorites, canBack = back.isNotEmpty(), browseRoot = if (append) _state.value.browseRoot else result.url, directory = (_state.value.directory + result.navigation).distinctBy { it.url }.take(3000))
                store.saveDirectory(_state.value.directory)
                log("OK entries=${result.entries.size} forms=${result.forms.size} fields=${result.forms.sumOf { it.fields.size }} links=${result.navigation.size} magnets=${result.detail?.magnets?.size ?: result.entries.sumOf { it.magnets.size }}")
                if (result.unmapped.isNotEmpty()) log("UNMAPPED: ${result.unmapped.joinToString(", ")}")
                failedAppend = false
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, error = e.message ?: "Load failed")
                log("ERROR ${e.javaClass.simpleName}")
            }
        }
    }
    fun toggle(entry: Entry) {
        val current = _state.value.favorites
        val updated = if (current.any { it.url == entry.url }) current.filterNot { it.url == entry.url } else listOf(entry) + current
        store.save("favorites", updated)
        _state.value = _state.value.copy(favorites = updated)
    }
    fun columns(value: Int) { store.columns(value); _state.value = _state.value.copy(columns = value) }
    fun autoPage(value: Boolean) { store.autoPage(value); _state.value = _state.value.copy(autoPage = value) }
    fun clearCache() { viewModelScope.launch { try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { source.clearCache() }; log("CACHE cleared") } catch (e: Exception) { log("CACHE error ${e.javaClass.simpleName}") } } }
    fun clearDirectory() { store.saveDirectory(emptyList()); _state.value = _state.value.copy(directory = emptyList()) }
    fun clearHistory() { store.save("history", emptyList()); _state.value = _state.value.copy(history = emptyList()) }
}
