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
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths={"task","owner"})
    @Query("select s from FocusSession s where s.completedAt is null and s.startedAt < :cutoff order by s.startedAt asc")
    List<FocusSession> lockStaleBefore(@Param("cutoff") Instant cutoff, Pageable pageable);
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
