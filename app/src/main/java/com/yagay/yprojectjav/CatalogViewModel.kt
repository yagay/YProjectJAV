package com.yagay.yprojectjav

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yagay.yprojectjav.catalog.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BrowseState(val page: CatalogPage? = null, val loading: Boolean = false, val error: String? = null, val target: String = "", val favorites: List<Entry> = emptyList(), val history: List<Entry> = emptyList(), val columns: Int = 2, val diagnostics: List<String> = emptyList(), val canBack: Boolean = false, val directory: List<NavLink> = emptyList(), val browseRoot: String = "", val searchHistory: List<String> = emptyList(), val autoPage: Boolean = true, val appendLoading: Boolean = false, val autoAppendBlocked: Boolean = false, val themeMode: Int = 0, val scriptLoading: Boolean = false, val scriptReport: String = "", val pendingNavigation: Boolean = false, val cacheClearing: Boolean = false, val cacheMessage: String? = null, val networkValidated: Boolean? = null)
class CatalogViewModel(app: Application) : AndroidViewModel(app) {
    private val source = ProjectSource(java.io.File(app.cacheDir, "catalog-http"))
    private val store = Store(app)
    private data class NavigationSnapshot(val page: CatalogPage, val root: String, val visited: Set<String>, val autoAppendBlocked: Boolean)
    private val back = ArrayDeque<NavigationSnapshot>()
    private var request: Job? = null
    private var inspectionJob: Job? = null
    private var activeLoad: LoadIntent? = null
    private val visitedPages = mutableSetOf<String>()
    private val _state = MutableStateFlow(BrowseState(favorites = store.read("favorites"), history = store.read("history"), columns = store.columns(), searchHistory = store.searchHistory(), directory = store.directory(), autoPage = store.autoPage(), themeMode = store.themeMode()))
    val state = _state.asStateFlow()
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private var callbackRegistered = false
    private fun updateConnection() {
        viewModelScope.launch {
            val validated = runCatching {
                connectivity?.let { manager ->
                    manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
                        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
                }
            }.getOrNull()
            _state.value = _state.value.copy(networkValidated = validated)
        }
    }
    private val connectionCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { updateConnection() }
        override fun onLost(network: Network) { updateConnection() }
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) { updateConnection() }
    }
    init {
        callbackRegistered = runCatching {
            connectivity?.let { it.registerDefaultNetworkCallback(connectionCallback); true } ?: false
        }.getOrDefault(false)
        updateConnection()
        open(source.home, remember = false)
    }
    override fun onCleared() {
        if (callbackRegistered) runCatching { connectivity?.unregisterNetworkCallback(connectionCallback) }
        super.onCleared()
    }
    private fun log(message: String) { _state.value = _state.value.copy(diagnostics = (_state.value.diagnostics + message).takeLast(100)) }
    fun inspectScripts() {
        val page = _state.value.page ?: return
        if (_state.value.scriptLoading || _state.value.cacheClearing) return
        inspectionJob?.cancel()
        _state.value = _state.value.copy(scriptLoading = true, scriptReport = "")
        inspectionJob = viewModelScope.launch {
            try {
                val report = source.inspectScripts(page)
                coroutineContext.ensureActive()
                _state.value = _state.value.copy(scriptLoading = false, scriptReport = report)
                log("SCRIPT inspection completed")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                coroutineContext.ensureActive()
                _state.value = _state.value.copy(scriptLoading = false, scriptReport = "Script inspection failed: " + e.javaClass.simpleName)
            }
        }
    }
    fun cancelScriptInspection() {
        inspectionJob?.cancel()
        _state.value = _state.value.copy(scriptLoading = false, scriptReport = "")
    }
    fun home() = open(source.home)
    fun ranking() = open(_state.value.page?.navigation?.firstOrNull { ProjectSource.groupOf(it.url) == "排行榜" && pageNumber(it.url) == null }?.url ?: "https://projectjav.com/mostviewed")
    fun jump(page: Int) { _state.value.page?.jumpAddress(page)?.let { open(it) } }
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
    fun refresh() {
        val s = _state.value
        open(refreshAddress(s.browseRoot, s.page?.url, s.target, source.home), remember = false, refresh = true)
    }
    fun retry() {
        val s = _state.value
        if (s.error == null) { refresh(); return }
        val load = activeLoad?.forRetry() ?: return
        open(load.url, append = load.append, remember = load.remember, refresh = load.refresh)
    }
    fun back() {
        val current = _state.value
        if (current.pendingNavigation && current.page != null) {
            request?.cancel()
            cancelScriptInspection()
            activeLoad = null
            _state.value = _state.value.copy(loading = false, appendLoading = false, error = null,
                target = current.page.url, pendingNavigation = false, canBack = back.isNotEmpty())
            return
        }
        if (back.isEmpty()) return
        request?.cancel()
        cancelScriptInspection()
        val snapshot = back.removeLast()
        val page = snapshot.page
        activeLoad = null
        visitedPages.clear()
        visitedPages.addAll(snapshot.visited)
        _state.value = _state.value.copy(page = page, loading = false, error = null, target = page.url, browseRoot = snapshot.root, canBack = back.isNotEmpty(), appendLoading = false, autoAppendBlocked = snapshot.autoAppendBlocked, pendingNavigation = false)
    }
    fun open(url: String, append: Boolean = false, remember: Boolean = true, refresh: Boolean = false) {
        if (!ProjectSource.isAllowed(url)) return
        if (_state.value.cacheClearing) return
        val old = _state.value.page
        if (isDuplicateLoad(_state.value.loading, _state.value.target, url)) return
        if (!refresh && !append && !_state.value.loading && _state.value.error == null && old?.url == url) return
        if (append && (_state.value.loading || url in visitedPages || old == null || !sameListing(old.url, url))) return
        if (!append) cancelScriptInspection()
        activeLoad = LoadIntent(url, append, remember, refresh)
        request?.cancel()
        val pending = shouldCancelNavigation(old?.url, url, append, remember)
        _state.value = _state.value.copy(loading = true, error = null, target = url, appendLoading = append, pendingNavigation = pending, canBack = back.isNotEmpty() || pending)
        log("LOAD ${if (append) "next" else "page"}")
        request = viewModelScope.launch {
            try {
                var result = source.loadPage(url, refresh)
                coroutineContext.ensureActive()
                val priorVisited = visitedPages.toSet()
                if (append && old != null) check(sameListing(old.url, result.url)) { "Pagination redirected to a different listing" }
                if (!append) visitedPages.clear()
                visitedPages.add(url)
                visitedPages.add(result.url)
                var noProgress = false
                if (append && old != null) {
                    noProgress = !hasNewCatalogueItems(old, result)
                    val links = (old.navigation + result.navigation).distinctBy { it.url }
                    result = result.copy(entries = (old.entries + result.entries).distinctBy { it.url }, form = result.form ?: old.form, forms = result.forms.ifEmpty { old.forms }, navigation = links, groups = links.groupBy { ProjectSource.groupOf(it.url) ?: "其他" }.map { (label, group) -> NavGroup(label, group) }, unmapped = (old.unmapped + result.unmapped).distinct(), popularTags = result.popularTags.ifEmpty { old.popularTags }, resultCount = result.resultCount.ifBlank { old.resultCount }, featured = old.featured, linkFilters = result.linkFilters.ifEmpty { old.linkFilters }, controlDiagnostics = (old.controlDiagnostics + result.controlDiagnostics).distinct(), next = result.next?.takeUnless { it in visitedPages })
                }
                else if (remember && old != null && old.url != result.url) { back.addLast(NavigationSnapshot(old, _state.value.browseRoot.ifBlank { old.url }, priorVisited, _state.value.autoAppendBlocked)); if (back.size > 30) back.removeFirst() }
                val detail = result.detail?.let { loaded ->
                    val previous = old?.entries?.firstOrNull { it.url == loaded.url }?.magnets.orEmpty()
                    val merged = (loaded.magnets + previous).distinctBy { it.identity }
                    loaded.copy(magnets = merged).withFallbackMetadata(old?.entries?.firstOrNull { it.url == loaded.url } ?: _state.value.favorites.firstOrNull { it.url == loaded.url })
                }
                if (detail != null) result = result.copy(detail = detail)
                val history = if (detail == null) _state.value.history else (listOf(detail) + _state.value.history).distinctBy { it.url }.take(200)
                if (detail != null) store.save("history", history)
                val favorites = if (detail != null && _state.value.favorites.any { it.url == detail.url }) _state.value.favorites.map { if (it.url == detail.url) detail else it } else _state.value.favorites
                if (favorites != _state.value.favorites) store.save("favorites", favorites)
                _state.value = _state.value.copy(page = result, target = result.url, pendingNavigation = false, loading = false, appendLoading = false, autoAppendBlocked = noProgress, error = null, history = history, favorites = favorites, canBack = back.isNotEmpty(), browseRoot = if (append) _state.value.browseRoot else result.url, directory = directoryLinks(result.navigation + result.entries.flatMap { it.related } + result.detail?.related.orEmpty() + _state.value.directory).take(3000))
                store.saveDirectory(_state.value.directory)
                log("OK entries=${result.entries.size} forms=${result.forms.size} fields=${result.forms.sumOf { it.fields.size }} links=${result.navigation.size} magnets=${result.detail?.magnets?.size ?: result.entries.sumOf { it.magnets.size }}")
                if (result.unmapped.isNotEmpty()) log("UNMAPPED: ${result.unmapped.joinToString(", ")}")
                if (result.controlDiagnostics.isNotEmpty()) result.controlDiagnostics.forEach { log("CONTROL ${it.kind}: ${it.label} — ${it.reason}") }
                log("COVERAGE linkFilters=${result.linkFilters.size} rankingLinks=${result.navigation.count { ProjectSource.groupOf(it.url) == "排行榜" }}")
                if (noProgress) log("PAGINATION no new records; automatic loading paused")
                activeLoad = null
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                coroutineContext.ensureActive()
                val failure = networkFailure(e)
                _state.value = _state.value.copy(loading = false, appendLoading = false, error = failure.message)
                log("ERROR " + failure.kind.name + " " + e.javaClass.simpleName)
            }
        }
    }
    fun toggle(entry: Entry) {
        val current = _state.value.favorites
        val updated = if (current.any { it.url == entry.url }) current.filterNot { it.url == entry.url } else listOf(entry) + current
        store.save("favorites", updated)
        _state.value = _state.value.copy(favorites = updated)
    }
    fun themeMode(value: Int) { val mode = value.coerceIn(0, 2); store.themeMode(mode); _state.value = _state.value.copy(themeMode = mode) }
    fun columns(value: Int) { store.columns(value); _state.value = _state.value.copy(columns = value) }
    fun autoPage(value: Boolean) { store.autoPage(value); _state.value = _state.value.copy(autoPage = value) }
    fun clearCache() {
        if (_state.value.cacheClearing || _state.value.loading || _state.value.scriptLoading) return
        _state.value = _state.value.copy(cacheClearing = true, cacheMessage = null)
        viewModelScope.launch {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { source.clearCache() }
                _state.value = _state.value.copy(cacheMessage = "网络缓存已清除")
                log("CACHE cleared")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(cacheMessage = "清除网络缓存失败，请重试")
                log("CACHE error " + e.javaClass.simpleName)
            } finally {
                _state.value = _state.value.copy(cacheClearing = false)
            }
        }
    }
    fun clearDirectory() { store.saveDirectory(emptyList()); _state.value = _state.value.copy(directory = emptyList()) }
    fun clearHistory() { store.save("history", emptyList()); _state.value = _state.value.copy(history = emptyList()) }
}
