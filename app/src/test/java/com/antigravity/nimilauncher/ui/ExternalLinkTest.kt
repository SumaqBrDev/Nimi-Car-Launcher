package com.antigravity.nimilauncher.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URISyntaxException

class ExternalLinkTest {

    @Test
    fun tapInVisibleMainFrameIsAllowed() {
        assertTrue(mayLeaveApp(isForMainFrame = true, hasGesture = true, isShown = true, isWindowVisible = true))
    }

    @Test
    fun missingAnyConditionIsBlocked() {
        assertFalse(mayLeaveApp(isForMainFrame = true, hasGesture = false, isShown = true, isWindowVisible = true))
        assertFalse(mayLeaveApp(isForMainFrame = false, hasGesture = true, isShown = true, isWindowVisible = true))
        assertFalse(mayLeaveApp(isForMainFrame = true, hasGesture = true, isShown = false, isWindowVisible = true))
        assertFalse(mayLeaveApp(isForMainFrame = true, hasGesture = true, isShown = true, isWindowVisible = false))
    }

    @Test
    fun hostileLinkFailuresAreSwallowed() {
        ignoringBadLink { throw NumberFormatException("intent://x#Intent;i.a=zz;end") }
        ignoringBadLink { throw RuntimeException("FileUriExposedException") }
        ignoringBadLink { throw URISyntaxException("intent:", "bad") }
    }
}
