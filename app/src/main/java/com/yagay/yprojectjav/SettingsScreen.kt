package com.yagay.yprojectjav

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsScreen(state: BrowseState, vm: CatalogViewModel) {
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item { Text("显示", style = MaterialTheme.typography.titleMedium) }
        item { Text("主题", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp)) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("跟随系统", "浅色", "深色").forEachIndexed { mode, label -> FilterChip(selected = state.themeMode == mode, onClick = { vm.themeMode(mode) }, label = { Text(label) }) } } }
        item { Text("列表列数", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp)) }
        item { Row { (1..3).forEach { n -> FilterChip(selected = n == state.columns, onClick = { vm.columns(n) }, label = { Text("${n}列") }, modifier = Modifier.padding(end = 8.dp)) } } }
        item { ListItem(headlineContent = { Text("自动加载下一页") }, trailingContent = { Switch(checked = state.autoPage, onCheckedChange = vm::autoPage) }) }
        item { HorizontalDivider(); Text("存储", style = MaterialTheme.typography.titleMedium); TextButton(onClick = vm::clearCache, enabled = !state.loading && !state.scriptLoading && !state.cacheClearing) { Text(if (state.cacheClearing) "正在清除网络缓存" else "清除网络缓存") }; state.cacheMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }; TextButton(onClick = vm::clearDirectory) { Text("清除已发现分类") } }
    }
}
