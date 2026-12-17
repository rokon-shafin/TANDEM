package com.tandem.mobile.ui

import com.tandem.mobile.data.HabitDto
import com.tandem.mobile.data.RoutineDto
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class HabitRoutineSupportTest {
    private fun habit(
        frequency: String = "DAILY",
        selectedDays: List<String> = emptyList(),
        completed: Set<String> = emptySet(),
        paused: Boolean = false,
        archived: Boolean = false,
        canEdit: Boolean = true,
        canDelete: Boolean = false
    ) = HabitDto(1, 4, "Ari", "Read", "Read a chapter", "Learning", frequency, 4, "2026-11-01", "08:30", selectedDays, "2026-11-30", paused, archived, completed, 3, 8, 2, 50, canEdit, canDelete)

    @Test fun frequencySchedulesDailyWeeklyAndOnlySelectedWeekdays() {
        val start = LocalDate.parse("2026-11-01")
        assertTrue(habitScheduledOn("DAILY", emptyList(), start, LocalDate.parse("2026-11-30")))
        assertTrue(habitScheduledOn("WEEKLY", emptyList(), start, LocalDate.parse("2026-11-30")))
        assertTrue(habitScheduledOn("SELECTED_DAYS", listOf("MONDAY", "FRIDAY"), start, LocalDate.parse("2026-11-30")))
        assertFalse(habitScheduledOn("SELECTED_DAYS", listOf("MONDAY", "FRIDAY"), start, LocalDate.parse("2026-12-01")))
        assertFalse(habitScheduledOn("DAILY", emptyList(), start, start.minusDays(1)))
    }

    @Test fun heatmapReturnsThirtyChronologicalDaysAndDistinguishesCompletionMissesAndRestDays() {
        val today = LocalDate.parse("2026-11-30")
        val row = habit("SELECTED_DAYS", listOf("MONDAY"), setOf("2026-11-30"))
        val history = habitHistory(row, today)
        assertEquals(30, history.size)
        assertEquals(today.minusDays(29), history.first().date)
        assertEquals(today, history.last().date)
        assertEquals(HabitDayState.COMPLETED, history.last().state)
        assertEquals(HabitDayState.NOT_SCHEDULED, history.first { it.date == LocalDate.parse("2026-11-29") }.state)
        assertEquals(HabitDayState.MISSED, history.first { it.date == LocalDate.parse("2026-11-23") }.state)
    }

    @Test fun completionUndoAndDestructiveControlsRespectIndependentPermissionsAndState() {
        val today = LocalDate.parse("2026-11-30")
        assertTrue(habitActions(habit(), today).canComplete)
        val checked = habit(completed = setOf(today.toString()))
        assertTrue(habitActions(checked, today).canUndo)
        assertFalse(habitActions(habit(canEdit = false, canDelete = true), today).canComplete)
        assertFalse(habitActions(habit(canEdit = false, canDelete = true), today).canEdit)
        assertTrue(habitActions(habit(canEdit = false, canDelete = true), today).canDelete)
        assertFalse(habitActions(habit(paused = true), today).canComplete)
        assertFalse(habitActions(habit(archived = true), today).canUndo)
    }

    @Test fun pauseAndArchivePreserveHistoryAndRoutineSummariesGroupByOwnerAndWeekday() {
        val done = habit(completed = setOf("2026-11-30"))
        val paused = habit(completed = done.completedDays, paused = true)
        val archived = habit(completed = done.completedDays, archived = true)
        assertTrue(habitHistory(paused, LocalDate.parse("2026-11-30")).any { it.state == HabitDayState.COMPLETED })
        assertTrue(habitHistory(archived, LocalDate.parse("2026-11-30")).any { it.state == HabitDayState.COMPLETED })

        val rows = listOf(
            RoutineDto(1, 4, "Ari", "MONDAY", "09:00:00", "10:30:00", "Math", "B1", null, "BLUE", true, false),
            RoutineDto(2, 4, "Ari", "MONDAY", "11:00:00", "12:00:00", "Physics", "B2", null, "MINT", true, false),
            RoutineDto(3, 8, "Bea", "FRIDAY", "13:00:00", "14:00:00", "Design", null, null, "VIOLET", false, false)
        )
        val summaries = routineOwnerSummaries(rows)
        assertEquals(2, summaries.size)
        val ari = summaries.first { it.ownerId == 4L }
        assertEquals(1, ari.activeDays)
        assertEquals(150, ari.weeklyMinutes)
        assertEquals(2, ari.days.first { it.day == DayOfWeek.MONDAY }.routines.size)
    }

    @Test fun routineDateUsesTheOwnerTimezoneBoundary() {
        val boundary = Instant.parse("2026-11-29T18:30:00Z")
        assertEquals(LocalDate.parse("2026-11-30"), routineDateForOwner(boundary, "Asia/Dhaka"))
        assertEquals(LocalDate.parse("2026-11-29"), routineDateForOwner(boundary, "UTC"))
    }

    @Test fun habitAndRoutineSectionsDistinguishLoadingErrorEmptyAndContent() {
        assertEquals(HabitLoadState.LOADING, habitLoadState(true, null, false))
        assertEquals(HabitLoadState.ERROR, habitLoadState(false, "Offline", false))
        assertEquals(HabitLoadState.EMPTY, habitLoadState(false, null, false))
        assertEquals(HabitLoadState.CONTENT, habitLoadState(false, "Offline", true))
    }
}
