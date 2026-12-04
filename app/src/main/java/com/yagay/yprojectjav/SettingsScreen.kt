package com.yagay.yprojectjav

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(state:BrowseState,vm:CatalogViewModel,onClearDirectory:()->Unit) {
    SettingsPage(gap=16) {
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
                if(android.os.Build.VERSION.SDK_INT>=31)SettingsSwitchRow("动态取色",state.dynamicColors,vm::dynamicColors,"使用系统壁纸配色")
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
                SettingsSwitchRow("自动加载下一页",state.autoPage,vm::autoPage)
            }
        }
        item {
            val link=LocalY115Mirror.current
            SettingsGroup("115 资源联动") {
                SettingsSwitchRow("启用115本地索引",link.enabled,{vm.y115Preference("enabled",it)},"仅在本地匹配 Hash")
                SettingsSwitchRow("启动时同步",link.startup,{vm.y115Preference("startup",it)})
                SettingsSwitchRow("刷新列表时同步",link.refresh,{vm.y115Preference("refresh",it)})
                SettingsSwitchRow("返回 App 时同步",link.resume,{vm.y115Preference("resume",it)})
                val time=link.snapshot.syncedAt.takeIf{it>0}?.let{java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}?:"尚无"
                SettingsRow(if(link.syncing)"同步中…" else "立即同步115索引",subtitle=link.message+" · 本地 "+link.snapshot.entries.size+" 条 · "+time,enabled=link.enabled&&!link.syncing,onClick=vm::syncY115)
                if(!link.live&&link.snapshot.entries.isNotEmpty())Text("历史缓存暂不用于已有标记",Modifier.padding(horizontal=16.dp,vertical=6.dp),style=MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SettingsGroup("存储") {
                SettingsRow(if(state.cacheClearing)"正在清除网络缓存" else "清除网络缓存",
                    subtitle=state.cacheMessage,enabled=!state.loading&&!state.scriptLoading&&!state.cacheClearing,onClick=vm::clearCache)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("清除已发现分类",onClick=onClearDirectory)
            }
        }
    }
}
