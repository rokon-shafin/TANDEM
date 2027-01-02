package com.tandem.mobile.ui

import com.tandem.mobile.data.PlannerDto
import com.tandem.mobile.data.RoutineDto
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.Instant

internal data class PlannerDateRange(val from: LocalDate, val to: LocalDate)
internal val plannerViewModes = listOf("DAY")
internal val plannerTimelineSlotMinutes = (0 until 48).map { it * 30 }
internal enum class PlannerLoadState { LOADING, ERROR, EMPTY, CONTENT }
internal fun plannerLoadState(loading: Boolean, error: String?, hasContent: Boolean): PlannerLoadState = when {
    loading && !hasContent -> PlannerLoadState.LOADING
    !error.isNullOrBlank() && !hasContent -> PlannerLoadState.ERROR
    hasContent -> PlannerLoadState.CONTENT
    else -> PlannerLoadState.EMPTY
}
internal fun plannerDateRange(date: LocalDate, mode: String): PlannerDateRange = when (mode) {
    "WEEK" -> PlannerDateRange(date.with(DayOfWeek.MONDAY), date.with(DayOfWeek.MONDAY).plusDays(6))
    "MONTH" -> { val month = YearMonth.from(date); PlannerDateRange(month.atDay(1), month.atEndOfMonth()) }
    "AGENDA" -> PlannerDateRange(date, date.plusDays(29))
    else -> PlannerDateRange(date, date)
}
internal fun plannerMove(date: LocalDate, mode: String, direction: Long): LocalDate = when (mode) {
    "WEEK" -> date.plusWeeks(direction)
    "MONTH" -> date.plusMonths(direction)
    "AGENDA" -> date.plusDays(30L * direction)
    else -> date.plusDays(direction)
}
internal fun canReusePlannerMonth(currentDate: LocalDate, currentMode: String, targetDate: LocalDate, targetMode: String, loaded: Boolean): Boolean =
    loaded && currentMode == "MONTH" && targetMode == "MONTH" && YearMonth.from(currentDate) == YearMonth.from(targetDate)
internal fun plannerMonthGrid(date: LocalDate): List<LocalDate> {
    val month = YearMonth.from(date)
    val first = month.atDay(1).with(DayOfWeek.MONDAY)
    val final = month.atEndOfMonth().with(DayOfWeek.SUNDAY)
    return generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(final) }.toList()
}
private fun plannerSchedule(
    days: List<LocalDate>, activities: List<PlannerDto>, routines: List<RoutineDto>
): Map<LocalDate, List<PlannerBlock>> {
    val activitiesByDate = activities.mapNotNull { activity ->
        runCatching { LocalDate.parse(activity.date) }.getOrNull()?.let { it to activity }
    }.groupBy({ it.first }, { it.second })
    val routinesByDay = routines.mapNotNull { routine ->
        runCatching { DayOfWeek.valueOf(routine.weekday) }.getOrNull()?.let { it to routine }
    }.groupBy({ it.first }, { it.second })
    return days.associateWith { day ->
        plannerBlocks(day, activitiesByDate[day].orEmpty(), routinesByDay[day.dayOfWeek].orEmpty())
    }
}

internal fun plannerMonthSchedule(date: LocalDate, activities: List<PlannerDto>, routines: List<RoutineDto>): Map<LocalDate, List<PlannerBlock>> =
    plannerSchedule(plannerMonthGrid(date), activities, routines)
internal fun accountToday(timezone: String?, deviceZone: ZoneId = ZoneId.systemDefault()): LocalDate =
    LocalDate.now(runCatching { ZoneId.of(timezone ?: "") }.getOrDefault(deviceZone))
internal fun accountDateAt(instant: Instant, timezone: String): LocalDate = instant.atZone(ZoneId.of(timezone)).toLocalDate()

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

internal data class PlannerBlock(
    val key: String, val id: Long, val ownerId: Long, val ownerName: String,
    val title: String, val date: LocalDate, val start: LocalTime?, val end: LocalTime?,
    val allDay: Boolean, val category: String, val status: String, val conflict: Boolean, val overdue: Boolean,
    val description: String?, val taskId: Long?, val goalId: Long?, val routine: Boolean,
    val canEdit: Boolean, val canDelete: Boolean, val source: PlannerDto? = null, val routineSource: RoutineDto? = null
)

