package com.tandem.mobile.ui

import com.tandem.mobile.data.ModuleAccessDto
import org.junit.Assert.*
import org.junit.Test

class NotificationSupportTest {
    @Test fun destinationsMustBeInternalAndSupported() {
        assertEquals("Tasks & Projects", notificationDestinationModule("/tasks/42"))
        assertEquals("Planner", notificationDestinationModule("/planner?date=2026-12-01"))
        assertNull(notificationDestinationModule("https://example.com/tasks"))
        assertNull(notificationDestinationModule("/goals"))
        assertNull(notificationDestinationModule("//evil.example/tasks"))
    }

    @Test fun notificationDestinationRequiresCurrentViewAccess() {
        val allowed = mapOf("TASKS_PROJECTS" to ModuleAccessDto("TASKS_PROJECTS", true, false, false, false))
        val denied = mapOf("TASKS_PROJECTS" to ModuleAccessDto("TASKS_PROJECTS", false, true, true, true))
        assertTrue(canOpenNotificationDestination("/tasks/42", "USER", allowed))
        assertFalse(canOpenNotificationDestination("/tasks/42", "USER", denied))
    }

    @Test fun legacyNotificationTypesHaveReadableCategoryLabels() {
        assertEquals("TASK_STATUS", notificationCategoryKey("Task status changes"))
        assertEquals("Task deadlines", notificationCategoryLabel("TASK_DEADLINE"))
    }
}
