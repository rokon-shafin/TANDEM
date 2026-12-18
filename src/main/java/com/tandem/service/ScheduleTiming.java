package com.tandem.service;

import com.tandem.model.ScheduledActivity;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

final class ScheduleTiming {
    record State(ScheduledActivity.Status status, boolean overdue) {}

    static State at(ScheduledActivity activity, LocalDate date, ScheduledActivity.Status saved,
                    Instant instant, ZoneId zone) {
        var local = instant.atZone(zone);
        LocalDate today = local.toLocalDate();
        LocalTime now = local.toLocalTime();
        boolean unfinished = saved == ScheduledActivity.Status.PENDING || saved == ScheduledActivity.Status.IN_PROGRESS;
        boolean timed = !activity.isAllDay() && activity.getStartTime() != null && activity.getEndTime() != null;
        boolean overdue = unfinished && (date.isBefore(today)
                || date.equals(today) && timed && !now.isBefore(activity.getEndTime()));
        boolean running = saved == ScheduledActivity.Status.PENDING && date.equals(today) && timed
                && !now.isBefore(activity.getStartTime()) && now.isBefore(activity.getEndTime());
        return new State(running ? ScheduledActivity.Status.IN_PROGRESS : saved, overdue);
    }

    private ScheduleTiming() {}
}
