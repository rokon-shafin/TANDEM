package com.tandem.study.persistence;

import com.tandem.study.*;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;
import java.util.function.UnaryOperator;

/** Internal persistence operations. Callers must establish access before invoking them. */
@Service
public class StudyNotebookService {
    public record NotebookView(StudyNotebook notebook, long ownerId, Instant archivedAt) {}
    public record PageView(StudyPageRevision revision, Instant archivedAt) {
        public StudyPageSummary summary() {
            return revision.page().summary();
        }
    }
    public record RecordedCompletion(StudyTopic.CompletionEvent event, long actorId) {}

    private final NotebookRepository notebooks;
    private final PageRepository pages;
    private final TopicRepository topics;
    private final CompletionRepository completions;
    private final EntityManager em;
    private final Clock clock;

    public StudyNotebookService(NotebookRepository notebooks, PageRepository pages, TopicRepository topics,
                                CompletionRepository completions, EntityManager em, Clock clock) {
        this.notebooks = notebooks;
        this.pages = pages;
        this.topics = topics;
        this.completions = completions;
        this.em = em;
        this.clock = clock;
    }

    @Transactional
    public NotebookView createNotebook(long ownerId, String title) {
        if (ownerId <= 0) throw new IllegalArgumentException("Invalid owner ID.");
        var notebook = new StudyNotebook(UUID.randomUUID(), title);
        var row = new NotebookRow(notebook.id(), ownerId, notebook.title(), clock.instant());
        em.persist(row);
        return view(row);
    }

    @Transactional(readOnly = true)
    public List<NotebookView> notebooks(long ownerId) {
        return notebooks.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream().map(this::view).toList();
    }

    @Transactional
    public NotebookView renameNotebook(UUID id, String title) {
        var row = notebook(id);
        requireActive(row);
        row.title = new StudyNotebook(id, title).title();
        return view(row);
    }

    @Transactional
    public void archiveNotebook(UUID id) {
        var row = notebook(id);
        if (row.archivedAt == null) row.archivedAt = clock.instant();
    }

    @Transactional
    public NotebookView restoreNotebook(UUID id) {
        var row = notebook(id);
        row.archivedAt = null;
        return view(row);
    }

    @Transactional
    public PageView createPage(UUID notebookId, LocalDate date, ZoneId zone) {
        requireActive(notebook(notebookId));
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(zone, "zone");
        if (pages.findByNotebookIdAndDate(notebookId, date).isPresent()) {
            throw new IllegalArgumentException("A page already exists for this date.");
        }
        var row = new PageRow(UUID.randomUUID(), notebookId, date, zone.getId(), clock.instant());
        em.persist(row);
        return new PageView(new StudyPageRevision(new StudyPage(row.id, notebookId, date, zone, List.of()), 0), null);
    }

    @Transactional(readOnly = true)
    public PageView page(UUID id) {
        return load(pages.findById(id).orElseThrow());
    }

    @Transactional(readOnly = true)
    public List<PageView> pages(UUID notebookId) {
        return pages.findByNotebookIdOrderByDateDesc(notebookId).stream().map(this::load).toList();
    }

    @Transactional(readOnly = true)
    public Map<UUID, List<PageView>> pagesForNotebooks(List<UUID> notebookIds) {
        if (notebookIds.isEmpty()) return Map.of();
        var rows = pages.findByNotebookIdInOrderByDateDesc(notebookIds);
        var grouped = new LinkedHashMap<UUID, List<PageView>>();
        for (var view : loadAll(rows)) {
            grouped.computeIfAbsent(view.revision().page().notebookId(), ignored -> new ArrayList<>()).add(view);
        }
        return grouped;
    }

