package com.yagay.yprojectjav

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowseApp(vm: CatalogViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val page = state.page
    val exportReport = rememberReportExporter()
    var tab by rememberSaveable { mutableStateOf(AppTab.BROWSE) }
    var query by rememberSaveable { mutableStateOf("") }
    var dialog by rememberSaveable { mutableStateOf(AppDialog.NONE) }
    var formIndex by rememberSaveable { mutableIntStateOf(0) }
    var directoryQuery by rememberSaveable { mutableStateOf("") }
    var jumpText by rememberSaveable { mutableStateOf("") }
    var linkFilterKind by rememberSaveable { mutableStateOf("") }
    var personalPage by rememberSaveable { mutableStateOf(ProfilePage.HOME) }
    var popularExpanded by rememberSaveable { mutableStateOf(true) }
    val ranking = page?.isRanking() == true
    val detailOpen = page?.detail != null
    val forms = remember(page?.forms) { page?.filterPanels().orEmpty() }
    LaunchedEffect(state.browseRoot) {
        val address = runCatching { java.net.URI(state.browseRoot) }.getOrNull()
        query = address?.rawQuery?.split("&")?.firstOrNull { it.substringBefore("=") == "searchTerm" }?.substringAfter("=", "")?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.orEmpty()
    }
    val scrollStates = rememberSaveableStateHolder()
    LaunchedEffect(page?.url, tab) {
        if (page == null && dialog in setOf(AppDialog.FILTER, AppDialog.SORT, AppDialog.LINK_FILTER, AppDialog.JUMP, AppDialog.COVERAGE)) dialog = AppDialog.NONE
    }
    val focus = LocalFocusManager.current
    val back = backDestination(tab, personalPage, dialog, state.canBack)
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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(when { tab == AppTab.DIRECTORY -> "分类"; tab == AppTab.FAVORITES -> "收藏"; tab == AppTab.PROFILE && personalPage == ProfilePage.HISTORY -> "浏览历史"; tab == AppTab.PROFILE && personalPage == ProfilePage.SETTINGS -> "设置"; tab == AppTab.PROFILE && personalPage == ProfilePage.DIAGNOSTICS -> "诊断"; tab == AppTab.PROFILE -> "我的"; detailOpen -> "作品详情"; ranking -> "排行榜"; else -> "YProjectJAV" }) },
                navigationIcon = {
                    if (tab == AppTab.BROWSE && state.canBack || tab == AppTab.PROFILE && personalPage != ProfilePage.HOME) IconButton(onClick = { goBack() }) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    if (tab == AppTab.BROWSE) Box {
                        IconButton(onClick = { dialog = AppDialog.MENU }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                        DropdownMenu(expanded = (dialog == AppDialog.MENU), onDismissRequest = { dialog = AppDialog.NONE }) {
                            DropdownMenuItem(text = { Text("首页") }, onClick = { dialog = AppDialog.NONE; vm.home() })
                            DropdownMenuItem(text = { Text("刷新") }, onClick = { dialog = AppDialog.NONE; vm.refresh() })
                            DropdownMenuItem(text = { Text("接入诊断") }, onClick = { dialog = AppDialog.NONE; dialog = AppDialog.COVERAGE })
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!detailOpen || tab != AppTab.BROWSE) NavigationBar {
                val icons = listOf(Icons.Default.Home, Icons.Default.List, Icons.Default.Favorite, Icons.Default.Person)
                AppTab.entries.forEachIndexed { i, destination ->
                    NavigationBarItem(selected = tab == destination, onClick = { dialog = AppDialog.NONE; tab = destination }, icon = { Icon(icons[i], contentDescription = null) }, label = { Text(destination.label) })
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                AppTab.BROWSE -> {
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
                    if (state.loading && !state.appendLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    connectionNotice(state.networkValidated, state.error != null)?.let { message ->
                        Text(message, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    state.error?.let { message ->
                        Row(Modifier.padding(12.dp)) { Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error); TextButton(onClick = { vm.retry() }) { Text("重试") } }
                    }
                    val detail = page?.detail
                    if (detail != null) {
                        key(detail.url) {
                            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                item {
                                    CatalogueImage(detail.image, detail.title)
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
                                items(detail.magnets, key = { "magnet:" + it.identity }) { magnet -> MagnetRow(magnet) }
                                val groups = detail.related.filter { it.isDirectory() }.distinctBy { it.url }.groupBy { ProjectSource.groupOf(it.url).orEmpty() }
                                groups.forEach { (label, links) ->
                                    item { HorizontalDivider(); Text(label, style = MaterialTheme.typography.titleMedium) }
                                    item { LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(links) { link -> AssistChip(onClick = { vm.open(link.url) }, label = { Text(link.label) }) } } }
                                }
                                val related = page.entries.filter { it.url != detail.url }
                                if (related.isNotEmpty()) item { HorizontalDivider(); Text("相关资料", style = MaterialTheme.typography.titleMedium) }
                                items(related) { entry -> EntryCard(entry, state.favorites.any { it.url == entry.url }, { vm.open(entry.url) }, { vm.toggle(entry) }) }
                            }
                        }
                    } else if (page != null && page.entries.isEmpty() && page.navigation.any { it.isDirectory() }) {
                        scrollStates.SaveableStateProvider("directory:" + state.browseRoot) { LazyColumn(contentPadding = PaddingValues(12.dp)) {
                            item { header() }
                            page.groups.filter { group -> group.links.any { it.isDirectory() } }.forEach { group ->
                                item { Text(group.label, style = MaterialTheme.typography.titleMedium) }
                                items(group.links.filter { it.isDirectory() }) { link -> ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { vm.open(link.url) }) }
                            }
                            if (page.next != null) item { OutlinedButton(onClick = vm::next, enabled = !state.loading) { Text("加载下一页") } }
                            if (page.pages.isNotEmpty()) item { PageStrip(page, { vm.open(it) }) }
                        } }
                    } else scrollStates.SaveableStateProvider("catalog:" + state.browseRoot) {
                        EntryGrid(page?.entries.orEmpty(), state, { vm.open(it.url) }, vm::toggle, page?.next != null, vm::next, footerPage = page, openPage = { vm.open(it) }, header = header)
                    }
                }
                AppTab.DIRECTORY -> {
                    OutlinedTextField(directoryQuery, { directoryQuery = it }, label = { Text("搜索已发现的分类") }, modifier = Modifier.fillMaxWidth().padding(12.dp), singleLine = true)
                    val groups = remember(state.directory, directoryQuery) { directoryLinks(state.directory).filter { link -> directoryQuery.trim().split(Regex("\\s+")).all { link.label.contains(it, true) } }.sortedBy { it.label.lowercase() }.groupBy { ProjectSource.groupOf(it.url).orEmpty() } }
                    var expandedGroup by rememberSaveable { mutableStateOf("标签与分类") }
                    LazyColumn(contentPadding = PaddingValues(12.dp)) {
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
                AppTab.FAVORITES -> EntryGrid(state.favorites, state, { tab = AppTab.BROWSE; vm.open(it.url) }, vm::toggle)
                AppTab.PROFILE -> when (personalPage) {
                    ProfilePage.HOME -> {
                        ListItem(headlineContent = { Text("浏览历史") }, supportingContent = { Text("${state.history.size} 条") }, modifier = Modifier.clickable { personalPage = ProfilePage.HISTORY })
                        ListItem(headlineContent = { Text("搜索历史") }, modifier = Modifier.clickable { dialog = AppDialog.HISTORY })
                        ListItem(headlineContent = { Text("设置") }, modifier = Modifier.clickable { personalPage = ProfilePage.SETTINGS })
                        ListItem(headlineContent = { Text("诊断") }, modifier = Modifier.clickable { personalPage = ProfilePage.DIAGNOSTICS })
                    }
                    ProfilePage.HISTORY -> {
                        TextButton(onClick = { dialog = AppDialog.CLEAR_HISTORY }) { Text("清除历史") }
                        EntryGrid(state.history, state, { tab = AppTab.BROWSE; vm.open(it.url) }, vm::toggle)
                    }
                    ProfilePage.SETTINGS -> SettingsScreen(state, vm)
                    ProfilePage.DIAGNOSTICS -> DiagnosticsScreen(state, vm, onCoverage = { dialog = AppDialog.COVERAGE }, exportReport = exportReport)
                }
            }
        }
    }
    if (dialog == AppDialog.CLEAR_HISTORY || dialog == AppDialog.CLEAR_SEARCH_HISTORY) {
        val history = dialog == AppDialog.CLEAR_HISTORY
        AlertDialog(onDismissRequest = { dialog = AppDialog.NONE },
            title = { Text(if (history) "清除浏览历史？" else "清除搜索历史？") },
            text = { Text("此操作不可撤销。") },
            confirmButton = { TextButton(onClick = {
                if (history) vm.clearHistory() else vm.clearSearchHistory()
                dialog = AppDialog.NONE
            }) { Text("清除") } },
            dismissButton = { TextButton(onClick = { dialog = AppDialog.NONE }) { Text("取消") } })
    }
    val linkGroup = page?.linkFilters?.firstOrNull { it.kind.name == linkFilterKind }
    if (dialog == AppDialog.LINK_FILTER && linkGroup != null) {
        AlertDialog(onDismissRequest = { dialog = AppDialog.NONE; linkFilterKind = "" }, title = { Text(linkGroup.kind.display) }, text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(linkGroup.links) { link ->
                    ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { dialog = AppDialog.NONE; linkFilterKind = ""; vm.open(link.url) })
                }
            }
        }, confirmButton = { TextButton(onClick = { dialog = AppDialog.NONE; linkFilterKind = "" }) { Text("关闭") } })
    }
    if ((dialog == AppDialog.SORT) && page?.sortControl() != null) {
        val (form, field) = page.sortControl()!!
        AlertDialog(onDismissRequest = { dialog = AppDialog.NONE }, title = { Text("排序方式") }, text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(field.options) { option -> ListItem(headlineContent = { Text(option.label) }, leadingContent = { RadioButton(selected = option.value in field.selected, onClick = null) }, modifier = Modifier.clickable { dialog = AppDialog.NONE; vm.filter(form, form.fields.associate { it.key to if (it.key == field.key) setOf(option.value) else it.selected }) }) }
            }
        }, confirmButton = { TextButton(onClick = { dialog = AppDialog.NONE }) { Text("取消") } })
    }
    if ((dialog == AppDialog.HISTORY)) {
        AlertDialog(onDismissRequest = { dialog = AppDialog.NONE }, title = { Text("搜索历史") }, text = { LazyColumn(Modifier.heightIn(max = 360.dp)) { items(state.searchHistory) { value -> ListItem(headlineContent = { Text(value) }, modifier = Modifier.clickable { query = value; dialog = AppDialog.NONE; tab = AppTab.BROWSE; vm.search(value) }) }; if (state.searchHistory.isEmpty()) item { Text("没有搜索历史") } } }, confirmButton = { TextButton(onClick = { dialog = AppDialog.NONE }) { Text("关闭") } }, dismissButton = { TextButton(onClick = { dialog = AppDialog.CLEAR_SEARCH_HISTORY }) { Text("清除") } })
    }
    if ((dialog == AppDialog.COVERAGE) && page != null) {
        AlertDialog(onDismissRequest = { dialog = AppDialog.NONE }, title = { Text("网页接入诊断") }, text = { LazyColumn(Modifier.heightIn(max = 380.dp)) { item { Text("已识别 ${page.forms.size} 张表单、${page.forms.sumOf { it.fields.size }} 个字段。") }; items(FilterKind.entries.filter { it != FilterKind.OTHER }) { kind -> Text(kind.display + when { page.forms.any { form -> form.fields.any { it.kind() == kind } } -> "：已识别静态字段"; page.linkFilter(kind) != null -> "：已识别网页筛选链接"; else -> "：未识别可提交字段" }) }; if (page.unmapped.isNotEmpty()) item { Text("未映射控件", style = MaterialTheme.typography.titleSmall) }; items(page.controlDiagnostics) { value -> ListItem(headlineContent = { Text(value.label) }, supportingContent = { Text(value.kind + " · " + value.reason) }) }; items(page.unmapped.filter { name -> page.controlDiagnostics.none { it.label == name } }) { value -> Text(value, Modifier.padding(vertical = 5.dp)) } } }, confirmButton = { TextButton(onClick = { dialog = AppDialog.NONE }) { Text("关闭") } })
    }
    if ((dialog == AppDialog.JUMP) && page != null) {
        AlertDialog(onDismissRequest = { dialog = AppDialog.NONE }, title = { Text("跳转页码") }, text = { Column { OutlinedTextField(jumpText, { jumpText = it.filter(Char::isDigit).take(6) }, label = { Text("页码") }, singleLine = true); page.lastPage?.let { Text("当前已发现页码上限：$it") } } }, confirmButton = { TextButton(onClick = { jumpText.toIntOrNull()?.let(vm::jump); dialog = AppDialog.NONE }, enabled = jumpText.toIntOrNull()?.let { n -> page.jumpAddress(n) != null } == true) { Text("跳转") } }, dismissButton = { TextButton(onClick = { dialog = AppDialog.NONE }) { Text("取消") } })
    }
    if ((dialog == AppDialog.FILTER) && page != null && forms.isNotEmpty()) {
        val index = formIndex.coerceIn(forms.indices)
        val form = forms[index]
        FilterSheet(form, forms, index, { formIndex = it }, page.unmapped, onDismiss = { dialog = AppDialog.NONE }, onApply = { values -> dialog = AppDialog.NONE; vm.filter(form, values) })
    }
}

