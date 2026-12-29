package com.tandem.mobile.ui

import com.tandem.mobile.data.ModuleAccessDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceModuleVisibilityTest {
    @Test fun normalNavigationIncludesOnlyModulesWithViewPermission() {
        val visible = availableWorkspaceModules(
            "USER",
            mapOf(
                "TASKS" to access("TASKS", view = true, create = false, edit = false, delete = false),
                "PLANNER" to access("PLANNER", view = false, create = true, edit = true, delete = true),
                "FOCUS" to access("FOCUS", view = true, create = true, edit = false, delete = false)
            )
        )

        // Sharing/account destinations are always reachable (grant + consent
        // gate the data, not the feature matrix); other modules still need view.
        assertEquals(
            listOf("Tasks & Projects", "Focus", "Settings", "Location", "Screen Time", "People"),
            visible.map { it.label }
        )
        assertFalse(canOpenWorkspaceModule("Planner", "USER", mapOf("PLANNER" to access("PLANNER", false, true, true, true))))
        assertFalse(canOpenWorkspaceModule("Calendar", "USER", mapOf("CALENDAR" to access("CALENDAR", false, true, true, true))))
    }

    @Test fun createEditAndDeleteDoNotIndependentlyExposeNavigation() {
        val visible = availableWorkspaceModules(
            "USER",
            mapOf("PLANNER" to access("PLANNER", view = false, create = true, edit = true, delete = true))
        )

        assertFalse(visible.any { it.label == "Planner" })
    }

    @Test fun userManagementRequiresMasterAdminRoleAndAdminKeepsItWithPartialMatrix() {
        val adminView = access("USER_MANAGEMENT", view = true, create = false, edit = false, delete = false)

        // Master Admin sees User Management with the view flag, and also when the
        // access matrix is partial/missing it (server grants admins every feature).
        assertTrue(canOpenWorkspaceModule("User Management", "MASTER_ADMIN", mapOf("USER_MANAGEMENT" to adminView)))
        assertTrue(canOpenWorkspaceModule("User Management", "MASTER_ADMIN", mapOf("USER_MANAGEMENT" to adminView.copy(view = false, create = true))))
        assertTrue(canOpenWorkspaceModule("User Management", "MASTER_ADMIN", emptyMap()))
        assertTrue(availableWorkspaceModules("MASTER_ADMIN", emptyMap()).any { it.label == "User Management" })
        // Non-admin never sees it, even with view=true.
        assertFalse(canOpenWorkspaceModule("User Management", "USER", mapOf("USER_MANAGEMENT" to adminView)))
        assertFalse(canOpenWorkspaceModule("User Management", "USER", emptyMap()))
        assertFalse(availableWorkspaceModules("USER", mapOf("USER_MANAGEMENT" to adminView)).any { it.label == "User Management" })
    }

    @Test fun absentOrEmptyAccessMatrixStillExposesSharingAndSettings() {
        // A partial matrix must never hide consent/pause or who-can-see-me.
        assertEquals(
            listOf("Settings", "Location", "Screen Time", "People"),
            availableWorkspaceModules("USER", emptyMap()).map { it.label }
        )
        assertFalse(canOpenWorkspaceModule("Tasks & Projects", "USER", emptyMap()))
    }

    @Test fun fixedMobileNavigationAndMorePartitionOnlyViewableModules() {
        val visible = availableWorkspaceModules("USER", workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, false, false, false) })
        val primary = mobileNavigationModules(visible)
        val more = moreWorkspaceModules(visible)

        assertEquals(listOf("Today", "Tasks", "Planner", "Calendar"), primary.map { it.label })
        assertTrue(more.map { it.label }.containsAll(listOf("Habits & Routines", "Insights", "Notifications", "Settings")))
        assertTrue(canOpenWorkspaceModule("Calendar", "USER", mapOf("CALENDAR" to access("CALENDAR", true, false, false, false))))
        assertEquals(visible.map { it.permissionKey }.toSet(), (primary + more).map { it.permissionKey }.toSet())
    }

    @Test fun bottomNavigationUsesExactlyTheRequestedFiveLabelsInOrder() {
        assertEquals(listOf("Today", "Tasks", "Planner", "Calendar", "More"), mobileBottomNavigationLabels)
        val all = availableWorkspaceModules("MASTER_ADMIN", workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, false, false, false) })
        assertEquals(listOf("today", "tasks", "planner", "calendar"), mobileNavigationModules(all).map { it.route })
        assertEquals("more", MORE_DESTINATION_ROUTE)
        // Focus moved to the More hub; Planner stays a primary destination.
        assertTrue(moreWorkspaceModules(all).map { it.label }.containsAll(listOf("Focus", "Habits & Routines", "Insights", "Notifications", "User Management", "Settings")))
        assertEquals("focus", navigationRoute("Focus", all))
    }

    @Test fun masterAdminAlwaysKeepsPlannerEvenWithPartialAccessMatrix() {
        assertTrue(canOpenWorkspaceModule("Planner", "MASTER_ADMIN", emptyMap()))
        assertTrue(availableWorkspaceModules("MASTER_ADMIN", emptyMap()).any { it.label == "Planner" })
        assertFalse(canOpenWorkspaceModule("Planner", "USER", emptyMap()))
        // Access keys match case-insensitively.
        assertTrue(canOpenWorkspaceModule("Planner", "USER", mapOf("planner" to access("planner", true, false, false, false))))
    }

    @Test fun moreModulesNeverIncludesModulesWithoutViewPermission() {
        val visible = availableWorkspaceModules("USER", mapOf(
            "PLANNER" to access("PLANNER", true, false, false, false),
            "HABITS" to access("HABITS", false, true, true, true),
            "ANALYTICS" to access("ANALYTICS", true, false, false, false)
        ))

        assertEquals(listOf("Today", "Tasks", "Planner", "Calendar"), mobileNavigationModules(visible).map { it.label })
        assertEquals(
            listOf("Insights", "Settings", "Location", "Screen Time", "People"),
            moreWorkspaceModules(visible).map { it.label }
        )
        assertFalse(canOpenWorkspaceModule("Tasks", "USER", emptyMap()))
        assertFalse(canOpenWorkspaceModule("Calendar", "USER", emptyMap()))
        assertFalse(moreWorkspaceModules(visible).any { it.label == "Habits & Routines" })
    }

    @Test fun masterAdminCanReachEveryModuleAcrossPrimaryAndMoreNavigation() {
        val all = availableWorkspaceModules("MASTER_ADMIN", workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, false, false, false) })

        assertEquals(workspaceModules.size, all.size)
        assertEquals(listOf("Today", "Tasks", "Planner", "Calendar"), mobileNavigationModules(all).map { it.label })
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "User Management" })
        // The web-only modules must now be reachable from the phone too.
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "Journal" })
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "Knowledge" })
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "Time Tracking" })
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "Weekly Plan" })
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "Learning" })
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "Achievements" })
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "Challenges" })
    }

    @Test fun separatelyGrantedLegacyGoalsAreaDoesNotChangeTheModuleRegistry() {
        val access = workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, false, false, false) } +
            ("GOALS" to access("GOALS", true, false, false, false))
        val visible = availableWorkspaceModules("USER", access)

        assertTrue(visible.any { it.label == "Goals" })
        assertTrue(moreWorkspaceModules(visible).any { it.label == "Goals" })
        assertEquals("Goals", moreWorkspaceModules(visible).last().label)
        assertFalse(availableWorkspaceModules("USER", access + ("GOALS" to access("GOALS", false, true, true, true))).any { it.label == "Goals" })
    }


    @Test fun calendarAndPlannerHaveSeparateRoutesWithSeparatePermissionGrants() {
        val visible = availableWorkspaceModules("USER", mapOf("PLANNER" to access("PLANNER", true, true, true, true)))
        assertEquals("planner", navigationRoute("Planner", visible))
        assertEquals("tasks", navigationRoute("Tasks", visible + workspaceModules.first { it.label == "Tasks & Projects" }))
        assertEquals("Calendar", canonicalModuleLabel("Calendar"))
        assertEquals("Calendar", plannerNavigationAfterDateSelection("Calendar"))
        assertEquals("Planner", plannerNavigationAfterDateSelection("Planner"))
    }

    @Test fun backFromSecondaryMainTabReturnsToTodayAndTodayRequiresExitConfirmation() {
        assertEquals(BackNavigationAction.GO_TO_TODAY, workspaceBackAction("tasks", "today", false))
        assertEquals(BackNavigationAction.GO_TO_TODAY, workspaceBackAction("planner", "today", false))
        assertEquals(BackNavigationAction.POP_TO_PARENT, workspaceBackAction("planner", "calendar", false))
        assertEquals(BackNavigationAction.CONFIRM_EXIT, workspaceBackAction("today", null, false))
    }

    @Test fun backPreservesMoreParentAndDistractionFreeBackBehavior() {
        assertEquals(BackNavigationAction.POP_TO_PARENT, workspaceBackAction("more", "focus", false))
        assertEquals(BackNavigationAction.RETURN_TO_MORE, workspaceBackAction("settings", "more", false))
        assertEquals(BackNavigationAction.DISMISS_FOCUS, workspaceBackAction("focus", "today", true))
        assertEquals(BackNavigationAction.RETURN_TO_MORE, workspaceBackAction("focus", "today", false))
    }

    @Test fun calendarAliasIsNotExposedWithoutCalendarViewPermission() {
        val visible = availableWorkspaceModules("USER", mapOf("CALENDAR" to access("CALENDAR", false, true, true, true)))
        assertEquals(null, navigationRoute("Calendar", visible))
        assertFalse(moreWorkspaceModules(visible).any { it.label == "Calendar" })
    }

    private fun access(module: String, view: Boolean, create: Boolean, edit: Boolean, delete: Boolean) =
        ModuleAccessDto(module, view, create, edit, delete)
}
