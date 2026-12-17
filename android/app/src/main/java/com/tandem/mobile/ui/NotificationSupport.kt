package com.tandem.mobile.ui

import com.tandem.mobile.data.ModuleAccessDto
import java.net.URI

internal fun notificationDestinationModule(link: String?): String? {
    if (link.isNullOrBlank()) return null
    val uri = runCatching { URI(link) }.getOrNull() ?: return null
    if (uri.isAbsolute || uri.rawAuthority != null || uri.rawUserInfo != null || uri.rawFragment != null) return null
    return when {
        uri.path == "/tasks" || uri.path?.matches(Regex("/tasks/[0-9]+")) == true -> "Tasks & Projects"
        uri.path == "/planner" -> "Planner"
        uri.path == "/habits" || uri.path == "/routine" -> "Habits & Routines"
        uri.path == "/focus" -> "Focus"
        else -> null
    }
}

internal fun canOpenNotificationDestination(link: String?, role: String, access: Map<String, ModuleAccessDto>): Boolean =
    notificationDestinationModule(link)?.let { canOpenWorkspaceModule(it, role, access) } == true

internal fun notificationCategoryKey(label: String): String = when (label) {
    "Task reminders" -> "TASK_REMINDER"; "Task deadlines" -> "TASK_DEADLINE"; "Goal deadlines" -> "GOAL_DEADLINE"
    "Schedule reminders" -> "SCHEDULE_REMINDER"; "Habit reminders" -> "HABIT_REMINDER"; "Task created" -> "TASK_CREATED"; "Task status changes" -> "TASK_STATUS"; else -> "ALL"
}

internal fun notificationCategoryLabel(type: String): String = when (type) {
    "TASK_REMINDER" -> "Task reminders"; "TASK_DEADLINE" -> "Task deadlines"; "GOAL_DEADLINE" -> "Goal deadlines"
    "SCHEDULE_REMINDER" -> "Schedule reminders"; "HABIT_REMINDER" -> "Habit reminders"; "TASK_CREATED" -> "Task created"; "TASK_STATUS" -> "Task status changes"
    "ALL" -> "All categories"; else -> type.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}
