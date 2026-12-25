package com.tandem.mobile.ui

import com.tandem.mobile.data.CalendarDayDto
import com.tandem.mobile.data.CalendarDaySummary
import com.tandem.mobile.data.CalendarEntryDto
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarEntriesTest {
    @Test fun overlappingMineAndSharedSidesRenderEachEntryOnce() {
        val plan = CalendarEntryDto("ACTIVITY", 7L, "Study", "Rokon", "09:00", "10:00")
        val task = CalendarEntryDto("TASK", 3L, "Assignment", "Rokon", "19:30", null)
        val sharedTask = CalendarEntryDto("TASK", 4L, "Partner task", "Partner", "12:00", null)
        val day = CalendarDayDto(
            date = "2026-12-25",
            mine = CalendarDaySummary(tasks = listOf(task), activities = listOf(plan)),
            // Simulates the old backend bug: shared repeated the viewer's own entries.
            shared = CalendarDaySummary(tasks = listOf(task, sharedTask), activities = listOf(plan))
        )
        val entries = calendarEntries(day)
        assertEquals(3, entries.size)
        assertEquals(1, entries.count { it.kind == "Activity" && it.id == 7L })
        assertEquals(1, entries.count { it.kind == "Task" && it.id == 3L })
    }
}
