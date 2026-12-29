package com.tandem.mobile.ui

import com.tandem.mobile.data.ModuleAccessDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the web/mobile feature parity contract.
 *
 * <p>The web application exposes these modules; the phone client used to hide them entirely. These
 * tests pin the mapping so a future change cannot silently drop one of them again.
 */
class FeatureParityTest {
    /** The modules that the web application exposes and the phone client must also reach. */
    private val webOnlyModules = listOf(
        "Journal",
        "Knowledge",
        "Time Tracking",
        "Quick Capture",
        "Weekly Plan",
        "Learning",
        "Achievements",
        "Challenges",
        "Study Notebook"
    )

    @Test fun everyWebOnlyModuleIsRegisteredInThePhoneNavigation() {
        val registered = workspaceModules.map { it.label }
        webOnlyModules.forEach { label ->
            assertTrue("$label is missing from the phone navigation", registered.contains(label))
        }
    }

    @Test fun everyWebOnlyModuleHasItsOwnRoute() {
        val all = availableWorkspaceModules("MASTER_ADMIN", fullAccess())
        webOnlyModules.forEach { label ->
            val route = navigationRoute(label, all)
            assertTrue("$label has no route", route != null)
            assertFalse("$label maps onto an existing route", route == "tasks" || route == "planner" || route == "today")
        }
    }

    @Test fun webOnlyModulesRequireTheirOwnPermissionGrant() {
        // Without any grant, none of the web-only modules may open.
        webOnlyModules.forEach { label ->
            assertFalse("$label opened without a grant", canOpenWorkspaceModule(label, "USER", emptyMap()))
        }

        // A grant on one module must not unlock another.
        val journalOnly = mapOf("JOURNAL" to access("JOURNAL", true, true, true, true))
        assertTrue(canOpenWorkspaceModule("Journal", "USER", journalOnly))
        assertFalse(canOpenWorkspaceModule("Knowledge", "USER", journalOnly))
        assertFalse(canOpenWorkspaceModule("Achievements", "USER", journalOnly))
        assertFalse(canOpenWorkspaceModule("Challenges", "USER", journalOnly))
    }

    @Test fun viewPermissionIsRequiredEvenWhenCreateIsGranted() {
        val createOnly = mapOf("JOURNAL" to access("JOURNAL", view = false, create = true, edit = true, delete = true))
        assertFalse(canOpenWorkspaceModule("Journal", "USER", createOnly))
    }

    @Test fun webOnlyModulesAppearInTheMoreListNotTheBottomBar() {
        val all = availableWorkspaceModules("MASTER_ADMIN", fullAccess())
        val bottom = mobileNavigationModules(all).map { it.label }
        val more = moreWorkspaceModules(all).map { it.label }
        webOnlyModules.forEach { label ->
            assertFalse("$label should not be in the bottom bar", bottom.contains(label))
            assertTrue("$label should be in the More list", more.contains(label))
        }
    }

    @Test fun journalAndKnowledgeOwnDistinctPermissionKeys() {
        val byLabel = workspaceModules.filter { it.label in webOnlyModules }.associate { it.label to it.permissionKey }
        // Study Notebook shares the learning grant on purpose; every other key must be unique.
        val sharedKeys = byLabel.values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertEquals(setOf("LEARNING"), sharedKeys)
        val labelsOnSharedKey = byLabel.filterValues { it in sharedKeys }.keys.sorted()
        assertEquals(listOf("Learning", "Study Notebook"), labelsOnSharedKey)
    }

    @Test fun studyNotebookAndLearningShareTheLearningGrant() {
        val learningOnly = mapOf("LEARNING" to access("LEARNING", true, true, true, true))
        assertTrue(canOpenWorkspaceModule("Learning", "USER", learningOnly))
        assertTrue(canOpenWorkspaceModule("Study Notebook", "USER", learningOnly))
        assertFalse(canOpenWorkspaceModule("Journal", "USER", learningOnly))
    }

    /**
     * The phone client must use the exact permission keys the server publishes through
     * `GET /api/v1/access` (com.tandem.service.FeatureAccessService.Feature).
     *
     * <p>A key that does not exist server-side silently hides the module, because the access map
     * simply never contains it. This pins the two sides together.
     *
     * <p>Single deliberate exception: People uses the local-only key PEOPLE. It is not a server
     * feature and must never become one — the screen is always reachable, and its data is gated
     * per category by the admin's viewer-to-subject grants plus each member's consent, not by
     * the feature matrix. Making it a grantable feature would let module access hide the whole
     * sharing view again. The assertions below pin PEOPLE as the only local-only key and prove
     * People opens with no grants at all.
     */
    @Test fun everyPhonePermissionKeyExistsOnTheServer() {
        val serverKeys = setOf(
            "TASKS", "ATTACHMENTS", "GOALS", "CALENDAR", "PLANNER", "WEEKLY_PLAN",
            "CLASS_ROUTINE", "HABITS", "FOCUS", "TIME_TRACKING", "LEARNING", "KNOWLEDGE",
            "JOURNAL", "DAILY_REVIEW", "CHALLENGES", "NOTIFICATIONS", "ACHIEVEMENTS",
            "ANALYTICS", "REPORTS", "QUICK_CAPTURE", "SETTINGS", "USER_MANAGEMENT",
            "LOCATION", "SCREEN_TIME"
        )
        val localOnlyKeys = workspaceModules.map { it.permissionKey }.toSet() - serverKeys
        assertEquals(setOf("PEOPLE"), localOnlyKeys)
        workspaceModules.filter { it.permissionKey != "PEOPLE" }.forEach { module ->
            assertTrue(
                "${module.label} uses unknown permission key ${module.permissionKey}",
                serverKeys.contains(module.permissionKey)
            )
        }
        // People is reachable with an empty access map for every role; the server
        // still gates each category read by grant + consent.
        assertTrue(canOpenWorkspaceModule("People", "USER", emptyMap()))
        assertTrue(canOpenWorkspaceModule("People", "MASTER_ADMIN", emptyMap()))
    }

    @Test fun knowledgeAndLearningUseTheServerPublishedKeys() {
        val byLabel = workspaceModules.associate { it.label to it.permissionKey }
        assertEquals("KNOWLEDGE", byLabel["Knowledge"])
        assertEquals("LEARNING", byLabel["Learning"])
        assertEquals("LEARNING", byLabel["Study Notebook"])
    }

    @Test fun calendarIsItsOwnModuleRatherThanAnAliasForThePlanner() {
        assertEquals("Calendar", canonicalModuleLabel("Calendar"))
        val plannerOnly = mapOf("PLANNER" to access("PLANNER", true, true, true, true))
        assertTrue(canOpenWorkspaceModule("Planner", "USER", plannerOnly))
        assertFalse(canOpenWorkspaceModule("Calendar", "USER", plannerOnly))
        val calendarOnly = mapOf("CALENDAR" to access("CALENDAR", true, true, true, true))
        assertTrue(canOpenWorkspaceModule("Calendar", "USER", calendarOnly))
    }

    private fun fullAccess() =
        workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, true, true, true) }

    private fun access(module: String, view: Boolean, create: Boolean, edit: Boolean, delete: Boolean) =
        ModuleAccessDto(module, view, create, edit, delete)
}