internal fun plannerBlocks(date: LocalDate, activities: List<PlannerDto>, routines: List<RoutineDto>): List<PlannerBlock> {
    val rows = activities.filter { runCatching { LocalDate.parse(it.date) == date }.getOrDefault(false) }.map { item ->
        PlannerBlock("activity:${item.id}:${item.date}", item.id, item.ownerId, item.ownerName, item.title,
            date, item.start?.let { runCatching { LocalTime.parse(it) }.getOrNull() }, item.end?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
            item.allDay, item.category, if (item.overdue) "OVERDUE" else item.status, item.conflict, item.overdue, item.description, item.taskId, item.goalId, false,
            item.canEdit, item.canDelete, source = item)
    }
    val classRows = routines.filter { runCatching { DayOfWeek.valueOf(it.weekday) == date.dayOfWeek }.getOrDefault(false) }
        .filterNot { routine -> rows.any { it.ownerId == routine.ownerId && it.title.equals(routine.subject, true) && it.start?.toString() == routine.start.take(5) && it.end?.toString() == routine.end.take(5) } }
        .map { routine ->
            PlannerBlock("routine:${routine.id}:$date", routine.id, routine.ownerId, routine.ownerName,
                routine.subject, date, runCatching { LocalTime.parse(routine.start.take(5)) }.getOrNull(),
                runCatching { LocalTime.parse(routine.end.take(5)) }.getOrNull(), false,
                "Class${routine.room?.let { " · $it" } ?: ""}", "CLASS", false, false, routine.instructor,
                null, null, true, routine.canEdit, routine.canDelete, routineSource = routine)
        }
    return (rows + classRows).sortedWith(compareBy<PlannerBlock>({ !it.allDay }, { it.start ?: LocalTime.MIN }, { it.title }))
}

internal fun plannerAgenda(date: LocalDate, activities: List<PlannerDto>, routines: List<RoutineDto>, days: Long = 30): List<Pair<LocalDate, List<PlannerBlock>>> =
    plannerSchedule((0 until days.coerceAtLeast(1)).map { date.plusDays(it) }, activities, routines)
        .filterValues { it.isNotEmpty() }.toList()

internal data class TimelineLane(val key: String, val lane: Int, val laneCount: Int)
internal fun timelineLanes(blocks: List<PlannerBlock>): List<TimelineLane> {
    val timed = blocks.filter { !it.allDay && it.start != null && it.end != null }
        .sortedWith(compareBy({ it.start }, { it.end }, { it.key }))
    data class ActiveLane(val end: LocalTime, val lane: Int)
    val active = java.util.PriorityQueue(compareBy<ActiveLane>({ it.end }, { it.lane }))
    val available = java.util.PriorityQueue<Int>()
    val result = mutableListOf<TimelineLane>()
    val group = mutableListOf<Pair<String, Int>>()
    var laneCount = 0

    fun finishGroup() {
        group.forEach { (key, lane) -> result += TimelineLane(key, lane, laneCount) }
        group.clear()
        active.clear()
        available.clear()
        laneCount = 0
    }

    timed.forEach { block ->
        val start = block.start!!
        while (active.peek()?.end?.isAfter(start) == false) {
            available.add(active.remove().lane)
        }
        if (active.isEmpty() && group.isNotEmpty()) finishGroup()
        val lane = if (available.isEmpty()) laneCount++ else available.remove()
        val end = maxOf(block.end!!, minimumVisualEnd(start))
        active.add(ActiveLane(end, lane))
        group += block.key to lane
    }
    finishGroup()
    return result
}
private fun minimumVisualEnd(start: LocalTime): LocalTime =
    start.plusMinutes(32).let { if (it.isBefore(start)) LocalTime.MAX else it }

internal fun validPlannerActivity(title: String, category: String, allDay: Boolean, start: String?, end: String?): Boolean {
    if (title.isBlank() || title.length > 160 || category.isBlank() || category.length > 60) return false
    if (allDay) return true
    val from = runCatching { LocalTime.parse(start) }.getOrNull() ?: return false
    val to = runCatching { LocalTime.parse(end) }.getOrNull() ?: return false
    return to.isAfter(from)
}

internal fun calendarOpeningDate(timezone: String?, now: Instant = Instant.now()): String =
    now.atZone(runCatching { ZoneId.of(timezone ?: "") }.getOrDefault(ZoneId.systemDefault())).toLocalDate().toString()

internal fun plannerNavigationAfterDateSelection(currentNavigation: String): String =
    if (currentNavigation == "Calendar") "Calendar" else "Planner"
