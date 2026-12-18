package com.tandem.study;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static com.tandem.study.StudyTopic.Action.*;
import static org.junit.jupiter.api.Assertions.*;

class StudyPageTest {
    private StudyTopic topic(String title) {
        return new StudyTopic(UUID.randomUUID(), title, null, false, List.of());
    }

    private StudyPage page(UUID notebook, LocalDate date) {
        return new StudyPage(UUID.randomUUID(), notebook, date, ZoneId.of("Asia/Dhaka"), List.of());
    }

    private StudyTopic.CompletionEvent event(StudyTopic.Action action) {
        return new StudyTopic.CompletionEvent(UUID.randomUUID(), action, Instant.parse("2026-12-18T12:00:00Z"));
    }

    @Test
    void completionAndReopenKeepHistoryAndRetryDoesNotChangeState() {
        var topic = topic("Read chapter");
        var complete = event(COMPLETE);
        var finished = topic.transition(complete);
        var reopened = finished.transition(event(REOPEN));
        assertFalse(reopened.completed());
        assertEquals(2, reopened.history().size());
        assertSame(reopened, reopened.transition(complete));
        assertThrows(IllegalArgumentException.class, () -> reopened.transition(
                new StudyTopic.CompletionEvent(complete.operationId(), REOPEN, complete.at())));
    }

    @Test
    void datedPagesRemainIndependentAndArchivePreservesHistory() {
        UUID notebook = UUID.randomUUID();
        var topic = topic("Practice");
        var yesterday = page(notebook, LocalDate.of(2026, 12, 17)).add(topic);
        var today = page(notebook, LocalDate.of(2026, 12, 18)).add(topic("Review"));
        var complete = event(COMPLETE);
        var changed = today.update(today.topics().get(0).id(), t -> t.transition(complete).archive());
        assertEquals(1, yesterday.activeCount());
        assertEquals(0, yesterday.completedCount());
        assertEquals(0, changed.activeCount());
        assertEquals(1, changed.topics().get(0).history().size());
        assertThrows(IllegalStateException.class, () -> changed.topics().get(0).transition(event(REOPEN)));
    }

    @Test
    void orderingAndProgressUseActiveTopics() {
        var first = topic("First");
        var second = topic("Second");
        var page = page(UUID.randomUUID(), LocalDate.of(2026, 12, 18)).add(first).add(second);
        var changed = page.move(second.id(), 0).update(second.id(), t -> t.transition(event(COMPLETE)));
        assertEquals(second.id(), changed.topics().get(0).id());
        assertEquals(2, changed.activeCount());
        assertEquals(1, changed.completedCount());
        assertThrows(IllegalArgumentException.class, () -> page.add(first));
        assertThrows(IllegalArgumentException.class, () -> page.move(first.id(), 2));
    }

    @Test
    void plannerSummariesUseTheStoredDateAndActiveTopics() {
        var date = LocalDate.of(2026, 12, 18);
        var topic = topic("Read");
        var page = page(UUID.randomUUID(), date).add(topic)
                .update(topic.id(), t -> t.transition(event(COMPLETE)));
        var summaries = StudyPageSummary.forDate(List.of(page, page(UUID.randomUUID(), date.plusDays(1))), date);
        assertEquals(1, summaries.size());
        assertEquals(page.id(), summaries.get(0).pageId());
        assertEquals(100, summaries.get(0).percent());
        assertThrows(IllegalArgumentException.class, () -> page.update(topic.id(),
                t -> new StudyTopic(t.id(), t.title(), t.notes(), false, List.of())));
    }

    @Test
    void staleRevisionCannotOverwriteAChangedPage() {
        var revision = new StudyPageRevision(page(UUID.randomUUID(), LocalDate.of(2026, 12, 18)), 0);
        var changed = revision.apply(0, p -> p.add(topic("Read")));
        var conflict = assertThrows(StudyPageRevision.RevisionConflict.class,
                () -> changed.apply(0, p -> p.add(topic("Review"))));
        assertEquals(1, conflict.currentVersion());
        assertEquals(1, changed.page().activeCount());
    }

    @Test
    void rejectsInvalidTitlesAndHistories() {
        assertThrows(IllegalArgumentException.class, () -> new StudyNotebook(UUID.randomUUID(), " "));
        var event = event(REOPEN);
        assertThrows(IllegalArgumentException.class, () -> new StudyTopic(
                UUID.randomUUID(), "Topic", null, false, List.of(event)));
    }
}
