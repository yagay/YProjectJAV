package com.yagay.yprojectjav

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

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

