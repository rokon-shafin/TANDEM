package com.tandem.mobile.notifications

import com.tandem.mobile.data.PlannerDto
import com.tandem.mobile.data.RoutineDto
import com.tandem.mobile.data.TaskDto
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncedReminderSyncTest {
    private val zone: ZoneId = ZoneId.of("Asia/Dhaka")
    private val account = 7L

    private fun task(
        id: Long, ownerId: Long = account, status: String = "PENDING",
        deadline: String? = "2027-01-10"
    ) = TaskDto(
        id = id, ownerId = ownerId, ownerName = "Member", title = "Task $id",
        description = null, category = "Personal", priority = "MEDIUM",
        status = status, deadline = deadline, estimatedMinutes = null,
        actualMinutes = 0, createdAt = "", updatedAt = ""
    )

    private fun planner(
        id: Long, ownerId: Long = account, status: String = "PENDING",
        date: String = "2027-01-10", start: String? = "10:00", end: String? = "11:00",
        allDay: Boolean = false, reminderMinutes: Int = -1
    ) = PlannerDto(
        id = id, ownerId = ownerId, ownerName = "Member", title = "Plan $id",
        description = null, date = date, start = start, end = end,
        allDay = allDay, category = "Personal", priority = "MEDIUM",
        status = status, conflict = false, taskId = null, goalId = null,
        recurrence = "NONE", reminderMinutes = reminderMinutes
    )

    @Test fun ownDateOnlyTaskUsesDefaultTimeAndOthersAreExcluded() {
        val items = syncedTaskItems(
            listOf(
                task(1),
                task(2, ownerId = 99L),
                task(3, status = "COMPLETED"),
                task(4, deadline = null),
                task(5, deadline = "2027-01-10T18:30")
            ), account, zone
        )
        assertEquals(listOf("task:1", "task:5"), items.map { it.itemKey })
        val expectedDefault = LocalDate.parse("2027-01-10")
            .atTime(LocalTime.parse(SYNCED_DEFAULT_TIME)).atZone(zone)
            .toInstant().toEpochMilli()
        assertEquals(expectedDefault, items[0].startMillis)
        val expectedExplicit = LocalDate.parse("2027-01-10")
            .atTime(LocalTime.of(18, 30)).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedExplicit, items[1].startMillis)
    }

    @Test fun plannerKeepsNearestFutureOccurrencePerSeries() {
        val now = LocalDate.parse("2027-01-09").atStartOfDay(zone)
            .toInstant().toEpochMilli()
        val items = syncedPlannerItems(
            listOf(
                planner(1, date = "2027-01-08", reminderMinutes = 0),
                planner(1, date = "2027-01-12", reminderMinutes = 0),
                planner(1, date = "2027-01-10", reminderMinutes = 0),
                planner(2, ownerId = 99L),
                planner(3, status = "COMPLETED"),
                planner(4, allDay = true, start = null, end = null, reminderMinutes = 0)
            ), account, zone, now
        )
        assertEquals(listOf("planner:1", "planner:4"), items.map { it.itemKey }.sorted())
        assertEquals("2027-01-10", items.first { it.itemKey == "planner:1" }.occurrenceDate)
        val allDay = items.first { it.itemKey == "planner:4" }
        assertEquals(
            LocalDate.parse("2027-01-10").atTime(LocalTime.parse(SYNCED_DEFAULT_TIME))
                .atZone(zone).toInstant().toEpochMilli(),
            allDay.startMillis
        )
    }

    @Test fun routinesAreOwnOnly() {
        val routine = RoutineDto(
            id = 3, ownerId = account, ownerName = "Member", weekday = "MONDAY",
            start = "09:00", end = "10:00", subject = "CSE 101", room = null,
            instructor = null, color = "BLUE"
        )
        val other = routine.copy(id = 4, ownerId = 99L)
        val rules = syncedRoutineRules(
            listOf(routine, other), account, zone.id, WorkReminderDefaults()
        )
        assertEquals(1, rules.size)
        assertEquals("routine:3", rules[0].second.seriesKey)
    }

    @Test fun alreadyScheduledDetectsRescheduleAndTitleChange() {
        val item = SyncedWorkItem("task:1", "Task 1", 1_000_000L, null, "2027-01-10")
        val existing = listOf(
            StoredWorkReminder(
                itemKey = "task:1", title = "Task 1",
                phase = WorkReminderPhase.AT_START, triggerAtMillis = 1_000_000L,
                beforeMinutes = 15, soundChoice = NotificationSoundChoice.CHIME,
                vibrationEnabled = true, accountId = account,
                occurrenceDate = "2027-01-10", scheduledStartMillis = 1_000_000L
            )
        )
        assertTrue(syncedItemAlreadyScheduled(item, existing))
        assertFalse(syncedItemAlreadyScheduled(item.copy(title = "Renamed"), existing))
        assertFalse(
            syncedItemAlreadyScheduled(
                item.copy(startMillis = 1_000_000L + 3L * 24 * 60 * 60 * 1000), existing
            )
        )
        assertFalse(syncedItemAlreadyScheduled(item, emptyList()))
    }
    @Test fun cancelledSkippedAndDisabledItemsDoNotSchedule() {
        assertTrue(syncedTaskItems(listOf(task(1, status = "CANCELLED")), account, zone).isEmpty())
        val now = LocalDate.parse("2027-01-09").atStartOfDay(zone).toInstant().toEpochMilli()
        assertTrue(syncedPlannerItems(listOf(
            planner(1, status = "SKIPPED", reminderMinutes = 0),
            planner(2, reminderMinutes = -1)
        ), account, zone, now).isEmpty())
    }

    @Test fun changedTimesRescheduleEvenWithinOneDayAndSnoozesKeepTheirAnchor() {
        val item = SyncedWorkItem("task:1", "Task", 1_000_000L, null, "2027-01-10")
        val reminder = StoredWorkReminder(
            itemKey = item.itemKey, title = item.title, phase = WorkReminderPhase.AT_START,
            triggerAtMillis = 1_300_000L, beforeMinutes = 15,
            soundChoice = NotificationSoundChoice.CHIME, vibrationEnabled = true,
            accountId = account, occurrenceDate = item.occurrenceDate,
            scheduledStartMillis = item.startMillis
        )
        assertTrue(syncedItemAlreadyScheduled(item, listOf(reminder)))
        assertFalse(syncedItemAlreadyScheduled(item.copy(startMillis = 4_600_000L), listOf(reminder)))
        assertFalse(syncedItemAlreadyScheduled(item.copy(endMillis = 5_000_000L), listOf(reminder)))
    }

    @Test fun plannerReminderOffsetIsHonored() {
        val item = SyncedWorkItem("planner:1", "Plan", 1_000_000L, null, "2027-01-10", 0)
        val (atStart, _) = syncedSettingsFor(item, emptyList(), WorkReminderDefaults())
        assertFalse(atStart.beforeEnabled)
        assertTrue(atStart.atStartEnabled)
        val (before, _) = syncedSettingsFor(item.copy(reminderMinutes = 30), emptyList(), WorkReminderDefaults())
        assertTrue(before.beforeEnabled)
        assertEquals(30, before.beforeMinutes)
    }

}
