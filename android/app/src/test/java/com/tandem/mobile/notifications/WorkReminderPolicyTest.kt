package com.tandem.mobile.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkReminderPolicyTest {
    private val start = 1_000_000_000L
    private val end = start + 60 * 60_000L
    private val now = start - 2 * 60 * 60_000L

    @Test fun beforeAtAndAfterTriggersUseUserSettings() {
        val triggers = workReminderTriggers(
            startMillis = start,
            endMillis = end,
            settings = WorkReminderSettings(beforeMinutes = 15),
            nowMillis = now
        )
        assertEquals(
            listOf(WorkReminderPhase.BEFORE, WorkReminderPhase.AT_START, WorkReminderPhase.AFTER),
            triggers.map { it.phase }
        )
        assertEquals(start - 15 * 60_000L, triggers[0].triggerAtMillis)
        assertEquals(start, triggers[1].triggerAtMillis)
        assertEquals(end, triggers[2].triggerAtMillis)
    }

    @Test fun disabledPhasesAndCustomOffsetAreRespected() {
        val triggers = workReminderTriggers(
            startMillis = start,
            endMillis = end,
            settings = WorkReminderSettings(
                beforeEnabled = true,
                beforeMinutes = 45,
                atStartEnabled = false,
                afterEnabled = false
            ),
            nowMillis = now
        )
        assertEquals(1, triggers.size)
        assertEquals(start - 45 * 60_000L, triggers.single().triggerAtMillis)
    }

    @Test fun pastTriggersAreDroppedSoSavingLateWorkNeverBursts() {
        val triggers = workReminderTriggers(
            startMillis = start,
            endMillis = end,
            settings = WorkReminderSettings(beforeMinutes = 15),
            nowMillis = start + 1
        )
        assertEquals(listOf(WorkReminderPhase.AFTER), triggers.map { it.phase })
    }

    @Test fun afterAlertNeedsARealEndTime() {
        val triggers = workReminderTriggers(
            startMillis = start,
            endMillis = null,
            settings = WorkReminderSettings(),
            nowMillis = now
        )
        assertTrue(triggers.none { it.phase == WorkReminderPhase.AFTER })
    }

    @Test fun requestCodesAreUniquePerItemAndPhase() {
        val codes = listOf("task:1", "task:2", "planner:1").flatMap { item ->
            WorkReminderPhase.entries.map { phase -> workReminderRequestCode(item, phase) }
        }
        assertEquals(codes.size, codes.toSet().size)
        assertEquals(
            workReminderRequestCode("task:1", WorkReminderPhase.BEFORE),
            workReminderRequestCode("task:1", WorkReminderPhase.BEFORE)
        )
    }

    @Test fun quietHoursDeferAcrossMidnight() {
        // 23:30 inside 22:00-07:00 defers to 07:00, 450 minutes later.
        assertEquals(450, quietHoursDelayMinutes(23 * 60 + 30, 22 * 60, 7 * 60))
        // 06:15 inside the same window defers 45 minutes.
        assertEquals(45, quietHoursDelayMinutes(6 * 60 + 15, 22 * 60, 7 * 60))
        // Midday is outside; unset and empty windows never defer.
        assertEquals(0, quietHoursDelayMinutes(12 * 60, 22 * 60, 7 * 60))
        assertEquals(0, quietHoursDelayMinutes(23 * 60, null, null))
        assertEquals(0, quietHoursDelayMinutes(23 * 60, 22 * 60, 22 * 60))
    }

    @Test fun messagesCarryTheRealTitle() {
        assertEquals(
            "Starting in 15 min" to "CSE class",
            workReminderMessage(WorkReminderPhase.BEFORE, "CSE class", 15)
        )
        assertEquals(
            "Starting now" to "CSE class",
            workReminderMessage(WorkReminderPhase.AT_START, "CSE class", 15)
        )
        assertTrue(
            workReminderMessage(WorkReminderPhase.AFTER, "CSE class", 15).second.contains("CSE class")
        )
    }
}