    @Transactional(readOnly = true)
    public List<StudyPageSummary> plannerSummaries(List<UUID> notebookIds, LocalDate date) {
        if (notebookIds.isEmpty()) return List.of();
        var rows = pages.findByNotebookIdInAndDateAndArchivedAtIsNull(notebookIds, date).stream()
                .filter(p -> notebook(p.notebookId).archivedAt == null).toList();
        var dated = loadAll(rows).stream().map(view -> view.revision().page()).toList();
        return StudyPageSummary.forDate(dated, date);
    }

    @Transactional(readOnly = true)
    public List<StudyPlannerCard> plannerCards(long ownerId, LocalDate date) {
        var active = notebooks.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
                .filter(notebook -> notebook.archivedAt == null).toList();
        if (active.isEmpty()) return List.of();
        var titles = new HashMap<UUID, String>();
        for (var notebook : active) titles.put(notebook.id, notebook.title);
        var rows = pages.findByNotebookIdInAndDateAndArchivedAtIsNull(List.copyOf(titles.keySet()), date);
        return loadAll(rows).stream().map(view -> StudyPlannerCard.from(
                        titles.get(view.revision().page().notebookId()), view.revision().page()))
                .sorted(Comparator.comparing(StudyPlannerCard::notebookTitle)
                        .thenComparing(card -> card.summary().pageId()))
                .toList();
    }

    @Transactional
    public PageView addTopic(UUID pageId, long expected, String title, String notes) {
        var topic = new StudyTopic(UUID.randomUUID(), title, notes, false, List.of());
        return change(pageId, expected, page -> page.add(topic), 0);
    }

    @Transactional
    public PageView editTopic(UUID pageId, long expected, UUID topicId, String title, String notes) {
        return change(pageId, expected, page -> page.update(topicId, t -> t.edit(title, notes)), 0);
    }

    @Transactional
    public PageView archiveTopic(UUID pageId, long expected, UUID topicId) {
        return change(pageId, expected, page -> page.update(topicId, StudyTopic::archive), 0);
    }

    @Transactional
    public PageView moveTopic(UUID pageId, long expected, UUID topicId, int position) {
        return change(pageId, expected, page -> page.move(topicId, position), 0);
    }

    @Transactional
    public PageView transition(UUID pageId, long expected, UUID topicId,
                               UUID operationId, StudyTopic.Action action, long actorId) {
        if (actorId <= 0) throw new IllegalArgumentException("Invalid actor ID.");
        var event = new StudyTopic.CompletionEvent(operationId, action, clock.instant());
        return change(pageId, expected, page -> page.update(topicId, t -> t.transition(event)), actorId, topicId, event);
    }

    @Transactional
    public void archivePage(UUID pageId, long expected) {
        var row = pages.lockPage(pageId).orElseThrow();
        if (row.revision != expected) throw new StudyPageRevision.RevisionConflict(row.revision);
        if (row.archivedAt == null) {
            row.archivedAt = clock.instant();
            row.revision = Math.incrementExact(row.revision);
        }
    }

    @Transactional
    public PageView restorePage(UUID pageId, long expected) {
        var row = pages.lockPage(pageId).orElseThrow();
        requireActive(notebook(row.notebookId));
        if (row.revision != expected) throw new StudyPageRevision.RevisionConflict(row.revision);
        if (row.archivedAt != null) {
            row.archivedAt = null;
            row.revision = Math.incrementExact(row.revision);
        }
        return load(row);
    }

    @Transactional(readOnly = true)
    public List<RecordedCompletion> history(UUID topicId) {
        return completions.findByTopicIdInOrderByTopicIdAscSequenceAsc(List.of(topicId)).stream()
                .map(row -> new RecordedCompletion(event(row), row.actorId)).toList();
    }

    private PageView change(UUID id, long expected, UnaryOperator<StudyPage> update, long actorId) {
        return change(id, expected, update, actorId, null, null);
    }

