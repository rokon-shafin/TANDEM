package com.tandem.service;

import com.tandem.model.ScheduledActivity;
import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScheduleTimingTest {
    private final ZoneId zone = ZoneId.of("Asia/Dhaka");
    private final LocalDate date = LocalDate.of(2026, 12, 18);

    private ScheduledActivity activity(boolean allDay) {
        return new ScheduledActivity(null, "Study", null, date, LocalTime.of(9, 0), LocalTime.of(10, 0),
                allDay, "Study", null, null, null, null, ScheduledActivity.Recurrence.NONE, null, null, -1);
    }

    @Test void pendingActivityRunsAtStartAndIsOverdueAtEnd() {
        var activity = activity(false);
        var start = ScheduleTiming.at(activity, date, ScheduledActivity.Status.PENDING,
                Instant.parse("2026-12-18T03:00:00Z"), zone);
        assertEquals(ScheduledActivity.Status.IN_PROGRESS, start.status());
        assertFalse(start.overdue());
        var end = ScheduleTiming.at(activity, date, ScheduledActivity.Status.PENDING,
                Instant.parse("2026-12-18T04:00:00Z"), zone);
        assertTrue(end.overdue());
    }

    @Test void pastAllDayItemsAreOverdueUnlessFinishedOrSkipped() {
        var activity = activity(true);
        Instant nextDay = Instant.parse("2026-12-18T18:00:00Z");
        assertTrue(ScheduleTiming.at(activity, date, ScheduledActivity.Status.PENDING, nextDay, zone).overdue());
        assertFalse(ScheduleTiming.at(activity, date, ScheduledActivity.Status.COMPLETED, nextDay, zone).overdue());
        assertFalse(ScheduleTiming.at(activity, date, ScheduledActivity.Status.SKIPPED, nextDay, zone).overdue());
    }

    @Test void futureDatesNeverBecomeOverdue() {
        var state = ScheduleTiming.at(activity(false), date.plusDays(1), ScheduledActivity.Status.IN_PROGRESS,
                Instant.parse("2026-12-18T18:00:00Z"), zone);
        assertFalse(state.overdue());
        assertEquals(ScheduledActivity.Status.IN_PROGRESS, state.status());
    }
}
