package com.tandem.mobile.ui

import com.tandem.mobile.data.PlannerDto
import com.tandem.mobile.data.RoutineDto
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PlannerTimelineTest {
    private fun block(id: Long, start: String, end: String, allDay: Boolean = false) = PlannerBlock(
        key = "activity:$id", id = id, ownerId = 1, ownerName = "Alex", title = "Plan $id",
        date = LocalDate.of(2026, 12, 18), start = LocalTime.parse(start), end = LocalTime.parse(end),
        allDay = allDay, category = "Study", status = "PENDING", conflict = false, overdue = false,
        description = null, taskId = null, goalId = null, routine = false, canEdit = false, canDelete = false
    )

    @Test fun chainedOverlapsShareGroupWidthAndReuseFreedLanes() {
        val blocks = listOf(block(1, "09:00", "10:00"), block(2, "09:30", "10:30"),
            block(3, "10:00", "11:00"), block(4, "11:00", "12:00"))
        val lanes = timelineLanes(blocks.reversed()).associateBy { it.key }
        assertEquals(TimelineLane("activity:1", 0, 2), lanes["activity:1"])
        assertEquals(TimelineLane("activity:2", 1, 2), lanes["activity:2"])
        assertEquals(TimelineLane("activity:3", 0, 2), lanes["activity:3"])
        assertEquals(TimelineLane("activity:4", 0, 1), lanes["activity:4"])
    }

    @Test fun minimumDisplayHeightPreventsVisualOverlapAndExcludesAllDay() {
        val lanes = timelineLanes(listOf(block(1, "09:00", "09:05"), block(2, "09:20", "09:25"),
            block(3, "09:00", "10:00", allDay = true)))
        assertEquals(2, lanes.size)
        assertEquals(2, lanes.first().laneCount)
        assertNotEquals(lanes[0].lane, lanes[1].lane)
    }

    @Test fun lateNightBlocksDoNotWrapIntoMorning() {
        val lanes = timelineLanes(listOf(block(1, "23:40", "23:45"), block(2, "23:50", "23:59")))
        assertEquals(listOf(2, 2), lanes.map { it.laneCount })
        assertTrue(timelineLanes(emptyList()).isEmpty())
    }

    @Test fun indexedScheduleMatchesDailyProjectionAndIgnoresInvalidDates() {
        val day = LocalDate.parse("2026-11-30")
        fun activity(id: Long, date: String) = PlannerDto(
            id = id, ownerId = 1, ownerName = "Alex", title = "Class", description = null,
            date = date, start = "09:00:00", end = "10:00:00", allDay = false,
            category = "Study", priority = "HIGH", status = "PENDING", conflict = false,
            taskId = null, goalId = null, recurrence = "NONE"
        )
        val activities = listOf(activity(1, day.toString()), activity(2, "invalid"),
            activity(3, day.plusDays(1).toString()))
        val routines = listOf(RoutineDto(1, 1, "Alex", "MONDAY", "09:00:00", "10:00:00",
            "Class", null, null, "BLUE"), RoutineDto(2, 1, "Alex", "INVALID", "09:00", "10:00",
            "Other", null, null, "BLUE"))
        val month = plannerMonthSchedule(day, activities, routines)
        month.forEach { (date, blocks) -> assertEquals(plannerBlocks(date, activities, routines), blocks) }
        val agenda = plannerAgenda(day, activities, routines, 2)
        assertEquals(listOf(day, day.plusDays(1)), agenda.map { it.first })
        assertEquals(1, agenda.first().second.size)
    }

}
