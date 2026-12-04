package com.yagay.yprojectjav

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(state:BrowseState,vm:CatalogViewModel) {
    var clearDirectory by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding=PaddingValues(CatalogueSpacing.page),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item {
            SettingsGroup("外观") {
                Column(Modifier.padding(horizontal=16.dp,vertical=8.dp)) {
                    Text("主题",style=MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        listOf("跟随系统","浅色","深色").forEachIndexed { mode,label ->
                            FilterChip(selected=state.themeMode==mode,onClick={vm.themeMode(mode)},label={Text(label)})
                        }
                    }
                }
                if(android.os.Build.VERSION.SDK_INT>=31)SettingsRow("动态取色","使用系统壁纸配色",trailing={
                    Switch(checked=state.dynamicColors,onCheckedChange=vm::dynamicColors)
                })
            }
        }
        item {
            SettingsGroup("显示") {
                Column(Modifier.padding(horizontal=16.dp,vertical=8.dp)) {
                    Text("列表列数",style=MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        (1..3).forEach { n -> FilterChip(selected=n==state.columns,onClick={vm.columns(n)},label={Text("${n}列")}) }
                    }
                }
                SettingsRow("自动加载下一页",trailing={Switch(checked=state.autoPage,onCheckedChange=vm::autoPage)})
            }
        }
        item {
            SettingsGroup("存储") {
                SettingsRow(if(state.cacheClearing)"正在清除网络缓存" else "清除网络缓存",
                    subtitle=state.cacheMessage,enabled=!state.loading&&!state.scriptLoading&&!state.cacheClearing,onClick=vm::clearCache)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("清除已发现分类",onClick={clearDirectory=true})
            }
        }
    }
    if(clearDirectory)AlertDialog(onDismissRequest={clearDirectory=false},title={Text("清除已发现分类？")},text={Text("此操作只清除本地分类记录。")},
        confirmButton={TextButton(onClick={vm.clearDirectory();clearDirectory=false}){Text("清除")}},
        dismissButton={TextButton(onClick={clearDirectory=false}){Text("取消")}})
}
