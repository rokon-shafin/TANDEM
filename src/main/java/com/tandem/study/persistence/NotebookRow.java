package com.tandem.study.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "study_notebooks")
public class NotebookRow {
    @Id UUID id;
    @Column(name = "owner_id", nullable = false) long ownerId;
    @Column(nullable = false, length = 160) String title;
    @Column(name = "archived_at") Instant archivedAt;
    @Column(name = "created_at", nullable = false) Instant createdAt;

    protected NotebookRow() {}
    NotebookRow(UUID id, long ownerId, String title, Instant now) {
        this.id = id;
        this.ownerId = ownerId;
        this.title = title;
        this.createdAt = now;
    }
}
