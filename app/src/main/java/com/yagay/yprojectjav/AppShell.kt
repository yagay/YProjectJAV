package com.yagay.yprojectjav

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppShell(tab:AppTab,title:String,showNavigation:Boolean,canBack:Boolean,menuOpen:Boolean,
    onBack:()->Unit,onMenu:(Boolean)->Unit,onTab:(AppTab)->Unit,onHome:()->Unit,
    onRefresh:()->Unit,onCoverage:()->Unit,content:@Composable (PaddingValues)->Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sideNavigation=useSideNavigation(showNavigation,maxWidth.value,maxHeight.value,LocalDensity.current.fontScale)
        val icons=listOf(Icons.Default.Home,Icons.Default.List,Icons.Default.Favorite,Icons.Default.Person)
        Scaffold(
            topBar={
                TopAppBar(title={Text(title,maxLines=1)},
                    navigationIcon={if(canBack)IconButton(onClick=onBack){Icon(Icons.Default.ArrowBack,contentDescription="返回")}},
                    actions={
                        if(tab==AppTab.BROWSE)Box {
                            IconButton(onClick={onMenu(true)}){Icon(Icons.Default.MoreVert,contentDescription="更多")}
                            DropdownMenu(expanded=menuOpen,onDismissRequest={onMenu(false)}){
                                DropdownMenuItem(text={Text("首页")},onClick=onHome)
                                DropdownMenuItem(text={Text("刷新")},onClick=onRefresh)
                                DropdownMenuItem(text={Text("接入诊断")},onClick=onCoverage)
                            }
                        }
                    })
            },
            bottomBar={
                if(showNavigation&&!sideNavigation)NavigationBar {
                    AppTab.entries.forEachIndexed { index,destination ->
                        NavigationBarItem(selected=tab==destination,onClick={onTab(destination)},
                            icon={Icon(icons[index],contentDescription=null)},label={Text(destination.label)})
                    }
                }
            }
        ){ padding ->
            // Keep the content at the same composition position when the rail changes.
            Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)){
                if(sideNavigation)NavigationRail(windowInsets=WindowInsets(0,0,0,0)){
                    AppTab.entries.forEachIndexed { index,destination ->
                        NavigationRailItem(selected=tab==destination,onClick={onTab(destination)},
                            icon={Icon(icons[index],contentDescription=null)},label={Text(destination.label)})
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight()){content(PaddingValues(0.dp))}
            }
        }
    }
}
