package com.tandem.service;

import com.tandem.model.Notification;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.time.Clock;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationVisibilityTest {
    @Test
    void workspaceEventsAreSentOnlyToEligibleViewers() {
        NotificationRepository notifications = mock(NotificationRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        NotificationService service = new NotificationService(
                notifications, users, mock(TaskRepository.class), mock(GoalRepository.class),
                mock(ScheduledActivityRepository.class), mock(ScheduledActivityOccurrenceRepository.class),
                mock(HabitRepository.class), mock(HabitEntryRepository.class), visibility, Clock.systemUTC());

        UserAccount owner = account(1L, "Owner");
        UserAccount allowed = account(2L, "Allowed");
        UserAccount denied = account(3L, "Denied");
        when(users.findAll()).thenReturn(List.of(owner, allowed, denied));
        when(visibility.mayView(owner, allowed, "TASKS", true)).thenReturn(true);
        when(visibility.mayView(owner, denied, "TASKS", true)).thenReturn(false);

        service.workspaceEvent(owner, owner, "TASKS", true, "Task changed", "Private task title changed.",
                "/tasks/7", "TASK_STATUS");

        var notification = org.mockito.ArgumentCaptor.forClass(Notification.class);
        verify(notifications, times(1)).save(notification.capture());
        org.junit.jupiter.api.Assertions.assertSame(allowed, notification.getValue().getUser());
        org.junit.jupiter.api.Assertions.assertEquals("Private task title changed.", notification.getValue().getBody());
        verify(visibility).mayView(owner, allowed, "TASKS", true);
        verify(visibility).mayView(owner, denied, "TASKS", true);
    }

    @Test
    void explicitModuleDenialPreventsNotificationEvenWhenLegacyRecordWasVisible() {
        NotificationRepository notifications = mock(NotificationRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        NotificationService service = new NotificationService(
                notifications, users, mock(TaskRepository.class), mock(GoalRepository.class),
                mock(ScheduledActivityRepository.class), mock(ScheduledActivityOccurrenceRepository.class),
                mock(HabitRepository.class), mock(HabitEntryRepository.class), visibility, Clock.systemUTC());

        UserAccount owner = account(1L, "Owner");
        UserAccount viewer = account(2L, "Viewer");
        when(users.findAll()).thenReturn(List.of(owner, viewer));
        when(visibility.mayView(owner, viewer, "TASKS", true)).thenReturn(false);

        service.workspaceEvent(owner, owner, "TASKS", true, "Task changed", "Hidden title", "/tasks/8", "TASK_STATUS");

        verify(notifications, never()).save(any(Notification.class));
    }

    private static UserAccount account(long id, String name) {
        UserAccount user = new UserAccount();
        user.setDisplayName(name);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
