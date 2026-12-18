package com.tandem.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;

final class ReminderIntervals {
    private ReminderIntervals() {}

    static boolean contains(Instant fromExclusive, Instant through, Instant due) {
        Instant minute = due.truncatedTo(ChronoUnit.MINUTES);
        return minute.isAfter(fromExclusive) && !minute.isAfter(through);
    }

    static Stream<LocalDate> dates(Instant fromExclusive, Instant through, ZoneId zone, int extraDays) {
        LocalDate first = fromExclusive.atZone(zone).toLocalDate();
        LocalDate last = through.atZone(zone).toLocalDate().plusDays(extraDays);
        return first.datesUntil(last.plusDays(1));
    }
}
