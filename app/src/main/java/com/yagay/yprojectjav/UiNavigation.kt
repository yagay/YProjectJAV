package com.yagay.yprojectjav

internal enum class AppTab(val label:String) { BROWSE("浏览"), DIRECTORY("分类"), FAVORITES("收藏"), PROFILE("我的") }
internal enum class ProfilePage(val title:String) { HOME("我的"), HISTORY("浏览历史"), SETTINGS("设置"), DIAGNOSTICS("诊断") }
internal enum class AppDialog { NONE, FILTER, SORT, LINK_FILTER, HISTORY, COVERAGE, JUMP, MENU, CLEAR_HISTORY, CLEAR_SEARCH_HISTORY, CLEAR_DIRECTORY }
internal enum class BackDestination { CLOSE_DIALOG, PROFILE_HOME, BROWSE, PAGE_BACK, NONE }

internal fun backDestination(tab:AppTab,profile:ProfilePage,dialog:AppDialog,canBack:Boolean):BackDestination = when {
    dialog != AppDialog.NONE -> BackDestination.CLOSE_DIALOG
    tab == AppTab.PROFILE && profile != ProfilePage.HOME -> BackDestination.PROFILE_HOME
    tab != AppTab.BROWSE -> BackDestination.BROWSE
    canBack -> BackDestination.PAGE_BACK
    else -> BackDestination.NONE
}

/** Choose the rail only when there is enough room for its labels at the current font scale. */
internal fun useSideNavigation(visible:Boolean,widthDp:Float,heightDp:Float,fontScale:Float):Boolean =
    visible && widthDp >= 600f && heightDp >= 360f * fontScale.coerceAtLeast(1f)

/** A modal whose backing data disappeared cannot consume the system back action. */
internal fun availableDialog(dialog:AppDialog,hasPage:Boolean,hasForms:Boolean,hasSort:Boolean,hasLinkGroup:Boolean):AppDialog {
    val available=when(dialog){
        AppDialog.FILTER -> hasPage&&hasForms
        AppDialog.SORT -> hasPage&&hasSort
        AppDialog.LINK_FILTER -> hasPage&&hasLinkGroup
        AppDialog.COVERAGE,AppDialog.JUMP -> hasPage
        else -> true
    }
    return if(available)dialog else AppDialog.NONE
}

/** Persist stable route names instead of enum ordinals or Android-specific objects. */
internal data class NavigationSnapshot(
    val tab:AppTab=AppTab.BROWSE,
    val profile:ProfilePage=ProfilePage.HOME,
    val dialog:AppDialog=AppDialog.NONE
) {
    fun encode():List<String> = listOf(tab.name,profile.name,dialog.name)

    companion object {
        fun decode(values:List<String>):NavigationSnapshot {
            val tab=AppTab.entries.firstOrNull{it.name==values.getOrNull(0)} ?: AppTab.BROWSE
            val profile=ProfilePage.entries.firstOrNull{it.name==values.getOrNull(1)} ?: ProfilePage.HOME
            val dialog=AppDialog.entries.firstOrNull{it.name==values.getOrNull(2)} ?: AppDialog.NONE
            return NavigationSnapshot(tab,profile,restorableDialog(dialog))
        }
    }
}

/** Page-bound dialogs require a live page; never restore stale input after process recreation. */
internal fun restorableDialog(dialog:AppDialog):AppDialog = when(dialog){
    AppDialog.MENU,AppDialog.FILTER,AppDialog.SORT,AppDialog.LINK_FILTER,AppDialog.JUMP,AppDialog.COVERAGE -> AppDialog.NONE
    else -> dialog
}
