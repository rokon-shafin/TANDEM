package com.tandem.mobile.ui

import com.tandem.mobile.data.PlannerDto
import com.tandem.mobile.data.RoutineDto
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate

class PlannerSupportTest {
    @Test fun timezoneArrivalMovesAndReloadsDateBackedScreensWhenAccountTodayChanges() {
        val oldToday = "2027-01-02"
        val state = AppState(
            timezone = "Asia/Dhaka",
            navigationModule = "Today",
            loadedScreens = setOf("Today", "Planner", "Calendar"),
            plannerDate = oldToday,
            plannerLoadedDate = oldToday,
            calendarDate = oldToday,
            calendarLoadedMonth = "2027-01"
        )

        val plan = accountTimezoneRefreshPlan(
            state,
            "America/Los_Angeles",
            Instant.parse("2027-01-02T01:00:00Z"),
            ZoneId.of("UTC")
        )

        assertEquals(setOf("Today", "Planner", "Calendar"), plan.screensToReload)
        assertEquals("2027-01-01", plan.plannerDate)
        assertEquals("2027-01-01", plan.calendarDate)
    }

    @Test fun timezoneArrivalKeepsManuallySelectedDatesAndDoesNotReloadWhenTodayIsUnchanged() {
        val state = AppState(
            timezone = "Asia/Dhaka",
            navigationModule = "Planner",
            plannerDate = "2026-12-28",
            plannerLoadedDate = "2026-12-28",
            calendarDate = "2026-12-01",
            calendarLoadedMonth = "2026-12"
        )

        val plan = accountTimezoneRefreshPlan(
            state,
            "Asia/Kolkata",
            Instant.parse("2027-01-02T01:00:00Z"),
            ZoneId.of("UTC")
        )

        assertTrue(plan.screensToReload.isEmpty())
        assertEquals("2026-12-28", plan.plannerDate)
        assertEquals("2026-12-01", plan.calendarDate)
    }

    private fun activity(id: Long, date: String, start: String, end: String, title: String = "Study") = PlannerDto(
        id = id, ownerId = 7, ownerName = "Alex", title = title, description = "Details", date = date,
        start = start, end = end, allDay = false, category = "Study", priority = "HIGH", status = "PENDING",
        conflict = false, taskId = null, goalId = null, recurrence = "NONE", canEdit = true, canDelete = false
    )

    @Test fun dayWeekAndMonthRangesUseExpectedBoundaries() {
        assertEquals(listOf("DAY"), plannerViewModes)
        val wednesday = LocalDate.parse("2026-11-25")
        assertEquals(LocalDate.parse("2026-11-25"), plannerDateRange(wednesday, "DAY").from)
        assertEquals(LocalDate.parse("2026-11-23"), plannerDateRange(wednesday, "WEEK").from)
        assertEquals(LocalDate.parse("2026-11-29"), plannerDateRange(wednesday, "WEEK").to)
        assertEquals(LocalDate.parse("2026-11-01"), plannerDateRange(wednesday, "MONTH").from)
        assertEquals(LocalDate.parse("2026-11-30"), plannerDateRange(wednesday, "MONTH").to)
        assertEquals(42, plannerMonthGrid(wednesday).size)
        assertEquals(LocalDate.parse("2026-10-26"), plannerMonthGrid(wednesday).first())
        assertEquals(LocalDate.parse("2026-12-06"), plannerMonthGrid(wednesday).last())
    }

    @Test fun navigationMovesWholeSelectedPeriodAndAccountTimezoneSetsDateBoundary() {
        val date = LocalDate.parse("2026-11-30")
        assertEquals(date.minusWeeks(1), plannerMove(date, "WEEK", -1))
        assertEquals(date.plusMonths(1), plannerMove(date, "MONTH", 1))
        assertEquals(LocalDate.parse("2026-11-30"), accountDateAt(Instant.parse("2026-11-29T18:30:00Z"), "Asia/Dhaka"))
        assertEquals("2026-11-30", calendarOpeningDate("Asia/Dhaka", Instant.parse("2026-11-29T18:30:00Z")))
        assertEquals("2026-11-29", calendarOpeningDate("UTC", Instant.parse("2026-11-29T18:30:00Z")))
        assertEquals(LocalDate.parse("2026-11-29"), accountDateAt(Instant.parse("2026-11-29T18:30:00Z"), "UTC"))
        assertEquals(date.plusDays(30), plannerMove(date, "AGENDA", 1))
        assertEquals(30L, java.time.temporal.ChronoUnit.DAYS.between(plannerDateRange(date, "AGENDA").from, plannerDateRange(date, "AGENDA").to) + 1)
        assertTrue(canReusePlannerMonth(LocalDate.parse("2026-11-01"), "MONTH", LocalDate.parse("2026-11-30"), "MONTH", loaded = true))
        assertFalse(canReusePlannerMonth(LocalDate.parse("2026-11-30"), "MONTH", LocalDate.parse("2026-12-01"), "MONTH", loaded = true))
        assertFalse(canReusePlannerMonth(LocalDate.parse("2026-11-30"), "MONTH", LocalDate.parse("2026-11-25"), "DAY", loaded = true))
    }

    @Test fun plannerTimelineCoversEveryHalfHourFromMidnightThroughLastSlotOfDay() {
        assertEquals(48, plannerTimelineSlotMinutes.size)
        assertEquals(0, plannerTimelineSlotMinutes.first())
        assertEquals(1_410, plannerTimelineSlotMinutes.last())
        assertTrue(plannerTimelineSlotMinutes.zipWithNext().all { (a, b) -> b - a == 30 })
    }

