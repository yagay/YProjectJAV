package com.yagay.yprojectjav.catalog

import org.junit.Assert.*
import org.junit.Test

class NavigationLoadTest {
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
