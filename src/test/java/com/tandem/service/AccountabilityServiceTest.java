package com.tandem.service;

import com.tandem.model.AccountabilityBlock;
import com.tandem.model.AccountabilityEvent;
import com.tandem.model.ScheduledActivity;
import com.tandem.model.UserAccount;
import com.tandem.repository.AccountabilityBlockRepository;
import com.tandem.repository.AccountabilityEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the accountability state machine: responses are recorded, timeouts are applied
 * once the response window closes, and members cannot act on another member's block.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountabilityServiceTest {
    @Mock AccountabilityBlockRepository blocks;
    @Mock AccountabilityEventRepository events;

    private AccountabilityService service;
    private UserAccount owner;

    @BeforeEach
    void setUp() throws Exception {
        service = new AccountabilityService(blocks, events);
        owner = new UserAccount();
        owner.setEmail("member@example.test");
        owner.setDisplayName("Member");
        java.lang.reflect.Field id = UserAccount.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(owner, 42L);
    }

    @Test
    void schedulingRecordsABlockAndAnInitialEvent() {
        when(blocks.save(any(AccountabilityBlock.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AccountabilityBlock block = service.schedule(owner, LocalDate.of(2026, 1, 31),
                LocalTime.of(9, 0), LocalTime.of(11, 0), "Finish the report", "Work");

        assertNotNull(block.getBlockKey());
        assertEquals("Finish the report", block.getTitle());
        assertEquals("Work", block.getCategory());
        assertEquals(AccountabilityBlock.State.SCHEDULED, block.getState());
        verify(events).save(any(AccountabilityEvent.class));
    }

    @Test
    void plannerOccurrenceIsLinkedAndNotCreatedTwice() {
        ScheduledActivity activity = plannerActivity(7L, LocalTime.of(9, 0), LocalTime.of(10, 0));
        LocalDate date = LocalDate.of(2026, 12, 29);
        when(activity.occursOn(date)).thenReturn(true);
        AccountabilityBlock created = blockIn(AccountabilityBlock.State.SCHEDULED);
        created.setSourceActivityId(7L);
        when(blocks.insertOccurrenceIfAbsent(anyString(), eq(42L), eq(7L), eq(date),
                eq(LocalTime.of(9, 0)), eq(LocalTime.of(10, 0)), eq("Study"), eq("Work"), any()))
                .thenReturn(1);
        // Absent on the first check, present when reloaded after the insert and on the
        // second call, so the occurrence is created exactly once.
        when(blocks.findBySourceActivityIdAndBlockDate(7L, date))
                .thenReturn(Optional.empty(), Optional.of(created), Optional.of(created));

        service.scheduleForActivity(activity, date);
        service.scheduleForActivity(activity, date);

        verify(blocks).insertOccurrenceIfAbsent(anyString(), eq(42L),
                eq(7L), eq(date), eq(LocalTime.of(9, 0)), eq(LocalTime.of(10, 0)), eq("Study"),
                eq("Work"), any());
        verify(blocks, never()).save(any(AccountabilityBlock.class));
        verify(events).save(any(AccountabilityEvent.class));
    }

    @Test
    void duplicateOccurrenceFromAConcurrentWriterDoesNotFailThePlannerMutation() {
        ScheduledActivity activity = plannerActivity(7L, LocalTime.of(9, 0), LocalTime.of(10, 0));
        LocalDate date = LocalDate.of(2026, 12, 29);
        when(activity.occursOn(date)).thenReturn(true);
        // A concurrent transaction committed this occurrence first, so the insert is a
        // no-op. The call must return normally so the surrounding planner transaction
        // (create/update/duplicate/status) is not rolled back, and no second SCHEDULED
        // event is recorded for the other writer's block.
        when(blocks.findBySourceActivityIdAndBlockDate(7L, date)).thenReturn(Optional.empty());
        when(blocks.insertOccurrenceIfAbsent(anyString(), eq(42L), eq(7L), eq(date),
                eq(LocalTime.of(9, 0)), eq(LocalTime.of(10, 0)), eq("Study"), eq("Work"), any()))
                .thenReturn(0);

        service.scheduleForActivity(activity, date);

        // Only the initial check ran; there is no reload and no event for a duplicate.
        verify(blocks).findBySourceActivityIdAndBlockDate(7L, date);
        verify(blocks, never()).save(any(AccountabilityBlock.class));
        verify(events, never()).save(any(AccountabilityEvent.class));
    }

    @Test
    void aDuplicateInTheMaterializerBatchDoesNotStopLaterOccurrences() {
        LocalDate date = LocalDate.of(2026, 12, 29);
        ScheduledActivity duplicate = plannerActivity(7L, LocalTime.of(9, 0), LocalTime.of(10, 0));
        ScheduledActivity fresh = plannerActivity(8L, LocalTime.of(11, 0), LocalTime.of(12, 0));
        when(duplicate.occursOn(date)).thenReturn(true);
        when(fresh.occursOn(date)).thenReturn(true);
        when(blocks.insertOccurrenceIfAbsent(anyString(), eq(42L), eq(7L), eq(date),
                eq(LocalTime.of(9, 0)), eq(LocalTime.of(10, 0)), eq("Study"), eq("Work"), any()))
                .thenReturn(0);
        when(blocks.insertOccurrenceIfAbsent(anyString(), eq(42L), eq(8L), eq(date),
                eq(LocalTime.of(11, 0)), eq(LocalTime.of(12, 0)), eq("Study"), eq("Work"), any()))
                .thenReturn(1);
        AccountabilityBlock created = blockIn(AccountabilityBlock.State.SCHEDULED);
        created.setSourceActivityId(8L);
        when(blocks.findBySourceActivityIdAndBlockDate(7L, date)).thenReturn(Optional.empty());
        when(blocks.findBySourceActivityIdAndBlockDate(8L, date))
                .thenReturn(Optional.empty(), Optional.of(created));

        // Same loop shape as the hourly materializer: a duplicate early in the batch
        // must not abort the occurrences after it.
        for (ScheduledActivity activity : List.of(duplicate, fresh)) {
            service.scheduleForActivity(activity, date);
        }

        verify(events).save(any(AccountabilityEvent.class));
    }

    @Test
    void allDayPlannerOccurrenceIsCreatedWithoutTimes() {
        ScheduledActivity activity = plannerActivity(7L, null, null);
        LocalDate date = LocalDate.of(2026, 12, 29);
        when(activity.occursOn(date)).thenReturn(true);
        when(blocks.insertOccurrenceIfAbsent(anyString(), eq(42L), eq(7L), eq(date),
                isNull(), isNull(), eq("Study"), eq("Work"), any()))
                .thenReturn(1);
        AccountabilityBlock created = blockIn(AccountabilityBlock.State.SCHEDULED);
        created.setSourceActivityId(7L);
        when(blocks.findBySourceActivityIdAndBlockDate(7L, date))
                .thenReturn(Optional.empty(), Optional.of(created));

        service.scheduleForActivity(activity, date);

        verify(events).save(any(AccountabilityEvent.class));
    }

    private ScheduledActivity plannerActivity(Long id, LocalTime start, LocalTime end) {
        ScheduledActivity activity = org.mockito.Mockito.mock(ScheduledActivity.class);
        when(activity.getId()).thenReturn(id);
        when(activity.getOwner()).thenReturn(owner);
        when(activity.getTitle()).thenReturn("Study");
        when(activity.getCategory()).thenReturn("Work");
        when(activity.getStartTime()).thenReturn(start);
        when(activity.getEndTime()).thenReturn(end);
        return activity;
    }

    @Test
    void deletingAPlannerSeriesCancelsOnlyPendingCommitments() {
        AccountabilityBlock pending = blockIn(AccountabilityBlock.State.SCHEDULED);
        AccountabilityBlock completed = blockIn(AccountabilityBlock.State.SCHEDULED);
        completed.respond(AccountabilityBlock.Outcome.COMPLETED, Instant.now());
        when(blocks.findAllBySourceActivityId(7L)).thenReturn(List.of(pending, completed));
        service.cancelActivity(7L);
        assertEquals(AccountabilityBlock.State.CANCELLED, pending.getState());
        assertEquals(AccountabilityBlock.State.COMPLETED, completed.getState());
    }

    @Test
    void plannerCompletionUpdatesItsPendingCommitment() {
        ScheduledActivity activity = org.mockito.Mockito.mock(ScheduledActivity.class);
        LocalDate date = LocalDate.of(2026, 12, 29);
        AccountabilityBlock block = blockIn(AccountabilityBlock.State.SCHEDULED);
        when(activity.getId()).thenReturn(7L);
        when(activity.occursOn(date)).thenReturn(true);
        when(blocks.findBySourceActivityIdAndBlockDate(7L, date)).thenReturn(Optional.of(block));
        service.activityStatus(activity, date, ScheduledActivity.Status.COMPLETED);
        assertEquals(AccountabilityBlock.State.COMPLETED, block.getState());
        assertNotNull(block.getRespondedAt());
    }

    @Test
    void schedulingRejectsAnEndTimeThatIsNotAfterTheStart() {
        assertThrows(IllegalArgumentException.class, () -> service.schedule(owner, LocalDate.of(2026, 1, 31),
                LocalTime.of(11, 0), LocalTime.of(9, 0), "Finish the report", "Work"));
    }

    @Test
    void respondingRecordsTheOutcomeAndMovesToTheMatchingState() {
        AccountabilityBlock block = blockIn(AccountabilityBlock.State.SCHEDULED);
        when(blocks.findByBlockKey("block-1")).thenReturn(Optional.of(block));

        AccountabilityBlock updated = service.respond(owner, "block-1", AccountabilityBlock.Outcome.COMPLETED);

        assertEquals(AccountabilityBlock.State.COMPLETED, updated.getState());
        assertEquals(AccountabilityBlock.Outcome.COMPLETED, updated.getOutcome());
        assertNotNull(updated.getRespondedAt());
        verify(events).save(any(AccountabilityEvent.class));
    }

    @Test
    void respondingToABlockOwnedByAnotherMemberIsDenied() throws Exception {
        AccountabilityBlock block = blockIn(AccountabilityBlock.State.SCHEDULED);
        UserAccount otherOwner = new UserAccount();
        otherOwner.setEmail("other@example.test");
        otherOwner.setDisplayName("Other");
        java.lang.reflect.Field otherId = UserAccount.class.getDeclaredField("id");
        otherId.setAccessible(true);
        otherId.set(otherOwner, 99L);
        block.setOwnerForCreation(otherOwner);
        when(blocks.findByBlockKey("block-1")).thenReturn(Optional.of(block));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.respond(owner, "block-1", AccountabilityBlock.Outcome.COMPLETED));
        verify(blocks, never()).save(any(AccountabilityBlock.class));
    }

    @Test
    void cancellingMovesTheBlockToCancelled() {
        AccountabilityBlock block = blockIn(AccountabilityBlock.State.SCHEDULED);
        when(blocks.findByBlockKey("block-1")).thenReturn(Optional.of(block));

        assertEquals(AccountabilityBlock.State.CANCELLED, service.cancel(owner, "block-1").getState());
    }

    @Test
    void aBlockPastItsResponseWindowIsMarkedAsTimedOut() {
        LocalDate past = LocalDate.of(2020, 1, 1);
        AccountabilityBlock block = new AccountabilityBlock();
        block.setBlockKeyForCreation("block-1");
        block.setOwnerForCreation(owner);
        block.setBlockDateForCreation(past);
        block.setStartTimeForCreation(LocalTime.of(9, 0));
        block.setEndTimeForCreation(LocalTime.of(10, 0));
        block.setTitleForCreation("Old work");
        block.setCategoryForCreation("Work");

        when(blocks.findAllByOwnerIdAndBlockDateBetweenOrderByBlockDateAscStartTimeAsc(any(), any(), any()))
                .thenReturn(List.of(block));

        service.applyTimeouts(owner, ZoneId.of("UTC"));

        assertEquals(AccountabilityBlock.State.INCOMPLETE, block.getState());
        assertNotNull(block.getResponseDeadline());
        verify(events).save(any(AccountabilityEvent.class));
    }

    @Test
    void scheduledTimeoutProcessesOldBlocksWithoutAListRequest() {
        AccountabilityBlock block = blockIn(AccountabilityBlock.State.SCHEDULED);
        block.setBlockDateForCreation(LocalDate.of(2020, 1, 1));
        block.setEndTimeForCreation(LocalTime.NOON);
        when(blocks.findAllByStateIn(any())).thenReturn(List.of(block));
        service.processTimeouts();
        assertEquals(AccountabilityBlock.State.INCOMPLETE, block.getState());
        assertEquals(AccountabilityBlock.Outcome.INCOMPLETE, block.getOutcome());
        service.processTimeouts();
        verify(events).save(any(AccountabilityEvent.class));
    }

    @Test
    void aBlockStillInsideItsResponseWindowIsNotTimedOut() {
        ZoneId zone = ZoneId.of("UTC");
        // Anchor the block to the current clock so the assertion holds at any hour of the day.
        // A hard-coded 09:00-10:00 slot would already be outside its response window whenever
        // the suite runs in the evening.
        Instant now = Instant.now();
        // Anchor the slot to a future instant so the block date and the end time always
        // describe the same calendar day. The deadline is computed from the END time on the
        // block date, so the date must come from the end instant; taking it from the start
        // instant lets a late-evening slot wrap past midnight and look already expired.
        Instant startInstant = now.plusSeconds(30 * 60);
        Instant endInstant = startInstant.plusSeconds(60 * 60);
        LocalDate today = LocalDate.ofInstant(endInstant, zone);
        LocalTime start = LocalTime.ofInstant(startInstant, zone);
        LocalTime end = LocalTime.ofInstant(endInstant, zone);
        AccountabilityBlock block = new AccountabilityBlock();
        block.setBlockKeyForCreation("block-1");
        block.setOwnerForCreation(owner);
        block.setBlockDateForCreation(today);
        block.setStartTimeForCreation(start);
        block.setEndTimeForCreation(end);
        block.setTitleForCreation("Current work");
        block.setCategoryForCreation("Work");

        when(blocks.findAllByOwnerIdAndBlockDateBetweenOrderByBlockDateAscStartTimeAsc(any(), any(), any()))
                .thenReturn(List.of(block));

        service.applyTimeouts(owner, zone);

        assertEquals(AccountabilityBlock.State.SCHEDULED, block.getState());
        verify(events, never()).save(any(AccountabilityEvent.class));
    }

    @Test
    void aRespondedBlockIsNotReportedAsTimedOut() {
        LocalDate past = LocalDate.of(2020, 1, 1);
        AccountabilityBlock block = new AccountabilityBlock();
        block.setBlockKeyForCreation("block-1");
        block.setOwnerForCreation(owner);
        block.setBlockDateForCreation(past);
        block.setStartTimeForCreation(LocalTime.of(9, 0));
        block.setEndTimeForCreation(LocalTime.of(10, 0));
        block.setTitleForCreation("Done work");
        block.setCategoryForCreation("Work");
        block.respond(AccountabilityBlock.Outcome.COMPLETED, java.time.Instant.now());

        assertFalse(service.isTimedOut(block, ZoneId.of("UTC")));
    }

    private AccountabilityBlock blockIn(AccountabilityBlock.State state) {
        AccountabilityBlock block = new AccountabilityBlock();
        block.setBlockKeyForCreation("block-1");
        block.setOwnerForCreation(owner);
        block.setBlockDateForCreation(LocalDate.of(2026, 1, 31));
        block.setStartTimeForCreation(LocalTime.of(9, 0));
        block.setEndTimeForCreation(LocalTime.of(10, 0));
        block.setTitleForCreation("Finish the report");
        block.setCategoryForCreation("Work");
        if (state == AccountabilityBlock.State.CANCELLED) block.cancel();
        return block;
    }
    @Test
    void reopeningPlannerOccurrenceClearsItsCompletedOutcome() {
        AccountabilityBlock block = blockIn(AccountabilityBlock.State.SCHEDULED);
        block.respond(AccountabilityBlock.Outcome.COMPLETED, Instant.now());
        ScheduledActivity activity = org.mockito.Mockito.mock(ScheduledActivity.class);
        when(activity.getId()).thenReturn(7L);
        LocalDate date = LocalDate.of(2027, 1, 10);
        when(blocks.findBySourceActivityIdAndBlockDate(7L, date)).thenReturn(Optional.of(block));
        service.activityReopened(activity, date, ScheduledActivity.Status.COMPLETED);
        assertEquals(AccountabilityBlock.State.SCHEDULED, block.getState());
        assertEquals(null, block.getOutcome());
        assertEquals(null, block.getRespondedAt());
    }

    @Test
    void reopeningDoesNotEraseAnIndependentOutcome() {
        AccountabilityBlock block = blockIn(AccountabilityBlock.State.SCHEDULED);
        block.respond(AccountabilityBlock.Outcome.PARTIALLY_COMPLETED, Instant.now());
        ScheduledActivity activity = org.mockito.Mockito.mock(ScheduledActivity.class);
        when(activity.getId()).thenReturn(7L);
        LocalDate date = LocalDate.of(2027, 1, 10);
        when(blocks.findBySourceActivityIdAndBlockDate(7L, date)).thenReturn(Optional.of(block));
        service.activityReopened(activity, date, ScheduledActivity.Status.COMPLETED);
        assertEquals(AccountabilityBlock.State.PARTIALLY_COMPLETED, block.getState());
    }

}
