package com.yagay.yprojectjav

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yagay.yprojectjav.catalog.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BrowseState(val page: CatalogPage? = null, val loading: Boolean = false, val error: String? = null, val target: String = "", val favorites: List<Entry> = emptyList(), val history: List<Entry> = emptyList(), val columns: Int = 2, val diagnostics: List<String> = emptyList(), val canBack: Boolean = false)
class CatalogViewModel(app: Application) : AndroidViewModel(app) {
    private val source: CatalogSource = ProjectSource()
    private val store = Store(app)
    private val back = ArrayDeque<CatalogPage>()
    private var request: Job? = null
    private var failedAppend = false
    private val _state = MutableStateFlow(BrowseState(favorites = store.read("favorites"), history = store.read("history"), columns = store.columns()))
    val state = _state.asStateFlow()
    init { open(source.home, remember = false) }
    private fun log(message: String) { _state.value = _state.value.copy(diagnostics = (_state.value.diagnostics + message).takeLast(100)) }
    fun home() = open(source.home)
    fun search(query: String) = open(source.search(query))
    fun filter(form: FilterForm, values: Map<String, Set<String>>) = open(source.apply(form, values))
    fun next() { _state.value.page?.next?.let { open(it, append = true) } }
    fun retry() { val s = _state.value; open(s.target.ifBlank { source.home }, append = failedAppend, remember = false) }
    fun back() {
        if (back.isEmpty()) return
        request?.cancel()
        val page = back.removeLast()
        _state.value = _state.value.copy(page = page, loading = false, error = null, target = page.url, canBack = back.isNotEmpty())
    }
    fun open(url: String, append: Boolean = false, remember: Boolean = true) {
        if (!ProjectSource.isAllowed(url)) return
        val old = _state.value.page
        failedAppend = append
        request?.cancel()
        _state.value = _state.value.copy(loading = true, error = null, target = url)
        log("LOAD ${if (append) "next" else "page"}")
        request = viewModelScope.launch {
            try {
                var result = source.load(url)
                if (append && old != null) result = result.copy(entries = (old.entries + result.entries).distinctBy { it.url }, form = result.form ?: old.form, forms = result.forms.ifEmpty { old.forms }, navigation = (old.navigation + result.navigation).distinctBy { it.url })
                else if (remember && old != null && old.url != result.url) { back.addLast(old); if (back.size > 30) back.removeFirst() }
                val detail = result.detail
                val history = if (detail == null) _state.value.history else (listOf(detail) + _state.value.history).distinctBy { it.url }.take(200)
                if (detail != null) store.save("history", history)
                _state.value = _state.value.copy(page = result, loading = false, error = null, history = history, canBack = back.isNotEmpty())
                log("OK entries=${result.entries.size} forms=${result.forms.size} fields=${result.forms.sumOf { it.fields.size }} links=${result.navigation.size}")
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
    fun clearHistory() { store.save("history", emptyList()); _state.value = _state.value.copy(history = emptyList()) }
}
