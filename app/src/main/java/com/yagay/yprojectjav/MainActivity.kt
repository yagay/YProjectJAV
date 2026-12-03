package com.yagay.yprojectjav

import android.os.Bundle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.yagay.yprojectjav.catalog.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = androidx.compose.foundation.isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) { BrowseApp() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseApp(vm: CatalogViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val page = state.page
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var formIndex by rememberSaveable { mutableIntStateOf(0) }
    var directoryQuery by rememberSaveable { mutableStateOf("") }
    var jumpOpen by rememberSaveable { mutableStateOf(false) }
    var jumpText by rememberSaveable { mutableStateOf("") }
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    var coverageOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(tab != 0 || state.canBack) { if (tab != 0) tab = 0 else vm.back() }
    Scaffold(topBar = { TopAppBar(title = { Text("YProjectJAV") }, actions = {
        if (state.canBack) TextButton(onClick = { tab = 0; vm.back() }) { Text("返回") }
        TextButton(onClick = { tab = 0; vm.home() }) { Text("首页") }
    }) }, bottomBar = {
        NavigationBar {
            listOf("浏览", "分类", "收藏", "历史", "设置").forEachIndexed { i, title ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(listOf("⌂", "▤", "♡", "◷", "⚙")[i]) }, label = { Text(title) })
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> {
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(query, { query = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("搜索") })
                        Button(onClick = { vm.search(query) }, modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically)) { Text("搜索") }
                    }
                    Row(Modifier.padding(horizontal = 12.dp)) {
                        TextButton(onClick = { filterOpen = true }, enabled = page?.forms?.isNotEmpty() == true) { Text("筛选 / 排序") }
                        TextButton(onClick = { vm.retry() }) { Text("刷新") }
                        TextButton(onClick = { historyOpen = true }) { Text("搜索历史") }
                        if (page?.pages?.isNotEmpty() == true) TextButton(onClick = { jumpText = page.currentPage.toString(); jumpOpen = true }) { Text("跳页") }
                    }
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { AssistChip(onClick = { vm.home() }, label = { Text("首页") }) }
                        item { AssistChip(onClick = { vm.ranking() }, label = { Text("排行榜") }) }
                        items(page?.groups?.firstOrNull { it.label == "排行榜" }?.links.orEmpty()) { link -> AssistChip(onClick = { vm.open(link.url) }, label = { Text(link.label) }) }
                        items(page?.groups?.firstOrNull { it.label == "标签与分类" }?.links.orEmpty().take(12)) { link -> AssistChip(onClick = { vm.open(link.url) }, label = { Text(link.label) }) }
                    }
                    if (page != null && page.detail == null) {
                        if (page.heading.isNotBlank()) Text(page.heading, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("第 ${page.currentPage} 页 · 已加载 ${page.entries.size} 条", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelMedium)
                        if (page.unmapped.isNotEmpty()) TextButton(onClick = { coverageOpen = true }) { Text("未映射网页选项 ${page.unmapped.size} 项") }
                    }
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.error?.let { message ->
                        Row(Modifier.padding(12.dp)) { Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error); TextButton(onClick = { vm.retry() }) { Text("重试") } }
                    }
                    val detail = page?.detail
                    if (detail != null) {
                        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { EntryCard(detail, state.favorites.any { it.url == detail.url }, {}, { vm.toggle(detail) }) }
                            if (page.description.isNotBlank()) item { Text(page.description) }
                            items(detail.facts) { fact -> Text(fact, style = MaterialTheme.typography.bodyMedium) }
                            items(detail.related) { link -> TextButton(onClick = { vm.open(link.url) }) { Text(link.label) } }
                            if (page.entries.any { it.url != detail.url }) item { Text("相关资料", style = MaterialTheme.typography.titleLarge) }
                            items(page.entries.filter { it.url != detail.url }) { entry -> EntryCard(entry, state.favorites.any { it.url == entry.url }, { vm.open(entry.url) }, { vm.toggle(entry) }) }
                            items(page.navigation) { link -> TextButton(onClick = { vm.open(link.url) }) { Text(link.label) } }
                        }
                    } else {
                        if (page != null && page.entries.isEmpty() && page.navigation.isNotEmpty()) {
                            LazyColumn(contentPadding = PaddingValues(12.dp)) {
                                page.groups.forEach { group ->
                                    item { Text(group.label, style = MaterialTheme.typography.titleMedium) }
                                    items(group.links) { link -> ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { vm.open(link.url) }) }
                                }
                                if (page.next != null) item { OutlinedButton(onClick = vm::next, enabled = !state.loading) { Text("加载下一页") } }
                            }
                        } else key(state.browseRoot) { EntryGrid(page?.entries.orEmpty(), state, { vm.open(it.url) }, vm::toggle, page?.next != null, vm::next) }
                    }
                }
                1 -> {
                    OutlinedTextField(directoryQuery, { directoryQuery = it }, label = { Text("搜索已发现的分类") }, modifier = Modifier.fillMaxWidth().padding(12.dp), singleLine = true)
                    val groups = state.directory.filter { it.label.contains(directoryQuery, true) }.groupBy { ProjectSource.groupOf(it.url) ?: "其他" }
                    var expandedGroup by rememberSaveable { mutableStateOf("标签与分类") }
                    LazyColumn(contentPadding = PaddingValues(12.dp)) {
                        item { ListItem(headlineContent = { Text("排行榜") }, supportingContent = { Text("网站提供的不同时间范围") }, modifier = Modifier.clickable { tab = 0; vm.ranking() }) }
                        groups.forEach { (label, links) ->
                            item { ListItem(headlineContent = { Text(label) }, supportingContent = { Text("${links.size} 项 · 点击展开") }, modifier = Modifier.clickable { expandedGroup = if (expandedGroup == label) "" else label }) }
                            if (expandedGroup == label || directoryQuery.isNotBlank()) items(links) { link -> ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { tab = 0; vm.open(link.url) }) }
                        }
                        if (groups.isEmpty()) item { Text("尚未发现匹配的分类。") }
                    }
                }
                2 -> EntryGrid(state.favorites, state, { tab = 0; vm.open(it.url) }, vm::toggle)
                3 -> {
                    TextButton(onClick = vm::clearHistory) { Text("清除历史") }
                    EntryGrid(state.history, state, { tab = 0; vm.open(it.url) }, vm::toggle)
                }
                4 -> {
                    val context = LocalContext.current
                    LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        item { Text("布局", style = MaterialTheme.typography.titleLarge) }
                        item { Row { (1..3).forEach { n -> FilterChip(selected = n == state.columns, onClick = { vm.columns(n) }, label = { Text("${n}列") }, modifier = Modifier.padding(end = 8.dp)) } } }
                        item { ListItem(headlineContent = { Text("自动加载下一页") }, trailingContent = { Switch(checked = state.autoPage, onCheckedChange = vm::autoPage) }) }
                        item { Text("缓存与目录", style = MaterialTheme.typography.titleLarge); TextButton(onClick = vm::clearCache) { Text("清除网络缓存") }; TextButton(onClick = vm::clearDirectory) { Text("清除已发现分类") } }
                        item { Text("诊断日志", style = MaterialTheme.typography.titleLarge); TextButton(onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("YProjectJAV diagnostics", state.diagnostics.joinToString("\n")))
                        }) { Text("复制日志") } }
                        items(state.diagnostics.reversed()) { line -> Text(line, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
    if (historyOpen) {
        AlertDialog(onDismissRequest = { historyOpen = false }, title = { Text("搜索历史") }, text = { LazyColumn(Modifier.heightIn(max = 360.dp)) { items(state.searchHistory) { value -> ListItem(headlineContent = { Text(value) }, modifier = Modifier.clickable { query = value; historyOpen = false; vm.search(value) }) }; if (state.searchHistory.isEmpty()) item { Text("没有搜索历史") } } }, confirmButton = { TextButton(onClick = { historyOpen = false }) { Text("关闭") } }, dismissButton = { TextButton(onClick = vm::clearSearchHistory) { Text("清除") } })
    }
    if (coverageOpen && page != null) {
        AlertDialog(onDismissRequest = { coverageOpen = false }, title = { Text("网页接入诊断") }, text = { LazyColumn(Modifier.heightIn(max = 380.dp)) { item { Text("已识别 ${page.forms.size} 张表单、${page.forms.sumOf { it.fields.size }} 个字段。以下控件尚未映射，不能保证与网站完全一致。") }; items(page.unmapped) { value -> Text(value, Modifier.padding(vertical = 5.dp)) } } }, confirmButton = { TextButton(onClick = { coverageOpen = false }) { Text("关闭") } })
    }
    if (jumpOpen && page != null) {
        AlertDialog(onDismissRequest = { jumpOpen = false }, title = { Text("跳转页码") }, text = { Column { OutlinedTextField(jumpText, { jumpText = it.filter(Char::isDigit).take(6) }, label = { Text("页码") }, singleLine = true); page.lastPage?.let { Text("当前已发现页码上限：$it") } } }, confirmButton = { TextButton(onClick = { jumpText.toIntOrNull()?.let(vm::jump); jumpOpen = false }, enabled = jumpText.toIntOrNull()?.let { n -> page.pages.any { it.label.trim().toIntOrNull() == n } || n in 1..(page.lastPage ?: 0) } == true) { Text("跳转") } }, dismissButton = { TextButton(onClick = { jumpOpen = false }) { Text("取消") } })
    }
    if (filterOpen && page != null && page.forms.isNotEmpty()) {
        val index = formIndex.coerceIn(page.forms.indices)
        val form = page.forms[index]
        FilterSheet(form, page.forms, index, { formIndex = it }, page.unmapped, onDismiss = { filterOpen = false }, onApply = { values -> filterOpen = false; vm.filter(form, values) })
    }
}

@Composable
private fun EntryGrid(entries: List<Entry>, state: BrowseState, open: (Entry) -> Unit, toggle: (Entry) -> Unit, hasNext: Boolean = false, next: () -> Unit = {}) {
    val grid = rememberLazyGridState()
    val favorites = remember(state.favorites) { state.favorites.map { it.url }.toSet() }
    val nearEnd by remember(entries.size, grid) { derivedStateOf { entries.isNotEmpty() && (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= entries.size - 3 } }
    LaunchedEffect(nearEnd, entries.size, hasNext, state.loading, state.error, state.autoPage) {
        if (state.autoPage && nearEnd && hasNext && !state.loading && state.error == null) next()
    }
    LazyVerticalGrid(columns = GridCells.Fixed(state.columns), state = grid, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(entries, key = { it.url }) { entry -> EntryCard(entry, entry.url in favorites, { open(entry) }, { toggle(entry) }) }
        if (entries.isEmpty() && !state.loading) item(span = { GridItemSpan(maxLineSpan) }) { Text("没有可显示的资料。") }
        if (hasNext) item(span = { GridItemSpan(maxLineSpan) }) { OutlinedButton(onClick = next, enabled = !state.loading) { Text("加载下一页") } }
    }
}

@Composable
private fun EntryCard(entry: Entry, favorite: Boolean, open: () -> Unit, toggle: () -> Unit) {
    ElevatedCard(onClick = open) {
        if (entry.image.isNotBlank()) AsyncImage(model = entry.image, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1.45f), contentScale = ContentScale.Fit)
        Column(Modifier.padding(10.dp)) {
            Text(entry.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            if (entry.summary.isNotBlank()) Text(entry.summary, maxLines = 2, style = MaterialTheme.typography.bodySmall)
            entry.facts.filterNot { it == entry.summary }.take(5).forEach { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
            TextButton(onClick = toggle) { Text(if (favorite) "已收藏" else "收藏") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(form: FilterForm, forms: List<FilterForm>, index: Int, selectForm: (Int) -> Unit, unmapped: List<String>, onDismiss: () -> Unit, onApply: (Map<String, Set<String>>) -> Unit) {
    val drafts = remember(forms) { mutableStateMapOf<Int, Map<String, Set<String>>>().apply { forms.forEachIndexed { i, entry -> put(i, entry.fields.associate { it.key to it.selected }) } } }
    val values = drafts[index].orEmpty()
    fun update(key: String, selected: Set<String>) { drafts[index] = drafts[index].orEmpty() + (key to selected) }
    var expanded by remember(form) { mutableStateOf("") }
    var optionQuery by remember(expanded) { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).padding(16.dp)) {
            Text("网页筛选", style = MaterialTheme.typography.titleLarge)
            if (forms.size > 1) {
                var show by remember { mutableStateOf(false) }
                Box { TextButton(onClick = { show = true }) { Text("表单 ${index + 1} / ${forms.size}") }; DropdownMenu(expanded = show, onDismissRequest = { show = false }) { forms.forEachIndexed { i, item -> DropdownMenuItem(text = { Text(item.label) }, onClick = { selectForm(i); show = false }) } } }
            }
            if (unmapped.isNotEmpty()) Text("有 ${unmapped.size} 项未映射控件，详见日志。", style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.weight(1f)) {
                items(form.fields, key = { it.key }) { field ->
                    val selected = values[field.key].orEmpty()
                    if (field.text) {
                        OutlinedTextField(selected.firstOrNull().orEmpty(), { update(field.key, setOf(it)) }, label = { Text(field.label) }, placeholder = { Text(field.placeholder) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                        if (field.options.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(field.options.filter { it.label.contains(selected.firstOrNull().orEmpty(), true) || it.value == selected.firstOrNull() }.take(50)) { option -> AssistChip(onClick = { update(field.key, setOf(option.value)) }, label = { Text(option.label) }) } }
                    }
                    else {
                        ListItem(headlineContent = { Text(field.label) }, supportingContent = { Text(field.options.filter { it.value in selected }.joinToString(", ") { it.label }.ifBlank { "默认" }) }, modifier = Modifier.clickable { expanded = if (expanded == field.key) "" else field.key })
                        if (expanded == field.key) {
                            if (field.options.size > 10) OutlinedTextField(optionQuery, { optionQuery = it }, label = { Text("搜索选项") }, modifier = Modifier.fillMaxWidth())
                            Text("匹配选项 ${field.options.count { it.label.contains(optionQuery, true) || it.group.contains(optionQuery, true) }} 项", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    HorizontalDivider()
                }
                val active = form.fields.firstOrNull { it.key == expanded && !it.text }
                if (active != null) {
                    val selected = values[active.key].orEmpty()
                    val matches = active.options.filter { it.label.contains(optionQuery, true) || it.group.contains(optionQuery, true) }
                    item { Text(active.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp)) }
                    matches.groupBy { it.group }.forEach { (group, options) ->
                        if (group.isNotBlank()) item { Text(group, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 6.dp)) }
                        items(options) { option ->
                            Row(Modifier.fillMaxWidth().clickable {
                                update(active.key, if (active.multiple) { if (option.value in selected) selected - option.value else selected + option.value } else setOf(option.value))
                            }.padding(vertical = 8.dp)) {
                                if (active.multiple) Checkbox(checked = option.value in selected, onCheckedChange = null) else RadioButton(selected = option.value in selected, onClick = null)
                                Text(option.label, Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                    if (matches.isEmpty()) item { Text("没有匹配选项") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { drafts[index] = form.fields.associate { it.key to it.defaults } }) { Text("清除") }
                Button(onClick = { onApply(values) }, modifier = Modifier.weight(1f)) { Text("应用筛选") }
            }
        }
    }
}
