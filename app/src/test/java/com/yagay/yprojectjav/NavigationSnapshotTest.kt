package com.yagay.yprojectjav

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationSnapshotTest {
    @Test fun routesRoundTripByName() {
        val snapshot=NavigationSnapshot(AppTab.PROFILE,ProfilePage.SETTINGS,AppDialog.CLEAR_DIRECTORY)
        assertEquals(snapshot,NavigationSnapshot.decode(snapshot.encode()))
    }

    @Test fun removedOrMissingRoutesRecoverSafely() {
        assertEquals(NavigationSnapshot(),NavigationSnapshot.decode(emptyList()))
        assertEquals(NavigationSnapshot(),NavigationSnapshot.decode(listOf("old_tab","old_profile","old_dialog")))
    }

    @Test fun transientMenuIsNotReopenedAfterRecreation() {
        val snapshot=NavigationSnapshot(AppTab.BROWSE,ProfilePage.HOME,AppDialog.MENU)
        assertEquals(AppDialog.NONE,NavigationSnapshot.decode(snapshot.encode()).dialog)
    }
    @Test fun transientPageDialogsAreNotRestoredWithoutLivePage(){
        val transient=listOf(AppDialog.FILTER,AppDialog.SORT,AppDialog.LINK_FILTER,AppDialog.JUMP,AppDialog.COVERAGE)
        transient.forEach{dialog->
            assertEquals(AppDialog.NONE,NavigationSnapshot.decode(NavigationSnapshot(dialog=dialog).encode()).dialog)
        }
        assertEquals(AppDialog.CLEAR_HISTORY,restorableDialog(AppDialog.CLEAR_HISTORY))
    }
}
