package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/** One app's screen-time minutes for one user on one date (upserted by upload). */
@Entity
@Table(name = "screen_time_app")
public class ScreenTimeApp {
    @EmbeddedId
    private Id id;
    @Column(name = "app_name", length = 255)
    private String appName;
    @Column(nullable = false)
    private int minutes;

    protected ScreenTimeApp() {
    }

    public ScreenTimeApp(Long userId, LocalDate date, String packageName, String appName, int minutes) {
        this.id = new Id(userId, date, packageName);
        this.appName = appName;
        this.minutes = minutes;
    }

    public Id getId() { return id; }
    public Long getUserId() { return id.userId; }
    public LocalDate getDate() { return id.date; }
    public String getPackageName() { return id.packageName; }
    public String getAppName() { return appName; }
    public int getMinutes() { return minutes; }

    public void update(String appName, int minutes) {
        this.appName = appName;
        this.minutes = minutes;
    }

    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "user_id", nullable = false)
        private Long userId;
        @Column(name = "date", nullable = false)
        private LocalDate date;
        @Column(name = "package_name", nullable = false, length = 255)
        private String packageName;

        protected Id() {
        }

        public Id(Long userId, LocalDate date, String packageName) {
            this.userId = userId;
            this.date = date;
            this.packageName = packageName;
        }

        public Long getUserId() { return userId; }
        public LocalDate getDate() { return date; }
        public String getPackageName() { return packageName; }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Id that)) return false;
            return Objects.equals(userId, that.userId)
                    && Objects.equals(date, that.date)
                    && Objects.equals(packageName, that.packageName);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, date, packageName);
        }
    }
}
