package com.tandem.controller;

import com.tandem.model.Notification;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationPollingTest {
    @Test
    void firstPollSetsHighWaterMarkWithoutReplayingOldNotices() {
        NotificationService service = mock(NotificationService.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Authentication auth = mock(Authentication.class);
        UserAccount user = mock(UserAccount.class);
        when(auth.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(user));
        when(user.getId()).thenReturn(7L);
        when(service.notificationHighWaterMark(7L)).thenReturn(42L);

        var response = new NotificationController(service, users).poll(auth, null);

        assertTrue(response.notifications().isEmpty());
        assertEquals(42L, response.nextAfterId());
        verify(service, never()).pollAfterId(anyLong(), anyLong());
    }

    @Test
    void pollAdvancesCursorPastNonBrowserNoticesAndReturnsOnlyReminderTypes() {
        NotificationService service = mock(NotificationService.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Authentication auth = mock(Authentication.class);
        UserAccount user = mock(UserAccount.class);
        Notification inboxOnly = mock(Notification.class);
        Notification reminder = mock(Notification.class);
        when(auth.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(user));
        when(user.getId()).thenReturn(7L);
        when(service.pollAfterId(7L, 40L)).thenReturn(List.of(inboxOnly, reminder));
        when(inboxOnly.getType()).thenReturn("WORKSPACE_EVENT");
        when(inboxOnly.getId()).thenReturn(41L);
        when(reminder.getType()).thenReturn("TASK_REMINDER");
        when(reminder.getId()).thenReturn(42L);
        when(reminder.getTitle()).thenReturn("Task reminder");
        when(reminder.getBody()).thenReturn("A task is still open.");
        when(reminder.getLink()).thenReturn("/tasks");
        when(reminder.getCreatedAt()).thenReturn(Instant.EPOCH);

        var response = new NotificationController(service, users).poll(auth, 40L);

        assertEquals(42L, response.nextAfterId());
        assertEquals(1, response.notifications().size());
        assertEquals(42L, response.notifications().getFirst().id());
    }
}
