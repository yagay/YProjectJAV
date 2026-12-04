package com.yagay.yprojectjav

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
internal fun DiagnosticsScreen(state: BrowseState, vm: CatalogViewModel, onCoverage: () -> Unit, exportReport: (String, String) -> Unit) {
    val page = state.page
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item { TextButton(onClick = { onCoverage() }) { Text("网页接入情况") } }
        item { ListItem(headlineContent = { Text("导出网页结构诊断") }, supportingContent = { Text("仅保存控件结构，不包含搜索内容、账号或网页正文") }, modifier = Modifier.clickable(enabled = !page?.inspection.isNullOrBlank()) {
            exportReport("YProjectJAV-structure.txt", page?.inspection.orEmpty())
        }) }
        item { ListItem(headlineContent = { Text("分析公开 JavaScript") }, supportingContent = { Text(if (state.scriptLoading) "正在读取公开脚本…" else "仅静态分析，不执行脚本或请求候选接口") }, trailingContent = { if (state.scriptLoading) TextButton(onClick = vm::cancelScriptInspection) { Text("取消") } }, modifier = Modifier.clickable(enabled = page != null && !state.scriptLoading) { vm.inspectScripts() }) }
        if (state.scriptReport.isNotBlank()) item {
            ListItem(headlineContent = { Text("导出接口分析报告") }, supportingContent = { Text("V3 · 控件归属、候选声明及语法统计，不包含参数值") }, modifier = Modifier.clickable {
                exportReport("YProjectJAV-interface-report.txt", state.scriptReport)
            })
        }
        item { TextButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("YProjectJAV diagnostics", state.diagnostics.joinToString("\n")))
        }) { Text("复制日志") } }
        items(state.diagnostics.reversed()) { line -> Text(line, style = MaterialTheme.typography.bodySmall) }
    }
}
