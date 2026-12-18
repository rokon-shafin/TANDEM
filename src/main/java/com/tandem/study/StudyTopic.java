package com.tandem.study;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record StudyTopic(UUID id, String title, String notes, boolean archived,
                         List<CompletionEvent> history) {
    public enum Action { COMPLETE, REOPEN }

    public record CompletionEvent(UUID operationId, Action action, Instant at) {
        public CompletionEvent {
            Objects.requireNonNull(operationId, "operationId");
            Objects.requireNonNull(action, "action");
            Objects.requireNonNull(at, "at");
        }
    }

    public StudyTopic {
        Objects.requireNonNull(id, "id");
        title = StudyNotebook.requireTitle(title);
        if (notes != null && notes.length() > 2000) throw new IllegalArgumentException("Notes exceed 2000 characters.");
        history = List.copyOf(history);
        var operations = new HashSet<UUID>();
        boolean complete = false;
        for (var event : history) {
            if (!operations.add(event.operationId()) || (event.action() == Action.COMPLETE) == complete) {
                throw new IllegalArgumentException("Invalid completion history.");
            }
            complete = !complete;
        }
    }

    public boolean completed() {
        return !history.isEmpty() && history.get(history.size() - 1).action() == Action.COMPLETE;
    }

    public StudyTopic transition(CompletionEvent event) {
        Objects.requireNonNull(event, "event");
        for (var previous : history) {
            if (previous.operationId().equals(event.operationId())) {
                if (previous.action() != event.action()) throw new IllegalArgumentException("Operation action differs.");
                return this;
            }
        }
        if (archived) throw new IllegalStateException("Archived topics cannot change completion.");
        if ((event.action() == Action.COMPLETE) == completed()) {
            throw new IllegalStateException("Topic already has the requested completion state.");
        }
        var updated = new ArrayList<>(history);
        updated.add(event);
        return new StudyTopic(id, title, notes, archived, updated);
    }

    public StudyTopic edit(String title, String notes) {
        return new StudyTopic(id, title, notes, archived, history);
    }

    public StudyTopic archive() {
        return new StudyTopic(id, title, notes, true, history);
    }
}
