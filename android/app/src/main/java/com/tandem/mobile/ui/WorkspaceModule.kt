package com.tandem.mobile.ui

import com.tandem.mobile.data.ModuleAccessDto

internal data class WorkspaceModule(
    val label: String,
    val permissionKey: String,
    val route: String
)

internal val workspaceModules = listOf(
    WorkspaceModule("Today", "TODAY_DASHBOARD", "today"),
    WorkspaceModule("Tasks & Projects", "TASKS_PROJECTS", "tasks"),
    WorkspaceModule("Planner", "PLANNER", "planner"),
    WorkspaceModule("Habits & Routines", "HABITS_ROUTINES", "habits"),
    WorkspaceModule("Focus", "FOCUS", "focus"),
    WorkspaceModule("Insights", "INSIGHTS", "insights"),
    WorkspaceModule("Notifications", "NOTIFICATIONS", "notifications"),
    WorkspaceModule("User Management", "USER_MANAGEMENT", "users"),
    WorkspaceModule("Settings", "SETTINGS", "settings")
)

// GOALS remains a legacy, separately permissioned area; it is not folded into the approved nine-module registry.
private val legacyGoalsModule = WorkspaceModule("Goals", "GOALS", "goals")

private val mobileNavigationDefinitions = listOf(
    WorkspaceModule("Today", "TODAY_DASHBOARD", "today"),
    WorkspaceModule("Tasks", "TASKS_PROJECTS", "tasks"),
    WorkspaceModule("Planner", "PLANNER", "planner"),
    WorkspaceModule("Calendar", "PLANNER", "calendar"),
    WorkspaceModule("Focus", "FOCUS", "focus")
)
internal val mobileBottomNavigationLabels = listOf("Today", "Tasks", "Planner", "Calendar", "Focus", "More")
internal const val MORE_DESTINATION_ROUTE = "more"

internal enum class BackNavigationAction { DISMISS_FOCUS, POP_TO_PARENT, RETURN_TO_MORE, GO_TO_TODAY, CONFIRM_EXIT }

internal fun workspaceBackAction(currentRoute: String?, previousRoute: String?, distractionFree: Boolean): BackNavigationAction = when {
    distractionFree -> BackNavigationAction.DISMISS_FOCUS
    currentRoute == MORE_DESTINATION_ROUTE -> BackNavigationAction.POP_TO_PARENT
    currentRoute == "planner" && previousRoute == "calendar" -> BackNavigationAction.POP_TO_PARENT
    previousRoute == MORE_DESTINATION_ROUTE -> BackNavigationAction.RETURN_TO_MORE
    currentRoute != null && currentRoute != "today" -> BackNavigationAction.GO_TO_TODAY
    else -> BackNavigationAction.CONFIRM_EXIT
}

internal fun mobileNavigationModules(modules: List<WorkspaceModule>): List<WorkspaceModule> =
    mobileNavigationDefinitions

internal fun moreWorkspaceModules(modules: List<WorkspaceModule>): List<WorkspaceModule> {
    val primaryPermissions = mobileNavigationDefinitions.mapTo(mutableSetOf()) { it.permissionKey }
    val secondary = modules.filterNot { it.permissionKey in primaryPermissions }
    return secondary
}

internal fun canonicalModuleLabel(label: String): String = when (label) {
    "Calendar" -> "Planner"
    "Tasks" -> "Tasks & Projects"
    else -> label
}

internal fun plannerNavigationAfterDateSelection(currentNavigation: String): String =
    if (currentNavigation == "Calendar") "Calendar" else "Planner"

internal fun navigationRoute(label: String, modules: List<WorkspaceModule>): String? =
    if (modules.none { canonicalModuleLabel(it.label) == canonicalModuleLabel(label) }) null
    else (mobileNavigationModules(modules) + moreWorkspaceModules(modules)).firstOrNull { it.label == label }?.route

internal fun availableWorkspaceModules(
    role: String,
    access: Map<String, ModuleAccessDto>
): List<WorkspaceModule> {
    val primary = workspaceModules.filter { module ->
        access[module.permissionKey]?.view == true &&
            (module.permissionKey != "USER_MANAGEMENT" || role == "MASTER_ADMIN")
    }
    return primary + listOfNotNull(legacyGoalsModule.takeIf { access[legacyGoalsModule.permissionKey]?.view == true })
}

internal fun canOpenWorkspaceModule(
    label: String,
    role: String,
    access: Map<String, ModuleAccessDto>
): Boolean {
    val canonicalLabel = canonicalModuleLabel(label)
    return availableWorkspaceModules(role, access).any { it.label == canonicalLabel }
}
