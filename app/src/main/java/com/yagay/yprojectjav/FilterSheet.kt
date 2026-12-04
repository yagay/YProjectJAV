package com.yagay.yprojectjav

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yagay.yprojectjav.catalog.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(form: FilterForm, forms: List<FilterForm>, index: Int, selectForm: (Int) -> Unit, unmapped: List<String>, onDismiss: () -> Unit, onApply: (Map<String, Set<String>>) -> Unit) {
    val drafts = remember(forms) { mutableStateMapOf<Int, Map<String, Set<String>>>().apply { forms.forEachIndexed { i, entry -> put(i, entry.appliedValues()) } } }
    val values = drafts[index].orEmpty()
    fun update(key: String, selected: Set<String>) { drafts[index] = drafts[index].orEmpty() + (key to selected) }
    var expanded by remember(form) { mutableStateOf("") }
    var optionQuery by remember(form, expanded) { mutableStateOf("") }
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).padding(horizontal = CatalogueSpacing.dialog).navigationBarsPadding().imePadding()) {
            Text("高级筛选", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = CatalogueSpacing.compact))
            if (forms.size > 1) {
                var show by remember { mutableStateOf(false) }
                Box { TextButton(onClick = { show = true }) { Text(form.label.ifBlank { "筛选组 ${index + 1}" }, maxLines = 1, overflow = TextOverflow.Ellipsis) }; DropdownMenu(expanded = show, onDismissRequest = { show = false }) { forms.forEachIndexed { i, item -> DropdownMenuItem(text = { Text(item.label) }, onClick = { selectForm(i); show = false }) } } }
            }
            Text("当前组 · 已修改 ${form.changedFields(values)} 项", style = MaterialTheme.typography.labelMedium)
            if (unmapped.isNotEmpty()) Text("部分网页选项暂未接入（${unmapped.size}）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f)) {
                form.fields.sortedBy { it.kind().ordinal }.forEach { field ->
                    val selected = values[field.key].orEmpty()
                    item(key = "field:" + field.key) {
                        if (field.text && field.inputType == "date") {
                            val date = parseDateField(selected.firstOrNull().orEmpty())
                            ListItem(headlineContent = { Text(field.displayLabel()) }, supportingContent = { Text(date?.toString() ?: "未选择日期") },
                                trailingContent = { TextButton(onClick = { update(field.key, emptySet()) }, enabled = selected.any { it.isNotBlank() }) { Text("清除") } },
                                modifier = Modifier.clickable {
                                    val initial = date ?: java.time.LocalDate.now()
                                    android.app.DatePickerDialog(context, { _, year, month, day ->
                                        val picked = java.time.LocalDate.of(year, month + 1, day)
                                        update(field.key, setOf(picked.toString()))
                                    }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                                })
                        } else if (field.text) {
                            OutlinedTextField(selected.firstOrNull().orEmpty(), { update(field.key, setOf(it)) }, label = { Text(field.displayLabel()) }, placeholder = { Text(field.placeholder) }, keyboardOptions = KeyboardOptions(keyboardType = if (field.inputType == "number" || field.inputType == "range") androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text), singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                            if (field.options.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(field.options.filter { it.label.contains(selected.firstOrNull().orEmpty(), true) || it.value == selected.firstOrNull() }.take(50)) { option -> AssistChip(onClick = { update(field.key, setOf(option.value)) }, label = { Text(option.label) }) }
                            }
                        } else {
                            ListItem(headlineContent = { Text(field.displayLabel()) }, supportingContent = { Text(field.options.filter { it.value in selected }.joinToString(", ") { it.label }.ifBlank { "默认" }, maxLines = 2, overflow = TextOverflow.Ellipsis) }, modifier = Modifier.clickable { expanded = if (expanded == field.key) "" else field.key })
                            if (expanded == field.key) {
                                if (field.options.size > 10) OutlinedTextField(optionQuery, { optionQuery = it }, label = { Text("搜索选项") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("已选 ${selected.count { it.isNotBlank() }} 项 · ${field.matchingOptions(optionQuery).size} 个选项", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                                    TextButton(onClick = { update(field.key, field.defaults) }) { Text("重置") }
                                }
                            }
                        }
                    }
                    if (expanded == field.key && !field.text) {
                        val matches = field.matchingOptions(optionQuery)
                        matches.groupBy { it.group }.forEach { (group, options) ->
                            if (group.isNotBlank()) item { Text(group, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 6.dp)) }
                            items(options) { option ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    update(field.key, if (field.multiple) { if (option.value in selected) selected - option.value else selected + option.value } else setOf(option.value))
                                }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (field.multiple) Checkbox(checked = option.value in selected, onCheckedChange = null) else RadioButton(selected = option.value in selected, onClick = null)
                                    Text(option.label, Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                        if (matches.isEmpty()) item { Text("没有匹配选项") }
                    }
                    item { HorizontalDivider() }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { drafts[index] = form.defaultValues(); expanded = "" }) { Text("默认") }
                TextButton(onClick = { drafts[index] = form.appliedValues(); expanded = "" }, enabled = form.changedFields(values) > 0) { Text("恢复") }
                TextButton(onClick = onDismiss) { Text("取消") }
                Button(onClick = { onApply(values) }, modifier = Modifier.weight(1f)) { Text("显示结果") }
            }
        }
    }
}
