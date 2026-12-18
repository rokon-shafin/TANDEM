package com.tandem.study.transport;

import com.tandem.study.*;
import com.tandem.study.persistence.StudyNotebookService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Transport shapes for future Study Notebook handlers. No routes are registered here. */
public final class StudyPayloads {
    private StudyPayloads() {}

    public record Notebook(UUID id, String title, String archivedAt) {}
    public record Completion(UUID operationId, StudyTopic.Action action, String at) {}
    public record Topic(UUID id, String title, String notes, boolean archived, List<Completion> history) {}
    public record Page(UUID id, UUID notebookId, String date, String zone, List<Topic> topics) {}
    public record PageRevision(Page page, long version, String archivedAt) {}
    public record PlannerSummary(UUID pageId, UUID notebookId, String date, long completed, long total) {}
    public record PlannerTopic(UUID id, String title, boolean completed) {}
    public record PlannerCard(String notebookTitle, PlannerSummary summary, List<PlannerTopic> topics) {}
    public record HistoryEntry(Completion event, long actorId) {}

    public record NotebookTitle(@NotBlank @Size(max = 160) String title) {}
    public record CreatePage(@NotNull LocalDate date, @NotBlank @Size(max = 100) String zone) {}
    public record TopicDetails(@PositiveOrZero long revision, @NotBlank @Size(max = 160) String title,
                               @Size(max = 2000) String notes) {}
    public record MoveTopic(@PositiveOrZero long revision, @PositiveOrZero int position) {}
    public record Transition(@PositiveOrZero long revision, @NotNull UUID operationId,
                             @NotNull StudyTopic.Action action) {}
    public record Revision(@PositiveOrZero long revision) {}

    public static Notebook notebook(StudyNotebookService.NotebookView view) {
        return new Notebook(view.notebook().id(), view.notebook().title(),
                view.archivedAt() == null ? null : view.archivedAt().toString());
    }

    public static PageRevision page(StudyNotebookService.PageView view) {
        var revision = view.revision();
        var page = revision.page();
        var topics = page.topics().stream().map(topic -> new Topic(topic.id(), topic.title(), topic.notes(),
                topic.archived(), topic.history().stream().map(StudyPayloads::completion).toList())).toList();
        return new PageRevision(new Page(page.id(), page.notebookId(), page.date().toString(),
                page.zone().getId(), topics), revision.version(),
                view.archivedAt() == null ? null : view.archivedAt().toString());
    }

    public static Completion completion(StudyTopic.CompletionEvent event) {
        return new Completion(event.operationId(), event.action(), event.at().toString());
    }

    public static PlannerSummary planner(StudyPageSummary summary) {
        return new PlannerSummary(summary.pageId(), summary.notebookId(), summary.date().toString(),
                summary.completed(), summary.total());
    }

    public static PlannerCard plannerCard(StudyPlannerCard card) {
        return new PlannerCard(card.notebookTitle(), planner(card.summary()),
                card.topics().stream().map(topic -> new PlannerTopic(topic.id(), topic.title(), topic.completed())).toList());
    }

    public static HistoryEntry history(StudyNotebookService.RecordedCompletion entry) {
        return new HistoryEntry(completion(entry.event()), entry.actorId());
    }
}
