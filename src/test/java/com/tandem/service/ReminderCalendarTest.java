package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.*;
import java.util.List;

import static org.mockito.Mockito.*;

class ReminderCalendarTest {
    @Test
    void tomorrowActivityCanRemindBeforeMidnightToday() {
        UserAccount user = user();
        LocalDate tomorrow = LocalDate.of(2026, 12, 19);
        ScheduledActivity activity = new ScheduledActivity(user, "Early class", null, tomorrow,
                LocalTime.of(0, 10), LocalTime.of(1, 0), false, "Study", TaskRecord.Priority.MEDIUM,
                null, null, null, ScheduledActivity.Recurrence.NONE, null, null, 30);
        ReflectionTestUtils.setField(activity, "id", 10L);
        ScheduledActivityRepository scheduled = mock(ScheduledActivityRepository.class);
        when(scheduled.findPotentialOccurrences(1L, false, tomorrow, ScheduledActivity.Recurrence.NONE))
                .thenReturn(List.of(activity));
        NotificationRepository notifications = mock(NotificationRepository.class);
        NotificationService service = service(user, notifications, scheduled, mock(HabitRepository.class),
                mock(HabitEntryRepository.class), "2026-12-18T23:40:00Z");

        service.remindForScheduledActivities();

        verify(notifications).save(argThat(n -> "SCHEDULE_REMINDER".equals(n.getType())
                && ("/planner?date=" + tomorrow).equals(n.getLink())));
    }

    @Test
    void weeklyHabitStopsRemindingAfterItsTargetIsMet() {
        UserAccount user = user();
        LocalDate monday = LocalDate.of(2026, 12, 14), friday = monday.plusDays(4);
        Habit habit = new Habit(user, "Read", null, "Study", Habit.Frequency.WEEKLY, null, 2, monday,
                LocalTime.of(8, 0));
        ReflectionTestUtils.setField(habit, "id", 11L);
        HabitRepository habits = mock(HabitRepository.class);
        when(habits.findAllByOwnerIdAndPausedFalseAndArchivedFalse(1L)).thenReturn(List.of(habit));
        HabitEntryRepository entries = mock(HabitEntryRepository.class);
        when(entries.findAllByHabitIdAndEntryDateBetweenAndCompletedTrueOrderByEntryDate(11L, monday, friday))
                .thenReturn(List.of(new HabitEntry(habit, monday, null), new HabitEntry(habit, monday.plusDays(2), null)));
        NotificationRepository notifications = mock(NotificationRepository.class);
        NotificationService service = service(user, notifications, mock(ScheduledActivityRepository.class), habits,
                entries, "2026-12-18T08:00:00Z");

        service.remindForHabits();

        verify(notifications, never()).save(any());
    }

    private UserAccount user() {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(1L);
        when(user.getTimezone()).thenReturn("UTC");
        when(user.isActive()).thenReturn(true);
        return user;
    }

    private NotificationService service(UserAccount user, NotificationRepository notifications,
            ScheduledActivityRepository scheduled, HabitRepository habits, HabitEntryRepository entries, String now) {
        UserAccountRepository users = mock(UserAccountRepository.class);
        when(users.findAll()).thenReturn(List.of(user));
        return new NotificationService(notifications, users, mock(TaskRepository.class), mock(GoalRepository.class),
                scheduled, mock(ScheduledActivityOccurrenceRepository.class), habits, entries,
                mock(MemberDataVisibilityService.class), Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }
}
