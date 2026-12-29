package com.tandem.repository;

import com.tandem.model.MobileSessionRefreshGraceToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface MobileSessionRefreshGraceTokenRepository
        extends JpaRepository<MobileSessionRefreshGraceToken, Long> {
    Optional<MobileSessionRefreshGraceToken> findByTokenHash(String tokenHash);

    boolean existsByTokenHash(String tokenHash);

    /** Revoking a session must also kill its grace-window tokens. */
    @Modifying
    @Query("delete from MobileSessionRefreshGraceToken g where g.mobileSessionId = :sessionId")
    int deleteByMobileSessionId(@Param("sessionId") Long sessionId);

    @Modifying
    @Query("delete from MobileSessionRefreshGraceToken g "
            + "where g.mobileSessionId = :sessionId and g.validUntil <= :now")
    int deleteExpiredForSession(@Param("sessionId") Long sessionId, @Param("now") Instant now);
}
