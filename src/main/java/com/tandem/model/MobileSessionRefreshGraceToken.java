package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Hash of a refresh token that was rotated out, kept for a short grace
 * window so a client that never received the rotation response can retry
 * with the previous token instead of being logged out.
 *
 * <p>Only the SHA-256 hash is stored. {@code validUntil} is fixed when the
 * token is rotated out; a retry inside the window does not extend it, and
 * after it the previous token is rejected like any unknown token.
 */
@Entity
@Table(name = "mobile_session_refresh_grace_tokens")
public class MobileSessionRefreshGraceToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @Column(name = "mobile_session_id", nullable = false) private Long mobileSessionId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64) private String tokenHash;

    @Column(name = "valid_until", nullable = false) private Instant validUntil;

    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();

    public MobileSessionRefreshGraceToken() { }

    public MobileSessionRefreshGraceToken(Long mobileSessionId, String tokenHash, Instant validUntil) {
        this.mobileSessionId = mobileSessionId;
        this.tokenHash = tokenHash;
        this.validUntil = validUntil;
    }

    public Long getId() { return id; }
    public Long getMobileSessionId() { return mobileSessionId; }
    public String getTokenHash() { return tokenHash; }
    public Instant getValidUntil() { return validUntil; }
    public Instant getCreatedAt() { return createdAt; }

    public boolean isValidAt(Instant now) { return validUntil.isAfter(now); }
}
