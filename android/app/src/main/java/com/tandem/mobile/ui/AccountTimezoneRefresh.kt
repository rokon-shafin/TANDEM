package com.tandem.mobile.ui

import java.time.Instant
import java.time.ZoneId

internal data class AccountTimezoneRefreshPlan(
    val plannerDate: String,
    val calendarDate: String,
    val screensToReload: Set<String>
)

/** Invalidates date-backed screens when a newly loaded account zone changes what "today" means. */
internal fun accountTimezoneRefreshPlan(
    state: AppState,
    timezone: String?,
    now: Instant = Instant.now(),
    deviceZone: ZoneId = ZoneId.systemDefault()
): AccountTimezoneRefreshPlan {
    fun zone(value: String?) = runCatching { ZoneId.of(value ?: "") }.getOrDefault(deviceZone)
    val previousToday = now.atZone(zone(state.timezone)).toLocalDate()
    val nextToday = now.atZone(zone(timezone)).toLocalDate()
    if (previousToday == nextToday) return AccountTimezoneRefreshPlan(state.plannerDate, state.calendarDate, emptySet())

    val reload = linkedSetOf<String>()
    if (state.navigationModule == "Today" || "Today" in state.loadedScreens) reload += "Today"
    val plannerWasOnToday = state.plannerDate == previousToday.toString() &&
        (state.plannerLoadedDate == previousToday.toString() || state.navigationModule == "Planner")
    if (plannerWasOnToday) reload += "Planner"
    val calendarWasOnToday = state.calendarDate == previousToday.toString() &&
        (state.calendarLoadedMonth != null || state.navigationModule == "Calendar")
    if (calendarWasOnToday) reload += "Calendar"

    return AccountTimezoneRefreshPlan(
        plannerDate = if (plannerWasOnToday) nextToday.toString() else state.plannerDate,
        calendarDate = if (calendarWasOnToday) nextToday.toString() else state.calendarDate,
        screensToReload = reload
    )
}
