package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * One Master Admin grant: whether {@code viewer} may see {@code subject}'s
 * data of one {@link SharingType}. The admin may be the subject (sharing the
 * admin's own data with a member by explicit grant). A missing row means not
 * allowed; a stored row with {@code allowed=false} is an explicit revoke.
 */
@Entity
@Table(name = "sharing_permission")
public class SharingPermission {
    @EmbeddedId
    private Id id;
    @Column(nullable = false)
    private boolean allowed;
    @Column(name = "updated_by")
    private Long updatedBy;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected SharingPermission() {
    }

    public SharingPermission(Long viewerId, Long subjectId, SharingType type, boolean allowed, Long updatedBy) {
        this.id = new Id(viewerId, subjectId, type);
        this.allowed = allowed;
        this.updatedBy = updatedBy;
    }

    public Id getId() { return id; }
    public Long getViewerId() { return id.viewerId; }
    public Long getSubjectId() { return id.subjectId; }
    public SharingType getType() { return id.type; }
    public boolean isAllowed() { return allowed; }
    public Long getUpdatedBy() { return updatedBy; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void update(boolean allowed, Long updatedBy) {
        this.allowed = allowed;
        this.updatedBy = updatedBy;
        this.updatedAt = Instant.now();
    }

    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "viewer_id", nullable = false)
        private Long viewerId;
        @Column(name = "subject_id", nullable = false)
        private Long subjectId;
        @Enumerated(EnumType.STRING)
        @Column(name = "type", nullable = false, length = 32)
        private SharingType type;

        protected Id() {
        }

        public Id(Long viewerId, Long subjectId, SharingType type) {
            this.viewerId = viewerId;
            this.subjectId = subjectId;
            this.type = type;
        }

        public Long getViewerId() { return viewerId; }
        public Long getSubjectId() { return subjectId; }
        public SharingType getType() { return type; }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Id that)) return false;
            return Objects.equals(viewerId, that.viewerId)
                    && Objects.equals(subjectId, that.subjectId)
                    && type == that.type;
        }

        @Override
        public int hashCode() {
            return Objects.hash(viewerId, subjectId, type);
        }
    }
}
