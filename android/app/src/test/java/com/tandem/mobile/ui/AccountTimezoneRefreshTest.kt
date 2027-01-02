package com.tandem.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class AccountTimezoneRefreshTest {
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
}
