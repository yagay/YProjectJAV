package com.yagay.yprojectjav

internal enum class AppTab(val label:String) { BROWSE("浏览"), DIRECTORY("分类"), FAVORITES("收藏"), PROFILE("我的") }
internal enum class ProfilePage { HOME, HISTORY, SETTINGS, DIAGNOSTICS }
internal enum class AppDialog { NONE, FILTER, SORT, LINK_FILTER, HISTORY, COVERAGE, JUMP, MENU, CLEAR_HISTORY, CLEAR_SEARCH_HISTORY }
internal enum class BackDestination { CLOSE_DIALOG, PROFILE_HOME, BROWSE, PAGE_BACK, NONE }

internal fun backDestination(tab:AppTab,profile:ProfilePage,dialog:AppDialog,canBack:Boolean):BackDestination = when {
    dialog != AppDialog.NONE -> BackDestination.CLOSE_DIALOG
    tab == AppTab.PROFILE && profile != ProfilePage.HOME -> BackDestination.PROFILE_HOME
    tab != AppTab.BROWSE -> BackDestination.BROWSE
    canBack -> BackDestination.PAGE_BACK
    else -> BackDestination.NONE
}
