package com.tandem.service;

import com.tandem.model.FocusSession;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FocusSessionAccountingTest {
    @Test
    void finishCountsLinkedTaskTimeOnceEvenWhenRepeated() {
        UserAccount owner = mock(UserAccount.class);
        when(owner.getId()).thenReturn(1L);
        when(owner.getRole()).thenReturn(UserAccount.Role.USER);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getId()).thenReturn(42L);
        FocusSession session = new FocusSession(owner, FocusSession.Type.FOCUS, 600, task, "");
        FocusSessionRepository sessions = mock(FocusSessionRepository.class);
        when(sessions.lockWithTaskById(5L)).thenReturn(Optional.of(session));
        TaskRepository tasks = mock(TaskRepository.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(visibility.allows(any(), any(), any(), any())).thenReturn(true);
        when(visibility.mayView(any(), any(), any(), anyBoolean())).thenReturn(true);
        FocusSessionService service = new FocusSessionService(sessions, tasks,
                mock(DistractionEntryRepository.class), mock(TimeEntryRepository.class),
                visibility, mock(UserAccountRepository.class));

        service.finish(5L, owner);
        service.finish(5L, owner);

        verify(tasks, times(1)).creditElapsedSeconds(42L, session.getElapsedSeconds());
        verify(sessions, times(2)).lockWithTaskById(5L);
    }

    @Test
    void breakSessionCannotBeLinkedToTask() {
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(visibility.allows(any(), any(), any(), any())).thenReturn(true);
        FocusSessionService service = new FocusSessionService(mock(FocusSessionRepository.class),
                mock(TaskRepository.class), mock(DistractionEntryRepository.class),
                mock(TimeEntryRepository.class), visibility, mock(UserAccountRepository.class));

        assertThrows(IllegalArgumentException.class,
                () -> service.start(new UserAccount(), FocusSession.Type.SHORT_BREAK, 300, 9L, ""));
    }

    @Test
    void finishingLegacyBreakLinkDoesNotAddTaskTime() {
        UserAccount owner = mock(UserAccount.class);
        when(owner.getId()).thenReturn(1L);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getId()).thenReturn(42L);
        FocusSession session = new FocusSession(owner, FocusSession.Type.SHORT_BREAK, 300, task, "");
        FocusSessionRepository sessions = mock(FocusSessionRepository.class);
        when(sessions.lockWithTaskById(6L)).thenReturn(Optional.of(session));
        TaskRepository tasks = mock(TaskRepository.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(visibility.allows(any(), any(), any(), any())).thenReturn(true);
        FocusSessionService service = new FocusSessionService(sessions, tasks,
                mock(DistractionEntryRepository.class), mock(TimeEntryRepository.class),
                visibility, mock(UserAccountRepository.class));

        service.finish(6L, owner);

        verify(tasks, never()).creditElapsedSeconds(anyLong(), anyLong());
    }

    @Test
    void recoveryFinishesStaleSessionAndAccountsOnlyFocusWork() {
        UserAccount owner = new UserAccount();
        TaskRecord task = mock(TaskRecord.class);
        when(task.getId()).thenReturn(42L);
        FocusSession stale = new FocusSession(owner, FocusSession.Type.FOCUS, 900, task, "");
        Instant now = stale.getStartedAt().plusSeconds(FocusSession.MAX_STOPWATCH_SECONDS + 1);
        FocusSessionRepository sessions = mock(FocusSessionRepository.class);
        when(sessions.lockDue(any(), any())).thenReturn(List.of(stale));
        TaskRepository tasks = mock(TaskRepository.class);
        FocusSessionRecoveryService recovery = new FocusSessionRecoveryService(sessions, tasks,
                Clock.fixed(now, ZoneOffset.UTC));

        assertEquals(1, recovery.recoverStaleSessions());
        assertEquals(900, stale.getElapsedSeconds());
        assertTrue(stale.getCompletedAt() != null);
        verify(tasks).creditElapsedSeconds(42L, 900);
        verify(sessions).lockDue(now, now.minusSeconds(FocusSession.MAX_STOPWATCH_SECONDS));
    }

    @Test void recoveryFinishesElapsedTimedSessionBeforeStopwatchLimit() {
        var owner = new UserAccount();
        var session = new FocusSession(owner, FocusSession.Type.FOCUS, 1500);
        Instant now = session.getStartedAt().plusSeconds(1501);
        var sessions = mock(FocusSessionRepository.class);
        when(sessions.lockDue(any(), any())).thenReturn(List.of(session));
        var recovery = new FocusSessionRecoveryService(sessions, mock(TaskRepository.class),
                Clock.fixed(now, ZoneOffset.UTC));

        assertEquals(1, recovery.recoverStaleSessions());
        assertEquals(1500, session.getElapsedSeconds());
        assertEquals(now, session.getCompletedAt());
    }

}
