package com.tandem.study.persistence;

import com.tandem.study.StudyTopic;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "study_completion_events")
public class CompletionRow {
    @Id UUID id;
    @Column(name = "topic_id", nullable = false) UUID topicId;
    @Column(name = "operation_id", nullable = false) UUID operationId;
    @Column(name = "event_sequence", nullable = false) int sequence;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10) StudyTopic.Action action;
    @Column(name = "occurred_at", nullable = false) Instant at;
    @Column(name = "actor_id", nullable = false) long actorId;

    protected CompletionRow() {}
    CompletionRow(UUID id, UUID topicId, StudyTopic.CompletionEvent event, int sequence, long actorId) {
        this.id = id;
        this.topicId = topicId;
        this.operationId = event.operationId();
        this.action = event.action();
        this.at = event.at();
        this.sequence = sequence;
        this.actorId = actorId;
    }
}
