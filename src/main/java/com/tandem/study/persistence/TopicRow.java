package com.tandem.study.persistence;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "study_topics")
public class TopicRow {
    @Id UUID id;
    @Column(name = "page_id", nullable = false) UUID pageId;
    @Column(nullable = false, length = 160) String title;
    @Column(length = 2000) String notes;
    @Column(name = "sort_position", nullable = false) int position;
    @Column(nullable = false) boolean archived;

    protected TopicRow() {}
    TopicRow(UUID id, UUID pageId, String title, String notes, int position) {
        this.id = id;
        this.pageId = pageId;
        this.title = title;
        this.notes = notes;
        this.position = position;
    }
}
