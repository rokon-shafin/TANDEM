package com.tandem.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A scheduled accountability block: work the member commits to completing, with a
 * response window, an outcome, and an audit trail of {@link AccountabilityEvent}.
 */
@Entity
@Table(name = "accountability_blocks")
public class AccountabilityBlock {
    public enum State { SCHEDULED, IN_PROGRESS, AWAITING_RESPONSE, COMPLETED, INCOMPLETE, PARTIALLY_COMPLETED, CANCELLED }
    public enum Outcome { COMPLETED, INCOMPLETE, PARTIALLY_COMPLETED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @Column(name = "block_key", nullable = false, unique = true, length = 64) private String blockKey;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false) private UserAccount owner;

    @Column(name = "source_activity_id")
    private Long sourceActivityId;

    @Column(name = "block_date", nullable = false) private LocalDate blockDate;

    @Column(name = "start_time") private LocalTime startTime;

    @Column(name = "end_time") private LocalTime endTime;

    @Column(name = "title", nullable = false, length = 160) private String title;

    @Column(name = "category", nullable = false, length = 60) private String category = "Personal";

    @Enumerated(EnumType.STRING) @Column(name = "state", nullable = false, length = 24)
    private State state = State.SCHEDULED;

    @Enumerated(EnumType.STRING) @Column(name = "outcome", length = 24) private Outcome outcome;

    @Column(name = "response_deadline") private Instant responseDeadline;

    @Column(name = "responded_at") private Instant respondedAt;

    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public Long getSourceActivityId() { return sourceActivityId; }
    public void setSourceActivityId(Long id) { sourceActivityId = id; }
    public void updateScheduledDetails(String title, String category, LocalTime start, LocalTime end) {
        this.title = title;
        this.category = category;
        this.startTime = start;
        this.endTime = end;
    }
    public String getBlockKey() { return blockKey; }
    public UserAccount getOwner() { return owner; }
    public LocalDate getBlockDate() { return blockDate; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public State getState() { return state; }
    public Outcome getOutcome() { return outcome; }
    public Instant getResponseDeadline() { return responseDeadline; }
    public Instant getRespondedAt() { return respondedAt; }
    public Instant getCreatedAt() { return createdAt; }

    public void begin() { state = State.IN_PROGRESS; }
    public void awaitResponse(Instant deadline) { state = State.AWAITING_RESPONSE; responseDeadline = deadline; }
    public void timeOut(Instant deadline) {
        state = State.INCOMPLETE;
        outcome = Outcome.INCOMPLETE;
        responseDeadline = deadline;
    }
    public void respond(Outcome value, Instant when) {
        this.outcome = value;
        this.respondedAt = when;
        this.state = switch (value) {
            case COMPLETED -> State.COMPLETED;
            case INCOMPLETE -> State.INCOMPLETE;
            case PARTIALLY_COMPLETED -> State.PARTIALLY_COMPLETED;
        };
    }
    public void cancel() { state = State.CANCELLED; }

    /** Reopen a source occurrence without retaining its previous outcome. */
    public void reopen() {
        state = State.SCHEDULED;
        outcome = null;
        respondedAt = null;
        responseDeadline = null;
    }

    public void setBlockKeyForCreation(String blockKey) { this.blockKey = blockKey; }
    public void setOwnerForCreation(UserAccount owner) { this.owner = owner; }
    public void setBlockDateForCreation(LocalDate blockDate) { this.blockDate = blockDate; }
    public void setStartTimeForCreation(LocalTime startTime) { this.startTime = startTime; }
    public void setEndTimeForCreation(LocalTime endTime) { this.endTime = endTime; }
    public void setTitleForCreation(String title) { this.title = title; }
    public void setCategoryForCreation(String category) { this.category = category; }
}
