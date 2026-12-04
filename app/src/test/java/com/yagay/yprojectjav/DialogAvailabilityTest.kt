package com.yagay.yprojectjav

import org.junit.Assert.assertEquals
import org.junit.Test

class DialogAvailabilityTest {
    @Test fun missingPageDoesNotTrapBack() {
        assertEquals(AppDialog.NONE,availableDialog(AppDialog.COVERAGE,false,false,false,false))
        assertEquals(BackDestination.PAGE_BACK,backDestination(AppTab.BROWSE,ProfilePage.HOME,
            availableDialog(AppDialog.COVERAGE,false,false,false,false),true))
    }
    @Test fun dialogsWithoutBackingDataAreDismissed() {
        assertEquals(AppDialog.NONE,availableDialog(AppDialog.FILTER,true,false,false,false))
        assertEquals(AppDialog.NONE,availableDialog(AppDialog.SORT,true,true,false,false))
        assertEquals(AppDialog.NONE,availableDialog(AppDialog.LINK_FILTER,true,true,true,false))
    }
    @Test fun localConfirmationDoesNotNeedPage() {
        assertEquals(AppDialog.CLEAR_DIRECTORY,availableDialog(AppDialog.CLEAR_DIRECTORY,false,false,false,false))
        assertEquals(AppDialog.COVERAGE,availableDialog(AppDialog.COVERAGE,true,false,false,false))
    }
}
