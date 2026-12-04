package com.yagay.yprojectjav

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsGroup(title:String, content:@Composable ColumnScope.()->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(title,style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(horizontal=4.dp))
        Card(shape=MaterialTheme.shapes.large,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)) { Column(content=content) }
    }
}

@Composable
internal fun SettingsRow(title:String,subtitle:String?=null,enabled:Boolean=true,onClick:(()->Unit)?=null,trailing:@Composable (()->Unit)?=null) {
    val supporting: (@Composable ()->Unit)? = subtitle?.let { value -> @Composable { Text(value) } }
    ListItem(headlineContent={Text(title,color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha=0.38f))},
        supportingContent=supporting,trailingContent=trailing,
        colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.surfaceContainer),
        modifier=Modifier.fillMaxWidth().then(if(onClick!=null)Modifier.clickable(enabled=enabled,onClick=onClick) else Modifier))
}

@Composable
internal fun StatusFeedback(message:String,error:Boolean=false,action:(()->Unit)?=null) {
    Surface(modifier=Modifier.fillMaxWidth().padding(horizontal=CatalogueSpacing.page,vertical=4.dp),shape=MaterialTheme.shapes.medium,
        color=if(error)MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor=if(error)MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant) {
        if(LocalDensity.current.fontScale>=1.3f){
            Column(Modifier.padding(horizontal=12.dp,vertical=8.dp)){
                Text(message,style=MaterialTheme.typography.bodySmall)
                if(action!=null)TextButton(onClick=action,modifier=Modifier.align(Alignment.End)){Text("重试")}
            }
        }else Row(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(message,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
            if(action!=null)TextButton(onClick=action){Text("重试")}
        }
    }
}
@Composable
internal fun LoadingFeedback() { LinearProgressIndicator(Modifier.fillMaxWidth()) }

@Composable
internal fun EmptyFeedback(message:String) {
    Box(Modifier.fillMaxWidth().padding(vertical=28.dp,horizontal=16.dp),contentAlignment=Alignment.Center) {
        Text(message,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
internal fun ProfileScreen(historyCount:Int,onHistory:()->Unit,onSearchHistory:()->Unit,onSettings:()->Unit,onDiagnostics:()->Unit) {
    LazyColumn(contentPadding=PaddingValues(CatalogueSpacing.page),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item {
            SettingsGroup("记录") {
                SettingsRow("浏览历史","$historyCount 条",onClick=onHistory)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("搜索历史",onClick=onSearchHistory)
            }
        }
        item {
            SettingsGroup("应用") {
                SettingsRow("设置",onClick=onSettings)
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("诊断",onClick=onDiagnostics)
            }
        }
    }
}

@Composable
internal fun ConfirmClearDialog(title:String,message:String,onDismiss:()->Unit,onConfirm:()->Unit) {
    AlertDialog(onDismissRequest=onDismiss,title={Text(title)},text={Text(message)},
        confirmButton={TextButton(onClick=onConfirm){Text("清除")}},
        dismissButton={TextButton(onClick=onDismiss){Text("取消")}})
}

@Composable
internal fun SettingsSwitchRow(title:String,checked:Boolean,onCheckedChange:(Boolean)->Unit,subtitle:String?=null,enabled:Boolean=true) {
    val supporting: (@Composable ()->Unit)? = subtitle?.let { value -> @Composable { Text(value) } }
    ListItem(
        headlineContent={Text(title,color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha=0.38f))},
        supportingContent=supporting,
        trailingContent={Switch(checked=checked,onCheckedChange=null,enabled=enabled)},
        colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.surfaceContainer),
        modifier=Modifier.fillMaxWidth().toggleable(value=checked,enabled=enabled,role=Role.Switch,onValueChange=onCheckedChange)
    )
}
