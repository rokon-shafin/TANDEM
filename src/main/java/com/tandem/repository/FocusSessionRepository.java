package com.tandem.repository;

import com.tandem.model.FocusSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;
import java.time.Instant;

public interface FocusSessionRepository extends JpaRepository<FocusSession,Long> {
    @EntityGraph(attributePaths={"task","owner"}) Optional<FocusSession> findFirstByOwnerIdAndCompletedAtIsNullOrderByStartedAtDesc(Long ownerId);
    @EntityGraph(attributePaths={"task","owner"}) List<FocusSession> findTop20ByOwnerIdAndCompletedAtIsNotNullOrderByStartedAtDesc(Long ownerId);
    @EntityGraph(attributePaths={"task","owner"}) List<FocusSession> findTop500ByCompletedAtIsNotNullOrderByStartedAtDesc();
    List<FocusSession> findAllByOwnerIdAndCompletedAtIsNotNull(Long ownerId);
    long countByOwnerId(Long ownerId);
    @Modifying @Query("delete from FocusSession s where s.owner.id=:ownerId") int deleteHistoryByOwnerId(@Param("ownerId") Long ownerId);
    List<FocusSession> findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(Long ownerId,Instant from,Instant until,FocusSession.Type type);
}
