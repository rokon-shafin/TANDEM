package com.tandem.repository;

import com.tandem.model.FocusSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import java.util.*;
import java.time.Instant;

public interface FocusSessionRepository extends JpaRepository<FocusSession,Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths={"task","owner"})
    @Query("select s from FocusSession s where s.id=:id")
    Optional<FocusSession> lockWithTaskById(@Param("id") Long id);
    @Query(value = """
        select * from focus_sessions s
        where s.completed_at is null and (
          (s.paused_at is null and s.started_at +
            ((cast(s.paused_seconds as bigint) + case when s.session_type = 'STOPWATCH' then 43200 else s.planned_seconds end)
              * interval '1 second') <= :now)
          or (s.paused_at is not null and s.started_at <= :pausedCutoff)
        )
        order by s.started_at, s.id
        limit 100 for update skip locked
        """, nativeQuery = true)
    List<FocusSession> lockDue(@Param("now") Instant now, @Param("pausedCutoff") Instant pausedCutoff);
    @EntityGraph(attributePaths={"task","owner"}) Optional<FocusSession> findFirstByOwnerIdAndCompletedAtIsNullOrderByStartedAtDesc(Long ownerId);
    @EntityGraph(attributePaths={"task","owner"}) List<FocusSession> findTop20ByOwnerIdAndCompletedAtIsNotNullOrderByStartedAtDesc(Long ownerId);
    @EntityGraph(attributePaths={"task","owner"}) List<FocusSession> findTop500ByCompletedAtIsNotNullOrderByStartedAtDesc();
    @EntityGraph(attributePaths={"task","owner"})
    @Query("select s from FocusSession s join fetch s.owner where s.completedAt is not null and (:admin = true or s.owner.id = :viewer or exists (select p.id from MemberDataVisibility p where p.owner.id=s.owner.id and p.viewer.id=:viewer and p.module='FOCUS' and p.canView=true)) order by s.startedAt desc, s.id asc")
    List<FocusSession> findVisibleCompletedTo(@Param("viewer") Long viewer, @Param("admin") boolean admin, Pageable pageable);
    List<FocusSession> findAllByOwnerIdAndCompletedAtIsNotNull(Long ownerId);
    long countByOwnerId(Long ownerId);
    @Modifying @Query("delete from FocusSession s where s.owner.id=:ownerId") int deleteHistoryByOwnerId(@Param("ownerId") Long ownerId);
    List<FocusSession> findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(Long ownerId,Instant from,Instant until,FocusSession.Type type);
}
