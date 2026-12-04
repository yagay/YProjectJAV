package com.yagay.yprojectjav

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yagay.yprojectjav.catalog.*

/** Presents the existing dialogs without owning navigation or draft state. */
@Composable
internal fun AppDialogs(
    dialog:AppDialog,
    state:BrowseState,
    vm:CatalogViewModel,
    forms:List<FilterForm>,
    formIndex:Int,
    jumpText:String,
    linkFilterKind:String,
    onDismiss:()->Unit,
    onClearSearchHistory:()->Unit,
    onHistorySelected:(String)->Unit,
    onJumpText:(String)->Unit,
    onFormIndex:(Int)->Unit
) {
    val page=state.page
    if (dialog in setOf(AppDialog.CLEAR_HISTORY, AppDialog.CLEAR_SEARCH_HISTORY, AppDialog.CLEAR_DIRECTORY)) {
        val target = dialog
        ConfirmClearDialog(
            title = when(target) {
                AppDialog.CLEAR_HISTORY -> "清除浏览历史？"
                AppDialog.CLEAR_SEARCH_HISTORY -> "清除搜索历史？"
                else -> "清除已发现分类？"
            },
            message = if (target == AppDialog.CLEAR_DIRECTORY) "此操作只清除本地分类记录。" else "此操作不可撤销。",
            onDismiss = { onDismiss() },
            onConfirm = {
                when(target) {
                    AppDialog.CLEAR_HISTORY -> vm.clearHistory()
                    AppDialog.CLEAR_SEARCH_HISTORY -> vm.clearSearchHistory()
                    AppDialog.CLEAR_DIRECTORY -> vm.clearDirectory()
                    else -> Unit
                }
                onDismiss()
            }
        )
    }
    val linkGroup = page?.linkFilters?.firstOrNull { it.kind.name == linkFilterKind }
    if (dialog == AppDialog.LINK_FILTER && linkGroup != null) {
        AlertDialog(onDismissRequest = { onDismiss() }, title = { Text(linkGroup.kind.display) }, text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(linkGroup.links) { link ->
                    ListItem(headlineContent = { Text(link.label) }, modifier = Modifier.clickable { onDismiss(); vm.open(link.url) })
                }
            }
        }, confirmButton = { TextButton(onClick = { onDismiss() }) { Text("关闭") } })
    }
    if ((dialog == AppDialog.SORT) && page?.sortControl() != null) {
        val (form, field) = page.sortControl()!!
        AlertDialog(onDismissRequest = { onDismiss() }, title = { Text("排序方式") }, text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(field.options) { option -> ListItem(headlineContent = { Text(option.label) }, leadingContent = { RadioButton(selected = option.value in field.selected, onClick = null) }, modifier = Modifier.clickable { onDismiss(); vm.filter(form, form.fields.associate { it.key to if (it.key == field.key) setOf(option.value) else it.selected }) }) }
            }
        }, confirmButton = { TextButton(onClick = { onDismiss() }) { Text("取消") } })
    }
    if ((dialog == AppDialog.HISTORY)) {
        AlertDialog(onDismissRequest = { onDismiss() }, title = { Text("搜索历史") }, text = { LazyColumn(Modifier.heightIn(max = 360.dp)) { items(state.searchHistory) { value -> ListItem(headlineContent = { Text(value) }, modifier = Modifier.clickable { onDismiss(); onHistorySelected(value) }) }; if (state.searchHistory.isEmpty()) item { Text("没有搜索历史") } } }, confirmButton = { TextButton(onClick = { onDismiss() }) { Text("关闭") } }, dismissButton = { TextButton(onClick = { onClearSearchHistory() }) { Text("清除") } })
    }
    if ((dialog == AppDialog.COVERAGE) && page != null) {
        AlertDialog(onDismissRequest = { onDismiss() }, title = { Text("网页接入诊断") }, text = { LazyColumn(Modifier.heightIn(max = 380.dp)) { item { Text("已识别 ${page.forms.size} 张表单、${page.forms.sumOf { it.fields.size }} 个字段。") }; items(FilterKind.entries.filter { it != FilterKind.OTHER }) { kind -> Text(kind.display + when { page.forms.any { form -> form.fields.any { it.kind() == kind } } -> "：已识别静态字段"; page.linkFilter(kind) != null -> "：已识别网页筛选链接"; else -> "：未识别可提交字段" }) }; if (page.unmapped.isNotEmpty()) item { Text("未映射控件", style = MaterialTheme.typography.titleSmall) }; items(page.controlDiagnostics) { value -> ListItem(headlineContent = { Text(value.label) }, supportingContent = { Text(value.kind + " · " + value.reason) }) }; items(page.unmapped.filter { name -> page.controlDiagnostics.none { it.label == name } }) { value -> Text(value, Modifier.padding(vertical = 5.dp)) } } }, confirmButton = { TextButton(onClick = { onDismiss() }) { Text("关闭") } })
    }
    if ((dialog == AppDialog.JUMP) && page != null) {
        AlertDialog(onDismissRequest = { onDismiss() }, title = { Text("跳转页码") }, text = { Column { OutlinedTextField(jumpText, { onJumpText(it.filter(Char::isDigit).take(6)) }, label = { Text("页码") }, singleLine = true); page.lastPage?.let { Text("当前已发现页码上限：$it") } } }, confirmButton = { TextButton(onClick = { jumpText.toIntOrNull()?.let(vm::jump); onDismiss() }, enabled = jumpText.toIntOrNull()?.let { n -> page.jumpAddress(n) != null } == true) { Text("跳转") } }, dismissButton = { TextButton(onClick = { onDismiss() }) { Text("取消") } })
    }
    if ((dialog == AppDialog.FILTER) && page != null && forms.isNotEmpty()) {
        val index = formIndex.coerceIn(forms.indices)
        val form = forms[index]
        FilterSheet(form, forms, index, onFormIndex, page.unmapped, onDismiss = { onDismiss() }, onApply = { values -> onDismiss(); vm.filter(form, values) })
    }
}