    @Test fun agendaProjectionIncludesOnlyDaysWithVisibleActivitiesInChronologicalOrder() {
        val from = LocalDate.parse("2026-11-25")
        val values = listOf(activity(1, from.plusDays(2).toString(), "13:00:00", "14:00:00", "Later"), activity(2, from.toString(), "09:00:00", "10:00:00", "Today"))
        val agenda = plannerAgenda(from, values, emptyList())
        assertEquals(listOf(from, from.plusDays(2)), agenda.map { it.first })
        assertEquals(listOf("Today", "Later"), agenda.flatMap { it.second }.map { it.title })
    }

    @Test fun calendarMonthProjectionUsesTheSamePlannerRecordsAndKeepsMultiplePlansOnADate() {
        val month = LocalDate.parse("2026-11-01")
        val first = activity(41, "2026-11-12", "09:00:00", "10:00:00", "Planning")
        val second = activity(42, "2026-11-12", "11:00:00", "12:00:00", "Review")
        val calendar = plannerMonthSchedule(month, listOf(first, second), emptyList())
        val day = plannerBlocks(LocalDate.parse("2026-11-12"), listOf(first, second), emptyList())

        assertEquals(2, calendar[LocalDate.parse("2026-11-12")]?.size)
        assertEquals(day.map { it.key }, calendar[LocalDate.parse("2026-11-12")]?.map { it.key })
        assertTrue(calendar[LocalDate.parse("2026-11-13")].orEmpty().isEmpty())
    }

    @Test fun dailyPlannerNavigationMovesExactlyOneDateAndCalendarStaysOnItsRoute() {
        val selected = LocalDate.parse("2026-11-12")
        assertEquals(selected.minusDays(1), plannerMove(selected, "DAY", -1))
        assertEquals(selected.plusDays(1), plannerMove(selected, "DAY", 1))
        assertEquals("Calendar", plannerNavigationAfterDateSelection("Calendar"))
        assertEquals("Planner", plannerNavigationAfterDateSelection("Planner"))
    }

    @Test fun agendaProjectionDoesNotCreateActivitiesOrExposeItemsOutsideItsInput() {
        val from = LocalDate.parse("2026-11-25")
        val routine = RoutineDto(4, 7, "Alex", "WEDNESDAY", "11:00:00", "12:00:00", "Class", "B-204", null, "BLUE", true, false)
        val agenda = plannerAgenda(from, emptyList(), listOf(routine), days = 1)
        assertEquals(1, agenda.size)
        assertTrue(agenda.single().second.single().routine)
        assertTrue(plannerAgenda(from.plusDays(1), emptyList(), listOf(routine), days = 1).isEmpty())
    }

    @Test fun recurringRoutineAppearsOnMatchingWeekdayAndMatchingPlannerEntryIsDeduplicated() {
        val monday = LocalDate.parse("2026-11-30")
        val routine = RoutineDto(4, 7, "Alex", "MONDAY", "09:00:00", "10:00:00", "Database Lab", "B-204", "Instructor", "BLUE", true, false)
        val duplicate = activity(9, monday.toString(), "09:00:00", "10:00:00", "Database Lab")
        val mondayItems = plannerBlocks(monday, listOf(duplicate), listOf(routine))
        assertEquals(1, mondayItems.size)
        assertFalse(mondayItems.single().routine)
        assertTrue(plannerBlocks(monday.plusDays(1), listOf(duplicate), listOf(routine)).isEmpty())
    }

    @Test fun overlappingActivitiesArePlacedInSeparateLanesAndIndependentItemsCanShareALane() {
        val day = "2026-11-30"
        val blocks = plannerBlocks(LocalDate.parse(day), listOf(
            activity(1, day, "09:00:00", "10:00:00", "First"),
            activity(2, day, "09:30:00", "10:30:00", "Overlap"),
            activity(3, day, "10:30:00", "11:00:00", "After")
        ), emptyList())
        val lanes = timelineLanes(blocks).associateBy { it.key }
        assertNotEquals(lanes.getValue("activity:1:$day").lane, lanes.getValue("activity:2:$day").lane)
        assertEquals(2, lanes.getValue("activity:1:$day").laneCount)
        assertEquals(0, lanes.getValue("activity:3:$day").lane)
    }

    @Test fun activityValidationAllowsAllDayAndRequiresIncreasingTimedInterval() {
        assertTrue(validPlannerActivity("Study", "Personal", true, null, null))
        assertTrue(validPlannerActivity("Study", "Personal", false, "09:00", "09:30"))
        assertFalse(validPlannerActivity("Study", "Personal", false, "09:30", "09:00"))
        assertFalse(validPlannerActivity(" ", "Personal", true, null, null))
        assertFalse(validPlannerActivity("Study", "", true, null, null))
    }

    @Test fun plannerShowsLoadingErrorEmptyAndCachedContentStates() {
        assertEquals(PlannerLoadState.LOADING, plannerLoadState(true, null, false))
        assertEquals(PlannerLoadState.ERROR, plannerLoadState(false, "Offline", false))
        assertEquals(PlannerLoadState.EMPTY, plannerLoadState(false, null, false))
        assertEquals(PlannerLoadState.CONTENT, plannerLoadState(false, "Offline", true))
    }
}
