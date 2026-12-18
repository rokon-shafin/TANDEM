package com.tandem.study;

import java.util.List;
import java.util.UUID;

public record StudyPlannerCard(String notebookTitle, StudyPageSummary summary, List<Topic> topics) {
    public record Topic(UUID id, String title, boolean completed) {}

    public StudyPlannerCard {
        topics = List.copyOf(topics);
    }

    public static StudyPlannerCard from(String notebookTitle, StudyPage page) {
        var topics = page.topics().stream().filter(topic -> !topic.archived())
                .map(topic -> new Topic(topic.id(), topic.title(), topic.completed())).toList();
        var summary = new StudyPageSummary(page.id(), page.notebookId(), page.date(),
                page.completedCount(), page.activeCount());
        return new StudyPlannerCard(notebookTitle, summary, topics);
    }
}
