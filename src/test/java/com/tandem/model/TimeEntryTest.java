package com.tandem.model;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeEntryTest {
    @Test
    void preservesTrackedSessionsLongerThanOneDay() {
        TimeEntry entry = new TimeEntry(null, null, null, null);
        Instant stop = entry.getStartedAt().plusSeconds(172_800);

        entry.stop(stop);

        assertEquals(172_800L, entry.getDurationSeconds());
        assertEquals(stop, entry.getStoppedAt());
    }
}
