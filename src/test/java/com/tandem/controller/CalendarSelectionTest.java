package com.tandem.controller;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CalendarSelectionTest {
    private final LocalDate today = LocalDate.of(2026, 12, 18);

    @Test void selectedMonthBecomesAnchorForSubsequentDayNavigation() {
        var selected = CalendarSelection.resolve("2027-02", null, "month", "mine", today);
        assertEquals(LocalDate.of(2027, 2, 1), selected.anchor());
        assertEquals(YearMonth.of(2027, 2), selected.month());
        assertEquals("mine", selected.filter());
        assertNull(selected.notice());
    }

    @Test void preservesSelectedDayWithinMonth() {
        var selected = CalendarSelection.resolve("2028-02", "2028-02-29", "agenda", "all", today);
        assertEquals(LocalDate.of(2028, 2, 29), selected.anchor());
    }

    @Test void malformedDatesFallBackWithoutThrowing() {
        var selected = CalendarSelection.resolve("2026-99", "2026-02-30", "unknown", "unknown", today);
        assertEquals(today, selected.anchor());
        assertEquals(YearMonth.from(today), selected.month());
        assertEquals("month", selected.view());
        assertEquals("all", selected.filter());
        assertNotNull(selected.notice());
    }

    @Test void dayAndWeekUseDateEvenWhenMonthDisagrees() {
        var selected = CalendarSelection.resolve("2026-11", "2026-12-18", "week", "all", today);
        assertEquals(today, selected.anchor());
        assertEquals(YearMonth.from(today), selected.month());
    }
}
