package com.tandem.repository;

import com.tandem.model.MobileSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MobileSessionRepository extends JpaRepository<MobileSession, Long> {
    /**
     * The account is fetched eagerly because sessions are resolved outside a request-scoped
     * transaction, so a lazy proxy would fail to initialise once the transaction closes.
     */
    @EntityGraph(attributePaths = "user")
    Optional<MobileSession> findBySessionId(String sessionId);

    /**
     * Refresh lookups take a row lock so two concurrent refreshes of one
     * session serialise: the second then sees the rotated state and is
     * handled as a grace-window retry instead of racing the first rotation
     * and invalidating its result.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "user")
    @Query("select s from MobileSession s where s.refreshTokenHash = :refreshTokenHash")
    Optional<MobileSession> findByRefreshTokenHashForUpdate(
            @Param("refreshTokenHash") String refreshTokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "user")
    @Query("select s from MobileSession s where s.id = :id")
    Optional<MobileSession> lockByIdForUpdate(@Param("id") Long id);

    List<MobileSession> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    List<MobileSession> findAllByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(Long userId);
}
