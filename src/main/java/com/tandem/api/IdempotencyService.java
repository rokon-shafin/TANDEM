package com.tandem.api;

import com.tandem.model.ApiIdempotencyRecord;
import com.tandem.repository.ApiIdempotencyRecordRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Claims and replays {@code X-Service-Operation-ID} values for API v1 writes.
 *
 * <p>Every step runs in its own short transaction, separate from the write
 * being protected: the claim must be visible to a concurrent repeat before
 * the first request finishes, and a failed claim insert (the unique
 * constraint firing) must not roll back anything else. The sequence for one
 * user action is claim, execute, then either {@link #complete} on a 2xx
 * response or {@link #release} so a corrected retry may execute.
 */
@Service
public class IdempotencyService {
    /** How long a claim may sit in progress before another repeat may take it over. */
    static final Duration CLAIM_LEASE = Duration.ofMinutes(5);
    /** How long a completed result is kept for replay. */
    static final Duration RETENTION = Duration.ofDays(7);

    public enum Outcome { ACQUIRED, REPLAY, IN_PROGRESS, CONFLICT }

    /**
     * @param claimToken set when {@link Outcome#ACQUIRED}; identifies this
     *                   request as the claim owner for complete/release
     * @param record     the stored record for REPLAY / IN_PROGRESS / CONFLICT
     */
    public record Claim(Outcome outcome, String claimToken, ApiIdempotencyRecord record) { }

    private final ApiIdempotencyRecordRepository records;
    private final TransactionTemplate transactions;
    private final Clock clock;

    @Autowired
    public IdempotencyService(ApiIdempotencyRecordRepository records,
                              PlatformTransactionManager transactionManager) {
        this(records, transactionManager, Clock.systemUTC());
    }

    IdempotencyService(ApiIdempotencyRecordRepository records,
                       PlatformTransactionManager transactionManager, Clock clock) {
        this.records = records;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /**
     * Tries to claim {@code operationId} for this account and request.
     *
     * <p>Expired rows are cleared first, so an operation whose owner crashed
     * mid-write (lease passed) or whose completed result aged out can be
     * claimed again. If the insert loses the race against a concurrent
     * repeat, the existing row decides the outcome: a different request
     * fingerprint is a {@link Outcome#CONFLICT}, a completed row is a
     * {@link Outcome#REPLAY}, anything else is still {@link Outcome#IN_PROGRESS}.
     */
    public Claim claim(Long userId, String operationId, String method, String path, String fingerprint) {
        Instant now = clock.instant();
        String claimToken = UUID.randomUUID().toString();
        try {
            transactions.executeWithoutResult(status -> {
                records.deleteExpired(now);
                records.saveAndFlush(new ApiIdempotencyRecord(userId, operationId, claimToken,
                        method, path, fingerprint, now.plus(CLAIM_LEASE)));
            });
            return new Claim(Outcome.ACQUIRED, claimToken, null);
        } catch (DataIntegrityViolationException duplicate) {
            return lookup(userId, operationId, fingerprint)
                    .orElseGet(() -> new Claim(Outcome.IN_PROGRESS, null, null));
        }
    }

    /**
     * Reads the current state of an operation without claiming it. Used to
     * wait for a concurrent repeat's owner to finish. Empty when no live row
     * exists (never claimed, released after a failure, or expired), which
     * means the caller should claim again.
     */
    public Optional<Claim> lookup(Long userId, String operationId, String fingerprint) {
        Instant now = clock.instant();
        return transactions.execute(status -> records.findByUserIdAndOperationId(userId, operationId)
                .filter(record -> record.getExpiresAt().isAfter(now))
                .map(record -> {
                    if (!record.getRequestFingerprint().equals(fingerprint)) {
                        return new Claim(Outcome.CONFLICT, null, record);
                    }
                    return record.isCompleted()
                            ? new Claim(Outcome.REPLAY, null, record)
                            : new Claim(Outcome.IN_PROGRESS, null, record);
                }));
    }

    /** Stores the 2xx result for replay. A no-op if the claim was taken over meanwhile. */
    public void complete(Long userId, String operationId, String claimToken,
                         int httpStatus, String contentType, String responseBody) {
        Instant expiresAt = clock.instant().plus(RETENTION);
        transactions.executeWithoutResult(status ->
                records.findByUserIdAndOperationId(userId, operationId)
                        .filter(record -> record.getClaimToken().equals(claimToken) && !record.isCompleted())
                        .ifPresent(record -> {
                            record.complete(httpStatus, contentType, responseBody, expiresAt);
                            records.save(record);
                        }));
    }

    /**
     * Drops the claim after a non-2xx outcome or an exception, so the same
     * operation id may execute again on retry. Only the claim owner can
     * release, and a completed record is never released.
     */
    public void release(Long userId, String operationId, String claimToken) {
        transactions.executeWithoutResult(status ->
                records.findByUserIdAndOperationId(userId, operationId)
                        .filter(record -> record.getClaimToken().equals(claimToken) && !record.isCompleted())
                        .ifPresent(records::delete));
    }
}
