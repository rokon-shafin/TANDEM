package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/** One user's screen-time totals for one calendar date (upserted by upload). */
@Entity
@Table(name = "screen_time_day")
public class ScreenTimeDay {
    @EmbeddedId
    private Id id;
    @Column(name = "total_minutes", nullable = false)
    private int totalMinutes;
    @Column(nullable = false)
    private int unlocks;

    protected ScreenTimeDay() {
    }

    public ScreenTimeDay(Long userId, LocalDate date, int totalMinutes, int unlocks) {
        this.id = new Id(userId, date);
        this.totalMinutes = totalMinutes;
        this.unlocks = unlocks;
    }

    public Id getId() { return id; }
    public Long getUserId() { return id.userId; }
    public LocalDate getDate() { return id.date; }
    public int getTotalMinutes() { return totalMinutes; }
    public int getUnlocks() { return unlocks; }

    public void update(int totalMinutes, int unlocks) {
        this.totalMinutes = totalMinutes;
        this.unlocks = unlocks;
    }

    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "user_id", nullable = false)
        private Long userId;
        @Column(name = "date", nullable = false)
        private LocalDate date;

        protected Id() {
        }

        public Id(Long userId, LocalDate date) {
            this.userId = userId;
            this.date = date;
        }

        public Long getUserId() { return userId; }
        public LocalDate getDate() { return date; }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Id that)) return false;
            return Objects.equals(userId, that.userId) && Objects.equals(date, that.date);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, date);
        }
    }
}
