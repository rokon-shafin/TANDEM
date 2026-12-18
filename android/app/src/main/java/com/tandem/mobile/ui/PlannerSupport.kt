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
internal fun plannerMonthSchedule(date: LocalDate, activities: List<PlannerDto>, routines: List<RoutineDto>): Map<LocalDate, List<PlannerBlock>> =
    plannerMonthGrid(date).associateWith { day -> plannerBlocks(day, activities, routines) }
internal fun accountToday(timezone: String?, deviceZone: ZoneId = ZoneId.systemDefault()): LocalDate =
    LocalDate.now(runCatching { ZoneId.of(timezone ?: "") }.getOrDefault(deviceZone))
internal fun accountDateAt(instant: Instant, timezone: String): LocalDate = instant.atZone(ZoneId.of(timezone)).toLocalDate()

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
    (0 until days.coerceAtLeast(1)).map { date.plusDays(it) to plannerBlocks(date.plusDays(it), activities, routines) }
        .filter { it.second.isNotEmpty() }

internal data class TimelineLane(val key: String, val lane: Int, val laneCount: Int)
internal fun timelineLanes(blocks: List<PlannerBlock>): List<TimelineLane> {
    val timed = blocks.filter { !it.allDay && it.start != null && it.end != null }.sortedWith(compareBy({ it.start }, { it.end }, { it.key }))
    val assigned = mutableMapOf<String, Int>()
    val components = mutableListOf<MutableList<PlannerBlock>>()
    timed.forEach { block ->
        val touching = components.filter { group -> group.any { overlaps(it, block) } }
        if (touching.isEmpty()) components += mutableListOf(block)
        else {
            val merged = mutableListOf(block)
            touching.forEach { merged.addAll(it); components.remove(it) }
            components += merged
        }
    }
    components.forEach { group ->
        val laneEnds = mutableListOf<LocalTime>()
        group.sortedWith(compareBy({ it.start }, { it.end }, { it.key })).forEach { block ->
            val start = block.start!!
            val lane = laneEnds.indexOfFirst { !it.isAfter(start) }.let { if (it < 0) laneEnds.size else it }
            val displayEnd = maxOf(block.end!!, minimumVisualEnd(start))
            if (lane == laneEnds.size) laneEnds += displayEnd else laneEnds[lane] = displayEnd
            assigned[block.key] = lane
        }
        group.forEach { assigned.putIfAbsent(it.key, 0) }
    }
    return timed.map { block ->
        val group = components.first { block in it }
        TimelineLane(block.key, assigned[block.key] ?: 0, group.maxOf { assigned[it.key] ?: 0 } + 1)
    }
}
private fun overlaps(a: PlannerBlock, b: PlannerBlock): Boolean = a.start!! < maxOf(b.end!!, minimumVisualEnd(b.start!!)) && b.start!! < maxOf(a.end!!, minimumVisualEnd(a.start!!))
private fun minimumVisualEnd(start: LocalTime): LocalTime = runCatching { start.plusMinutes(32) }.getOrDefault(LocalTime.MAX).let { if (it.isBefore(start)) LocalTime.MAX else it }

internal fun validPlannerActivity(title: String, category: String, allDay: Boolean, start: String?, end: String?): Boolean {
    if (title.isBlank() || title.length > 160 || category.isBlank() || category.length > 60) return false
    if (allDay) return true
    val from = runCatching { LocalTime.parse(start) }.getOrNull() ?: return false
    val to = runCatching { LocalTime.parse(end) }.getOrNull() ?: return false
    return to.isAfter(from)
}
