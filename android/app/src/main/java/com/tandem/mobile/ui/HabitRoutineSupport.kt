package com.tandem.mobile.ui

import com.tandem.mobile.data.HabitDto
import com.tandem.mobile.data.RoutineDto
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

internal enum class HabitDayState { COMPLETED, MISSED, NOT_SCHEDULED, FUTURE }
internal enum class HabitLoadState { LOADING, ERROR, EMPTY, CONTENT }
internal data class HabitDay(val date: LocalDate, val state: HabitDayState)
internal data class HabitActions(val canComplete: Boolean, val canUndo: Boolean, val canEdit: Boolean, val canDelete: Boolean, val canPause: Boolean, val canArchive: Boolean)
internal data class RoutineDaySummary(val day: DayOfWeek, val routines: List<RoutineDto>, val minutes: Int)
internal data class RoutineOwnerSummary(val ownerId: Long, val ownerName: String, val days: List<RoutineDaySummary>, val weeklyMinutes: Int) {
    val activeDays: Int get() = days.count { it.routines.isNotEmpty() }
}

internal fun habitLoadState(loading: Boolean, error: String?, hasContent: Boolean): HabitLoadState = when {
    loading && !hasContent -> HabitLoadState.LOADING
    !error.isNullOrBlank() && !hasContent -> HabitLoadState.ERROR
    hasContent -> HabitLoadState.CONTENT
    else -> HabitLoadState.EMPTY
}

internal fun habitScheduledOn(frequency: String, selectedDays: List<String>, startDate: LocalDate, date: LocalDate): Boolean {
    if (date.isBefore(startDate)) return false
    return when (frequency.uppercase()) {
        "DAILY", "WEEKLY" -> true
        "SELECTED_DAYS" -> selectedDays.any { it.equals(date.dayOfWeek.name, ignoreCase = true) }
        else -> false
    }
}

internal fun habitHistory(habit: HabitDto, today: LocalDate, days: Int = 30): List<HabitDay> {
    if (days <= 0) return emptyList()
    val start = runCatching { LocalDate.parse(habit.startDate) }.getOrDefault(today)
    val completed = habit.completedDays
    return (days - 1 downTo 0).map { offset ->
        val date = today.minusDays(offset.toLong())
        val state = when {
            date.isAfter(today) -> HabitDayState.FUTURE
            date.toString() in completed -> HabitDayState.COMPLETED
            habitScheduledOn(habit.frequency, habit.selectedDays, start, date) -> HabitDayState.MISSED
            else -> HabitDayState.NOT_SCHEDULED
        }
        HabitDay(date, state)
    }
}

internal fun habitActions(habit: HabitDto, today: LocalDate): HabitActions {
    val completed = today.toString() in habit.completedDays
    val scheduled = habitScheduledOn(habit.frequency, habit.selectedDays, runCatching { LocalDate.parse(habit.startDate) }.getOrDefault(today), today)
    val active = !habit.paused && !habit.archived
    return HabitActions(
        canComplete = habit.canEdit && active && scheduled && !completed,
        canUndo = habit.canEdit && active && scheduled && completed,
        canEdit = habit.canEdit,
        canDelete = habit.canDelete,
        canPause = habit.canEdit,
        canArchive = habit.canEdit
    )
}

internal fun routineOwnerSummaries(routines: List<RoutineDto>): List<RoutineOwnerSummary> = routines
    .groupBy { it.ownerId }
    .map { (ownerId, ownerRows) ->
        val byDay = ownerRows.groupBy { runCatching { DayOfWeek.valueOf(it.weekday.uppercase()) }.getOrNull() }
        val days = DayOfWeek.entries.map { day ->
            val rows = byDay[day].orEmpty().sortedBy { it.start }
            val minutes = rows.sumOf { row ->
                val start = runCatching { java.time.LocalTime.parse(row.start.take(5)) }.getOrNull()
                val end = runCatching { java.time.LocalTime.parse(row.end.take(5)) }.getOrNull()
                if (start == null || end == null || !end.isAfter(start)) 0 else java.time.Duration.between(start, end).toMinutes().toInt()
            }
            RoutineDaySummary(day, rows, minutes)
        }
        RoutineOwnerSummary(ownerId, ownerRows.first().ownerName, days, days.sumOf { it.minutes })
    }
    .sortedBy { it.ownerName.lowercase() }

internal fun routineDateForOwner(instant: Instant, timezone: String): LocalDate = instant.atZone(ZoneId.of(timezone)).toLocalDate()
