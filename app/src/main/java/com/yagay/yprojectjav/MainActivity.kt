package com.yagay.yprojectjav

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

class MainActivity : ComponentActivity() {
    private val vm by lazy { ViewModelProvider(this)[CatalogViewModel::class.java] }
    override fun onResume() { super.onResume(); vm.onAppResumed() }
    override fun onPause() { vm.onAppPaused(); super.onPause() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mirror by vm.y115.collectAsStateWithLifecycle()
            val workHashes by vm.workMagnetHashes.collectAsStateWithLifecycle()
            val appearance by remember(vm) {
                vm.state.map { it.themeMode to it.dynamicColors }.distinctUntilChanged()
            }.collectAsStateWithLifecycle(initialValue = vm.state.value.let { it.themeMode to it.dynamicColors })
            val (themeMode, dynamicColors) = appearance
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val dark = when (themeMode) { 1 -> false; 2 -> true; else -> systemDark }
            SideEffect {
                val bar = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            CatalogueTheme(dark, dynamicColors) {
                CompositionLocalProvider(LocalY115Mirror provides mirror,LocalWorkMagnetHashes provides workHashes) { BrowseApp(vm) }
            }
        }
    }
}
