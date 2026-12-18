package com.tandem.service;

import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

final class ScheduleSlots {
    record Busy(LocalTime start, LocalTime end, boolean allDay) {}
    record Slot(LocalTime start, LocalTime end) {}
    private static final int[][] WINDOWS = {{9 * 3600, 12 * 3600}, {13 * 3600, 17 * 3600}};
    private static final int GAP_SECONDS = 15 * 60;

    static Optional<Slot> firstAvailable(List<Busy> busy, int minutes) {
        if (minutes < 1 || minutes > 240 || busy.stream().anyMatch(Busy::allDay)) return Optional.empty();
        int duration = minutes * 60;
        var ordered = busy.stream().filter(b -> b.start() != null && b.end() != null)
                .sorted(Comparator.comparing(Busy::start)).toList();
        for (int[] window : WINDOWS) {
            int cursor = window[0];
            for (Busy period : ordered) {
                int start = period.start().toSecondOfDay();
                int end = period.end().toSecondOfDay();
                if (end + GAP_SECONDS <= cursor || end <= start || start >= window[1] + GAP_SECONDS) continue;
                if (cursor + duration <= Math.min(start - GAP_SECONDS, window[1])) {
                    return Optional.of(new Slot(LocalTime.ofSecondOfDay(cursor), LocalTime.ofSecondOfDay(cursor + duration)));
                }
                cursor = Math.max(cursor, end + GAP_SECONDS);
                if (cursor + duration > window[1]) break;
            }
            if (cursor + duration <= window[1]) {
                return Optional.of(new Slot(LocalTime.ofSecondOfDay(cursor), LocalTime.ofSecondOfDay(cursor + duration)));
            }
        }
        return Optional.empty();
    }

    private ScheduleSlots() {}
}
