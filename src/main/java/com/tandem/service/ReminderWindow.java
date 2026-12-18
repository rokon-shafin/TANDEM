package com.tandem.service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Allows a delayed scheduler tick to deliver a recent reminder once. */
final class ReminderWindow {
    static final Duration GRACE = Duration.ofMinutes(5);

    private ReminderWindow() {}

    static boolean due(Instant scheduled, Instant now) {
        if (scheduled.isAfter(now)) return false;
        Instant minute = now.truncatedTo(ChronoUnit.MINUTES);
        Instant dueMinute = scheduled.truncatedTo(ChronoUnit.MINUTES);
        return !dueMinute.isAfter(minute) && !dueMinute.isBefore(minute.minus(GRACE));
    }
}
