package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** One uploaded device location fix. Pruned after 30 days on later uploads. */
@Entity
@Table(name = "location_point")
public class LocationPoint {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "lat", nullable = false)
    private double latitude;
    @Column(name = "lng", nullable = false)
    private double longitude;
    @Column(name = "accuracy")
    private Double accuracyMeters;
    @Column(name = "battery")
    private Integer batteryPercent;
    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected LocationPoint() {
    }

    public LocationPoint(Long userId, double latitude, double longitude, Double accuracyMeters,
                         Integer batteryPercent, Instant recordedAt) {
        this.userId = userId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyMeters = accuracyMeters;
        this.batteryPercent = batteryPercent;
        this.recordedAt = recordedAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public Double getAccuracyMeters() { return accuracyMeters; }
    public Integer getBatteryPercent() { return batteryPercent; }
    public Instant getRecordedAt() { return recordedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
