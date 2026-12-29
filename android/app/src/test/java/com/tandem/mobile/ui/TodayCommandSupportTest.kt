package com.tandem.mobile.ui

import com.tandem.mobile.data.PlannerDto
import com.tandem.mobile.data.RoutineDto
import com.tandem.mobile.data.TaskDto
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TodayCommandSupportTest {
    private fun planner(
        title: String,
        start: String?,
        end: String?,
        status: String = "PENDING",
        allDay: Boolean = false,
        recurrence: String = "NONE"
    ) = PlannerDto(
        id = title.hashCode().toLong(), ownerId = 1, ownerName = "Rokon", title = title,
        description = null, date = "2026-12-29", start = start, end = end, allDay = allDay,
        category = "Study", priority = "HIGH", status = status, conflict = false,
        taskId = null, goalId = null, recurrence = recurrence, canEdit = true
    )

    private fun routine(subject: String, start: String, end: String) = RoutineDto(
        id = subject.hashCode().toLong(), ownerId = 1, ownerName = "Rokon", weekday = "TUESDAY",
        start = start, end = end, subject = subject, room = "402", instructor = null, color = "BLUE"
    )

    private fun task(deadline: String?) = TaskDto(
        id = 1, ownerId = 1, ownerName = "Rokon", title = "Task", description = null,
        category = "CSE", priority = "HIGH", status = "PENDING", deadline = deadline,
        estimatedMinutes = null, actualMinutes = 0, createdAt = "", updatedAt = ""
    )

    @Test fun currentBlockIsStartInclusiveEndExclusiveAndSkipsCompleted() {
        val blocks = todayTimedBlocks(
            listOf(
                planner("Deep work", "09:00", "10:30"),
                planner("Done already", "09:30", "10:00", status = "COMPLETED"),
                planner("All day", null, null, allDay = true)
            ),
            listOf(routine("Operating Systems", "11:00", "12:30"))
        )
        assertEquals("Deep work", currentTodayBlock(blocks, 9 * 60 + 41)?.title)
        assertEquals("Deep work", currentTodayBlock(blocks, 9 * 60)?.title)
        assertNull(currentTodayBlock(blocks, 10 * 60 + 30))
        assertEquals("Operating Systems", nextTodayBlock(blocks, 10 * 60 + 30)?.title)
    }

    @Test fun overlappingCurrentPrefersLatestStartThenPlanner() {
        val blocks = todayTimedBlocks(
            listOf(planner("Planner overlap", "10:00", "11:00")),
            listOf(routine("Long class", "09:00", "12:00"))
        )
        assertEquals("Planner overlap", currentTodayBlock(blocks, 10 * 60 + 15)?.title)
    }

    @Test fun freeGapsMergeOverlapsAndNeedTwentyMinutes() {
        val blocks = todayTimedBlocks(
            listOf(
                planner("Now block", "09:00", "10:30"),
                planner("Overlap", "10:00", "11:00"),
                planner("Afternoon", "14:00", "15:00"),
                planner("Evening", "15:10", "16:00")
            ),
            emptyList()
        )
        // 11:00-14:00 is a real gap; 15:00-15:10 is too short; nothing trails 16:00.
        assertEquals(listOf(TodayFreeGap(11 * 60, 14 * 60)), todayFreeGaps(blocks, 9 * 60 + 41))
        // Free right now: the gap runs from now to the first block.
        assertEquals(
            listOf(TodayFreeGap(8 * 60, 9 * 60), TodayFreeGap(11 * 60, 14 * 60)),
            todayFreeGaps(blocks, 8 * 60)
        )
    }

    @Test fun progressAndDurationLabels() {
        val block = todayTimedBlocks(listOf(planner("Deep work", "09:00", "10:30")), emptyList()).single()
        assertEquals(41f / 90f, todayBlockProgress(block, 9 * 60 + 41), 0.001f)
        assertEquals(0f, todayBlockProgress(block, 8 * 60))
        assertEquals(1f, todayBlockProgress(block, 11 * 60))
        assertEquals("49m", todayDurationLabel(49))
        assertEquals("1h 19m", todayDurationLabel(79))
        assertEquals("2h", todayDurationLabel(120))
        assertEquals("1d 3h", todayDurationLabel(27 * 60))
        assertEquals("now", todayDurationLabel(0))
    }

    @Test fun extendPreservesFieldsAndRefusesRecurringAllDayAndMidnight() {
        val item = planner("Deep work", "09:00", "10:30")
        val extended = extendedPlannerRequest(item)
        assertEquals("10:45", extended?.end)
        assertEquals("09:00", extended?.start)
        assertEquals("Deep work", extended?.title)
        assertNull(extendedPlannerRequest(planner("Series", "09:00", "10:30", recurrence = "WEEKLY")))
        assertNull(extendedPlannerRequest(planner("All day", null, null, allDay = true)))
        assertNull(extendedPlannerRequest(planner("Late", "23:00", "23:50")))
    }

    @Test fun plansLeftAndDueTones() {
        val items = listOf(
            planner("Past", "08:00", "09:00"),
            planner("Current", "09:00", "10:30"),
            planner("Done future", "12:00", "13:00", status = "COMPLETED"),
            planner("All day", null, null, allDay = true)
        )
        assertEquals(2, todayPlansLeft(items, 9 * 60 + 41))
        val today = LocalDate.parse("2026-12-29")
        assertEquals(TodayDueTone.OVERDUE, todayDueTone(task("2026-12-28T16:00"), today))
        assertEquals(TodayDueTone.TODAY, todayDueTone(task("2026-12-29T16:00"), today))
        assertEquals(TodayDueTone.SOON, todayDueTone(task("2026-12-30"), today))
        assertEquals(TodayDueTone.LATER, todayDueTone(task("2027-01-05"), today))
        assertEquals(TodayDueTone.NONE, todayDueTone(task(null), today))
    }
}
