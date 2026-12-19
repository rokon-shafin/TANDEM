package com.tandem.api;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.study.StudyNotebook;
import com.tandem.study.StudyPage;
import com.tandem.study.StudyPageRevision;
import com.tandem.study.StudyTopic;
import com.tandem.study.persistence.StudyNotebookService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Study-notebook endpoints for the Android client.
 *
 * <p>The notebook domain is revision-based: every mutation carries the revision the client last
 * saw, and the server rejects the write when another device moved the page on. The Android client
 * already models this contract, so the payload shapes mirror {@code StudyPayloads}.
 */
@RestController
@RequestMapping("/api/v1/study")
public class StudyApiController extends ApiController {
    private final StudyNotebookService study;

    public StudyApiController(UserAccountRepository users, StudyNotebookService study) {
        super(users);
        this.study = study;
    }

    @GetMapping("/notebooks")
    List<ApiDtos.StudyNotebookDto> notebooks(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        return study.notebooks(viewer.getId()).stream().map(this::toNotebookDto).toList();
    }

    @PostMapping("/notebooks")
    ApiDtos.StudyNotebookDto createNotebook(HttpServletRequest request,
                                           @RequestBody ApiRequests.StudyNotebookTitle body) {
        UserAccount viewer = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Add a title for the notebook.");
        }
        return toNotebookDto(study.createNotebook(viewer.getId(), body.title().trim()));
    }

    @PutMapping("/notebooks/{id}")
    ApiDtos.StudyNotebookDto renameNotebook(HttpServletRequest request, @PathVariable String id,
                                            @RequestBody ApiRequests.StudyNotebookTitle body) {
        UserAccount viewer = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Add a title for the notebook.");
        }
        return toNotebookDto(study.renameNotebook(uuid(id), body.title().trim()));
    }

    @DeleteMapping("/notebooks/{id}")
    void archiveNotebook(HttpServletRequest request, @PathVariable String id) {
        actor(request);
        study.archiveNotebook(uuid(id));
    }

    @GetMapping("/notebooks/{id}/pages")
    List<ApiDtos.StudyPageRevisionDto> pages(HttpServletRequest request, @PathVariable String id) {
        actor(request);
        return study.pages(uuid(id)).stream().map(this::toPageDto).toList();
    }

    @PostMapping("/notebooks/{id}/pages")
    ApiDtos.StudyPageRevisionDto createPage(HttpServletRequest request, @PathVariable String id,
                                            @RequestBody ApiRequests.StudyCreatePage body) {
        UserAccount viewer = actor(request);
        LocalDate date = parseDate(body == null ? null : body.date(), viewer);
        ZoneId zone = zone(viewer);
        return toPageDto(study.createPage(uuid(id), date, zone));
    }

    @GetMapping("/pages/{id}")
    ApiDtos.StudyPageRevisionDto page(HttpServletRequest request, @PathVariable String id) {
        actor(request);
        return toPageDto(study.page(uuid(id)));
    }

    @PostMapping("/pages/{id}/topics")
    ApiDtos.StudyPageRevisionDto addTopic(HttpServletRequest request, @PathVariable String id,
                                          @RequestBody ApiRequests.StudyTopicDetails body) {
        actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Add a title for the topic.");
        }
        return toPageDto(study.addTopic(uuid(id), body.revision(), body.title().trim(), body.notes()));
    }

    @PutMapping("/pages/{id}/topics/{topicId}")
    ApiDtos.StudyPageRevisionDto editTopic(HttpServletRequest request, @PathVariable String id,
                                           @PathVariable String topicId,
                                           @RequestBody ApiRequests.StudyTopicDetails body) {
        actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Add a title for the topic.");
        }
        return toPageDto(study.editTopic(uuid(id), body.revision(), uuid(topicId), body.title().trim(), body.notes()));
    }

    @PutMapping("/pages/{id}/topics/{topicId}/move")
    ApiDtos.StudyPageRevisionDto moveTopic(HttpServletRequest request, @PathVariable String id,
                                           @PathVariable String topicId,
                                           @RequestBody ApiRequests.StudyMoveTopic body) {
        actor(request);
        return toPageDto(study.moveTopic(uuid(id), body.revision(), uuid(topicId), body.position()));
    }

    @PutMapping("/pages/{id}/topics/{topicId}/transition")
    ApiDtos.StudyPageRevisionDto transition(HttpServletRequest request, @PathVariable String id,
                                            @PathVariable String topicId,
                                            @RequestBody ApiRequests.StudyTransition body) {
        UserAccount viewer = actor(request);
        StudyTopic.Action action = parseEnum(StudyTopic.Action.class,
                body == null ? null : body.action(), StudyTopic.Action.COMPLETE, "topic action");
        UUID operationId = body == null || body.operationId() == null || body.operationId().isBlank()
                ? UUID.randomUUID() : uuid(body.operationId());
        return toPageDto(study.transition(uuid(id), body.revision(), uuid(topicId), operationId, action, viewer.getId()));
    }

    @DeleteMapping("/pages/{id}/topics/{topicId}")
    ApiDtos.StudyPageRevisionDto archiveTopic(HttpServletRequest request, @PathVariable String id,
                                              @PathVariable String topicId,
                                              @RequestBody ApiRequests.StudyRevision body) {
        actor(request);
        long revision = body == null ? 0 : body.revision();
        return toPageDto(study.archiveTopic(uuid(id), revision, uuid(topicId)));
    }

    @DeleteMapping("/pages/{id}")
    void archivePage(HttpServletRequest request, @PathVariable String id,
                     @RequestBody ApiRequests.StudyRevision body) {
        actor(request);
        study.archivePage(uuid(id), body == null ? 0 : body.revision());
    }

    @GetMapping("/planner")
    List<ApiDtos.StudyPlannerCardDto> planner(HttpServletRequest request,
                                              @RequestParam(name = "date", required = false) String date) {
        UserAccount viewer = actor(request);
        LocalDate day = parseDate(date, viewer);
        return study.plannerCards(viewer.getId(), day).stream().map(this::toPlannerCard).toList();
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("That identifier is not valid.");
        }
    }

    private ApiDtos.StudyNotebookDto toNotebookDto(StudyNotebookService.NotebookView view) {
        return new ApiDtos.StudyNotebookDto(
                view.notebook().id().toString(),
                view.notebook().title(),
                iso(view.archivedAt()));
    }

    private ApiDtos.StudyPageRevisionDto toPageDto(StudyNotebookService.PageView view) {
        StudyPageRevision revision = view.revision();
        StudyPage page = revision.page();
        List<ApiDtos.StudyTopicDto> topics = page.topics().stream()
                .map(topic -> new ApiDtos.StudyTopicDto(
                        topic.id().toString(),
                        topic.title(),
                        topic.notes(),
                        topic.archived(),
                        topic.history().stream()
                                .map(event -> new ApiDtos.StudyCompletionDto(
                                        event.operationId().toString(),
                                        event.action().name(),
                                        iso(event.at())))
                                .toList()))
                .toList();
        return new ApiDtos.StudyPageRevisionDto(
                new ApiDtos.StudyPageDto(
                        page.id().toString(),
                        page.notebookId().toString(),
                        isoDate(page.date()),
                        page.zone().getId(),
                        topics),
                revision.version(),
                iso(view.archivedAt()));
    }

    private ApiDtos.StudyPlannerCardDto toPlannerCard(com.tandem.study.StudyPlannerCard card) {
        return new ApiDtos.StudyPlannerCardDto(
                card.notebookTitle(),
                new ApiDtos.StudyPlannerSummaryDto(
                        card.summary().pageId().toString(),
                        card.summary().notebookId().toString(),
                        isoDate(card.summary().date()),
                        card.summary().completed(),
                        card.summary().total()),
                card.topics().stream()
                        .map(topic -> new ApiDtos.StudyPlannerTopicDto(
                                topic.id().toString(), topic.title(), topic.completed()))
                        .toList());
    }

}
