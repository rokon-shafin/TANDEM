package com.tandem.service;

import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class NotificationPaginationTest {
    @Test
    void notificationHistoryUsesFiftyRowStablePage() {
        NotificationRepository repository = mock(NotificationRepository.class);
        when(repository.findAllByUserIdOrderByCreatedAtDescIdDesc(5L, PageRequest.of(2, 50)))
                .thenReturn(new PageImpl<>(List.of()));
        NotificationService service = service(repository);

        assertEquals(0, service.page(5L, 2).getContent().size());

        verify(repository).findAllByUserIdOrderByCreatedAtDescIdDesc(5L, PageRequest.of(2, 50));
    }

    @Test
    void readAllUsesOneOwnerScopedBulkUpdate() {
        NotificationRepository repository = mock(NotificationRepository.class);
        UserAccount actor = mock(UserAccount.class);
        when(actor.getId()).thenReturn(8L);
        when(repository.markAllUnreadAsRead(eq(8L), any())).thenReturn(137);
        NotificationService service = service(repository);

        assertEquals(137, service.markAllRead(actor));

        verify(repository).markAllUnreadAsRead(eq(8L), any());
        verify(repository, never()).findAllByUserIdOrderByCreatedAtDesc(anyLong(), any());
    }

    private NotificationService service(NotificationRepository repository) {
        return new NotificationService(repository, mock(UserAccountRepository.class), mock(TaskRepository.class),
                mock(GoalRepository.class), mock(ScheduledActivityRepository.class),
                mock(ScheduledActivityOccurrenceRepository.class), mock(HabitRepository.class),
                mock(HabitEntryRepository.class), mock(MemberDataVisibilityService.class));
    }
}
