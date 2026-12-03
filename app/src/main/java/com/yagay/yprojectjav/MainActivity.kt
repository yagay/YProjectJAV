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
                        if (page?.pages?.isNotEmpty() == true) TextButton(onClick = { tab = 1 }) { Text("跳页") }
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
                        EntryGrid(page?.entries.orEmpty(), state, { vm.open(it.url) }, vm::toggle, page?.next != null, vm::next)
                    }
                }
                1 -> {
                    LazyColumn(contentPadding = PaddingValues(12.dp)) {
                        item { Text("网页目录与分类", style = MaterialTheme.typography.titleLarge) }
                        if (page?.navigation.isNullOrEmpty()) item { Text("当前页面未发现可用分类。") }
                        items(page?.navigation.orEmpty()) { link -> ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { tab = 0; vm.open(link.url) }) }
                        if (page?.pages?.isNotEmpty() == true) item { Text("页码", style = MaterialTheme.typography.titleLarge) }
                        items(page?.pages.orEmpty()) { link -> TextButton(onClick = { tab = 0; vm.open(link.url) }) { Text(link.label) } }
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
    LaunchedEffect(nearEnd, entries.size, hasNext, state.loading, state.error) {
        if (nearEnd && hasNext && !state.loading && state.error == null) next()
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
            entry.facts.filterNot { it == entry.summary }.take(3).forEach { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
            TextButton(onClick = toggle) { Text(if (favorite) "已收藏" else "收藏") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(form: FilterForm, forms: List<FilterForm>, index: Int, selectForm: (Int) -> Unit, unmapped: List<String>, onDismiss: () -> Unit, onApply: (Map<String, Set<String>>) -> Unit) {
    val values = remember(form) { mutableStateMapOf<String, Set<String>>().apply { form.fields.forEach { put(it.key, it.selected) } } }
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
                    if (field.text) OutlinedTextField(selected.firstOrNull().orEmpty(), { values[field.key] = setOf(it) }, label = { Text(field.label) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    else {
                        ListItem(headlineContent = { Text(field.label) }, supportingContent = { Text(field.options.filter { it.value in selected }.joinToString(", ") { it.label }.ifBlank { "默认" }) }, modifier = Modifier.clickable { expanded = if (expanded == field.key) "" else field.key })
                        if (expanded == field.key) {
                            if (field.options.size > 10) OutlinedTextField(optionQuery, { optionQuery = it }, label = { Text("搜索选项") }, modifier = Modifier.fillMaxWidth())
                            field.options.filter { it.label.contains(optionQuery, true) }.forEach { option ->
                                Row(Modifier.fillMaxWidth().clickable { values[field.key] = if (field.multiple) { if (option.value in selected) selected - option.value else selected + option.value } else setOf(option.value) }.padding(vertical = 8.dp)) {
                                    if (field.multiple) Checkbox(checked = option.value in selected, onCheckedChange = null) else RadioButton(selected = option.value in selected, onClick = null)
                                    Text(option.label, Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { values.clear(); form.fields.forEach { values[it.key] = it.defaults } }) { Text("清除") }
                Button(onClick = { onApply(values.toMap()) }, modifier = Modifier.weight(1f)) { Text("应用筛选") }
            }
        }
    }
}
