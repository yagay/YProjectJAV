package com.yagay.yprojectjav

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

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
            val enabled by vm.onlineLtxEnabled.collectAsStateWithLifecycle()
            val concurrency by vm.onlineConcurrency.collectAsStateWithLifecycle()
            val realtime by vm.onlineRealtime.collectAsStateWithLifecycle()
            SettingsGroup("LTX 在线解析") {
                SettingsSwitchRow("在线自动检测",enabled,vm::setOnlineLtxEnabled,"仅检测当前可见及后续2个作品中带 AI DECENSORED 标识的磁力；不下载视频，不提交115任务")
                Column(Modifier.padding(horizontal=16.dp,vertical=8.dp)){
                    Text("快速查询并发",style=MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        listOf(2,4,6).forEach{count->
                            FilterChip(selected=concurrency==count,onClick={vm.setOnlineConcurrency(count)},enabled=enabled,label={Text("$count")})
                        }
                    }
                }
                SettingsSwitchRow("慢速实时解析",realtime,vm::setOnlineRealtime,"缓存未命中后独立排队，最多2个并发，不阻塞快速查询",enabled=enabled)
                SettingsRow("解析策略",subtitle="iTorrents、Torrage、BTCache 并行查询；快速请求3秒超时，实时接口18秒超时；异常服务自动暂停。")
                SettingsRow("隐私",subtitle="开启后第三方可获知所查询的磁力 Hash；关闭不影响已识别记录。")
            }
        }
        item {
            val link=LocalY115Mirror.current
            SettingsGroup("115 资源联动设置") {
                SettingsSwitchRow("启用115本地索引",link.enabled,{vm.y115Preference("enabled",it)},"仅使用本地 Hash 匹配")
                SettingsSwitchRow("隐藏115已有作品",state.hideOwned115,vm::hideOwned115,"隐藏带115封面标记的浏览结果；保留收藏和历史",enabled=link.enabled)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsSwitchRow("启动时自动同步",link.startup,{vm.y115Preference("startup",it)},enabled=link.enabled)
                SettingsSwitchRow("刷新列表时自动同步",link.refresh,{vm.y115Preference("refresh",it)},enabled=link.enabled)
                SettingsSwitchRow("返回 App 时自动同步",link.resume,{vm.y115Preference("resume",it)},enabled=link.enabled)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                Text("匹配范围",Modifier.padding(horizontal=16.dp,vertical=10.dp),style=MaterialTheme.typography.titleSmall)
                SettingsSwitchRow("临时下载",true,{},"始终包含 · ${link.count("temp")} 条",enabled=false)
                SettingsSwitchRow("手动保存",link.includeSaved,{vm.y115Preference("includeSaved",it)},"${link.count("saved")} 条",enabled=link.enabled)
                SettingsSwitchRow("已播放",link.includePlayed,{vm.y115Preference("includePlayed",it)},"${link.count("played")} 条",enabled=link.enabled)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                val time=link.snapshot.syncedAt.takeIf{it>0}?.let{java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}?:"尚未同步"
                val matched=remember(link){link.snapshot.entries.keys.count{link.status(it)!=null}}
                SettingsRow("已完成下载历史",subtitle="按磁力去重，文件移动或删除后仍保留记录",trailing={Text(if(link.historySupported)"${link.historyCount()} 条" else "未同步")})
                SettingsRow("本地磁力索引",trailing={Text("${link.snapshot.entries.size} 条")})
                SettingsRow("当前匹配范围",trailing={Text("$matched 条")})
                SettingsRow("最后同步时间",subtitle=time)
                SettingsRow("同步状态",subtitle=if(link.syncing)"正在读取 Y115 索引…" else link.message)
                if(link.syncing)LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal=16.dp))
                if(!link.live&&link.snapshot.entries.isNotEmpty())Text("历史缓存暂不用于已有标记",Modifier.padding(horizontal=16.dp,vertical=6.dp),style=MaterialTheme.typography.bodySmall)
                Button(onClick=vm::syncY115,enabled=link.enabled&&!link.syncing,modifier=Modifier.fillMaxWidth().padding(16.dp)){
                    Text(if(link.syncing)"正在同步…" else "立即同步115索引")
                }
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
