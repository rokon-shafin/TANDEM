package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A subject's opt-in switches for sharing their own live location and screen
 * time. No row for a user means both switches are off.
 */
@Entity
@Table(name = "sharing_consent")
public class SharingConsent {
    @Id
    @Column(name = "user_id")
    private Long userId;
    @Column(name = "location_enabled", nullable = false)
    private boolean locationEnabled;
    @Column(name = "screen_time_enabled", nullable = false)
    private boolean screenTimeEnabled;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected SharingConsent() {
    }

    public SharingConsent(Long userId, boolean locationEnabled, boolean screenTimeEnabled) {
        this.userId = userId;
        this.locationEnabled = locationEnabled;
        this.screenTimeEnabled = screenTimeEnabled;
    }

    public Long getUserId() { return userId; }
    public boolean isLocationEnabled() { return locationEnabled; }
    public boolean isScreenTimeEnabled() { return screenTimeEnabled; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void update(boolean locationEnabled, boolean screenTimeEnabled) {
        this.locationEnabled = locationEnabled;
        this.screenTimeEnabled = screenTimeEnabled;
        this.updatedAt = Instant.now();
    }
}
