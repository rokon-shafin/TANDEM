package com.tandem.study;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;

public record StudyPage(UUID id, UUID notebookId, LocalDate date, ZoneId zone, List<StudyTopic> topics) {
    public StudyPage {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(notebookId, "notebookId");
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(zone, "zone");
        topics = List.copyOf(topics);
        var ids = new HashSet<UUID>();
        for (var topic : topics) {
            if (!ids.add(topic.id())) throw new IllegalArgumentException("Duplicate topic ID.");
        }
    }

    public StudyPage add(StudyTopic topic) {
        var updated = new ArrayList<>(topics);
        updated.add(Objects.requireNonNull(topic, "topic"));
        return withTopics(updated);
    }

    public StudyPage update(UUID topicId, UnaryOperator<StudyTopic> change) {
        var updated = new ArrayList<>(topics);
        int index = indexOf(topicId);
        StudyTopic replacement = Objects.requireNonNull(change.apply(updated.get(index)), "topic");
        if (!replacement.id().equals(topicId)) throw new IllegalArgumentException("Topic ID cannot change.");
        StudyTopic previous = updated.get(index);
        if (replacement.history().size() < previous.history().size()
                || !replacement.history().subList(0, previous.history().size()).equals(previous.history())) {
            throw new IllegalArgumentException("Completion history cannot be removed or rewritten.");
        }
        updated.set(index, replacement);
        return withTopics(updated);
    }

    public StudyPage move(UUID topicId, int position) {
        if (position < 0 || position >= topics.size()) throw new IllegalArgumentException("Invalid position.");
        var updated = new ArrayList<>(topics);
        var topic = updated.remove(indexOf(topicId));
        updated.add(position, topic);
        return withTopics(updated);
    }

    public long activeCount() {
        return topics.stream().filter(t -> !t.archived()).count();
    }

    public long completedCount() {
        return topics.stream().filter(t -> !t.archived() && t.completed()).count();
    }

    public StudyPageSummary summary() {
        return new StudyPageSummary(id, notebookId, date, completedCount(), activeCount());
    }

    private int indexOf(UUID topicId) {
        for (int i = 0; i < topics.size(); i++) {
            if (topics.get(i).id().equals(topicId)) return i;
        }
        throw new IllegalArgumentException("Topic not found.");
    }

    private StudyPage withTopics(List<StudyTopic> updated) {
        return new StudyPage(id, notebookId, date, zone, updated);
    }
}
