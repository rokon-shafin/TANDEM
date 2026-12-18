package com.tandem.model;

import jakarta.persistence.*;

import java.time.Instant;

/** A push-delivery token registered by the Android client. */
@Entity
@Table(name = "mobile_device_tokens")
public class MobileDeviceToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false) private UserAccount user;

    @Column(name = "token", nullable = false, length = 400) private String token;

    @Column(nullable = false, length = 20) private String platform = "Android";

    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();

    @Column(name = "last_used_at", nullable = false) private Instant lastUsedAt = Instant.now();

    @Column(name = "revoked_at") private Instant revokedAt;

    public Long getId() { return id; }
    public UserAccount getUser() { return user; }
    public String getToken() { return token; }
    public String getPlatform() { return platform; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastUsedAt() { return lastUsedAt; }
    public Instant getRevokedAt() { return revokedAt; }

    public boolean isRevoked() { return revokedAt != null; }
    public void setUserForCreation(UserAccount user) { this.user = user; }
    public void setTokenForCreation(String token) { this.token = token; }
    public void setPlatformForCreation(String platform) { this.platform = platform; }
    public void touch() { lastUsedAt = Instant.now(); }
    public void revoke() { revokedAt = Instant.now(); }
}
