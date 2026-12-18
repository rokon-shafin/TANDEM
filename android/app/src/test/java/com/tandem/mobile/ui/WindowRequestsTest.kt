package com.tandem.mobile.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowRequestsTest {
    @Test fun newerRequestsDiscardOlderResponses() {
        val requests = WindowRequests()
        val first = requests.begin()
        val second = requests.begin()
        assertFalse(requests.isCurrent(first))
        assertTrue(requests.isCurrent(second))
        val third = requests.begin()
        assertFalse(requests.isCurrent(second))
        assertTrue(requests.isCurrent(third))
    }

    @Test fun calendarKeepsNewSelectionWithinLoadedMonth() {
        val requested = LocalDate.parse("2026-12-01")
        val selected = LocalDate.parse("2026-12-19")
        assertEquals(selected, calendarSelectionAfterLoad(requested, selected))
        assertEquals(requested, calendarSelectionAfterLoad(requested, LocalDate.parse("2027-01-01")))
    }
}
