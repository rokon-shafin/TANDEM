package com.tandem.mobile.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParkedWeeklyRulesTest {
    private val now = 1_800_000_000_000L
    private val custom = WorkReminderSettings(
        beforeEnabled = true, beforeMinutes = 45,
        atStartEnabled = true, afterEnabled = false
    )

    private fun rule(series: String, settings: WorkReminderSettings) = WeeklyReminderRule(
        seriesKey = series, weekday = "MONDAY", start = "09:00", end = "10:00",
        timezone = "Asia/Dhaka", settings = settings,
        soundChoice = NotificationSoundChoice.CHIME
    )

    @Test fun sameAccountChoicesRestoredServerDetailsWin() {
        val desired = listOf("CSE 101" to rule("routine:3", WorkReminderSettings())
            .copy(weekday = "TUESDAY", start = "11:00", end = "12:00"))
        val parked = listOf(ParkedWeeklyRule(7L, rule("routine:3", custom), now))
        val restored = restoreParkedWeeklyChoices(desired, parked, 7L, now)
        assertEquals(45, restored[0].second.settings.beforeMinutes)
        assertEquals(false, restored[0].second.settings.afterEnabled)
        assertEquals("TUESDAY", restored[0].second.weekday)
        assertEquals("11:00", restored[0].second.start)
    }

    @Test fun otherAccountNeverRestored() {
        val desired = listOf("CSE 101" to rule("routine:3", WorkReminderSettings()))
        val parked = listOf(ParkedWeeklyRule(7L, rule("routine:3", custom), now))
        val restored = restoreParkedWeeklyChoices(desired, parked, 99L, now)
        assertEquals(15, restored[0].second.settings.beforeMinutes)
    }

    @Test fun deletedClassNotResurrectedAndExpiredParkedDropped() {
        val desired = listOf("CSE 102" to rule("routine:4", WorkReminderSettings()))
        val parked = listOf(
            ParkedWeeklyRule(7L, rule("routine:3", custom), now),
            ParkedWeeklyRule(
                7L, rule("routine:4", custom),
                now - PARKED_WEEKLY_RETENTION_MILLIS - 1
            )
        )
        val restored = restoreParkedWeeklyChoices(desired, parked, 7L, now)
        assertEquals(1, restored.size)
        assertEquals(15, restored[0].second.settings.beforeMinutes)
        assertTrue(liveParkedWeeklyRules(parked, now).size == 1)
    }
}
