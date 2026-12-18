package com.tandem.repository;

import com.tandem.model.MobileSession;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MobileSessionRepository extends JpaRepository<MobileSession, Long> {
    /**
     * The account is fetched eagerly because sessions are resolved outside a request-scoped
     * transaction, so a lazy proxy would fail to initialise once the transaction closes.
     */
    @EntityGraph(attributePaths = "user")
    Optional<MobileSession> findBySessionId(String sessionId);

    @EntityGraph(attributePaths = "user")
    Optional<MobileSession> findByRefreshTokenHash(String refreshTokenHash);

    List<MobileSession> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    List<MobileSession> findAllByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(Long userId);
}
