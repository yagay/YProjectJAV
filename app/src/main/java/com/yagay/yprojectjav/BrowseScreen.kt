package com.yagay.yprojectjav

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yagay.yprojectjav.catalog.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowseApp(vm: CatalogViewModel = viewModel(),popupMinimized:Boolean=false,restorePopup:()->Unit={}) {
    val state by vm.state.collectAsStateWithLifecycle()
    val page = state.page
    val exportReport = rememberReportExporter()
    val navigation = rememberAppNavigationState()
    var tab by navigation.tab
    var query by rememberSaveable { mutableStateOf("") }
    var dialog by navigation.dialog
    var formIndex by rememberSaveable { mutableIntStateOf(0) }
    var directoryQuery by rememberSaveable { mutableStateOf("") }
    var jumpText by rememberSaveable { mutableStateOf("") }
    var linkFilterKind by rememberSaveable { mutableStateOf("") }
    var personalPage by navigation.profile
    var popularExpanded by rememberSaveable { mutableStateOf(true) }
    val ranking = page?.isRanking() == true
    val detailOpen = page?.detail != null
    val forms = remember(page?.forms) { page?.filterPanels().orEmpty() }
    val remoteLtx by vm.onlineLtxEnabled.collectAsStateWithLifecycle()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val detailOnlineOwner=remember{Any()}
    LaunchedEffect(remoteLtx,tab,page?.detail,lifecycle){
        val detail=page?.detail
        if(remoteLtx&&tab==AppTab.BROWSE&&detail!=null)lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            try{
                vm.submitOnlineLtx(detailOnlineOwner,listOf(detail))
                awaitCancellation()
            }finally{vm.releaseOnlineLtx(detailOnlineOwner)}
        }
    }
    LaunchedEffect(state.browseRoot) {
        val address = runCatching { java.net.URI(state.browseRoot) }.getOrNull()
        query = address?.rawQuery?.split("&")?.firstOrNull { it.substringBefore("=") == "searchTerm" }?.substringAfter("=", "")?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.orEmpty()
    }
    val scrollStates = rememberSavedPageState()
    val visibleDialog = availableDialog(
        dialog,
        hasPage = page != null,
        hasForms = forms.isNotEmpty(),
        hasSort = page?.sortControl() != null,
        hasLinkGroup = page?.linkFilters?.any { it.kind.name == linkFilterKind } == true
    )
    LaunchedEffect(dialog, visibleDialog) {
        if (dialog != visibleDialog) dialog = visibleDialog
    }
    val focus = LocalFocusManager.current
    val back = backDestination(tab, personalPage, visibleDialog, state.canBack)
    fun goBack() {
        when (back) {
            BackDestination.CLOSE_DIALOG -> dialog = AppDialog.NONE
            BackDestination.PROFILE_HOME -> personalPage = ProfilePage.HOME
            BackDestination.BROWSE -> tab = AppTab.BROWSE
            BackDestination.PAGE_BACK -> vm.back()
            BackDestination.NONE -> Unit
        }
    }
    BackHandler(back != BackDestination.NONE) { goBack() }
    AppShell(
        tab = tab,
        title = when {
            tab == AppTab.PROFILE -> personalPage.title
            tab != AppTab.BROWSE -> tab.label
            detailOpen -> "作品详情"
            ranking -> "排行榜"
            else -> "YProjectJAV"
        },
        showNavigation = !detailOpen || tab != AppTab.BROWSE,
        canBack = tab == AppTab.BROWSE && state.canBack || tab == AppTab.PROFILE && personalPage != ProfilePage.HOME,
        menuOpen = visibleDialog == AppDialog.MENU,
        onBack = { goBack() },
        onMenu = { dialog = if (it) AppDialog.MENU else AppDialog.NONE },
        onTab = navigation::select,
        onHome = { dialog = AppDialog.NONE; vm.home() },
        onRefresh = { dialog = AppDialog.NONE; vm.refresh() },
        onCoverage = { dialog = AppDialog.COVERAGE }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if(popupMinimized){
                Surface(color=MaterialTheme.colorScheme.secondaryContainer,modifier=Modifier.fillMaxWidth().clickable(onClick=restorePopup)){
                    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                        Text("115 · 磁力窗口已折叠",Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
                        TextButton(onClick=restorePopup){Text("展开")}
                    }
                }
            }
            when (tab) {
                AppTab.BROWSE -> {
                    val mirror=LocalY115Mirror.current
                    val known=LocalOwnershipHashes.current
                    val header: @Composable () -> Unit = {
                        Column(Modifier.fillMaxWidth()) {
                    if (!detailOpen && !ranking) {
                        page?.featured?.let { feature ->
                            ListItem(headlineContent = { Text(feature.label) }, overlineContent = { Text("网站推荐") }, trailingContent = { Text("›") }, modifier = Modifier.clickable { vm.open(feature.url) })
                            HorizontalDivider()
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(page?.heading.orEmpty().ifBlank { "作品目录" }, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { vm.ranking() }) { Text("排行榜 ›") }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(query, { query = it }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); vm.search(query) }), placeholder = { Text("标题、演员或编号") }, trailingIcon = { IconButton(onClick = { focus.clearFocus(); vm.search(query) }) { Icon(Icons.Default.Search, contentDescription = "搜索") } })
                            TextButton(onClick = { dialog = AppDialog.HISTORY }) { Text("历史") }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val sort = page?.sortControl()
                            val sortLabel = sort?.second?.let { field -> field.options.firstOrNull { it.value in field.selected }?.label }.orEmpty()
                            OutlinedButton(onClick = { if (forms.isEmpty()) dialog = AppDialog.COVERAGE else { formIndex = 0; dialog = AppDialog.FILTER } }, enabled = page != null) { Text("筛选") }
                            OutlinedButton(onClick = { if (sort != null) dialog = AppDialog.SORT else run { linkFilterKind = FilterKind.SORT.name; dialog = AppDialog.LINK_FILTER } }, enabled = sort != null || page?.linkFilter(FilterKind.SORT) != null, modifier = Modifier.weight(1f)) { Text(if (sortLabel.isBlank()) "排序" else "排序 · " + sortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                        val extraLinkFilters = page?.linkFilters.orEmpty().filter { group -> group.kind != FilterKind.SORT && forms.none { form -> form.fields.any { it.kind() == group.kind } } }
                        if (extraLinkFilters.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            extraLinkFilters.forEach { group -> AssistChip(onClick = { linkFilterKind = group.kind.name; dialog = AppDialog.LINK_FILTER }, label = { Text(group.kind.display) }) }
                        }
                        FilterChip(selected=state.hideOwned115,enabled=mirror.enabled,onClick={vm.hideOwned115(!state.hideOwned115)},label={Text("隐藏115已有")},modifier=Modifier.padding(horizontal=12.dp))
                        val confirmedTags = page?.popularTags.orEmpty()
                        val shortcuts = confirmedTags.ifEmpty { page?.navigation.orEmpty().filter { ProjectSource.groupOf(it.url) == "标签与分类" }.distinctBy { it.url }.take(10) }
                        if (shortcuts.isNotEmpty()) {
                            TextButton(onClick = { popularExpanded = !popularExpanded }, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text((if (confirmedTags.isEmpty()) "分类快捷入口" else "热门标签") + if (popularExpanded) "  ▴" else "  ▾")
                            }
                            if (popularExpanded) FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                shortcuts.forEach { link -> AssistChip(onClick = { vm.open(link.url) }, label = { Text(link.label) }) }
                            }
                        }
                        if (page != null) {
                            val selected = forms.flatMap { it.fields }.distinctBy { it.key }.filter { f -> f.active() && f.kind() != FilterKind.SORT }
                            if (selected.isNotEmpty()) {
                                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(selected) { field ->
                                        val display = if (field.text) field.selected.firstOrNull().orEmpty() else field.options.filter { it.value in field.selected }.joinToString(", ") { it.label }
                                        AssistChip(onClick = { formIndex = forms.indexOfFirst { form -> form.fields.any { it.key == field.key } }.coerceAtLeast(0); dialog = AppDialog.FILTER }, label = { Text(field.displayLabel() + ": " + display, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                                    }
                                }
                            }
                        }
                    }
                    if (ranking) {
                        FilterChip(selected=state.hideOwned115,enabled=mirror.enabled,onClick={vm.hideOwned115(!state.hideOwned115)},label={Text("隐藏115已有")},modifier=Modifier.padding(horizontal=12.dp))
                        val times = page?.navigation.orEmpty().filter { ProjectSource.groupOf(it.url) == "排行榜" }.distinctBy { it.url }
                        if (page != null) {
                            val current = NavLink(page.heading.ifBlank { "当前排行" }, page.url)
                            val periods = page.rankingLinks()
                            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(periods) { link ->
                                    val label = link.label
                                    FilterChip(selected = link.url == page.url, onClick = { if (link.url != page.url) vm.open(link.url) }, label = { Text(label) })
                                }
                            }
                        }
                    }
                    if (page != null && !detailOpen) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(listOfNotNull(page.resultCount.takeIf { it.isNotBlank() }, "第 ${page.currentPage} 页", "已加载 ${page.entries.size} 条").joinToString(" · "), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                            if (page.pages.isNotEmpty()) TextButton(onClick = { jumpText = page.currentPage.toString(); dialog = AppDialog.JUMP }) { Text("跳页") }
                        }
                    }
                    if (page != null && !detailOpen && page.pages.isNotEmpty()) PageStrip(page, { vm.open(it) })
                        }
                    }
                    if (state.loading && !state.appendLoading) LoadingFeedback()
                    connectionNotice(state.networkValidated, state.error != null)?.let { message -> StatusFeedback(message) }
                    state.error?.let { message -> StatusFeedback(message, error = true, action = vm::retry) }
                    val detail = page?.detail
                    PullToRefreshBox(isRefreshing=state.loading&&!state.appendLoading,onRefresh=vm::refresh,modifier=Modifier.weight(1f).fillMaxWidth()) {
                    if (detail != null) {
                        scrollStates.SaveableStateProvider("detail:" + detail.url) {
                            BackToTopColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                item {
                                    WorkCover(detail)
                                    Text(detail.title, style = MaterialTheme.typography.titleLarge)
                                    FilledTonalButton(onClick = { vm.toggle(detail) }) { Text(if (state.favorites.any { it.url == detail.url }) "已收藏" else "收藏") }
                                }
                                if (detail.facts.isNotEmpty()) item { Text("基本资料", style = MaterialTheme.typography.titleMedium) }
                                val structured = detail.detailFields()
                                items(structured) { field ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(field.label, Modifier.weight(0.35f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(field.value, Modifier.weight(0.65f), style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                items(detail.facts.distinct().filterNot { fact -> structured.any { field -> fact.substringBefore(':').trim() == field.label && fact.substringAfter(':').trim() == field.value || fact.substringBefore('：').trim() == field.label && fact.substringAfter('：').trim() == field.value } }) { fact -> Text(fact, style = MaterialTheme.typography.bodyMedium) }
                                if (page.description.isNotBlank()) item { HorizontalDivider(); Text("简介", style = MaterialTheme.typography.titleMedium); Text(page.description) }
                                item { HorizontalDivider(); Text("磁力链接 (${detail.magnets.size})", style = MaterialTheme.typography.titleMedium) }
                                if (detail.magnets.isEmpty()) item { Text("当前页面未解析到磁力链接", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                items(detail.magnets, key = { "magnet:" + it.identity }) { magnet -> MagnetRow(magnet,workUrl=detail.url) }
                                val groups = detail.related.filter { it.isDirectory() }.distinctBy { it.url }.groupBy { ProjectSource.groupOf(it.url).orEmpty() }
                                groups.forEach { (label, links) ->
                                    item { HorizontalDivider(); Text(label, style = MaterialTheme.typography.titleMedium) }
                                    item { LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(links) { link -> AssistChip(onClick = { vm.open(link.url) }, label = { Text(link.label) }) } } }
                                }
                                val related = WorkMagnetPolicy.visibleEntries(page.entries.filter { it.url != detail.url },state.hideOwned115,known,mirror)
                                if (related.isNotEmpty()) item { HorizontalDivider(); Text("相关资料", style = MaterialTheme.typography.titleMedium) }
                                items(related) { entry -> EntryCard(entry, state.favorites.any { it.url == entry.url }, { vm.open(entry.url) }, { vm.toggle(entry) }) }
                            }
                        }
                    } else if (page != null && page.entries.isEmpty() && page.navigation.any { it.isDirectory() }) {
                        scrollStates.SaveableStateProvider("directory:" + state.browseRoot) { BackToTopColumn(contentPadding = PaddingValues(12.dp)) {
                            item { header() }
                            page.groups.filter { group -> group.links.any { it.isDirectory() } }.forEach { group ->
                                item { Text(group.label, style = MaterialTheme.typography.titleMedium) }
                                items(group.links.filter { it.isDirectory() }) { link -> ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { vm.open(link.url) }) }
                            }
                            if (page.next != null) item { OutlinedButton(onClick = vm::next, enabled = !state.loading) { Text("加载下一页") } }
                            if (page.pages.isNotEmpty()) item { PageStrip(page, { vm.open(it) }) }
                        } }
                    } else scrollStates.SaveableStateProvider("catalog:" + state.browseRoot) {
                        EntryGrid(page?.entries.orEmpty(), state, { vm.open(it.url) }, vm::toggle, page?.next != null, vm::next, footerPage = page, openPage = { vm.open(it) }, header = header, hideOwned=state.hideOwned115,onlineVm=vm)
                    }
                    }
                }
                AppTab.DIRECTORY -> scrollStates.SaveableStateProvider("tab:directory") {
                    OutlinedTextField(directoryQuery, { directoryQuery = it }, label = { Text("搜索本地已发现分类") }, modifier = Modifier.fillMaxWidth().padding(12.dp), singleLine = true)
                    Text("本地浏览记录形成的分类索引，并非网页完整目录。", modifier = Modifier.padding(horizontal = CatalogueSpacing.page, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val groups = remember(state.directory, directoryQuery) { directoryLinks(state.directory).filter { link -> directoryQuery.trim().split(Regex("\\s+")).all { link.label.contains(it, true) } }.sortedBy { it.label.lowercase() }.groupBy { ProjectSource.groupOf(it.url).orEmpty() } }
                    var expandedGroup by rememberSaveable { mutableStateOf("标签与分类") }
                    BackToTopColumn(contentPadding = PaddingValues(12.dp)) {
                        listOf("标签与分类", "演员", "制作商").forEach { label ->
                            val links = groups[label].orEmpty()
                            item { ListItem(headlineContent = { Text(label) }, supportingContent = { Text("${links.size} 个已发现条目") }, modifier = Modifier.clickable { expandedGroup = if (expandedGroup == label) "" else label }) }
                            if (expandedGroup == label || directoryQuery.isNotBlank()) {
                                items(links) { link -> ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { tab = AppTab.BROWSE; vm.open(link.url) }) }
                                if (links.isEmpty()) item { Text("尚无已发现条目", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) }
                            }
                            item { HorizontalDivider() }
                        }
                    }
                }
                AppTab.FAVORITES -> scrollStates.SaveableStateProvider("tab:favorites") {
                    EntryGrid(state.favorites, state, { tab = AppTab.BROWSE; vm.open(it.url) }, vm::toggle,onlineVm=vm)
                }
                AppTab.PROFILE -> scrollStates.SaveableStateProvider("profile:" + personalPage.name) { when (personalPage) {
                    ProfilePage.HOME -> ProfileScreen(state.history.size, { personalPage = ProfilePage.HISTORY },
                        { dialog = AppDialog.HISTORY }, { personalPage = ProfilePage.SETTINGS }, { personalPage = ProfilePage.DIAGNOSTICS })
                    ProfilePage.HISTORY -> {
                        TextButton(onClick = { dialog = AppDialog.CLEAR_HISTORY }) { Text("清除历史") }
                        EntryGrid(state.history, state, { tab = AppTab.BROWSE; vm.open(it.url) }, vm::toggle,onlineVm=vm)
                    }
                    ProfilePage.SETTINGS -> SettingsScreen(state, vm, onClearDirectory = { dialog = AppDialog.CLEAR_DIRECTORY })
                    ProfilePage.DIAGNOSTICS -> DiagnosticsScreen(state, vm, onCoverage = { dialog = AppDialog.COVERAGE }, exportReport = exportReport.launch, exportBusy = exportReport.busy)
                } }
            }
        }
    }
    AppDialogs(
        dialog = visibleDialog,
        state = state,
        vm = vm,
        forms = forms,
        formIndex = formIndex,
        jumpText = jumpText,
        linkFilterKind = linkFilterKind,
        onDismiss = { dialog = AppDialog.NONE },
        onClearSearchHistory = { dialog = AppDialog.CLEAR_SEARCH_HISTORY },
        onHistorySelected = { value -> query = value; tab = AppTab.BROWSE; vm.search(value) },
        onJumpText = { jumpText = it },
        onFormIndex = { formIndex = it }
    )
}

/** Shared compact overlay, local to the current scroll container. */
@Composable
private fun BackToTopButton(visible:Boolean,onClick:()->Unit,modifier:Modifier=Modifier){
    if(visible)SmallFloatingActionButton(
        onClick=onClick,
        modifier=modifier,
        containerColor=MaterialTheme.colorScheme.secondaryContainer,
        contentColor=MaterialTheme.colorScheme.onSecondaryContainer
    ){
        Icon(Icons.Default.KeyboardArrowUp,contentDescription="回到顶部")
    }
}

@Composable
private fun BackToTopColumn(
    contentPadding:PaddingValues,
    verticalArrangement:Arrangement.Vertical=Arrangement.Top,
    content:LazyListScope.()->Unit
){
    val list=rememberLazyListState()
    val scope=rememberCoroutineScope()
    val threshold=with(androidx.compose.ui.platform.LocalDensity.current){240.dp.roundToPx()}
    val visible by remember(list,threshold){derivedStateOf{
        list.firstVisibleItemIndex>0||list.firstVisibleItemScrollOffset>threshold
    }}
    Box(Modifier.fillMaxWidth().fillMaxHeight()){
        LazyColumn(state=list,modifier=Modifier.fillMaxSize(),contentPadding=contentPadding,
            verticalArrangement=verticalArrangement,content=content)
        BackToTopButton(visible=visible,modifier=Modifier.align(Alignment.BottomEnd).padding(16.dp),onClick={
            scope.launch{
                if(list.firstVisibleItemIndex>20)list.scrollToItem(5)
                list.animateScrollToItem(0)
            }
        })
    }
}

@Composable
private fun EntryGrid(entries: List<Entry>, state: BrowseState, open: (Entry) -> Unit, toggle: (Entry) -> Unit, hasNext: Boolean = false, next: () -> Unit = {}, footerPage: CatalogPage? = null, openPage: (String) -> Unit = {}, header: (@Composable () -> Unit)? = null,hideOwned:Boolean=false,onlineVm:CatalogViewModel?=null) {
    val mirror=LocalY115Mirror.current
    val known=LocalOwnershipHashes.current
    val visible=remember(entries,hideOwned,known,mirror){WorkMagnetPolicy.visibleEntries(entries,hideOwned,known,mirror)}
    val hiddenCount=entries.size-visible.size
    val grid = rememberLazyGridState()
    val onlineEnabled=onlineVm?.onlineLtxEnabled?.collectAsStateWithLifecycle()?.value==true
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val gridOnlineOwner=remember{Any()}
    val currentVisible by rememberUpdatedState(visible)
    LaunchedEffect(onlineVm,onlineEnabled,grid,lifecycle){
        if(onlineVm!=null&&onlineEnabled)lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            try{
                snapshotFlow{
                    val items=grid.layoutInfo.visibleItemsInfo
                    val all=currentVisible
                    val keys=items.mapNotNull{it.key as? String}.toSet()
                    val onscreen=all.filter{it.url in keys}
                    val end=all.indexOfLast{it.url in keys}
                    val ahead=if(end>=0)all.drop(end+1).take(2) else emptyList()
                    (onscreen+ahead).distinctBy{it.url}
                }.collectLatest{entries->
                    delay(150)
                    onlineVm.submitOnlineLtx(gridOnlineOwner,entries)
                }
            }finally{onlineVm.releaseOnlineLtx(gridOnlineOwner)}
        }
    }
    val favorites = remember(state.favorites) { state.favorites.map { it.url }.toSet() }
    val headerCount = if (header == null) 0 else 1
    val nearEnd by remember(visible.size,grid,headerCount){derivedStateOf{
        visible.isNotEmpty()&&grid.layoutInfo.visibleItemsInfo.any{it.index>=headerCount&&it.index>=(visible.size+headerCount-3).coerceAtLeast(headerCount)}
    }}
    // Bound automatic scans across pages that yield no new visible works.
    var attempts by rememberSaveable(hideOwned,state.browseRoot){mutableIntStateOf(0)}
    var previousVisible by rememberSaveable(hideOwned,state.browseRoot){mutableIntStateOf(visible.size)}
    LaunchedEffect(nearEnd,entries.size,visible.size,hasNext,state.loading,state.error,state.autoPage,state.autoAppendBlocked,hideOwned){
        if(visible.size>previousVisible)attempts=0
        previousVisible=visible.size
        val shouldContinue=nearEnd||(hideOwned&&hiddenCount>0&&visible.isEmpty())
        if(state.autoPage&&!state.autoAppendBlocked&&shouldContinue&&hasNext&&!state.loading&&state.error==null&&(!hideOwned||attempts<3)){
            if(hideOwned)attempts++
            next()
        }
    }
    val scope=rememberCoroutineScope()
    val threshold=with(androidx.compose.ui.platform.LocalDensity.current){240.dp.roundToPx()}
    val showTop by remember(grid,threshold){derivedStateOf{grid.firstVisibleItemIndex>0||grid.firstVisibleItemScrollOffset>threshold}}
    Box(Modifier.fillMaxWidth().fillMaxHeight()) {
    LazyVerticalGrid(columns = GridCells.Fixed(state.columns), state = grid, modifier=Modifier.fillMaxSize(), contentPadding = PaddingValues(CatalogueSpacing.page), verticalArrangement = Arrangement.spacedBy(CatalogueSpacing.card), horizontalArrangement = Arrangement.spacedBy(CatalogueSpacing.card)) {
        if (header != null) item(key = "catalog-header", span = { GridItemSpan(maxLineSpan) }) { header() }
        items(visible, key = { it.url }) { entry -> EntryCard(entry, entry.url in favorites, { open(entry) }, { toggle(entry) }, full = state.columns == 1, navigate = if (footerPage != null) openPage else null) }
        if(hiddenCount>0)item(key="hidden-owned",span={GridItemSpan(maxLineSpan)}){Text("已隐藏 $hiddenCount 个115已有作品",style=MaterialTheme.typography.labelMedium)}
        if (visible.isEmpty() && !state.loading) item(span = { GridItemSpan(maxLineSpan) }) { EmptyFeedback(if(hiddenCount>0)"当前已加载作品均有115标记，可继续加载下一页" else "没有可显示的资料") }
        if (hasNext) item(span = { GridItemSpan(maxLineSpan) }) {
            if (state.appendLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else OutlinedButton(onClick = { attempts=0;next() }, enabled = !state.loading) { Text(if (state.autoAppendBlocked||hideOwned&&attempts>=3) "继续加载下一页" else "加载下一页") }
        }
        if (footerPage != null && footerPage.pages.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { PageStrip(footerPage, openPage) }
    }
    BackToTopButton(visible=showTop,modifier=Modifier.align(Alignment.BottomEnd).padding(16.dp),onClick={
        scope.launch{
            if(grid.firstVisibleItemIndex>20)grid.scrollToItem(6)
            grid.animateScrollToItem(0)
        }
    })
    }
}

@Composable
private fun PageStrip(page: CatalogPage, open: (String) -> Unit) {
    val numbers = page.numberedPages()
    val previous = page.pages.firstOrNull { it.label.trim().lowercase() in setOf("prev", "previous", "‹", "«", "<") }?.url
    val all = (numbers.map { it.label.trim().toInt() } + page.currentPage).distinct().sorted()
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (previous != null) item { TextButton(onClick = { open(previous) }) { Text("上一页") } }
        all.forEachIndexed { index, n ->
            if (index > 0 && n > all[index - 1] + 1) item { Text("…") }
            item {
                val link = numbers.firstOrNull { it.label.trim().toIntOrNull() == n }
                FilterChip(selected = n == page.currentPage, onClick = { if (n != page.currentPage && link != null) open(link.url) }, label = { Text(n.toString()) })
            }
        }
        page.next?.let { next -> item { TextButton(onClick = { open(next) }) { Text("下一页") } } }
    }
}

/** Independent variant badge and verified same-hash ownership badge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkCover(entry:Entry){
    val mirror=LocalY115Mirror.current
    val known=LocalOwnershipHashes.current
    val owned=WorkMagnetPolicy.isOwned(entry,known,mirror)
    val ai=LocalWorkMagnetHashes.current
    val hasVariant=WorkMagnetPolicy.hasQualifiedVariant(entry,ai)
    val ltxKnown=LocalWorkLtxHashes.current
    val hasLtx=WorkMagnetPolicy.hasLtx(entry,ltxKnown,mirror.ltxHashes,ai)
    LaunchedEffect(entry,owned,hasVariant,hasLtx,mirror.live,known[WorkMagnetPolicy.key(entry.url)]){
        WorkMagnetPolicy.logEntry(entry,ai,mirror,"render",ltxKnown,known)
    }
    Box(Modifier.fillMaxWidth()){
        CatalogueImage(entry.image,entry.title)
        if(owned||hasLtx) FlowRow(
            modifier=Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(6.dp),
            horizontalArrangement=when{
                owned&&hasLtx->Arrangement.SpaceBetween
                hasLtx->Arrangement.End
                else->Arrangement.Start
            },
            verticalArrangement=Arrangement.spacedBy(4.dp)
        ){
            if(owned) WorkCoverBadge("115",androidx.compose.ui.graphics.Color(0xFF22683D))
            if(hasLtx) WorkCoverBadge("LTX",androidx.compose.ui.graphics.Color(0xFFB66A20))
        }
    }
}

@Composable
private fun WorkCoverBadge(label:String,color:androidx.compose.ui.graphics.Color){
    Surface(color=color,contentColor=androidx.compose.ui.graphics.Color.White,shape=MaterialTheme.shapes.small){
        Text(label,Modifier.padding(horizontal=6.dp,vertical=3.dp),style=MaterialTheme.typography.labelSmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryCard(entry: Entry, favorite: Boolean, open: () -> Unit, toggle: () -> Unit, full: Boolean = true, navigate: ((String) -> Unit)? = null) {
    OutlinedCard(onClick = open, shape = MaterialTheme.shapes.medium, colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        if (full) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(entry.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = toggle) { Icon(Icons.Default.Favorite, contentDescription = if (favorite) "取消收藏" else "收藏", tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline) }
            }
        }
        WorkCover(entry)
        Column(Modifier.padding(if (full) CatalogueSpacing.page else CatalogueSpacing.compact), verticalArrangement = Arrangement.spacedBy(CatalogueSpacing.compactGap)) {
            if (!full) Text(entry.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            if (entry.summary.isNotBlank()) Text(entry.summary, style = MaterialTheme.typography.bodySmall, maxLines = if (full) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
            val facts = entry.facts.filterNot { it == entry.summary }.distinct()
            (if (full) facts else facts.take(2)).forEach { Text(it, maxLines = if (full) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
            if (full && navigate != null) {
                val links = entry.related.filter { it.isDirectory() }.distinctBy { it.url }
                if (links.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    links.forEach { link -> AssistChip(onClick = { navigate(link.url) }, label = { Text(link.label, style = MaterialTheme.typography.labelSmall) }) }
                }
            }
            if (!full) TextButton(onClick = toggle) { Text(if (favorite) "已收藏" else "收藏") }
            if (entry.magnets.isNotEmpty()) {
                var showMagnets by rememberSaveable(entry.url) { mutableStateOf(full) }
                HorizontalDivider()
                val mirror=LocalY115Mirror.current
                val ownedCount=entry.magnets.count{mirror.status(it.identity)!=null}
                TextButton(onClick = { showMagnets = !showMagnets }) { Text("磁力链接 (${entry.magnets.size})"+(if(ownedCount>0)" · 115 已有 $ownedCount" else "")+" "+if (showMagnets) "▴" else "▾") }
                if (showMagnets) entry.magnets.forEach { magnet -> MagnetRow(magnet, compact = true, workUrl=entry.url) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MagnetRow(magnet: MagnetItem, compact: Boolean = false,workUrl:String) {
    val context = LocalContext.current
    val known=LocalWorkMagnetHashes.current[WorkMagnetPolicy.key(workUrl)].orEmpty()
    val rowStatus=WorkMagnetPolicy.rowStatus(magnet,LocalY115Mirror.current,knownHashes=known)
    val owned=rowStatus.ownership
    val ltx=WorkMagnetPolicy.isLtx(magnet,LocalWorkLtxHashes.current[WorkMagnetPolicy.key(workUrl)].orEmpty()+LocalY115Mirror.current.ltxHashes,known)
    LaunchedEffect(magnet.identity,magnet.variant,owned,rowStatus.variant,ltx,LocalY115Mirror.current.live){
        AppDiagnostics.changed("magnet.render",AppDiagnostics.id(magnet.identity),"variant" to WorkMagnetPolicy.variantReason(magnet.variant),"length" to magnet.variant.length,"variantText" to WorkMagnetPolicy.variantDiagnostic(magnet.variant),"qualified" to rowStatus.variant,"ltxMatched" to ltx,"namePresent" to magnet.name.isNotBlank(),"owned" to (owned?:"none"))
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val metadata: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth()) {
            FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if(owned!=null) Surface(color=MaterialTheme.colorScheme.tertiaryContainer,shape=MaterialTheme.shapes.small){
                Text(when(owned){"history"->"115 已下载";"played"->"115 已播放";"saved"->"115 已保存";else->"115 已有"},
                    Modifier.padding(horizontal=6.dp,vertical=2.dp),color=MaterialTheme.colorScheme.onTertiaryContainer,style=MaterialTheme.typography.labelMedium)
            }
            if(ltx) WorkCoverBadge("LTX",androidx.compose.ui.graphics.Color(0xFFB66A20))
            Text(magnet.size.ifBlank { "—" }, style = MaterialTheme.typography.labelMedium)
            magnet.seeds?.let { Text("S: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
            magnet.peers?.let { Text("L: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (magnet.date.isNotBlank()) Text(magnet.date, style = MaterialTheme.typography.labelMedium)
            if (rowStatus.variant||magnet.variant.isNotBlank()) Text(if(rowStatus.variant)WorkMagnetPolicy.VARIANT_LABEL else magnet.variant, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
        if (magnet.name.isNotBlank()) Text(magnet.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
        val actions: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Magnet", magnet.uri))
            }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("复制") }
            TextButton(onClick = {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(magnet.uri))
                    if(owned!=null){
                        try{context.startActivity(Intent(intent).setPackage("com.yagay.y115"))}
                        catch(_:ActivityNotFoundException){context.startActivity(intent)}
                    } else context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "没有支持磁力链接的应用，请先复制链接", Toast.LENGTH_LONG).show()
                } catch (_: SecurityException) {
                    Toast.makeText(context, "无法打开此链接，请复制后手动打开", Toast.LENGTH_LONG).show()
                }
            }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text(if(owned!=null)"115 打开" else "打开") }
        }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 340.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { metadata() }
                    actions()
                }
            } else {
                Column {
                    metadata()
                    Box(Modifier.align(Alignment.End)) { actions() }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
