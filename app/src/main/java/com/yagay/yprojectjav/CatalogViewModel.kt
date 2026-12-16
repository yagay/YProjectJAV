package com.yagay.yprojectjav

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yagay.yprojectjav.catalog.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CatalogViewModel(app: Application) : AndroidViewModel(app) {
    private val source = ProjectSource(java.io.File(app.cacheDir, "catalog-http"))
    private val store = Store(app)
    private val mirror = Y115Mirror(app)
    private val workMagnetIndex=WorkMagnetIndex(app)
    private val onlineLtx=OnlineLtxResolver(app)
    private val onlinePrefs=app.getSharedPreferences("online_ltx_settings",0)
    private val _onlineLtxEnabled=MutableStateFlow(onlinePrefs.getBoolean("enabled",false))
    val onlineLtxEnabled=_onlineLtxEnabled.asStateFlow()
    private val _onlineConcurrency=MutableStateFlow(onlinePrefs.getInt("concurrency",6).coerceIn(2,6))
    val onlineConcurrency=_onlineConcurrency.asStateFlow()
    private val _onlineRealtime=MutableStateFlow(onlinePrefs.getBoolean("realtime",true))
    val onlineRealtime=_onlineRealtime.asStateFlow()
    private var onlineOwner:Any?=null
    private var onlineEntries:List<Entry> = emptyList()
    private val fastJobs=linkedMapOf<String,Job>()
    private val slowJobs=linkedMapOf<String,Job>()
    private val fastMiss=linkedMapOf<String,Long>()
    private val slowAttempted=linkedMapOf<String,Long>()

    fun setOnlineLtxEnabled(enabled:Boolean){
        onlinePrefs.edit().putBoolean("enabled",enabled).apply()
        _onlineLtxEnabled.value=enabled
        if(!enabled)stopOnlineLtx() else pumpOnlineLtx()
    }
    fun setOnlineConcurrency(value:Int){
        val count=value.coerceIn(2,6)
        onlinePrefs.edit().putInt("concurrency",count).apply()
        _onlineConcurrency.value=count
        pumpOnlineLtx()
    }
    fun setOnlineRealtime(enabled:Boolean){
        onlinePrefs.edit().putBoolean("realtime",enabled).apply()
        _onlineRealtime.value=enabled
        if(!enabled)slowJobs.values.toList().forEach{it.cancel()}
        else pumpOnlineLtx()
    }

    /** UI only publishes visible priorities. In-flight requests survive ordinary scrolling. */
    fun submitOnlineLtx(owner:Any,entries:List<Entry>){
        if(!_onlineLtxEnabled.value)return
        onlineOwner=owner
        onlineEntries=entries.distinctBy{it.url}.take(12)
        pumpOnlineLtx()
    }
    fun releaseOnlineLtx(owner:Any){
        if(onlineOwner!==owner)return
        onlineOwner=null
        onlineEntries=emptyList()
    }
    private fun stopOnlineLtx(){
        onlineOwner=null
        onlineEntries=emptyList()
        (fastJobs.values+slowJobs.values).toList().forEach{it.cancel()}
    }
    private fun rememberAttempt(map:LinkedHashMap<String,Long>,hash:String){
        map[hash]=android.os.SystemClock.elapsedRealtime()
        while(map.size>512)map.remove(map.keys.first())
    }
    private fun recent(map:Map<String,Long>,hash:String,now:Long)=
        map[hash]?.let{now-it in 0 until 120_000L}==true

    /** Round-robin across works, not one entire work or batch at a time. Separate slow slots. */
    private fun pumpOnlineLtx(){
        if(!_onlineLtxEnabled.value||onlineEntries.isEmpty())return
        val now=android.os.SystemClock.elapsedRealtime()
        val rows=onlineEntries.filter{WorkMagnetPolicy.key(it.url)!=null}.filterNot{WorkMagnetPolicy.hasLtx(it,workLtxHashes.value,_y115.value.ltxHashes,workMagnetHashes.value)}
            .map{entry->entry to WorkMagnetPolicy.onlineLtxCandidates(entry,workMagnetHashes.value[WorkMagnetPolicy.key(entry.url)].orEmpty()).take(12)}
        val targets=linkedMapOf<String,MutableList<Entry>>()
        for(i in 0 until (rows.maxOfOrNull{it.second.size}?:0)){
            rows.forEach{(entry,hashes)->hashes.getOrNull(i)?.let{hash->targets.getOrPut(hash){mutableListOf()}.add(entry)}}
        }
        AppDiagnostics.changed("ltx.queue","visible","works" to onlineEntries.size,"hashes" to targets.size,"aiOnly" to true,"fast" to fastJobs.size,"slow" to slowJobs.size)
        for((hash,entries) in targets){
            if(hash in fastJobs||hash in slowJobs||onlineLtx.cached(hash)==false)continue
            val cached=onlineLtx.cached(hash)
            if(cached==true||!recent(fastMiss,hash,now)){
                if(fastJobs.size>=_onlineConcurrency.value)continue
                startOnlineLtx(hash,entries,false)
            }else if(_onlineRealtime.value&&slowJobs.size<2&&!onlineLtx.retryLater(hash)&&!recent(slowAttempted,hash,now)){
                startOnlineLtx(hash,entries,true)
            }
        }
    }
    private fun startOnlineLtx(hash:String,entries:List<Entry>,slow:Boolean){
        val active=if(slow)slowJobs else fastJobs
        val job=viewModelScope.launch(start=kotlinx.coroutines.CoroutineStart.LAZY){
            try{
                val hit=withContext(Dispatchers.IO){if(slow)onlineLtx.slow(hash) else onlineLtx.fast(hash)}
                if(hit==true){
                    val matching=(entries+onlineEntries.filter{entry->hash in WorkMagnetPolicy.onlineLtxCandidates(entry,workMagnetHashes.value[WorkMagnetPolicy.key(entry.url)].orEmpty())}).distinctBy{it.url}
                    withContext(Dispatchers.IO){workMagnetIndex.record(matching,setOf(hash))}
                }else if(slow){
                    rememberAttempt(slowAttempted,hash)
                }else if(hit==null){
                    rememberAttempt(fastMiss,hash)
                }
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){
                AppDiagnostics.error("ltx.queue_error",e)
                rememberAttempt(if(slow)slowAttempted else fastMiss,hash)
            }finally{
                if(active[hash]===coroutineContext[Job]){
                    active.remove(hash)
                    pumpOnlineLtx()
                }
            }
        }
        active[hash]=job
        job.start()
    }
    val ownershipHashes=workMagnetIndex.ownership
    val workMagnetHashes=workMagnetIndex.hashes
    val workLtxHashes=workMagnetIndex.ltxHashes
    private val _y115 = MutableStateFlow(mirror.initial())
    val y115 = _y115.asStateFlow()
    private var mirrorJob: Job? = null
    private var hasResumed = false
    private var mirrorObserverRegistered = false
    private var mirrorObserverJob:Job?=null
    private var appResumed=false
    private val mirrorObserver = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange:Boolean) {
            if(!appResumed)return
            mirrorObserverJob?.cancel()
            mirrorObserverJob=viewModelScope.launch { kotlinx.coroutines.delay(1000); if(appResumed)syncY115("provider_change") }
        }
    }
    private data class NavigationSnapshot(val page: CatalogPage, val root: String, val visited: Set<String>, val autoAppendBlocked: Boolean,val rootEntries:Set<String>)
    private val back = ArrayDeque<NavigationSnapshot>()
    private var request: Job? = null
    private var inspectionJob: Job? = null
    private var activeLoad: LoadIntent? = null
    private val visitedPages = mutableSetOf<String>()
    private var rootEntries=emptySet<String>()
    private val _state = MutableStateFlow(BrowseState(favorites = store.read("favorites"), history = store.read("history"), columns = store.columns(), searchHistory = store.searchHistory(), directory = store.directory(), autoPage = store.autoPage(), themeMode = store.themeMode(), dynamicColors = store.dynamicColors(),hideOwned115=store.hideOwned115()))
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
        AppDiagnostics.init(app)
        callbackRegistered = runCatching {
            connectivity?.let { it.registerDefaultNetworkCallback(connectionCallback); true } ?: false
        }.getOrDefault(false)
        updateConnection()
        mirrorObserverRegistered = runCatching { app.contentResolver.registerContentObserver(Y115Mirror.URI, false, mirrorObserver); true }.getOrDefault(false)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO){workMagnetIndex.load();workMagnetIndex.record(state.value.history+state.value.favorites,_y115.value.ltxHashes)}
        open(source.home, remember = false)
    }
    override fun onCleared() {
        if (callbackRegistered) runCatching { connectivity?.unregisterNetworkCallback(connectionCallback) }
        if (mirrorObserverRegistered) runCatching { getApplication<Application>().contentResolver.unregisterContentObserver(mirrorObserver) }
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
        AppDiagnostics.event("catalog.refresh")
        if(_y115.value.refresh) syncY115("refresh")
        val s = _state.value
        open(refreshAddress(s.browseRoot, s.page?.url, s.target, source.home), remember = false, refresh = true)
    }
    fun onAppPaused(){appResumed=false;mirrorObserverJob?.cancel();stopOnlineLtx()}
    fun onAppResumed(){
        appResumed=true
        val s=_y115.value
        if((!hasResumed&&s.startup)||(hasResumed&&s.resume))syncY115(if(hasResumed)"resume" else "startup")
        hasResumed=true
    }
    private var pendingMirrorSync=false
    fun syncY115(){syncY115("manual")}
    private fun syncY115(trigger:String){
        AppDiagnostics.event("mirror.request","trigger" to trigger,"enabled" to _y115.value.enabled)
        if(!_y115.value.enabled)return
        if(mirrorJob?.isActive==true){pendingMirrorSync=true;AppDiagnostics.event("mirror.coalesced");return}
        mirrorJob=viewModelScope.launch{
            do{
                pendingMirrorSync=false
                val before=_y115.value
                val started=android.os.SystemClock.elapsedRealtime()
                _y115.value=before.copy(syncing=true)
                AppDiagnostics.event("mirror.start","cached" to before.snapshot.entries.size,"saved" to before.includeSaved,"played" to before.includePlayed)
                val result=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){mirror.synchronize(before)}
                val latest=_y115.value
                _y115.value=result.copy(enabled=latest.enabled,startup=latest.startup,refresh=latest.refresh,resume=latest.resume,
                    includeSaved=latest.includeSaved,includePlayed=latest.includePlayed,live=result.live&&latest.enabled)
                val visible=_state.value
                val entries=visible.page?.entries.orEmpty()+listOfNotNull(visible.page?.detail)+visible.history+visible.favorites
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
                    workMagnetIndex.record(entries,result.ltxHashes)
                    AppDiagnostics.event("mirror.finish","historySupported" to result.historySupported,"history" to result.historyCount(),"live" to result.live,"total" to result.snapshot.entries.size,"temp" to result.count("temp"),"played" to result.count("played"),"saved" to result.count("saved"),"ms" to (android.os.SystemClock.elapsedRealtime()-started))
                }
            }while(pendingMirrorSync&&_y115.value.enabled)
        }
    }
    fun y115Preference(key:String,value:Boolean){
        mirror.preference(key,value)
        val s=_y115.value
        _y115.value=when(key){
            "enabled"->s.copy(enabled=value,live=s.live&&value,message=if(value)"等待同步" else "联动已关闭")
            "startup"->s.copy(startup=value)
            "refresh"->s.copy(refresh=value)
            "resume"->s.copy(resume=value)
            "includeSaved"->s.copy(includeSaved=value)
            "includePlayed"->s.copy(includePlayed=value)
            else->s
        }
        AppDiagnostics.event("mirror.preference","key" to key,"value" to value)
        if(key=="enabled"&&value)syncY115("enable")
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
        rootEntries=snapshot.rootEntries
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
        AppDiagnostics.event("catalog.load","append" to append,"refresh" to refresh,"id" to AppDiagnostics.id(url))
        request = viewModelScope.launch {
            try {
                var result = source.loadPage(url, refresh)
                coroutineContext.ensureActive()
                val priorVisited = visitedPages.toSet()
                val priorRootEntries=rootEntries
                val freshRootEntries=result.entries.map{it.url}.toSet()
                val sameRootRefresh=refresh&&!append&&!remember&&old!=null&&url==_state.value.browseRoot&&result.url==url
                val preserveTail=sameRootRefresh&&old!=null&&old.detail==null&&result.detail==null&&old.entries.any{it.url !in priorRootEntries}&&priorRootEntries.isNotEmpty()
                if (append && old != null) check(sameListing(old.url, result.url)) { "Pagination redirected to a different listing" }
                val nextVisited=visitedAfterLoad(priorVisited,url,result.url,append,preserveTail)
                val previousSnapshot=if(old!=null&&pushNavigationHistory(remember,append,old.url,result.url)){
                    NavigationSnapshot(old,_state.value.browseRoot.ifBlank{old.url},priorVisited,
                        _state.value.autoAppendBlocked,priorRootEntries)
                }else null
                var noProgress = false
                if(preserveTail&&old!=null){
                    result=retainLoadedTail(result,old,priorRootEntries)
                    noProgress=_state.value.autoAppendBlocked
                    AppDiagnostics.event("catalog.refresh_retained","entries" to result.entries.size)
                }
                if (append && old != null) {
                    noProgress = !hasNewCatalogueItems(old, result)
                    val links = (old.navigation + result.navigation).distinctBy { it.url }
                    result = result.copy(entries = (old.entries + result.entries).distinctBy { it.url }, form = result.form ?: old.form, forms = result.forms.ifEmpty { old.forms }, navigation = links, groups = links.groupBy { ProjectSource.groupOf(it.url) ?: "其他" }.map { (label, group) -> NavGroup(label, group) }, unmapped = (old.unmapped + result.unmapped).distinct(), popularTags = result.popularTags.ifEmpty { old.popularTags }, resultCount = result.resultCount.ifBlank { old.resultCount }, featured = old.featured, linkFilters = result.linkFilters.ifEmpty { old.linkFilters }, controlDiagnostics = (old.controlDiagnostics + result.controlDiagnostics).distinct(), next = result.next?.takeUnless { it in nextVisited })
                }
                val detail = result.detail?.let { loaded ->
                    val previous = old?.entries?.firstOrNull { it.url == loaded.url }?.magnets.orEmpty()
                    val merged = WorkMagnetPolicy.mergeMagnetRows(loaded.magnets, previous)
                    loaded.copy(magnets = merged).withFallbackMetadata(old?.entries?.firstOrNull { it.url == loaded.url } ?: _state.value.favorites.firstOrNull { it.url == loaded.url })
                }
                if (detail != null) result = result.copy(detail = detail)
                // Keep explicit qualifying row-to-hash associations, including currently unowned hashes.
                val observedEntries=result.entries+listOfNotNull(detail)+listOfNotNull(old?.entries?.firstOrNull{it.url==detail?.url})
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){workMagnetIndex.record(observedEntries,_y115.value.ltxHashes)}
                coroutineContext.ensureActive()
                val qualifiedRows=observedEntries.sumOf { entry -> entry.magnets.count { WorkMagnetPolicy.isQualifiedVariant(it.variant) } }
                val ownedQualifiedRows=observedEntries.sumOf { entry -> entry.magnets.count { WorkMagnetPolicy.rowStatus(it,_y115.value).qualifiedOwned } }
                log("COVER_BADGES qualified=$qualifiedRows ownedQualified=$ownedQualifiedRows cachedWorks=${workMagnetHashes.value.size}")
                AppDiagnostics.event("catalog.parsed","entries" to result.entries.size,"detail" to (detail!=null),"rows" to observedEntries.sumOf{it.magnets.size},"qualified" to qualifiedRows,"ownedQualified" to ownedQualifiedRows,"cachedWorks" to workMagnetHashes.value.size)
                detail?.let{WorkMagnetPolicy.logEntry(it,workMagnetHashes.value,_y115.value,"detail",workLtxHashes.value,ownershipHashes.value) }
                val history = if (detail == null) _state.value.history else (listOf(detail) + _state.value.history).distinctBy { it.url }.take(200)
                if (detail != null) store.save("history", history)
                val favorites = if (detail != null && _state.value.favorites.any { it.url == detail.url }) _state.value.favorites.map { if (it.url == detail.url) detail else it } else _state.value.favorites
                if (favorites != _state.value.favorites) store.save("favorites", favorites)
                val discoveredDirectory=directoryLinks(result.navigation + result.entries.flatMap { it.related } + result.detail?.related.orEmpty() + _state.value.directory).take(3000)
                store.saveDirectory(discoveredDirectory)
                // Do not commit visited pages or back history until all suspendable work succeeds.
                coroutineContext.ensureActive()
                visitedPages.clear()
                visitedPages.addAll(nextVisited)
                previousSnapshot?.let { back.addLast(it); if(back.size>30)back.removeFirst() }
                if(!append)rootEntries=freshRootEntries
                _state.value = _state.value.copy(page = result, target = result.url, pendingNavigation = false, loading = false, appendLoading = false, autoAppendBlocked = noProgress, error = null, history = history, favorites = favorites, canBack = back.isNotEmpty(), browseRoot = if (append) _state.value.browseRoot else result.url, directory = discoveredDirectory)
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
                AppDiagnostics.event("catalog.error","kind" to failure.kind.name,"error" to e.javaClass.simpleName)
            }
        }
    }
    fun toggle(entry: Entry) {
        val current = _state.value.favorites
        val updated = if (current.any { it.url == entry.url }) current.filterNot { it.url == entry.url } else listOf(entry) + current
        store.save("favorites", updated)
        _state.value = _state.value.copy(favorites = updated)
    }
    fun dynamicColors(value:Boolean) { store.dynamicColors(value); _state.value = _state.value.copy(dynamicColors=value) }
    fun themeMode(value: Int) { val mode = value.coerceIn(0, 2); store.themeMode(mode); _state.value = _state.value.copy(themeMode = mode) }
    fun columns(value: Int) { store.columns(value); _state.value = _state.value.copy(columns = value) }
    fun hideOwned115(value:Boolean){store.hideOwned115(value);_state.value=_state.value.copy(hideOwned115=value)}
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
