package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TimeTrackingAccountingTest {
    @Test void stopCreditsWholeElapsedSecondsToTheTask() {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(1L);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getId()).thenReturn(2L);
        TimeEntry entry = new TimeEntry(user, task, null, null);
        ReflectionTestUtils.setField(entry, "startedAt", Instant.now().minusSeconds(35));
        TimeEntryRepository entries = mock(TimeEntryRepository.class);
        when(entries.findFirstByOwnerIdAndStoppedAtIsNullOrderByStartedAtDesc(1L)).thenReturn(Optional.of(entry));
        TaskRepository tasks = mock(TaskRepository.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(visibility.allows(any(), any(), any(), any())).thenReturn(true);
        var service = new TimeTrackingService(entries, tasks, mock(ScheduledActivityRepository.class),
                mock(FocusSessionRepository.class), visibility);

        service.stop(user);

        assertFalse(entry.isRunning());
        assertTrue(entry.getDurationSeconds() >= 35);
        verify(tasks).creditElapsedSeconds(2L, entry.getDurationSeconds());
    }

    @Test void startAcquiresSharedTimerLockBeforeCheckingExistingSessions() {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(1L);
        TimeEntryRepository entries = mock(TimeEntryRepository.class);
        when(entries.lockTimerOwner(1L)).thenReturn(Optional.of(1L));
        FocusSessionRepository focus = mock(FocusSessionRepository.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(visibility.allows(any(), any(), any(), any())).thenReturn(true);
        var service = new TimeTrackingService(entries, mock(TaskRepository.class),
                mock(ScheduledActivityRepository.class), focus, visibility);

        service.start(user, null, null, null);

        var order = inOrder(entries, focus);
        order.verify(entries).lockTimerOwner(1L);
        order.verify(entries).findFirstByOwnerIdAndStoppedAtIsNull(1L);
        order.verify(focus).findFirstByOwnerIdAndCompletedAtIsNullOrderByStartedAtDesc(1L);
        order.verify(entries).save(any(TimeEntry.class));
    }
}
