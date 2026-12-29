package com.tandem.mobile.notifications

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeeklyReminderPolicyTest {
    private val rule = WeeklyReminderRule("routine:1", "MONDAY", "09:00", "10:00",
        "Asia/Dhaka", WorkReminderSettings(), NotificationSoundChoice.CHIME)

    @Test fun choosesNextWeekAfterLastPhase() {
        val now = Instant.parse("2026-12-28T05:00:00Z").toEpochMilli()
        assertEquals(LocalDate.parse("2027-01-04"), nextWeeklyOccurrence(rule, now)!!.date)
    }

    @Test fun retainsTodayWhenAfterPhaseIsPending() {
        val now = Instant.parse("2026-12-28T03:30:00Z").toEpochMilli()
        assertEquals(LocalDate.parse("2026-12-28"), nextWeeklyOccurrence(rule, now)!!.date)
    }

    @Test fun respectsLowerBoundAndInvalidSchedules() {
        val now = Instant.parse("2026-12-28T00:00:00Z").toEpochMilli()
        assertEquals(LocalDate.parse("2027-01-04"), nextWeeklyOccurrence(rule, now, LocalDate.parse("2026-12-29"))!!.date)
        assertNull(nextWeeklyOccurrence(rule.copy(end = "08:00"), now))
        assertNull(nextWeeklyOccurrence(rule.copy(weekday = "INVALID"), now))
        assertNull(nextWeeklyOccurrence(rule.copy(settings = WorkReminderSettings(false, 15, false, false)), now))
    }

    @Test fun preservesLocalTimeAcrossDaylightSaving() {
        val ny = rule.copy(timezone = "America/New_York")
        val now = Instant.parse("2026-03-02T00:00:00Z").toEpochMilli()
        val occurrence = nextWeeklyOccurrence(ny, now, LocalDate.parse("2026-03-09"))!!
        assertEquals("09:00", Instant.ofEpochMilli(occurrence.startMillis).atZone(ZoneId.of(ny.timezone)).toLocalTime().toString())
        assertEquals(Instant.parse("2026-03-09T13:00:00Z").toEpochMilli(), occurrence.startMillis)
    }
}
