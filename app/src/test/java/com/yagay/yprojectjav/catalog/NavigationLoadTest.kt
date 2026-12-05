package com.yagay.yprojectjav.catalog

import org.junit.Assert.*
import org.junit.Test

class NavigationLoadTest {
    @Test fun duplicateRefreshDoesNotRestartIdenticalInFlightRequest() {
        assertTrue(isDuplicateLoad(true, "https://example.org/page", "https://example.org/page"))
        assertFalse(isDuplicateLoad(false, "https://example.org/page", "https://example.org/page"))
        assertFalse(isDuplicateLoad(true, "https://example.org/page", "https://example.org/other"))
    }

    @Test fun failedLoadRetainsOriginalNavigationIntent() {
        val load = LoadIntent("https://example.org/page", append = true, remember = false, refresh = false)
        assertEquals(LoadIntent("https://example.org/page", true, false, true), load.forRetry())
    }

    @Test fun connectionNoticeDistinguishesUnknownAndUnvalidatedNetworks() {
        assertNull(connectionNotice(null, false))
        assertNull(connectionNotice(true, false))
        assertTrue(connectionNotice(false, false)!!.contains("网络"))
        assertTrue(connectionNotice(true, true)!!.contains("重试"))
    }

    @Test fun pendingNavigationIsCancelledBeforePoppingHistory() {
        assertTrue(shouldCancelNavigation("https://example.org/current", "https://example.org/next", false, true))
        assertFalse(shouldCancelNavigation("https://example.org/current", "https://example.org/next", true, true))
        assertFalse(shouldCancelNavigation("https://example.org/current", "https://example.org/current", false, true))
        assertFalse(shouldCancelNavigation(null, "https://example.org/next", false, true))
        assertFalse(shouldCancelNavigation("https://example.org/current", "https://example.org/next", false, false))
    }

    @Test fun refreshUsesVisibleRootInsteadOfFailedTarget() {
        assertEquals("root", refreshAddress("root", "visible", "failed", "home"))
        assertEquals("visible", refreshAddress("", "visible", "failed", "home"))
        assertEquals("failed", refreshAddress("", null, "failed", "home"))
        assertEquals("home", refreshAddress("", null, "", "home"))
    }
    @Test fun preparingNavigationLeavesCommittedVisitedSetUntouched() {
        val previous=mutableSetOf("root","page2")
        val proposed=visitedAfterLoad(previous,"page3","page3",true,false)
        assertEquals(setOf("root","page2"),previous)
        assertEquals(setOf("root","page2","page3"),proposed)
    }

    @Test fun rootNavigationReplacesVisitedPagesButRefreshCanKeepTail() {
        assertEquals(setOf("other"),visitedAfterLoad(setOf("root","page2"),"other","other",false,false))
        assertEquals(setOf("root","page2"),visitedAfterLoad(setOf("root","page2"),"root","root",false,true))
    }

    @Test fun historyOnlyRecordsSuccessfulForwardDestination() {
        assertTrue(pushNavigationHistory(true,false,"old","new"))
        assertFalse(pushNavigationHistory(true,true,"old","new"))
        assertFalse(pushNavigationHistory(false,false,"old","new"))
        assertFalse(pushNavigationHistory(true,false,"old","old"))
        assertFalse(pushNavigationHistory(true,false,null,"new"))
    }
}
