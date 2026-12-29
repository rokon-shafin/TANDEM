package com.tandem.repository;

import com.tandem.model.ApiIdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface ApiIdempotencyRecordRepository extends JpaRepository<ApiIdempotencyRecord, Long> {
    Optional<ApiIdempotencyRecord> findByUserIdAndOperationId(Long userId, String operationId);

    /** Drops expired leases and completed records past their retention. */
    @Modifying
    @Query("delete from ApiIdempotencyRecord r where r.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);
}