@Composable
private fun EntryGrid(entries: List<Entry>, state: BrowseState, open: (Entry) -> Unit, toggle: (Entry) -> Unit, hasNext: Boolean = false, next: () -> Unit = {}, footerPage: CatalogPage? = null, openPage: (String) -> Unit = {}, header: (@Composable () -> Unit)? = null) {
    val grid = rememberLazyGridState()
    val favorites = remember(state.favorites) { state.favorites.map { it.url }.toSet() }
    val headerCount = if (header == null) 0 else 1
    val nearEnd by remember(entries.size, grid, headerCount) { derivedStateOf { entries.isNotEmpty() && grid.layoutInfo.visibleItemsInfo.any { it.index >= headerCount && it.index >= (entries.size + headerCount - 3).coerceAtLeast(headerCount) } } }
    LaunchedEffect(nearEnd, entries.size, hasNext, state.loading, state.error, state.autoPage, state.autoAppendBlocked) {
        if (state.autoPage && !state.autoAppendBlocked && nearEnd && hasNext && !state.loading && state.error == null) next()
    }
    LazyVerticalGrid(columns = GridCells.Fixed(state.columns), state = grid, contentPadding = PaddingValues(CatalogueSpacing.page), verticalArrangement = Arrangement.spacedBy(CatalogueSpacing.card), horizontalArrangement = Arrangement.spacedBy(CatalogueSpacing.card)) {
        if (header != null) item(key = "catalog-header", span = { GridItemSpan(maxLineSpan) }) { header() }
        items(entries, key = { it.url }) { entry -> EntryCard(entry, entry.url in favorites, { open(entry) }, { toggle(entry) }, full = state.columns == 1, navigate = if (footerPage != null) openPage else null) }
        if (entries.isEmpty() && !state.loading) item(span = { GridItemSpan(maxLineSpan) }) { Text("没有可显示的资料。") }
        if (hasNext) item(span = { GridItemSpan(maxLineSpan) }) {
            if (state.appendLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else OutlinedButton(onClick = next, enabled = !state.loading) { Text(if (state.autoAppendBlocked) "继续加载下一页" else "加载下一页") }
        }
        if (footerPage != null && footerPage.pages.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { PageStrip(footerPage, openPage) }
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
        CatalogueImage(entry.image, entry.title)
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
                TextButton(onClick = { showMagnets = !showMagnets }) { Text("磁力链接 (${entry.magnets.size}) " + if (showMagnets) "▴" else "▾") }
                if (showMagnets) entry.magnets.forEach { magnet -> MagnetRow(magnet, compact = true) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MagnetRow(magnet: MagnetItem, compact: Boolean = false) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val metadata: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth()) {
            FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(magnet.size.ifBlank { "—" }, style = MaterialTheme.typography.labelMedium)
            magnet.seeds?.let { Text("S: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
            magnet.peers?.let { Text("L: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (magnet.date.isNotBlank()) Text(magnet.date, style = MaterialTheme.typography.labelMedium)
            if (magnet.variant.isNotBlank()) Text(magnet.variant, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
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
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "没有支持磁力链接的应用，请先复制链接", Toast.LENGTH_LONG).show()
                } catch (_: SecurityException) {
                    Toast.makeText(context, "无法打开此链接，请复制后手动打开", Toast.LENGTH_LONG).show()
                }
            }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("打开") }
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
