package com.yagay.yprojectjav

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: CatalogViewModel = viewModel()
            val themeMode by androidx.compose.runtime.remember(vm) { vm.state.map { it.themeMode }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = vm.state.value.themeMode)
            val dynamicColors by androidx.compose.runtime.remember(vm) { vm.state.map { it.dynamicColors }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = vm.state.value.dynamicColors)
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val dark = when (themeMode) { 1 -> false; 2 -> true; else -> systemDark }
            SideEffect {
                val bar = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            CatalogueTheme(dark, dynamicColors) { BrowseApp(vm) }
        }
    }
}
