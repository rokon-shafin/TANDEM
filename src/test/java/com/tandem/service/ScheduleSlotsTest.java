package com.tandem.service;

import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScheduleSlotsTest {
    private ScheduleSlots.Busy busy(String start, String end) {
        return new ScheduleSlots.Busy(LocalTime.parse(start), LocalTime.parse(end), false);
    }

    @Test void lateNightEndCannotWrapIntoEarlyMorning() {
        assertTrue(ScheduleSlots.firstAvailable(List.of(busy("09:30", "23:59")), 60).isEmpty());
        assertEquals(new ScheduleSlots.Slot(LocalTime.of(13, 0), LocalTime.of(13, 30)),
                ScheduleSlots.firstAvailable(List.of(busy("09:00", "11:59")), 30).orElseThrow());
    }

    @Test void skipsOccupiedWindowsAndUsesGapAfterCollision() {
        var slot = ScheduleSlots.firstAvailable(List.of(busy("10:00", "11:00"), busy("09:00", "10:15")), 60);
        assertEquals(new ScheduleSlots.Slot(LocalTime.of(13, 0), LocalTime.of(14, 0)), slot.orElseThrow());
    }

    @Test void overlappingPeriodsExtendTheGapFromTheLatestEnd() {
        var slot = ScheduleSlots.firstAvailable(List.of(busy("09:00", "09:05"), busy("09:04", "09:09")), 30);
        assertEquals(new ScheduleSlots.Slot(LocalTime.of(9, 24), LocalTime.of(9, 54)), slot.orElseThrow());
    }

    @Test void leavesFifteenMinutesBeforeAndAfterExistingActivities() {
        assertEquals(new ScheduleSlots.Slot(LocalTime.of(9, 0), LocalTime.of(9, 15)),
                ScheduleSlots.firstAvailable(List.of(busy("09:30", "10:00")), 15).orElseThrow());
        assertEquals(new ScheduleSlots.Slot(LocalTime.of(10, 15), LocalTime.of(10, 31)),
                ScheduleSlots.firstAvailable(List.of(busy("09:30", "10:00")), 16).orElseThrow());
    }

    @Test void respectsBufferAtTheEndOfAWorkWindow() {
        assertEquals(new ScheduleSlots.Slot(LocalTime.of(13, 0), LocalTime.of(13, 30)),
                ScheduleSlots.firstAvailable(List.of(busy("09:00", "11:40"), busy("12:05", "12:30")), 30).orElseThrow());
    }

    @Test void allDayAndOversizedRequestsHaveNoSlot() {
        assertTrue(ScheduleSlots.firstAvailable(List.of(new ScheduleSlots.Busy(null, null, true)), 30).isEmpty());
        assertTrue(ScheduleSlots.firstAvailable(List.of(), 241).isEmpty());
        assertTrue(ScheduleSlots.firstAvailable(List.of(busy("09:00", "23:59")), 30).isEmpty());
    }
}
