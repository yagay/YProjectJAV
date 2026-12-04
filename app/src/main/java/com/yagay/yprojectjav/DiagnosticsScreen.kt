package com.yagay.yprojectjav

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun DiagnosticsScreen(state:BrowseState,vm:CatalogViewModel,onCoverage:()->Unit,exportReport:(String,String)->Unit) {
    val page=state.page
    val context=LocalContext.current
    val logs=remember(state.diagnostics){state.diagnostics.asReversed()}
    LazyColumn(contentPadding=PaddingValues(CatalogueSpacing.page),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            SettingsGroup("诊断工具") {
                SettingsRow("网页接入情况",enabled=page!=null,onClick=onCoverage)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("导出网页结构诊断","仅保存控件结构，不包含搜索内容、账号或网页正文",
                    enabled=!page?.inspection.isNullOrBlank(),onClick={exportReport("YProjectJAV-structure.txt",page?.inspection.orEmpty())})
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("分析公开 JavaScript",if(state.scriptLoading)"正在读取公开脚本…" else "仅静态分析，不执行脚本或请求候选接口",
                    enabled=page!=null&&!state.scriptLoading,onClick=vm::inspectScripts,
                    trailing={if(state.scriptLoading)TextButton(onClick=vm::cancelScriptInspection){Text("取消")}})
                if(state.scriptLoading)LoadingFeedback()
                if(state.scriptReport.isNotBlank()){
                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow("导出接口分析报告","V3 · 控件归属、候选声明及语法统计，不包含参数值",
                        onClick={exportReport("YProjectJAV-interface-report.txt",state.scriptReport)})
                }
            }
        }
        item {
            SettingsGroup("日志") {
                SettingsRow("复制日志","${logs.size} 条记录",enabled=logs.isNotEmpty(),onClick={
                    val ok=runCatching{
                        val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("YProjectJAV diagnostics",state.diagnostics.joinToString("\n")))
                    }.isSuccess
                    Toast.makeText(context,if(ok)"日志已复制" else "无法复制日志",Toast.LENGTH_SHORT).show()
                })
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
