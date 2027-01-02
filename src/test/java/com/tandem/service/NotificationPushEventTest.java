package com.tandem.service;

import com.tandem.model.Notification;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationPushEventTest {
    @Test
    void personalNotificationPublishesOnlyItsUserAndNotificationIdentifiers() {
        NotificationRepository notifications = mock(NotificationRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        UserAccount user = mock(UserAccount.class);
        Notification saved = mock(Notification.class);
        when(user.getId()).thenReturn(22L);
        when(saved.getId()).thenReturn(31L);
        when(saved.getUser()).thenReturn(user);
        when(notifications.save(org.mockito.ArgumentMatchers.any(Notification.class))).thenReturn(saved);
        NotificationService service = new NotificationService(notifications, mock(UserAccountRepository.class),
                mock(TaskRepository.class), mock(GoalRepository.class), mock(ScheduledActivityRepository.class),
                mock(ScheduledActivityOccurrenceRepository.class), mock(HabitRepository.class),
                mock(HabitEntryRepository.class), mock(MemberDataVisibilityService.class), Clock.systemUTC(), events);

        service.personal(user, "Private content", "Private body", "/tasks", "TASK_REMINDER");

        verify(events).publishEvent(new NotificationCreatedEvent(22L, 31L));
    }
}
