package com.yagay.yprojectjav

import android.os.Bundle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: CatalogViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val dark = when (state.themeMode) { 1 -> false; 2 -> true; else -> systemDark }
            SideEffect {
                val bar = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            CatalogueTheme(dark) { BrowseApp(vm) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowseApp(vm: CatalogViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val page = state.page
    val exportContext = LocalContext.current
    var exportText by remember { mutableStateOf("") }
    val reportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val result = runCatching { exportContext.contentResolver.openOutputStream(uri)?.use { it.write(exportText.toByteArray(Charsets.UTF_8)) } ?: error("No output stream") }
            Toast.makeText(exportContext, if (result.isSuccess) "诊断已保存" else "诊断保存失败", Toast.LENGTH_SHORT).show()
        }
        exportText = ""
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var formIndex by rememberSaveable { mutableIntStateOf(0) }
    var directoryQuery by rememberSaveable { mutableStateOf("") }
    var jumpOpen by rememberSaveable { mutableStateOf(false) }
    var jumpText by rememberSaveable { mutableStateOf("") }
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    var coverageOpen by rememberSaveable { mutableStateOf(false) }
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    var linkFilterKind by rememberSaveable { mutableStateOf("") }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var personalPage by rememberSaveable { mutableStateOf(0) }
    var popularExpanded by rememberSaveable { mutableStateOf(true) }
    val ranking = page?.isRanking() == true
    val detailOpen = page?.detail != null
    val forms = remember(page?.forms) { page?.filterPanels().orEmpty() }
    LaunchedEffect(state.browseRoot) {
        val address = runCatching { java.net.URI(state.browseRoot) }.getOrNull()
        query = address?.rawQuery?.split("&")?.firstOrNull { it.substringBefore("=") == "searchTerm" }?.substringAfter("=", "")?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.orEmpty()
    }
    val scrollStates = rememberSaveableStateHolder()
    val focus = LocalFocusManager.current
    fun goBack() {
        when {
            tab == 3 && personalPage != 0 -> personalPage = 0
            tab != 0 -> tab = 0
            state.canBack -> vm.back()
        }
    }
    BackHandler(tab != 0 || state.canBack) { goBack() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(when { tab == 1 -> "分类"; tab == 2 -> "收藏"; tab == 3 && personalPage == 1 -> "浏览历史"; tab == 3 && personalPage == 2 -> "设置"; tab == 3 && personalPage == 3 -> "诊断"; tab == 3 -> "我的"; detailOpen -> "作品详情"; ranking -> "排行榜"; else -> "YProjectJAV" }) },
                navigationIcon = {
                    if (tab == 0 && state.canBack || tab == 3 && personalPage != 0) IconButton(onClick = { goBack() }) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    if (tab == 0) Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("首页") }, onClick = { menuOpen = false; vm.home() })
                            DropdownMenuItem(text = { Text("刷新") }, onClick = { menuOpen = false; vm.refresh() })
                            DropdownMenuItem(text = { Text("接入诊断") }, onClick = { menuOpen = false; coverageOpen = true })
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!detailOpen || tab != 0) NavigationBar {
                val labels = listOf("浏览", "分类", "收藏", "我的")
                val icons = listOf(Icons.Default.Home, Icons.Default.List, Icons.Default.Favorite, Icons.Default.Person)
                labels.forEachIndexed { i, label ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icons[i], contentDescription = null) }, label = { Text(label) })
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> {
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
                            TextButton(onClick = { historyOpen = true }) { Text("历史") }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val sort = page?.sortControl()
                            val sortLabel = sort?.second?.let { field -> field.options.firstOrNull { it.value in field.selected }?.label }.orEmpty()
                            OutlinedButton(onClick = { if (forms.isEmpty()) coverageOpen = true else { formIndex = 0; filterOpen = true } }, enabled = page != null) { Text("筛选") }
                            OutlinedButton(onClick = { if (sort != null) sortOpen = true else linkFilterKind = FilterKind.SORT.name }, enabled = sort != null || page?.linkFilter(FilterKind.SORT) != null, modifier = Modifier.weight(1f)) { Text(if (sortLabel.isBlank()) "排序" else "排序 · " + sortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                        val extraLinkFilters = page?.linkFilters.orEmpty().filter { group -> group.kind != FilterKind.SORT && forms.none { form -> form.fields.any { it.kind() == group.kind } } }
                        if (extraLinkFilters.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            extraLinkFilters.forEach { group -> AssistChip(onClick = { linkFilterKind = group.kind.name }, label = { Text(group.kind.display) }) }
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
                                        AssistChip(onClick = { formIndex = forms.indexOfFirst { form -> form.fields.any { it.key == field.key } }.coerceAtLeast(0); filterOpen = true }, label = { Text(field.displayLabel() + ": " + display, maxLines = 1, overflow = TextOverflow.Ellipsis) })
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
                            if (page.pages.isNotEmpty()) TextButton(onClick = { jumpText = page.currentPage.toString(); jumpOpen = true }) { Text("跳页") }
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
                1 -> {
                    OutlinedTextField(directoryQuery, { directoryQuery = it }, label = { Text("搜索已发现的分类") }, modifier = Modifier.fillMaxWidth().padding(12.dp), singleLine = true)
                    val groups = remember(state.directory, directoryQuery) { directoryLinks(state.directory).filter { link -> directoryQuery.trim().split(Regex("\\s+")).all { link.label.contains(it, true) } }.sortedBy { it.label.lowercase() }.groupBy { ProjectSource.groupOf(it.url).orEmpty() } }
                    var expandedGroup by rememberSaveable { mutableStateOf("标签与分类") }
                    LazyColumn(contentPadding = PaddingValues(12.dp)) {
                        listOf("标签与分类", "演员", "制作商").forEach { label ->
                            val links = groups[label].orEmpty()
                            item { ListItem(headlineContent = { Text(label) }, supportingContent = { Text("${links.size} 个已发现条目") }, modifier = Modifier.clickable { expandedGroup = if (expandedGroup == label) "" else label }) }
                            if (expandedGroup == label || directoryQuery.isNotBlank()) {
                                items(links) { link -> ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { tab = 0; vm.open(link.url) }) }
                                if (links.isEmpty()) item { Text("尚无已发现条目", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) }
                            }
                            item { HorizontalDivider() }
                        }
                    }
                }
                2 -> EntryGrid(state.favorites, state, { tab = 0; vm.open(it.url) }, vm::toggle)
                3 -> when (personalPage) {
                    0 -> {
                        ListItem(headlineContent = { Text("浏览历史") }, supportingContent = { Text("${state.history.size} 条") }, modifier = Modifier.clickable { personalPage = 1 })
                        ListItem(headlineContent = { Text("搜索历史") }, modifier = Modifier.clickable { historyOpen = true })
                        ListItem(headlineContent = { Text("设置") }, modifier = Modifier.clickable { personalPage = 2 })
                        ListItem(headlineContent = { Text("诊断") }, modifier = Modifier.clickable { personalPage = 3 })
                    }
                    1 -> {
                        TextButton(onClick = vm::clearHistory) { Text("清除历史") }
                        EntryGrid(state.history, state, { tab = 0; vm.open(it.url) }, vm::toggle)
                    }
                    2 -> LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        item { Text("显示", style = MaterialTheme.typography.titleMedium) }
                        item { Text("主题", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp)) }
                        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("跟随系统", "浅色", "深色").forEachIndexed { mode, label -> FilterChip(selected = state.themeMode == mode, onClick = { vm.themeMode(mode) }, label = { Text(label) }) } } }
                        item { Text("列表列数", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp)) }
                        item { Row { (1..3).forEach { n -> FilterChip(selected = n == state.columns, onClick = { vm.columns(n) }, label = { Text("${n}列") }, modifier = Modifier.padding(end = 8.dp)) } } }
                        item { ListItem(headlineContent = { Text("自动加载下一页") }, trailingContent = { Switch(checked = state.autoPage, onCheckedChange = vm::autoPage) }) }
                        item { HorizontalDivider(); Text("存储", style = MaterialTheme.typography.titleMedium); TextButton(onClick = vm::clearCache, enabled = !state.loading && !state.scriptLoading && !state.cacheClearing) { Text(if (state.cacheClearing) "正在清除网络缓存" else "清除网络缓存") }; state.cacheMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }; TextButton(onClick = vm::clearDirectory) { Text("清除已发现分类") } }
                    }
                    3 -> {
                        val context = LocalContext.current
                        LazyColumn(contentPadding = PaddingValues(16.dp)) {
                            item { TextButton(onClick = { coverageOpen = true }) { Text("网页接入情况") } }
                            item { ListItem(headlineContent = { Text("导出网页结构诊断") }, supportingContent = { Text("仅保存控件结构，不包含搜索内容、账号或网页正文") }, modifier = Modifier.clickable(enabled = !page?.inspection.isNullOrBlank()) {
                                exportText = page?.inspection.orEmpty()
                                reportLauncher.launch("YProjectJAV-structure.txt")
                            }) }
                            item { ListItem(headlineContent = { Text("分析公开 JavaScript") }, supportingContent = { Text(if (state.scriptLoading) "正在读取公开脚本…" else "仅静态分析，不执行脚本或请求候选接口") }, trailingContent = { if (state.scriptLoading) TextButton(onClick = vm::cancelScriptInspection) { Text("取消") } }, modifier = Modifier.clickable(enabled = page != null && !state.scriptLoading) { vm.inspectScripts() }) }
                            if (state.scriptReport.isNotBlank()) item {
                                ListItem(headlineContent = { Text("导出接口分析报告") }, supportingContent = { Text("V3 · 控件归属、候选声明及语法统计，不包含参数值") }, modifier = Modifier.clickable {
                                    exportText = state.scriptReport
                                    reportLauncher.launch("YProjectJAV-interface-report.txt")
                                })
                            }
                            item { TextButton(onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("YProjectJAV diagnostics", state.diagnostics.joinToString("\n")))
                            }) { Text("复制日志") } }
                            items(state.diagnostics.reversed()) { line -> Text(line, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        }
    }
    val linkGroup = page?.linkFilters?.firstOrNull { it.kind.name == linkFilterKind }
    if (linkGroup != null) {
        AlertDialog(onDismissRequest = { linkFilterKind = "" }, title = { Text(linkGroup.kind.display) }, text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(linkGroup.links) { link ->
                    ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { linkFilterKind = ""; vm.open(link.url) })
                }
            }
        }, confirmButton = { TextButton(onClick = { linkFilterKind = "" }) { Text("关闭") } })
    }
    if (sortOpen && page?.sortControl() != null) {
        val (form, field) = page.sortControl()!!
        AlertDialog(onDismissRequest = { sortOpen = false }, title = { Text("排序方式") }, text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(field.options) { option -> ListItem(headlineContent = { Text(option.label) }, leadingContent = { RadioButton(selected = option.value in field.selected, onClick = null) }, modifier = Modifier.clickable { sortOpen = false; vm.filter(form, form.fields.associate { it.key to if (it.key == field.key) setOf(option.value) else it.selected }) }) }
            }
        }, confirmButton = { TextButton(onClick = { sortOpen = false }) { Text("取消") } })
    }
    if (historyOpen) {
        AlertDialog(onDismissRequest = { historyOpen = false }, title = { Text("搜索历史") }, text = { LazyColumn(Modifier.heightIn(max = 360.dp)) { items(state.searchHistory) { value -> ListItem(headlineContent = { Text(value) }, modifier = Modifier.clickable { query = value; historyOpen = false; tab = 0; vm.search(value) }) }; if (state.searchHistory.isEmpty()) item { Text("没有搜索历史") } } }, confirmButton = { TextButton(onClick = { historyOpen = false }) { Text("关闭") } }, dismissButton = { TextButton(onClick = vm::clearSearchHistory) { Text("清除") } })
    }
    if (coverageOpen && page != null) {
        AlertDialog(onDismissRequest = { coverageOpen = false }, title = { Text("网页接入诊断") }, text = { LazyColumn(Modifier.heightIn(max = 380.dp)) { item { Text("已识别 ${page.forms.size} 张表单、${page.forms.sumOf { it.fields.size }} 个字段。") }; items(FilterKind.entries.filter { it != FilterKind.OTHER }) { kind -> Text(kind.display + when { page.forms.any { form -> form.fields.any { it.kind() == kind } } -> "：已识别静态字段"; page.linkFilter(kind) != null -> "：已识别网页筛选链接"; else -> "：未识别可提交字段" }) }; if (page.unmapped.isNotEmpty()) item { Text("未映射控件", style = MaterialTheme.typography.titleSmall) }; items(page.controlDiagnostics) { value -> ListItem(headlineContent = { Text(value.label) }, supportingContent = { Text(value.kind + " · " + value.reason) }) }; items(page.unmapped.filter { name -> page.controlDiagnostics.none { it.label == name } }) { value -> Text(value, Modifier.padding(vertical = 5.dp)) } } }, confirmButton = { TextButton(onClick = { coverageOpen = false }) { Text("关闭") } })
    }
    if (jumpOpen && page != null) {
        AlertDialog(onDismissRequest = { jumpOpen = false }, title = { Text("跳转页码") }, text = { Column { OutlinedTextField(jumpText, { jumpText = it.filter(Char::isDigit).take(6) }, label = { Text("页码") }, singleLine = true); page.lastPage?.let { Text("当前已发现页码上限：$it") } } }, confirmButton = { TextButton(onClick = { jumpText.toIntOrNull()?.let(vm::jump); jumpOpen = false }, enabled = jumpText.toIntOrNull()?.let { n -> page.jumpAddress(n) != null } == true) { Text("跳转") } }, dismissButton = { TextButton(onClick = { jumpOpen = false }) { Text("取消") } })
    }
    if (filterOpen && page != null && forms.isNotEmpty()) {
        val index = formIndex.coerceIn(forms.indices)
        val form = forms[index]
        FilterSheet(form, forms, index, { formIndex = it }, page.unmapped, onDismiss = { filterOpen = false }, onApply = { values -> filterOpen = false; vm.filter(form, values) })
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(form: FilterForm, forms: List<FilterForm>, index: Int, selectForm: (Int) -> Unit, unmapped: List<String>, onDismiss: () -> Unit, onApply: (Map<String, Set<String>>) -> Unit) {
    val drafts = remember(forms) { mutableStateMapOf<Int, Map<String, Set<String>>>().apply { forms.forEachIndexed { i, entry -> put(i, entry.appliedValues()) } } }
    val values = drafts[index].orEmpty()
    fun update(key: String, selected: Set<String>) { drafts[index] = drafts[index].orEmpty() + (key to selected) }
    var expanded by remember(form) { mutableStateOf("") }
    var optionQuery by remember(form, expanded) { mutableStateOf("") }
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).padding(horizontal = CatalogueSpacing.dialog).navigationBarsPadding().imePadding()) {
            Text("高级筛选", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = CatalogueSpacing.compact))
            if (forms.size > 1) {
                var show by remember { mutableStateOf(false) }
                Box { TextButton(onClick = { show = true }) { Text(form.label.ifBlank { "筛选组 ${index + 1}" }, maxLines = 1, overflow = TextOverflow.Ellipsis) }; DropdownMenu(expanded = show, onDismissRequest = { show = false }) { forms.forEachIndexed { i, item -> DropdownMenuItem(text = { Text(item.label) }, onClick = { selectForm(i); show = false }) } } }
            }
            Text("当前组 · 已修改 ${form.changedFields(values)} 项", style = MaterialTheme.typography.labelMedium)
            if (unmapped.isNotEmpty()) Text("部分网页选项暂未接入（${unmapped.size}）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f)) {
                form.fields.sortedBy { it.kind().ordinal }.forEach { field ->
                    val selected = values[field.key].orEmpty()
                    item(key = "field:" + field.key) {
                        if (field.text && field.inputType == "date") {
                            val date = parseDateField(selected.firstOrNull().orEmpty())
                            ListItem(headlineContent = { Text(field.displayLabel()) }, supportingContent = { Text(date?.toString() ?: "未选择日期") },
                                trailingContent = { TextButton(onClick = { update(field.key, emptySet()) }, enabled = selected.any { it.isNotBlank() }) { Text("清除") } },
                                modifier = Modifier.clickable {
                                    val initial = date ?: java.time.LocalDate.now()
                                    android.app.DatePickerDialog(context, { _, year, month, day ->
                                        val picked = java.time.LocalDate.of(year, month + 1, day)
                                        update(field.key, setOf(picked.toString()))
                                    }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                                })
                        } else if (field.text) {
                            OutlinedTextField(selected.firstOrNull().orEmpty(), { update(field.key, setOf(it)) }, label = { Text(field.displayLabel()) }, placeholder = { Text(field.placeholder) }, keyboardOptions = KeyboardOptions(keyboardType = if (field.inputType == "number" || field.inputType == "range") androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text), singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                            if (field.options.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(field.options.filter { it.label.contains(selected.firstOrNull().orEmpty(), true) || it.value == selected.firstOrNull() }.take(50)) { option -> AssistChip(onClick = { update(field.key, setOf(option.value)) }, label = { Text(option.label) }) }
                            }
                        } else {
                            ListItem(headlineContent = { Text(field.displayLabel()) }, supportingContent = { Text(field.options.filter { it.value in selected }.joinToString(", ") { it.label }.ifBlank { "默认" }, maxLines = 2, overflow = TextOverflow.Ellipsis) }, modifier = Modifier.clickable { expanded = if (expanded == field.key) "" else field.key })
                            if (expanded == field.key) {
                                if (field.options.size > 10) OutlinedTextField(optionQuery, { optionQuery = it }, label = { Text("搜索选项") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("已选 ${selected.count { it.isNotBlank() }} 项 · ${field.matchingOptions(optionQuery).size} 个选项", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                                    TextButton(onClick = { update(field.key, field.defaults) }) { Text("重置") }
                                }
                            }
                        }
                    }
                    if (expanded == field.key && !field.text) {
                        val matches = field.matchingOptions(optionQuery)
                        matches.groupBy { it.group }.forEach { (group, options) ->
                            if (group.isNotBlank()) item { Text(group, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 6.dp)) }
                            items(options) { option ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    update(field.key, if (field.multiple) { if (option.value in selected) selected - option.value else selected + option.value } else setOf(option.value))
                                }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (field.multiple) Checkbox(checked = option.value in selected, onCheckedChange = null) else RadioButton(selected = option.value in selected, onClick = null)
                                    Text(option.label, Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                        if (matches.isEmpty()) item { Text("没有匹配选项") }
                    }
                    item { HorizontalDivider() }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { drafts[index] = form.defaultValues(); expanded = "" }) { Text("默认") }
                TextButton(onClick = { drafts[index] = form.appliedValues(); expanded = "" }, enabled = form.changedFields(values) > 0) { Text("恢复") }
                TextButton(onClick = onDismiss) { Text("取消") }
                Button(onClick = { onApply(values) }, modifier = Modifier.weight(1f)) { Text("显示结果") }
            }
        }
    }
}
