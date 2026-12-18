package com.tandem.model;

import jakarta.persistence.*;

import java.time.Instant;

/** A recorded change in an accountability block's lifecycle. */
@Entity
@Table(name = "accountability_events")
public class AccountabilityEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "block_id", nullable = false) private AccountabilityBlock block;

    @Column(name = "type", nullable = false, length = 40) private String type;

    @Column(name = "occurred_at", nullable = false) private Instant occurredAt = Instant.now();

    @Column(name = "actor", length = 100) private String actor;

    @Column(name = "before", length = 200) private String before;

    @Column(name = "after", length = 200) private String after;

    protected AccountabilityEvent() { }

    public AccountabilityEvent(AccountabilityBlock block, String type, String actor, String before, String after) {
        this.block = block;
        this.type = type;
        this.actor = actor;
        this.before = before;
        this.after = after;
    }

    public Long getId() { return id; }
    public AccountabilityBlock getBlock() { return block; }
    public String getType() { return type; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getActor() { return actor; }
    public String getBefore() { return before; }
    public String getAfter() { return after; }
}
