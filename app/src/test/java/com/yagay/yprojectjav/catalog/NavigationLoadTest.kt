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
}
