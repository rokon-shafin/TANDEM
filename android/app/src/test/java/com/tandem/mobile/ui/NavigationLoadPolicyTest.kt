package com.tandem.mobile.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationLoadPolicyTest {
    @Test fun alreadyLoadedScreenNavigatesWithoutAnotherDataLoad() {
        assertFalse(shouldLoadScreen("Calendar", setOf("Calendar"), emptySet()))
        assertFalse(shouldLoadScreen("Focus", emptySet(), setOf("Focus")))
        assertTrue(shouldLoadScreen("Planner", setOf("Calendar"), emptySet()))
    }
}
