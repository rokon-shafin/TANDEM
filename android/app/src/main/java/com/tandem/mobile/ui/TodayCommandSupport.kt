package com.tandem.mobile.ui

import com.tandem.mobile.data.PlannerCreate
import com.tandem.mobile.data.PlannerDto
import com.tandem.mobile.data.RoutineDto
import com.tandem.mobile.data.TaskDto
import java.time.LocalDate
import java.time.LocalTime

/**
 * Pure derivations behind the Today command centre (preview v2): which timed
 * block is happening now, what is next, where the free gaps are, and whether
 * the current planner block can really be extended. Everything here is
 * computed from the overview payload the server already sends — no invented
 * streaks, XP or sample numbers.
 */

internal enum class TodayBlockKind { PLANNER, CLASS }

internal data class TodayBlock(
    val kind: TodayBlockKind,
    val title: String,
    val detail: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val planner: PlannerDto? = null,
    val routine: RoutineDto? = null
) {
    val startLabel: String get() = todayClockLabel(startMinutes)
    val endLabel: String get() = todayClockLabel(endMinutes)
}

internal data class TodayFreeGap(val startMinutes: Int, val endMinutes: Int) {
    val minutes: Int get() = endMinutes - startMinutes
    val startLabel: String get() = todayClockLabel(startMinutes)
    val endLabel: String get() = todayClockLabel(endMinutes)
}

/** Minutes since midnight for an "HH:mm" string, or null when unparseable. */
internal fun todayMinutesOfDay(value: String?): Int? =
    runCatching { LocalTime.parse(value?.take(5)).toSecondOfDay() / 60 }.getOrNull()

/** "HH:mm" for a minute-of-day, clamped into the day. */
internal fun todayClockLabel(minutes: Int): String {
    val clamped = minutes.coerceIn(0, 23 * 60 + 59)
    return "%02d:%02d".format(clamped / 60, clamped % 60)
}

/**
 * Timed blocks that still count for now/next/gaps: planner blocks that are
 * not completed and not all-day, plus today's classes. Sorted by start, then
 * end, so overlapping blocks resolve deterministically.
 */
internal fun todayTimedBlocks(
    plannerItems: List<PlannerDto>,
    classes: List<RoutineDto>
): List<TodayBlock> {
    val blocks = mutableListOf<TodayBlock>()
    plannerItems.forEach { item ->
        if (item.allDay || item.status == "COMPLETED") return@forEach
        val start = todayMinutesOfDay(item.start) ?: return@forEach
        val end = todayMinutesOfDay(item.end) ?: return@forEach
        if (end <= start) return@forEach
        blocks += TodayBlock(
            kind = TodayBlockKind.PLANNER,
            title = item.title,
            detail = listOfNotNull(
                item.category.takeIf { it.isNotBlank() },
                item.ownerName.takeIf { it.isNotBlank() }
            ).joinToString(" · "),
            startMinutes = start,
            endMinutes = end,
            planner = item
        )
    }
    classes.forEach { routine ->
        val start = todayMinutesOfDay(routine.start) ?: return@forEach
        val end = todayMinutesOfDay(routine.end) ?: return@forEach
        if (end <= start) return@forEach
        blocks += TodayBlock(
            kind = TodayBlockKind.CLASS,
            title = routine.subject,
            detail = listOfNotNull(
                routine.room?.takeIf { it.isNotBlank() }?.let { "Room $it" },
                routine.instructor?.takeIf { it.isNotBlank() }
            ).joinToString(" · "),
            startMinutes = start,
            endMinutes = end,
            routine = routine
        )
    }
    return blocks.sortedWith(compareBy({ it.startMinutes }, { it.endMinutes }, { it.title }))
}

/**
 * The block happening at [nowMinutes] (start inclusive, end exclusive). When
 * blocks overlap, the one that started most recently wins — it is the more
 * specific thing the user is in the middle of; a planner block beats a class
 * on an exact tie because it carries the actions.
 */
internal fun currentTodayBlock(blocks: List<TodayBlock>, nowMinutes: Int): TodayBlock? =
    blocks
        .filter { nowMinutes >= it.startMinutes && nowMinutes < it.endMinutes }
        .maxWithOrNull(
            compareBy(
                { it.startMinutes },
                { if (it.kind == TodayBlockKind.PLANNER) 1 else 0 },
                { it.endMinutes }
            )
        )

