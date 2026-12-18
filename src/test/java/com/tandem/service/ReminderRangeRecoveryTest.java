package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;

class ReminderRangeRecoveryTest {
    private final UserAccount user = mock(UserAccount.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final ScheduledActivityRepository scheduled = mock(ScheduledActivityRepository.class);
    private final HabitRepository habits = mock(HabitRepository.class);
    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final Instant now = Instant.parse("2026-12-18T08:03:00Z");

    private NotificationService service() {
        when(user.getId()).thenReturn(1L);
        when(user.getTimezone()).thenReturn("UTC");
        when(user.isActive()).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(user));
        return new NotificationService(notifications, users, tasks, mock(GoalRepository.class), scheduled,
                mock(ScheduledActivityOccurrenceRepository.class), habits, mock(HabitEntryRepository.class),
                mock(MemberDataVisibilityService.class), Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test void recoversEachDeadlineDueDuringOutageWithoutSendingForLaterCreatedRecords() {
        var task = mock(TaskRecord.class);
        when(task.getId()).thenReturn(5L);
        when(task.getTitle()).thenReturn("Read");
        when(task.getCreatedAt()).thenReturn(Instant.parse("2026-12-01T00:00:00Z"));
        var later = mock(TaskRecord.class);
        when(later.getCreatedAt()).thenReturn(now);
        for (int day = 16; day <= 19; day++) {
            when(tasks.findAllByOwnerIdAndDeletedAtIsNullAndDeadline(1L, LocalDate.of(2026, 12, day)))
                    .thenReturn(List.of(task, later));
        }
        service().recover(ReminderKind.DEADLINES, Instant.parse("2026-12-15T07:59:00Z"), now);
        for (int day = 16; day <= 19; day++) {
            verify(notifications).insertReminderIfAbsent(eq(1L), anyString(), anyString(), anyString(),
                    eq("TASK_DEADLINE"), eq("task-deadline:5:2026-12-" + day), eq(now));
        }
        verify(notifications, times(4)).insertReminderIfAbsent(anyLong(), anyString(), anyString(),
                anyString(), anyString(), anyString(), any());
    }

    @Test void scheduledReminderRecoversAcrossMidnightWithPastTenseMessage() {
        LocalDate date = LocalDate.of(2026, 12, 16);
        var activity = new ScheduledActivity(user, "Class", null, date, LocalTime.of(0, 10),
                LocalTime.of(1, 0), false, "Study", TaskRecord.Priority.MEDIUM, null, null, null,
                ScheduledActivity.Recurrence.NONE, null, null, 30);
        ReflectionTestUtils.setField(activity, "id", 9L);
        ReflectionTestUtils.setField(activity, "createdAt", Instant.parse("2026-12-01T00:00:00Z"));
        when(scheduled.findPotentialOccurrences(1L, false, date, ScheduledActivity.Recurrence.NONE))
                .thenReturn(List.of(activity));
        service().recover(ReminderKind.SCHEDULED_ACTIVITIES,
                Instant.parse("2026-12-15T23:39:00Z"), now);
        verify(notifications).insertReminderIfAbsent(eq(1L), anyString(), contains("was scheduled"),
                eq("/planner?date=2026-12-16"), eq("SCHEDULE_REMINDER"),
                eq("schedule-reminder:9:2026-12-16:30"), eq(now));
    }

    @Test void recurringTasksCoalesceOldBuckets() {
        when(user.getTaskReminderMinutes()).thenReturn(30);
        var task = mock(TaskRecord.class);
        when(task.getTitle()).thenReturn("Read");
        when(tasks.findAllByOwnerIdAndDeletedAtIsNullAndStatusInOrderByDeadlineAsc(eq(1L), anyList()))
                .thenReturn(List.of(task));
        var service = service();
        service.recover(ReminderKind.INCOMPLETE_TASKS,
                Instant.parse("2026-12-15T08:00:00Z"), Instant.parse("2026-12-16T08:00:00Z"));
        verifyNoInteractions(notifications);
        service.recover(ReminderKind.INCOMPLETE_TASKS, Instant.parse("2026-12-18T07:59:00Z"), now);
        verify(notifications).insertReminderIfAbsent(eq(1L), anyString(), contains("Read"), eq("/tasks"),
                eq("TASK_REMINDER"), anyString(), eq(now));
    }
}
