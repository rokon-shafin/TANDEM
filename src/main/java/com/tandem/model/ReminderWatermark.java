package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "reminder_watermarks")
public class ReminderWatermark {
    @Id
    @Column(name = "job_name", length = 40)
    private String jobName;

    @Column(name = "processed_through", nullable = false)
    private Instant processedThrough;

    protected ReminderWatermark() {}

    public Instant getProcessedThrough() {
        return processedThrough;
    }

    public void advance(Instant through) {
        if (through.isBefore(processedThrough)) {
            throw new IllegalArgumentException("Reminder cursor cannot move backward.");
        }
        processedThrough = through;
    }
}
