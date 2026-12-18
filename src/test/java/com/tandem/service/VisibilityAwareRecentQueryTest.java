package com.tandem.service;

import com.tandem.model.UserAccount;
import com.tandem.model.Habit;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class VisibilityAwareRecentQueryTest {
    @Test
    void focusRecentUsesVisibilityFilteredQueryAndFiftyRowPage() {
        UserAccount viewer = mock(UserAccount.class);
        when(viewer.getId()).thenReturn(7L);
        when(viewer.getRole()).thenReturn(UserAccount.Role.USER);
        FocusSessionRepository sessions = mock(FocusSessionRepository.class);
        when(sessions.findVisibleCompletedTo(7L, false, PageRequest.of(0, 50))).thenReturn(List.of());
        FocusSessionService service = new FocusSessionService(sessions, mock(TaskRepository.class),
                mock(DistractionEntryRepository.class), mock(TimeEntryRepository.class),
                mock(MemberDataVisibilityService.class), mock(UserAccountRepository.class));

        assertEquals(List.of(), service.recent(viewer));
        verify(sessions).findVisibleCompletedTo(7L, false, PageRequest.of(0, 50));
        verify(sessions, never()).findTop500ByCompletedAtIsNotNullOrderByStartedAtDesc();
    }

    @Test
    void timeTrackingRecentUsesVisibilityFilteredQueryAndFiftyRowPage() {
        UserAccount viewer = mock(UserAccount.class);
        when(viewer.getId()).thenReturn(8L);
        when(viewer.getRole()).thenReturn(UserAccount.Role.MASTER_ADMIN);
        TimeEntryRepository entries = mock(TimeEntryRepository.class);
        when(entries.findVisibleTo(8L, true, PageRequest.of(0, 50))).thenReturn(List.of());
        TimeTrackingService service = new TimeTrackingService(entries, mock(TaskRepository.class),
                mock(ScheduledActivityRepository.class), mock(FocusSessionRepository.class),
                mock(MemberDataVisibilityService.class));

        assertEquals(List.of(), service.recent(viewer));
        verify(entries).findVisibleTo(8L, true, PageRequest.of(0, 50));
        verify(entries, never()).findTop500ByOrderByStartedAtDesc();
    }

    @Test
    void habitListingUsesRepositoryVisibilityPredicate() {
        UserAccount viewer = mock(UserAccount.class);
        when(viewer.getId()).thenReturn(9L);
        when(viewer.getRole()).thenReturn(UserAccount.Role.USER);
        when(viewer.getTimezone()).thenReturn("UTC");
        HabitRepository habits = mock(HabitRepository.class);
        when(habits.findVisibleTo(9L, false)).thenReturn(List.of());
        HabitService service = new HabitService(habits, mock(HabitEntryRepository.class), mock(AuditLogRepository.class));

        assertEquals(List.of(), service.list(viewer));
        verify(habits).findVisibleTo(9L, false);
        verify(habits, never()).findAllByOrderByArchivedAscCreatedAtDesc();
    }

    @Test
    void learningPathListingUsesRepositoryVisibilityPredicate() {
        UserAccount viewer = mock(UserAccount.class);
        when(viewer.getId()).thenReturn(10L);
        when(viewer.getRole()).thenReturn(UserAccount.Role.USER);
        LearningPathRepository paths = mock(LearningPathRepository.class);
        when(paths.findVisibleTo(10L, false)).thenReturn(List.of());
        LearningPathService service = new LearningPathService(paths, mock(LearningTopicRepository.class),
                mock(GoalRepository.class), mock(AuditLogRepository.class), mock(MemberDataVisibilityService.class));

        assertEquals(List.of(), service.list(viewer));
        verify(paths).findVisibleTo(10L, false);
        verify(paths, never()).findAllByOrderByCreatedAtDesc();
    }
}
