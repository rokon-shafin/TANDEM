package com.tandem.mobile.notifications

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class WeeklyReminderRule(
    val seriesKey: String,
    val weekday: String,
    val start: String,
    val end: String,
    val timezone: String,
    val settings: WorkReminderSettings,
    val soundChoice: NotificationSoundChoice
)

internal data class WeeklyOccurrence(val date: LocalDate, val startMillis: Long, val endMillis: Long)

/** Find a weekly occurrence with at least one remaining enabled alert. Calendar arithmetic
 * preserves the local start time across daylight-saving changes. */
internal fun nextWeeklyOccurrence(
    rule: WeeklyReminderRule, nowMillis: Long, notBefore: LocalDate? = null
): WeeklyOccurrence? = runCatching {
    val zone = ZoneId.of(rule.timezone)
    val weekday = DayOfWeek.valueOf(rule.weekday.uppercase())
    val start = LocalTime.parse(rule.start)
    val end = LocalTime.parse(rule.end)
    if (!end.isAfter(start)) return null
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    // A before alert may be on the previous day, and an after alert can still be pending today.
    val earliest = maxOf(today, notBefore ?: today)
    var day = earliest.with(TemporalAdjusters.nextOrSame(weekday))
    repeat(2) {
        val first = day.atTime(start).atZone(zone).toInstant().toEpochMilli()
        val last = day.atTime(end).atZone(zone).toInstant().toEpochMilli()
        if (workReminderTriggers(first, last, rule.settings, nowMillis).isNotEmpty()) {
            return WeeklyOccurrence(day, first, last)
        }
        day = day.plusWeeks(1)
    }
    null
}.getOrNull()
