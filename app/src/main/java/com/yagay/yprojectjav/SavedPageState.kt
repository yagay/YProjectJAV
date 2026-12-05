package com.yagay.yprojectjav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

/** Keep a bounded set of transient UI snapshots, not an ever-growing Bundle. */
internal class SavedPageState(
    private val holder:SaveableStateHolder,
    private val activate:(String)->Unit
) {
    @Composable
    fun SaveableStateProvider(key:String,content:@Composable ()->Unit) {
        holder.SaveableStateProvider(key,content)
        SideEffect{activate(key)}
    }
}

@Composable
internal fun rememberSavedPageState():SavedPageState {
    val holder=rememberSaveableStateHolder()
    var keys by rememberSaveable{mutableStateOf(arrayListOf<String>())}
    return remember(holder){
        SavedPageState(holder){active->
            val result=retainPageState(keys,active)
            result.evicted.forEach(holder::removeState)
            if(keys!=result.retained)keys=ArrayList(result.retained)
        }
    }
}
