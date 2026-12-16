package com.yagay.yprojectjav

import android.os.Bundle
import android.net.Uri
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val popupMinimized=mutableStateOf(false)
    private var popupQuery:Job?=null
    private fun updatePopup(){
        popupQuery?.cancel()
        popupQuery=lifecycleScope.launch{
            popupMinimized.value=withContext(Dispatchers.IO){
                runCatching{
                    contentResolver.query(Uri.parse("content://com.yagay.y115.magnetindex/popup"),null,null,null,null)?.use{
                        it.moveToFirst()&&it.getInt(0)==1
                    }?:false
                }.getOrDefault(false)
            }
        }
    }
    private fun restorePopup(){
        try{
            startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("nap511://command?resume=magnet")).setPackage("com.yagay.y115"))
        }catch(_:Exception){popupMinimized.value=false}
    }
    override fun onResume() { super.onResume(); vm.onAppResumed();updatePopup() }
    override fun onPause() { popupQuery?.cancel();vm.onAppPaused(); super.onPause() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mirror by vm.y115.collectAsStateWithLifecycle()
            val ownership by vm.ownershipHashes.collectAsStateWithLifecycle()
            val workHashes by vm.workMagnetHashes.collectAsStateWithLifecycle()
            val ltxHashes by vm.workLtxHashes.collectAsStateWithLifecycle()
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
                CompositionLocalProvider(LocalY115Mirror provides mirror,LocalOwnershipHashes provides ownership,LocalWorkMagnetHashes provides workHashes,LocalWorkLtxHashes provides ltxHashes) { BrowseApp(vm,popupMinimized.value,::restorePopup) }
            }
        }
    }
}
