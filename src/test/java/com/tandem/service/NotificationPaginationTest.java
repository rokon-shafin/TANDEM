package com.tandem.service;

import com.tandem.model.UserAccount;
import com.tandem.model.TaskRecord;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class NotificationPaginationTest {
    @Test
    void notificationHistoryUsesFiftyRowStablePage() {
        NotificationRepository repository = mock(NotificationRepository.class);
        when(repository.findAllByUserIdOrderByCreatedAtDescIdDesc(5L, PageRequest.of(2, 50)))
                .thenReturn(new PageImpl<>(List.of()));
        NotificationService service = service(repository, Clock.systemUTC());

        assertEquals(0, service.page(5L, 2).getContent().size());

        verify(repository).findAllByUserIdOrderByCreatedAtDescIdDesc(5L, PageRequest.of(2, 50));
    }

    @Test
    void readAllUsesOneOwnerScopedBulkUpdate() {
        NotificationRepository repository = mock(NotificationRepository.class);
        UserAccount actor = mock(UserAccount.class);
        when(actor.getId()).thenReturn(8L);
        when(repository.markAllUnreadAsRead(eq(8L), any())).thenReturn(137);
        NotificationService service = service(repository, Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC));

        assertEquals(137, service.markAllRead(actor));

        verify(repository).markAllUnreadAsRead(eq(8L), any());
        verify(repository, never()).findAllByUserIdOrderByCreatedAtDesc(anyLong(), any());
    }

    @Test
    void deadlineReminderUsesTheUsersLocalTomorrowAcrossDst() {
        NotificationRepository notificationRepository = mock(NotificationRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(4L);
        when(user.getTimezone()).thenReturn("America/New_York");
        when(user.isActive()).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(user));
        TaskRecord task = mock(TaskRecord.class);
        when(task.getOwner()).thenReturn(user);
        when(task.getStatus()).thenReturn(TaskRecord.Status.PENDING);
        when(task.getId()).thenReturn(21L);
        when(task.getTitle()).thenReturn("Submit the paper");
        TaskRepository tasks = mock(TaskRepository.class);
        when(tasks.findAllByOwnerIdAndDeletedAtIsNullAndDeadline(4L, java.time.LocalDate.of(2026, 3, 9)))
                .thenReturn(List.of(task));
        when(notificationRepository.existsByUserIdAndDedupeKey(4L, "task-deadline:21:2026-03-09"))
                .thenReturn(false);
        Clock clock = Clock.fixed(Instant.parse("2026-03-08T12:00:00Z"), ZoneOffset.UTC);
        NotificationService service = new NotificationService(notificationRepository, users, tasks,
                mock(GoalRepository.class), mock(ScheduledActivityRepository.class),
                mock(ScheduledActivityOccurrenceRepository.class), mock(HabitRepository.class),
                mock(HabitEntryRepository.class), mock(MemberDataVisibilityService.class), clock);

        service.remindForTomorrow();

        verify(tasks).findAllByOwnerIdAndDeletedAtIsNullAndDeadline(4L, java.time.LocalDate.of(2026, 3, 9));
        verify(notificationRepository).save(argThat(n -> "TASK_DEADLINE".equals(n.getType())));
    }

    private NotificationService service(NotificationRepository repository, Clock clock) {
        return new NotificationService(repository, mock(UserAccountRepository.class), mock(TaskRepository.class),
                mock(GoalRepository.class), mock(ScheduledActivityRepository.class),
                mock(ScheduledActivityOccurrenceRepository.class), mock(HabitRepository.class),
                mock(HabitEntryRepository.class), mock(MemberDataVisibilityService.class), clock);
    }
}
