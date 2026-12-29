package com.tandem.mobile.ui

import com.tandem.mobile.data.ModuleAccessDto

internal data class WorkspaceModule(
    val label: String,
    val permissionKey: String,
    val route: String
)

internal val workspaceModules = listOf(
    WorkspaceModule("Today", "PLANNER", "today"),
    WorkspaceModule("Tasks & Projects", "TASKS", "tasks"),
    WorkspaceModule("Planner", "PLANNER", "planner"),
    WorkspaceModule("Calendar", "CALENDAR", "calendar"),
    WorkspaceModule("Habits & Routines", "HABITS", "habits"),
    WorkspaceModule("Focus", "FOCUS", "focus"),
    WorkspaceModule("Insights", "ANALYTICS", "insights"),
    WorkspaceModule("Notifications", "NOTIFICATIONS", "notifications"),
    WorkspaceModule("User Management", "USER_MANAGEMENT", "users"),
    WorkspaceModule("Settings", "SETTINGS", "settings"),
    // Modules the web application exposes and the phone client used to hide.
    // Permission keys mirror FeatureAccessService.Feature on the server.
    WorkspaceModule("Journal", "JOURNAL", "journal"),
    WorkspaceModule("Knowledge", "KNOWLEDGE", "knowledge"),
    WorkspaceModule("Time Tracking", "TIME_TRACKING", "time-tracking"),
    WorkspaceModule("Quick Capture", "QUICK_CAPTURE", "quick-capture"),
    WorkspaceModule("Weekly Plan", "WEEKLY_PLAN", "weekly-plan"),
    WorkspaceModule("Learning", "LEARNING", "learning"),
    WorkspaceModule("Achievements", "ACHIEVEMENTS", "achievements"),
    WorkspaceModule("Challenges", "CHALLENGES", "challenges"),
    WorkspaceModule("Study Notebook", "LEARNING", "study-notebook"),
    // Opt-in sharing (backend PR #22). Consent itself stays reachable from
    // Settings even when these modules are not granted, so sharing can
    // always be paused.
    WorkspaceModule("Location", "LOCATION", "location"),
    WorkspaceModule("Screen Time", "SCREEN_TIME", "screen-time"),
    // Unified read-only member view. Its data is gated per category by the
    // admin's viewer->subject grants plus each member's consent, not by
    // the feature matrix, so it is always reachable (see viewableBy).
    WorkspaceModule("People", "PEOPLE", "people")
)

// GOALS remains a legacy, separately permissioned area; it is not folded into the approved nine-module registry.
private val legacyGoalsModule = WorkspaceModule("Goals", "GOALS", "goals")

// Five bottom-bar destinations only: six items squeezed each label to ~55dp on a
// phone, which made Planner easy to miss. Planner is a primary destination;
// Focus lives in the More hub (route unchanged, Today quick action still starts it).
private val mobileNavigationDefinitions = listOf(
    WorkspaceModule("Today", "PLANNER", "today"),
    WorkspaceModule("Tasks", "TASKS", "tasks"),
    WorkspaceModule("Planner", "PLANNER", "planner"),
    WorkspaceModule("Calendar", "CALENDAR", "calendar")
)
internal val mobileBottomNavigationLabels = listOf("Today", "Tasks", "Planner", "Calendar", "More")
internal const val MORE_DESTINATION_ROUTE = "more"

internal enum class BackNavigationAction { DISMISS_FOCUS, POP_TO_PARENT, RETURN_TO_MORE, GO_TO_TODAY, CONFIRM_EXIT }

internal fun workspaceBackAction(currentRoute: String?, previousRoute: String?, distractionFree: Boolean): BackNavigationAction = when {
    distractionFree -> BackNavigationAction.DISMISS_FOCUS
    currentRoute == MORE_DESTINATION_ROUTE -> BackNavigationAction.POP_TO_PARENT
    currentRoute == "planner" && previousRoute == "calendar" -> BackNavigationAction.POP_TO_PARENT
    currentRoute == "focus" -> BackNavigationAction.RETURN_TO_MORE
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
    "Tasks" -> "Tasks & Projects"
    else -> label
}

internal fun navigationRoute(label: String, modules: List<WorkspaceModule>): String? =
    if (modules.none { canonicalModuleLabel(it.label) == canonicalModuleLabel(label) }) null
    else (mobileNavigationModules(modules) + moreWorkspaceModules(modules)).firstOrNull { it.label == label }?.route

// Access keys come from the server matrix; match them case-insensitively so a
// key-format drift can never silently hide a module. The Master Admin always
// keeps Today/Planner (the server grants admins every feature), so Planner
// cannot vanish from the bottom bar if the matrix response is partial.
private fun Map<String, ModuleAccessDto>.accessFor(permissionKey: String): ModuleAccessDto? =
    this[permissionKey] ?: entries.firstOrNull { it.key.equals(permissionKey, ignoreCase = true) }?.value

// Sharing and account destinations are never hidden by feature-matrix
// defaults: a missing LOCATION/SCREEN_TIME row used to make the whole
// sharing UI vanish, so a member could neither consent, pause, nor see
// who was shared with them. The server still gates every data read by
// grant + consent; these screens only need to be reachable.
private val alwaysReachableKeys = setOf("PEOPLE", "LOCATION", "SCREEN_TIME", "SETTINGS")

private fun WorkspaceModule.viewableBy(role: String, access: Map<String, ModuleAccessDto>): Boolean =
    (permissionKey in alwaysReachableKeys ||
        access.accessFor(permissionKey)?.view == true ||
        (role == "MASTER_ADMIN" && permissionKey in setOf("PLANNER", "USER_MANAGEMENT", "SETTINGS"))) &&
        (permissionKey != "USER_MANAGEMENT" || role == "MASTER_ADMIN")

internal fun availableWorkspaceModules(
    role: String,
    access: Map<String, ModuleAccessDto>
): List<WorkspaceModule> {
    val primary = workspaceModules.filter { module -> module.viewableBy(role, access) }
    return primary + listOfNotNull(legacyGoalsModule.takeIf { access.accessFor(it.permissionKey)?.view == true })
}

internal fun canOpenWorkspaceModule(
    label: String,
    role: String,
    access: Map<String, ModuleAccessDto>
): Boolean {
    // Direct lookup with the same rules as availableWorkspaceModules, without
    // rebuilding/filtering the whole module list on every call — this runs for
    // every bottom-bar item and screen check on every recomposition.
    val canonicalLabel = canonicalModuleLabel(label)
    val module = workspaceModules.firstOrNull { it.label == canonicalLabel }
        ?: legacyGoalsModule.takeIf { it.label == canonicalLabel }
        ?: return false
    return module.viewableBy(role, access)
}
