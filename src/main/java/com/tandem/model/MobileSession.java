package com.tandem.model;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A mobile (API v1) session. Each Android device gets its own session so that
 * tokens can be revoked per device and listed through {@code GET /api/v1/auth/sessions}.
 */
@Entity
@Table(name = "mobile_sessions")
public class MobileSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @Column(name = "session_id", nullable = false, unique = true, length = 64) private String sessionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false) private UserAccount user;

    @Column(name = "device_name", nullable = false, length = 120) private String deviceName = "Unknown device";

    @Column(nullable = false, length = 20) private String platform = "Android";

    /** SHA-256 hash of the refresh token; the plaintext is never stored. */
    @Column(name = "refresh_token_hash", nullable = false, length = 64) private String refreshTokenHash;

    @Column(name = "token_secret", nullable = false, length = 64) private String tokenSecret;

    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();

    @Column(name = "last_used_at", nullable = false) private Instant lastUsedAt = Instant.now();

    @Column(name = "expires_at", nullable = false) private Instant expiresAt;

    @Column(name = "access_expires_at", nullable = false) private Instant accessExpiresAt;

    @Column(name = "revoked_at") private Instant revokedAt;

    public Long getId() { return id; }
    public String getSessionId() { return sessionId; }
    public UserAccount getUser() { return user; }
    public String getDeviceName() { return deviceName; }
    public String getPlatform() { return platform; }
    public String getRefreshTokenHash() { return refreshTokenHash; }
    public String getTokenSecret() { return tokenSecret; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastUsedAt() { return lastUsedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getAccessExpiresAt() { return accessExpiresAt; }
    public Instant getRevokedAt() { return revokedAt; }

    public boolean isRevoked() { return revokedAt != null; }
    public boolean isExpired() { return expiresAt.isBefore(Instant.now()); }

    public void setSessionIdForCreation(String sessionId) { this.sessionId = sessionId; }
    public void setUserForCreation(UserAccount user) { this.user = user; }
    public void setDeviceNameForCreation(String deviceName) { this.deviceName = deviceName; }
    public void setPlatformForCreation(String platform) { this.platform = platform; }

    public void touch() { lastUsedAt = Instant.now(); }
    public void revoke() { revokedAt = Instant.now(); }
    public void rotate(String refreshTokenHash, String tokenSecret, Instant expiresAt) {
        rotate(refreshTokenHash, tokenSecret, expiresAt, expiresAt);
    }
    public void rotate(String refreshTokenHash, String tokenSecret, Instant expiresAt, Instant accessExpiresAt) {
        this.refreshTokenHash = refreshTokenHash;
        this.tokenSecret = tokenSecret;
        this.expiresAt = expiresAt;
        this.accessExpiresAt = accessExpiresAt;
        this.lastUsedAt = Instant.now();
    }
}
