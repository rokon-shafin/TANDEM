package com.tandem.controller;

import java.time.LocalDate;
import java.time.YearMonth;

record CalendarSelection(LocalDate anchor, YearMonth month, String view, String filter, String notice) {
    static CalendarSelection resolve(String rawMonth, String rawDate, String rawView, String rawFilter, LocalDate today) {
        boolean invalid = false;
        LocalDate date = null;
        YearMonth month = null;
        if (rawDate != null && !rawDate.isBlank()) {
            try {
                if (!rawDate.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException();
                date = LocalDate.parse(rawDate);
                if (date.getYear() < 1) throw new IllegalArgumentException();
            } catch (RuntimeException failure) {
                date = null;
                invalid = true;
            }
        }
        if (rawMonth != null && !rawMonth.isBlank()) {
            try {
                if (!rawMonth.matches("[0-9]{4}-[0-9]{2}")) throw new IllegalArgumentException();
                month = YearMonth.parse(rawMonth);
                if (month.getYear() < 1) throw new IllegalArgumentException();
            } catch (RuntimeException failure) {
                month = null;
                invalid = true;
            }
        }
        String view = switch (rawView == null ? "" : rawView) {
            case "day", "week", "agenda", "month" -> rawView;
            default -> "month";
        };
        String filter = "mine".equals(rawFilter) ? "mine" : "all";
        LocalDate anchor = date == null ? today : date;
        if (month != null && (view.equals("month") || view.equals("agenda"))) {
            if (!YearMonth.from(anchor).equals(month)) anchor = month.atDay(1);
        } else {
            month = YearMonth.from(anchor);
        }
        return new CalendarSelection(anchor, month, view, filter,
                invalid ? "The calendar date was invalid. Showing the available date." : null);
    }
}
