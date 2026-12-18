package com.tandem.service;

import org.junit.jupiter.api.Test;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

class ReminderWindowTest {
    @Test
    void acceptsDelayedTicksWithinFiveMinutesOnly() {
        Instant due = Instant.parse("2026-12-18T08:00:00Z");
        assertFalse(ReminderWindow.due(due, due.minusSeconds(1)));
        assertFalse(ReminderWindow.due(due.plusSeconds(30), due));
        assertTrue(ReminderWindow.due(due, due));
        assertTrue(ReminderWindow.due(due, due.plusSeconds(359)));
        assertFalse(ReminderWindow.due(due, due.plusSeconds(360)));
    }

    @Test
    void comparesInstantsAcrossDaylightSavingTransitions() {
        ZoneId zone = ZoneId.of("America/New_York");
        Instant due = LocalDate.of(2026, 3, 8).atTime(3, 0).atZone(zone).toInstant();
        assertTrue(ReminderWindow.due(due, due.plusSeconds(240)));
        assertFalse(ReminderWindow.due(due, due.minusSeconds(60)));
    }
}
