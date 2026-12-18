package com.tandem.study.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "study_pages")
public class PageRow {
    @Id UUID id;
    @Column(name = "notebook_id", nullable = false) UUID notebookId;
    @Column(name = "page_date", nullable = false) LocalDate date;
    @Column(name = "zone_id", nullable = false, length = 100) String zone;
    @Column(nullable = false) long revision;
    @Column(name = "archived_at") Instant archivedAt;
    @Column(name = "created_at", nullable = false) Instant createdAt;

    protected PageRow() {}
    PageRow(UUID id, UUID notebookId, LocalDate date, String zone, Instant now) {
        this.id = id;
        this.notebookId = notebookId;
        this.date = date;
        this.zone = zone;
        this.createdAt = now;
    }
}
