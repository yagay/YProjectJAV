package com.yagay.yprojectjav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable

/** UI-only navigation state. Network and persistent records remain in the ViewModel. */
@Stable
internal class AppNavigationState(initial:NavigationSnapshot=NavigationSnapshot()) {
    val tab=mutableStateOf(initial.tab)
    val profile=mutableStateOf(initial.profile)
    val dialog=mutableStateOf(initial.dialog)

    fun select(destination:AppTab) {
        dialog.value=AppDialog.NONE
        tab.value=destination
    }

    fun snapshot():NavigationSnapshot = NavigationSnapshot(tab.value,profile.value,dialog.value)

    companion object {
        val Saver=listSaver<AppNavigationState,String>(
            save={it.snapshot().encode()},
            restore={AppNavigationState(NavigationSnapshot.decode(it))}
        )
    }
}

@Composable
internal fun rememberAppNavigationState():AppNavigationState =
    rememberSaveable(saver=AppNavigationState.Saver){AppNavigationState()}
