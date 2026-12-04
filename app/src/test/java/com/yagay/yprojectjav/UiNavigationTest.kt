package com.yagay.yprojectjav

import org.junit.Assert.assertEquals
import org.junit.Test

class UiNavigationTest {
    @Test fun dialogPrecedesNavigation() {
        assertEquals(BackDestination.CLOSE_DIALOG,backDestination(AppTab.PROFILE,ProfilePage.SETTINGS,AppDialog.HISTORY,true))
    }
    @Test fun profileBackPrecedesTabSwitch() {
        assertEquals(BackDestination.PROFILE_HOME,backDestination(AppTab.PROFILE,ProfilePage.SETTINGS,AppDialog.NONE,true))
    }
    @Test fun otherTabReturnsToBrowse() {
        assertEquals(BackDestination.BROWSE,backDestination(AppTab.FAVORITES,ProfilePage.HOME,AppDialog.NONE,true))
    }
    @Test fun browseBackUsesHistoryOrSystem() {
        assertEquals(BackDestination.PAGE_BACK,backDestination(AppTab.BROWSE,ProfilePage.HOME,AppDialog.NONE,true))
        assertEquals(BackDestination.NONE,backDestination(AppTab.BROWSE,ProfilePage.HOME,AppDialog.NONE,false))
    }
}
