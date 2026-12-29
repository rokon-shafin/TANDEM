package com.tandem.mobile.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the phone client's permission keys against the server's published feature ids.
 *
 * <p>The module list, the overview panels and the quick actions are all gated on
 * `GET /api/v1/access`, whose keys come from `FeatureAccessService.Feature` on the server. A key
 * that does not exist there is simply absent from the map, so the matching panel or screen is
 * silently hidden — the feature still exists in the web application and in the database, but the
 * phone never shows it.
 *
 * <p>That failure mode is invisible in unit tests, because the tests build the access map by hand.
 * This test therefore reads the production sources and checks every literal that is used as an
 * access-map key against the ids the server actually publishes.
 */
class AccessMatrixKeyContractTest {
    /**
     * The ids published by `FeatureAccessService.Feature` through `GET /api/v1/access`.
     *
     * <p>Kept in step with the server enum by `thePhoneClientModulesUseThePublishedFeatureIds`
     * in the backend's FeatureAccessServiceTest.
     */
    private val publishedIds = setOf(
        "TASKS", "ATTACHMENTS", "GOALS", "CALENDAR", "PLANNER", "WEEKLY_PLAN",
        "CLASS_ROUTINE", "HABITS", "FOCUS", "TIME_TRACKING", "LEARNING", "KNOWLEDGE",
        "JOURNAL", "DAILY_REVIEW", "CHALLENGES", "NOTIFICATIONS", "ACHIEVEMENTS",
        "ANALYTICS", "REPORTS", "QUICK_CAPTURE", "SETTINGS", "USER_MANAGEMENT",
        "LOCATION", "SCREEN_TIME"
    )

    @Test fun everyAccessMapLookupUsesAPublishedFeatureId() {
        val offenders = mutableListOf<String>()

        sourceFiles().forEach { file ->
            val text = file.readText()
            // Matches access["KEY"] and moduleAccess["KEY"] style lookups only.
            Regex("""(?:moduleAccess|access)\["([A-Z_]+)"]""").findAll(text).forEach { match ->
                val key = match.groupValues[1]
                if (key !in publishedIds) offenders += "${file.name}: $key"
            }
        }

        assertTrue(
            "These access-map keys are not published by the server, so the matching screen stays hidden: ${offenders.joinToString()}",
            offenders.isEmpty()
        )
    }

    @Test fun theDashboardGatesOnThePublishedTaskHabitAndAnalyticsIds() {
        val access = mapOf(
            "TASKS" to com.tandem.mobile.data.ModuleAccessDto("TASKS", true, true, true, true),
            "HABITS" to com.tandem.mobile.data.ModuleAccessDto("HABITS", true, true, true, true),
            "ANALYTICS" to com.tandem.mobile.data.ModuleAccessDto("ANALYTICS", true, true, true, true)
        )

        val sections = dashboardSections(access)
        assertTrue("The overview must show task panels", sections.tasks)
        assertTrue("The overview must show habit panels", sections.habits)
        assertTrue("The overview must show insight panels", sections.insights)
        assertTrue("The overview must offer the task quick action", dashboardQuickActions(access).task)
    }

    /** Locates the production sources regardless of the directory the tests run from. */
    private fun sourceFiles(): List<File> {
        val candidates = listOf(
            File("src/main/java/com/tandem/mobile"),
            File("app/src/main/java/com/tandem/mobile")
        )
        val root = candidates.firstOrNull { it.isDirectory } ?: error("Cannot locate the Android sources")
        return root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }
}