/** The next block starting after [nowMinutes], if any. */
internal fun nextTodayBlock(blocks: List<TodayBlock>, nowMinutes: Int): TodayBlock? =
    blocks
        .filter { it.startMinutes > nowMinutes }
        .minWithOrNull(
            compareBy(
                { it.startMinutes },
                { if (it.kind == TodayBlockKind.PLANNER) 0 else 1 },
                { it.endMinutes }
            )
        )

/**
 * Free gaps of at least [minimumMinutes] from now until the last block ends,
 * merging overlapping spans first. There is no trailing gap after the final
 * block — the rest of the evening is unbounded, not a plan-able slot.
 */
internal fun todayFreeGaps(
    blocks: List<TodayBlock>,
    nowMinutes: Int,
    minimumMinutes: Int = 20
): List<TodayFreeGap> {
    val gaps = mutableListOf<TodayFreeGap>()
    var cursor = nowMinutes
    blocks.sortedBy { it.startMinutes }.forEach { block ->
        if (block.endMinutes <= cursor) return@forEach
        if (block.startMinutes - cursor >= minimumMinutes) {
            gaps += TodayFreeGap(cursor, block.startMinutes)
        }
        cursor = maxOf(cursor, block.endMinutes)
    }
    return gaps
}

/** Elapsed fraction of [block] at [nowMinutes], clamped to 0..1. */
internal fun todayBlockProgress(block: TodayBlock, nowMinutes: Int): Float {
    val span = block.endMinutes - block.startMinutes
    if (span <= 0) return 0f
    return ((nowMinutes - block.startMinutes).toFloat() / span).coerceIn(0f, 1f)
}

/**
 * The "+15 min" write for a planner block, through the existing planner
 * update API with every other field preserved. Returns null when extending
 * would not be honest: all-day blocks, recurring series (extending would
 * rewrite every occurrence, not just today's), unparseable ends, or an end
 * that would cross midnight.
 */
internal fun extendedPlannerRequest(item: PlannerDto, extraMinutes: Int = 15): PlannerCreate? {
    if (item.allDay) return null
    val recurrence = item.recurrence.uppercase()
    if (recurrence.isNotBlank() && recurrence != "NONE") return null
    val end = todayMinutesOfDay(item.end) ?: return null
    val newEnd = end + extraMinutes
    if (newEnd >= 24 * 60) return null
    return PlannerCreate(
        title = item.title,
        description = item.description,
        date = item.date,
        start = item.start,
        end = todayClockLabel(newEnd),
        allDay = false,
        category = item.category,
        priority = item.priority,
        notes = item.notes,
        taskId = item.taskId,
        goalId = item.goalId,
        recurrence = item.recurrence,
        recurrenceDays = item.recurrenceDays,
        recurrenceUntil = item.recurrenceUntil,
        reminderMinutes = item.reminderMinutes
    )
}

/** Planner blocks still ahead today (all-day counts until completed). */
internal fun todayPlansLeft(plannerItems: List<PlannerDto>, nowMinutes: Int): Int =
    plannerItems.count { item ->
        item.status != "COMPLETED" && (item.allDay || (todayMinutesOfDay(item.end) ?: Int.MAX_VALUE) > nowMinutes)
    }

internal enum class TodayDueTone { OVERDUE, TODAY, SOON, LATER, NONE }

/** Due-badge tone for the priority queue: overdue, today, tomorrow, later, undated. */
internal fun todayDueTone(task: TaskDto, today: LocalDate): TodayDueTone {
    val deadline = task.deadline?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?: return TodayDueTone.NONE
    return when {
        deadline.isBefore(today) -> TodayDueTone.OVERDUE
        deadline == today -> TodayDueTone.TODAY
        deadline == today.plusDays(1) -> TodayDueTone.SOON
        else -> TodayDueTone.LATER
    }
}

/** Compact duration for countdowns and gaps: "49m", "1h 19m", "2h", "1d 3h". */
internal fun todayDurationLabel(minutes: Long): String = when {
    minutes <= 0L -> "now"
    minutes < 60L -> "${minutes}m"
    minutes < 24L * 60L ->
        if (minutes % 60L == 0L) "${minutes / 60}h" else "${minutes / 60}h ${minutes % 60}m"
    else -> "${minutes / (24 * 60)}d ${(minutes % (24 * 60)) / 60}h"
}
