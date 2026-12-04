package com.yagay.yprojectjav

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun DiagnosticsScreen(state:BrowseState,vm:CatalogViewModel,onCoverage:()->Unit,exportReport:(String,String)->Unit,exportBusy:Boolean) {
    val page=state.page
    val context=LocalContext.current
    val logs by AppDiagnostics.recent.collectAsStateWithLifecycle()
    val logging by AppDiagnostics.enabled.collectAsStateWithLifecycle()
    val scope=rememberCoroutineScope()
    var reading by remember{mutableStateOf(false)}
    var confirmClear by remember{mutableStateOf(false)}
    if(confirmClear)ConfirmClearDialog("清除日志","仅清除诊断日志，不会清除索引、收藏或历史。",{confirmClear=false},{confirmClear=false;AppDiagnostics.clear()})
    SettingsPage(gap=12) {
        item {
            SettingsGroup("诊断工具") {
                SettingsRow("网页接入情况",enabled=page!=null,onClick=onCoverage)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("导出网页结构诊断","仅保存控件结构，不包含搜索内容、账号或网页正文",
                    enabled=!exportBusy&&!page?.inspection.isNullOrBlank(),onClick={exportReport("YProjectJAV-structure.txt",page?.inspection.orEmpty())})
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("分析公开 JavaScript",if(state.scriptLoading)"正在读取公开脚本…" else "仅静态分析，不执行脚本或请求候选接口",
                    enabled=page!=null&&!state.scriptLoading,onClick=vm::inspectScripts,
                    trailing={if(state.scriptLoading)TextButton(onClick=vm::cancelScriptInspection){Text("取消")}})
                if(state.scriptLoading)LoadingFeedback()
                if(state.scriptReport.isNotBlank()){
                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow("导出接口分析报告","V3 · 控件归属、候选声明及语法统计，不包含参数值",
                        enabled=!exportBusy,onClick={exportReport("YProjectJAV-interface-report.txt",state.scriptReport)})
                }
            }
        }
        item {
            if(exportBusy)StatusFeedback("报告导出正在进行")
            SettingsGroup("运行日志") {
                SettingsSwitchRow("记录诊断日志",logging,AppDiagnostics::setEnabled,"仅保存在本机；自动轮转，最多约1MB")
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("导出完整日志","包含115联动、磁力匹配、封面标记、缓存与异常；不含原始链接或账号凭证",
                    enabled=!exportBusy&&!reading,onClick={
                        scope.launch{
                            reading=true
                            try{
                                val report=withContext(Dispatchers.IO){AppDiagnostics.snapshot()}
                                val stamp=java.text.SimpleDateFormat("yyyyMMdd-HHmmss",java.util.Locale.ROOT).format(java.util.Date())
                                exportReport("YProjectJAV-diagnostic-$stamp.txt",report)
                            }finally{reading=false}
                        }
                    })
                SettingsRow("复制日志","最近 ${logs.size} 条记录",enabled=logs.isNotEmpty(),onClick={
                    val ok=runCatching{
                        val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("YProjectJAV diagnostics",logs.asReversed().joinToString("\n")))
                    }.isSuccess
                    Toast.makeText(context,if(ok)"日志已复制" else "无法复制日志",Toast.LENGTH_SHORT).show()
                })
                SettingsRow("清除日志",onClick={confirmClear=true})
            }
        }
        if(logs.isEmpty())item{EmptyFeedback("暂无诊断日志")}
        items(logs){line->
            SelectionContainer{
                Text(line,style=MaterialTheme.typography.bodySmall,modifier=Modifier.fillMaxWidth().padding(horizontal=8.dp))
            }
        }
    }
}
