package com.tandem.mobile.ui

import com.tandem.mobile.data.DashboardTaskSummary
import com.tandem.mobile.data.ModuleAccessDto
import com.tandem.mobile.data.OverviewDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardOverviewTest {
    @Test fun dueTodayProgressUsesServerPercentageAndClampsInvalidValues() {
        assertEquals(.5f, completionFraction(DashboardTaskSummary(dueTodayCompletionPercent = 50)))
        assertEquals(0f, completionFraction(DashboardTaskSummary(dueTodayCompletionPercent = -1)))
        assertEquals(1f, completionFraction(DashboardTaskSummary(dueTodayCompletionPercent = 101)))
    }

    @Test fun emptyTrendHasZeroHeightAndNonemptyTrendScalesAgainstPeak() {
        assertEquals(0f, trendFraction(0, 0))
        assertEquals(.5f, trendFraction(30, 60))
        assertEquals(1f, trendFraction(100, 60))
    }

    @Test fun summarySectionsRequireTheirOwnViewPermission() {
        val sections = dashboardSections(
            mapOf(
                "TASKS_PROJECTS" to ModuleAccessDto("TASKS_PROJECTS", false, true, true, true),
                "FOCUS" to ModuleAccessDto("FOCUS", true, false, false, false),
                "INSIGHTS" to ModuleAccessDto("INSIGHTS", false, true, false, false)
            )
        )
        assertFalse(sections.tasks)
        assertTrue(sections.focus)
        assertFalse(sections.insights)
        assertFalse(sections.planner)
        assertFalse(sections.habits)
        assertFalse(sections.notifications)
    }

    @Test fun quickCreateActionsRespectCreateIndependentlyOfView() {
        val actions = dashboardQuickActions(
            mapOf(
                "TASKS_PROJECTS" to ModuleAccessDto("TASKS_PROJECTS", false, true, false, false),
                "PLANNER" to ModuleAccessDto("PLANNER", false, false, false, false),
                "FOCUS" to ModuleAccessDto("FOCUS", true, true, false, false)
            )
        )
        assertTrue(actions.task)
        assertFalse(actions.planner)
        assertTrue(actions.focus)
    }

    @Test fun dashboardLoadHasExplicitLoadingErrorEmptyAndContentStates() {
        assertEquals(DashboardLoadState.LOADING, dashboardLoadState(true, null, null))
        assertEquals(DashboardLoadState.ERROR, dashboardLoadState(false, "offline", null))
        assertEquals(DashboardLoadState.EMPTY, dashboardLoadState(false, null, null))
        assertEquals(DashboardLoadState.CONTENT, dashboardLoadState(false, null, emptyOverview()))
    }

    private fun emptyOverview() = OverviewDto(
        date = "2026-11-30",
        timezone = "Asia/Dhaka",
        priorities = emptyList(),
        schedule = emptyList(),
        habits = emptyList(),
        currentFocus = null,
        focusMinutes = 0,
        unreadNotifications = 0
    )
}
