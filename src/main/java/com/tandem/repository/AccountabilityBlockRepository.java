package com.tandem.repository;

import com.tandem.model.AccountabilityBlock;
import com.tandem.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface AccountabilityBlockRepository extends JpaRepository<AccountabilityBlock, Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "owner")
    List<AccountabilityBlock> findAllByStateIn(List<AccountabilityBlock.State> states);
    Optional<AccountabilityBlock> findBySourceActivityIdAndBlockDate(Long sourceActivityId, LocalDate date);
    List<AccountabilityBlock> findAllBySourceActivityId(Long sourceActivityId);
    Optional<AccountabilityBlock> findByBlockKey(String blockKey);
    List<AccountabilityBlock> findAllByOwnerIdAndBlockDateBetweenOrderByBlockDateAscStartTimeAsc(
            Long ownerId, LocalDate from, LocalDate to);

    /**
     * Insert one planner occurrence, or do nothing when that occurrence already exists.
     *
     * <p>The conflict target is the V37 partial unique index
     * {@code accountability_source_occurrence_uq}. Unlike a check-then-insert, this is
     * atomic: when a concurrent transaction inserts the same occurrence first, Postgres
     * waits for that transaction and then skips this row instead of raising a unique
     * violation that would abort the caller's transaction (a planner mutation, or the
     * whole hourly materializer batch). Returns 1 when this call created the block and
     * 0 when the occurrence was already present.
     */
    @Modifying
    @Query(value = """
            insert into accountability_blocks(block_key, owner_id, source_activity_id, block_date,
                    start_time, end_time, title, category, state, created_at)
            values (:blockKey, :ownerId, :sourceActivityId, cast(:blockDate as date),
                    cast(:startTime as time), cast(:endTime as time), :title, :category,
                    'SCHEDULED', :createdAt)
            on conflict (source_activity_id, block_date) where source_activity_id is not null do nothing
            """, nativeQuery = true)
    int insertOccurrenceIfAbsent(@Param("blockKey") String blockKey,
                                 @Param("ownerId") Long ownerId,
                                 @Param("sourceActivityId") Long sourceActivityId,
                                 @Param("blockDate") LocalDate blockDate,
                                 @Param("startTime") LocalTime startTime,
                                 @Param("endTime") LocalTime endTime,
                                 @Param("title") String title,
                                 @Param("category") String category,
                                 @Param("createdAt") Instant createdAt);
}
