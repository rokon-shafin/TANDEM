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
                "TASKS_PROJECTS" to access("TASKS_PROJECTS", view = true, create = false, edit = false, delete = false),
                "PLANNER" to access("PLANNER", view = false, create = true, edit = true, delete = true),
                "FOCUS" to access("FOCUS", view = true, create = true, edit = false, delete = false)
            )
        )

        assertEquals(listOf("Tasks & Projects", "Focus"), visible.map { it.label })
        assertFalse(canOpenWorkspaceModule("Planner", "USER", mapOf("PLANNER" to access("PLANNER", false, true, true, true))))
        assertFalse(canOpenWorkspaceModule("Calendar", "USER", mapOf("PLANNER" to access("PLANNER", false, true, true, true))))
    }

    @Test fun createEditAndDeleteDoNotIndependentlyExposeNavigation() {
        val visible = availableWorkspaceModules(
            "USER",
            mapOf("PLANNER" to access("PLANNER", view = false, create = true, edit = true, delete = true))
        )

        assertFalse(visible.any { it.label == "Planner" })
    }

    @Test fun userManagementRequiresBothViewAndMasterAdminRole() {
        val adminView = access("USER_MANAGEMENT", view = true, create = false, edit = false, delete = false)

        assertTrue(canOpenWorkspaceModule("User Management", "MASTER_ADMIN", mapOf("USER_MANAGEMENT" to adminView)))
        assertFalse(canOpenWorkspaceModule("User Management", "USER", mapOf("USER_MANAGEMENT" to adminView)))
        assertFalse(canOpenWorkspaceModule("User Management", "MASTER_ADMIN", mapOf("USER_MANAGEMENT" to adminView.copy(view = false, create = true))))
    }

    @Test fun absentOrEmptyAccessMatrixExposesNoDestinations() {
        assertTrue(availableWorkspaceModules("USER", emptyMap()).isEmpty())
    }

    @Test fun fixedMobileNavigationAndMorePartitionOnlyViewableModules() {
        val visible = availableWorkspaceModules("USER", workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, false, false, false) })
        val primary = mobileNavigationModules(visible)
        val more = moreWorkspaceModules(visible)

        assertEquals(listOf("Today", "Tasks", "Planner", "Calendar", "Focus"), primary.map { it.label })
        assertEquals(listOf("Habits & Routines", "Insights", "Notifications", "Settings"), more.map { it.label })
        assertTrue(canOpenWorkspaceModule("Calendar", "USER", mapOf("PLANNER" to access("PLANNER", true, false, false, false))))
        assertEquals(visible.map { it.permissionKey }.toSet(), (primary + more).map { it.permissionKey }.toSet())
    }

    @Test fun bottomNavigationUsesExactlyTheRequestedSixLabelsInOrder() {
        assertEquals(listOf("Today", "Tasks", "Planner", "Calendar", "Focus", "More"), mobileBottomNavigationLabels)
        val all = availableWorkspaceModules("MASTER_ADMIN", workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, false, false, false) })
        assertEquals(listOf("today", "tasks", "planner", "calendar", "focus"), mobileNavigationModules(all).map { it.route })
        assertEquals("more", MORE_DESTINATION_ROUTE)
        assertEquals(listOf("Habits & Routines", "Insights", "Notifications", "User Management", "Settings"), moreWorkspaceModules(all).map { it.label })
    }

    @Test fun moreModulesNeverIncludesModulesWithoutViewPermission() {
        val visible = availableWorkspaceModules("USER", mapOf(
            "TODAY_DASHBOARD" to access("TODAY_DASHBOARD", true, false, false, false),
            "HABITS_ROUTINES" to access("HABITS_ROUTINES", false, true, true, true),
            "INSIGHTS" to access("INSIGHTS", true, false, false, false)
        ))

        assertEquals(listOf("Today", "Tasks", "Planner", "Calendar", "Focus"), mobileNavigationModules(visible).map { it.label })
        assertEquals(listOf("Insights"), moreWorkspaceModules(visible).map { it.label })
        assertFalse(canOpenWorkspaceModule("Tasks", "USER", emptyMap()))
        assertFalse(canOpenWorkspaceModule("Calendar", "USER", emptyMap()))
        assertFalse(moreWorkspaceModules(visible).any { it.label == "Habits & Routines" })
    }

    @Test fun masterAdminCanReachAllNineModulesAcrossPrimaryAndMoreNavigation() {
        val all = availableWorkspaceModules("MASTER_ADMIN", workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, false, false, false) })

        assertEquals(9, all.size)
        assertEquals(listOf("Today", "Tasks", "Planner", "Calendar", "Focus"), mobileNavigationModules(all).map { it.label })
        assertEquals(5, moreWorkspaceModules(all).size)
        assertTrue((mobileNavigationModules(all) + moreWorkspaceModules(all)).any { it.label == "User Management" })
    }

    @Test fun separatelyGrantedLegacyGoalsAreaDoesNotChangeTheNineModuleRegistry() {
        val access = workspaceModules.associate { it.permissionKey to access(it.permissionKey, true, false, false, false) } +
            ("GOALS" to access("GOALS", true, false, false, false))
        val visible = availableWorkspaceModules("USER", access)

        assertEquals(9, workspaceModules.size)
        assertTrue(visible.any { it.label == "Goals" })
        assertTrue(moreWorkspaceModules(visible).any { it.label == "Goals" })
        assertEquals("Goals", moreWorkspaceModules(visible).last().label)
        assertFalse(availableWorkspaceModules("USER", access + ("GOALS" to access("GOALS", false, true, true, true))).any { it.label == "Goals" })
    }


    @Test fun calendarAndPlannerHaveSeparateRoutesWithOnePermissionGrant() {
        val visible = availableWorkspaceModules("USER", mapOf("PLANNER" to access("PLANNER", true, true, true, true)))
        assertEquals("planner", navigationRoute("Planner", visible))
        assertEquals("tasks", navigationRoute("Tasks", visible + workspaceModules.first { it.label == "Tasks & Projects" }))
        assertEquals("calendar", navigationRoute("Calendar", visible))
        assertEquals("Planner", canonicalModuleLabel("Calendar"))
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
    }

    @Test fun calendarAliasIsNotExposedWithoutPlannerViewPermission() {
        val visible = availableWorkspaceModules("USER", mapOf("PLANNER" to access("PLANNER", false, true, true, true)))
        assertEquals(null, navigationRoute("Calendar", visible))
        assertFalse(moreWorkspaceModules(visible).any { it.label == "Calendar" })
    }

    private fun access(module: String, view: Boolean, create: Boolean, edit: Boolean, delete: Boolean) =
        ModuleAccessDto(module, view, create, edit, delete)
}
