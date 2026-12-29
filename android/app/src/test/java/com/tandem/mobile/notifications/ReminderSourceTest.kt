package com.tandem.mobile.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderSourceTest {
    @Test fun identifiesOnlyCompletableSources() {
        assertEquals("task" to 12L, reminderSource("task:12"))
        assertEquals("planner" to 34L, reminderSource("planner:34"))
        assertNull(reminderSource("routine:3:2026-12-29"))
        assertNull(reminderSource("task:0"))
        assertNull(reminderSource("test-alert"))
    }
}