    private PageView change(UUID id, long expected, UnaryOperator<StudyPage> update, long actorId,
                            UUID topicId, StudyTopic.CompletionEvent retry) {
        var row = pages.lockPage(id).orElseThrow();
        requireActive(notebook(row.notebookId));
        if (row.archivedAt != null) throw new IllegalStateException("Page is archived.");
        var before = load(row).revision();
        if (retry != null) {
            var topic = before.page().topics().stream().filter(t -> t.id().equals(topicId)).findFirst().orElseThrow();
            for (var prior : topic.history()) {
                if (prior.operationId().equals(retry.operationId())) {
                    if (prior.action() != retry.action()) throw new IllegalArgumentException("Operation action differs.");
                    return new PageView(before, null);
                }
            }
        }
        var after = before.apply(expected, update);
        if (before == after) return new PageView(after, null);

        var stored = new HashMap<UUID, TopicRow>();
        for (var topic : topics.findByPageIdOrderByPositionAscIdAsc(id)) stored.put(topic.id, topic);
        var old = new HashMap<UUID, StudyTopic>();
        for (var topic : before.page().topics()) old.put(topic.id(), topic);
        int position = 0;
        for (var topic : after.page().topics()) {
            var entity = stored.get(topic.id());
            if (entity == null) {
                entity = new TopicRow(topic.id(), id, topic.title(), topic.notes(), position);
                em.persist(entity);
            }
            entity.title = topic.title();
            entity.notes = topic.notes();
            entity.archived = topic.archived();
            entity.position = position++;
        }
        em.flush();
        for (var topic : after.page().topics()) {
            int previous = old.containsKey(topic.id()) ? old.get(topic.id()).history().size() : 0;
            for (int i = previous; i < topic.history().size(); i++) {
                if (actorId <= 0) throw new IllegalStateException("Completion actor is required.");
                em.persist(new CompletionRow(UUID.randomUUID(), topic.id(), topic.history().get(i), i, actorId));
            }
        }
        row.revision = after.version();
        return new PageView(after, null);
    }

    private PageView load(PageRow row) {
        return loadAll(List.of(row)).get(0);
    }

    private List<PageView> loadAll(List<PageRow> rows) {
        if (rows.isEmpty()) return List.of();
        var topicRows = topics.findByPageIdInOrderByPageIdAscPositionAscIdAsc(rows.stream().map(p -> p.id).toList());
        var byPage = new HashMap<UUID, List<TopicRow>>();
        for (var topic : topicRows) byPage.computeIfAbsent(topic.pageId, ignored -> new ArrayList<>()).add(topic);
        var histories = new HashMap<UUID, List<StudyTopic.CompletionEvent>>();
        if (!topicRows.isEmpty()) {
            for (var event : completions.findByTopicIdInOrderByTopicIdAscSequenceAsc(
                    topicRows.stream().map(t -> t.id).toList())) {
                histories.computeIfAbsent(event.topicId, ignored -> new ArrayList<>()).add(event(event));
            }
        }
        return rows.stream().map(row -> {
            var items = byPage.getOrDefault(row.id, List.of()).stream()
                    .map(t -> new StudyTopic(t.id, t.title, t.notes, t.archived,
                            histories.getOrDefault(t.id, List.of()))).toList();
            var page = new StudyPage(row.id, row.notebookId, row.date, ZoneId.of(row.zone), items);
            return new PageView(new StudyPageRevision(page, row.revision), row.archivedAt);
        }).toList();
    }

    private StudyTopic.CompletionEvent event(CompletionRow row) {
        return new StudyTopic.CompletionEvent(row.operationId, row.action, row.at);
    }

    private NotebookRow notebook(UUID id) {
        return notebooks.findById(id).orElseThrow();
    }

    private void requireActive(NotebookRow row) {
        if (row.archivedAt != null) throw new IllegalStateException("Notebook is archived.");
    }

    private NotebookView view(NotebookRow row) {
        return new NotebookView(new StudyNotebook(row.id, row.title), row.ownerId, row.archivedAt);
    }
}
