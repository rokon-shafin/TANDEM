package com.tandem.study;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record StudyPageSummary(UUID pageId, UUID notebookId, LocalDate date, long completed, long total) {
    public static List<StudyPageSummary> forDate(List<StudyPage> pages, LocalDate date) {
        return pages.stream().filter(page -> page.date().equals(date))
                .map(page -> new StudyPageSummary(page.id(), page.notebookId(), page.date(),
                        page.completedCount(), page.activeCount()))
                .toList();
    }

    public long remaining() {
        return total - completed;
    }

    public int percent() {
        return total == 0 ? 0 : (int) Math.round(100.0 * completed / total);
    }
}
