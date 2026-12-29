package com.tandem.api;

import com.tandem.model.ApiIdempotencyRecord;
import com.tandem.repository.ApiIdempotencyRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the claim/replay state machine behind X-Service-Operation-ID:
 * one owner executes, repeats replay, a different request conflicts, and
 * only the owner can complete or release.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IdempotencyServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-29T05:00:00Z");
    private static final String FINGERPRINT = "a".repeat(64);

    @Mock ApiIdempotencyRecordRepository records;
    @Mock PlatformTransactionManager transactions;
    @Mock TransactionStatus transactionStatus;

    private IdempotencyService service;

    @BeforeEach
    void setUp() {
        when(transactions.getTransaction(any())).thenReturn(transactionStatus);
        service = new IdempotencyService(records, transactions, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void theFirstClaimAcquiresTheOperation() {
        when(records.saveAndFlush(any(ApiIdempotencyRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        IdempotencyService.Claim claim = service.claim(42L, "op-1", "POST", "/api/v1/tasks", FINGERPRINT);

        assertEquals(IdempotencyService.Outcome.ACQUIRED, claim.outcome());
        assertNotNull(claim.claimToken());
        verify(records).deleteExpired(NOW);
    }

    @Test
    void aRepeatOfACompletedOperationReplaysTheStoredResult() {
        ApiIdempotencyRecord stored = record(FINGERPRINT);
        stored.complete(201, "application/json", "{\"id\":7}", NOW.plus(Duration.ofDays(7)));
        when(records.saveAndFlush(any(ApiIdempotencyRecord.class)))
                .thenThrow(new DataIntegrityViolationException("unique"));
        when(records.findByUserIdAndOperationId(42L, "op-1")).thenReturn(Optional.of(stored));

        IdempotencyService.Claim claim = service.claim(42L, "op-1", "POST", "/api/v1/tasks", FINGERPRINT);

        assertEquals(IdempotencyService.Outcome.REPLAY, claim.outcome());
        assertEquals("{\"id\":7}", claim.record().getResponseBody());
        assertEquals(201, claim.record().getHttpStatus());
    }

    @Test
    void aRepeatWhileTheFirstAttemptRunsReportsInProgress() {
        when(records.saveAndFlush(any(ApiIdempotencyRecord.class)))
                .thenThrow(new DataIntegrityViolationException("unique"));
        when(records.findByUserIdAndOperationId(42L, "op-1")).thenReturn(Optional.of(record(FINGERPRINT)));

        IdempotencyService.Claim claim = service.claim(42L, "op-1", "POST", "/api/v1/planner", FINGERPRINT);

        assertEquals(IdempotencyService.Outcome.IN_PROGRESS, claim.outcome());
    }

    @Test
    void reusingAnOperationIdForADifferentRequestConflicts() {
        ApiIdempotencyRecord stored = record("b".repeat(64));
        stored.complete(201, "application/json", "{}", NOW.plus(Duration.ofDays(7)));
        when(records.saveAndFlush(any(ApiIdempotencyRecord.class)))
                .thenThrow(new DataIntegrityViolationException("unique"));
        when(records.findByUserIdAndOperationId(42L, "op-1")).thenReturn(Optional.of(stored));

        IdempotencyService.Claim claim = service.claim(42L, "op-1", "POST", "/api/v1/habits", FINGERPRINT);

        assertEquals(IdempotencyService.Outcome.CONFLICT, claim.outcome());
    }

    @Test
    void anExpiredRecordNoLongerBlocksOrReplays() {
        ApiIdempotencyRecord expired = new ApiIdempotencyRecord(42L, "op-1", "token-1",
                "POST", "/api/v1/tasks", FINGERPRINT, NOW.minusSeconds(1));
        expired.complete(201, "application/json", "{}", NOW.minusSeconds(1));
        when(records.findByUserIdAndOperationId(42L, "op-1")).thenReturn(Optional.of(expired));

        assertTrue(service.lookup(42L, "op-1", FINGERPRINT).isEmpty());
    }

    @Test
    void onlyTheClaimOwnerCanCompleteTheOperation() {
        ApiIdempotencyRecord stored = record(FINGERPRINT);
        when(records.findByUserIdAndOperationId(42L, "op-1")).thenReturn(Optional.of(stored));

        service.complete(42L, "op-1", "someone-else", 201, "application/json", "{}");
        assertEquals(ApiIdempotencyRecord.IN_PROGRESS, stored.getStatus());

        service.complete(42L, "op-1", "token-1", 201, "application/json", "{\"id\":7}");
        assertEquals(ApiIdempotencyRecord.COMPLETED, stored.getStatus());
        assertEquals(NOW.plus(Duration.ofDays(7)), stored.getExpiresAt());
    }

    @Test
    void onlyTheClaimOwnerCanReleaseAndCompletedRecordsStay() {
        ApiIdempotencyRecord stored = record(FINGERPRINT);
        when(records.findByUserIdAndOperationId(42L, "op-1")).thenReturn(Optional.of(stored));

        service.release(42L, "op-1", "someone-else");
        verify(records, never()).delete(any(ApiIdempotencyRecord.class));

        service.release(42L, "op-1", "token-1");
        verify(records).delete(stored);

        stored.complete(200, "application/json", "{}", NOW.plus(Duration.ofDays(7)));
        service.release(42L, "op-1", "token-1");
        verify(records, org.mockito.Mockito.times(1)).delete(any(ApiIdempotencyRecord.class));
    }

    private ApiIdempotencyRecord record(String fingerprint) {
        return new ApiIdempotencyRecord(42L, "op-1", "token-1",
                "POST", "/api/v1/tasks", fingerprint, NOW.plus(Duration.ofMinutes(5)));
    }
}
