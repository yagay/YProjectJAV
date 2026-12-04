package com.yagay.yprojectjav

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveShellTest {
    @Test fun onlyWideAndTallWindowsUseRail() {
        assertTrue(useSideNavigation(true,600f,360f,1f))
        assertFalse(useSideNavigation(true,599f,800f,1f))
        assertFalse(useSideNavigation(true,800f,359f,1f))
        assertFalse(useSideNavigation(false,1000f,1000f,1f))
    }
    @Test fun largeFontsNeedAdditionalSpace() {
        assertFalse(useSideNavigation(true,800f,400f,1.5f))
        assertTrue(useSideNavigation(true,800f,600f,1.5f))
    }
}
