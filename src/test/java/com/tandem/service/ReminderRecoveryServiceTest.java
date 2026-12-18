package com.tandem.service;

import com.tandem.model.ReminderWatermark;
import com.tandem.repository.ReminderWatermarkRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReminderRecoveryServiceTest {
    private final ReminderWatermarkRepository repository = mock(ReminderWatermarkRepository.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final ReminderWatermark cursor = mock(ReminderWatermark.class);
    private final ReminderRecoveryService recovery = new ReminderRecoveryService(repository, notifications);
    private final Instant start = Instant.parse("2026-12-01T08:00:00Z");

    @Test
    void boundsLongOutageAndAdvancesOnlyAfterDelivery() {
        when(repository.lock("HABITS")).thenReturn(cursor);
        when(cursor.getProcessedThrough()).thenReturn(start);
        Instant end = start.plusSeconds(86400);
        assertTrue(recovery.recoverBatch(ReminderKind.HABITS, start.plusSeconds(3 * 86400 + 42)));
        var order = inOrder(notifications, cursor);
        order.verify(notifications).recover(ReminderKind.HABITS, start, end);
        order.verify(cursor).advance(end);
    }

    @Test
    void failureDoesNotAdvanceCursor() {
        when(repository.lock("DEADLINES")).thenReturn(cursor);
        when(cursor.getProcessedThrough()).thenReturn(start);
        doThrow(new IllegalStateException("delivery failed")).when(notifications)
                .recover(ReminderKind.DEADLINES, start, start.plusSeconds(60));
        assertThrows(IllegalStateException.class,
                () -> recovery.recoverBatch(ReminderKind.DEADLINES, start.plusSeconds(65)));
        verify(cursor, never()).advance(any());
    }

    @Test
    void initializesWithShortLookbackAndNeverMovesBackward() {
        when(repository.lock("HABITS")).thenReturn(cursor);
        when(cursor.getProcessedThrough()).thenReturn(start);
        assertFalse(recovery.recoverBatch(ReminderKind.HABITS, start.minusSeconds(60)));
        verify(repository).initialize("HABITS", start.minusSeconds(420));
        verifyNoInteractions(notifications);
        verify(cursor, never()).advance(any());
    }

    @Test
    void intervalIsOpenAtStartAndClosedAtEndAcrossDst() {
        Instant start = Instant.parse("2026-03-08T06:59:00Z");
        Instant end = Instant.parse("2026-03-08T07:00:00Z");
        assertFalse(ReminderIntervals.contains(start, end, start));
        assertTrue(ReminderIntervals.contains(start, end, end.plusSeconds(30)));
        assertFalse(ReminderIntervals.contains(start, end, end.plusSeconds(60)));
        assertEquals(2, ReminderIntervals.dates(start, end, ZoneOffset.UTC, 1).count());
    }

    @Test
    void schedulerContinuesOtherJobsAfterOneFails() {
        ReminderRecoveryService schedulerRecovery = mock(ReminderRecoveryService.class);
        when(schedulerRecovery.recoverBatch(ReminderKind.DEADLINES, start)).thenThrow(new IllegalStateException("failed"));
        new ReminderScheduler(schedulerRecovery, Clock.fixed(start, ZoneOffset.UTC)).recover();
        verify(schedulerRecovery).recoverBatch(ReminderKind.INCOMPLETE_TASKS, start);
        verify(schedulerRecovery).recoverBatch(ReminderKind.SCHEDULED_ACTIVITIES, start);
        verify(schedulerRecovery).recoverBatch(ReminderKind.HABITS, start);
    }
}
