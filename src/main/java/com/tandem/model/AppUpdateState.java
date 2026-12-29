package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Singleton (id = 1) gate for staged Android auto-updates.
 *
 * <p>The approved fields are a snapshot of the release metadata the Master
 * Admin approved, so members keep being offered exactly that APK (URL and
 * SHA-256 included) even after CI publishes a newer, still unapproved build
 * to the rolling {@code latest-debug} release. {@code heldVersionCode} is a
 * build the admin rejected; it is never offered to members.
 */
@Entity
@Table(name = "app_update_state")
public class AppUpdateState {
    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Column(name = "approved_version_code")
    private Long approvedVersionCode;
    @Column(name = "approved_version_name", length = 32)
    private String approvedVersionName;
    @Column(name = "approved_apk_url", columnDefinition = "TEXT")
    private String approvedApkUrl;
    @Column(name = "approved_sha256", length = 64)
    private String approvedSha256;
    @Column(name = "approved_notes", columnDefinition = "TEXT")
    private String approvedNotes;
    @Column(name = "approved_size_bytes")
    private Long approvedSizeBytes;
    @Column(name = "approved_at")
    private Instant approvedAt;
    @ManyToOne
    @JoinColumn(name = "approved_by_id")
    private UserAccount approvedBy;

    @Column(name = "held_version_code")
    private Long heldVersionCode;
    @Column(name = "held_at")
    private Instant heldAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected AppUpdateState() { }

    public AppUpdateState(long id) {
        this.id = id;
    }

    public Long getId() { return id; }
    public Long getApprovedVersionCode() { return approvedVersionCode; }
    public String getApprovedVersionName() { return approvedVersionName; }
    public String getApprovedApkUrl() { return approvedApkUrl; }
    public String getApprovedSha256() { return approvedSha256; }
    public String getApprovedNotes() { return approvedNotes; }
    public Long getApprovedSizeBytes() { return approvedSizeBytes; }
    public Instant getApprovedAt() { return approvedAt; }
    public UserAccount getApprovedBy() { return approvedBy; }
    public Long getHeldVersionCode() { return heldVersionCode; }
    public Instant getHeldAt() { return heldAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void approve(long versionCode, String versionName, String apkUrl, String sha256,
                        String notes, long sizeBytes, UserAccount admin, Instant at) {
        this.approvedVersionCode = versionCode;
        this.approvedVersionName = versionName;
        this.approvedApkUrl = apkUrl;
        this.approvedSha256 = sha256;
        this.approvedNotes = notes;
        this.approvedSizeBytes = sizeBytes;
        this.approvedAt = at;
        this.approvedBy = admin;
        if (heldVersionCode != null && heldVersionCode <= versionCode) {
            heldVersionCode = null;
            heldAt = null;
        }
        this.updatedAt = at;
    }

    public void hold(long versionCode, Instant at) {
        this.heldVersionCode = versionCode;
        this.heldAt = at;
        this.updatedAt = at;
    }
}
