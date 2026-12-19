package com.tandem.api;

import com.tandem.model.LearningPath;
import com.tandem.model.LearningTopic;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.LearningPathService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Learning-path endpoints for the Android client.
 *
 * <p>A path carries a set of topics; each topic tracks its own status and practiced minutes, which
 * is what drives the path's progress figure on both clients.
 */
@RestController
@RequestMapping("/api/v1/learning")
public class LearningApiController extends ApiController {
    private final LearningPathService learning;

    public LearningApiController(UserAccountRepository users, LearningPathService learning) {
        super(users);
        this.learning = learning;
    }

    @GetMapping
    List<ApiDtos.LearningPathDto> list(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        return learning.list(viewer).stream().map(this::toDto).toList();
    }

    @PostMapping
    ApiDtos.LearningPathDto create(HttpServletRequest request, @RequestBody ApiRequests.LearningPathCreate body) {
        UserAccount viewer = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Add a title for the learning path.");
        }
        String category = body.category() == null || body.category().isBlank() ? "Learning" : body.category();
        learning.create(viewer, body.title().trim(), body.description(), category,
                parseDate(body.startDate(), viewer), parseOptionalDate(body.targetDate(), viewer), body.goalId());
        return findByTitle(body.title().trim(), viewer);
    }

    @PostMapping("/{id}/topics")
    ApiDtos.LearningPathDto addTopic(HttpServletRequest request, @PathVariable Long id,
                                     @RequestBody ApiRequests.LearningTopicCreate body) {
        UserAccount viewer = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Add a title for the topic.");
        }
        learning.addTopic(id, viewer, body.title().trim());
        return findById(id, viewer);
    }

    @PutMapping("/{id}/topics/{topicId}")
    ApiDtos.LearningPathDto updateTopic(HttpServletRequest request, @PathVariable Long id,
                                        @PathVariable Long topicId,
                                        @RequestBody ApiRequests.LearningTopicUpdate body) {
        UserAccount viewer = actor(request);
        LearningTopic.Status status = parseEnum(LearningTopic.Status.class,
                body == null ? null : body.status(), LearningTopic.Status.NOT_STARTED, "topic status");
        int minutes = body == null || body.practicedMinutes() == null ? 0 : body.practicedMinutes();
        String notes = body == null ? null : body.notes();
        learning.updateTopic(id, topicId, viewer, status, minutes, notes);
        return findById(id, viewer);
    }

    @PatchMapping("/{id}/status")
    ApiDtos.LearningPathDto setStatus(HttpServletRequest request, @PathVariable Long id,
                                      @RequestBody ApiRequests.LearningPathStatus body) {
        UserAccount viewer = actor(request);
        LearningPath.Status status = parseEnum(LearningPath.Status.class,
                body == null ? null : body.status(), LearningPath.Status.NOT_STARTED, "path status");
        learning.setPathStatus(id, viewer, status);
        return findById(id, viewer);
    }

    @DeleteMapping("/{id}")
    void delete(HttpServletRequest request, @PathVariable Long id) {
        learning.delete(id, actor(request), "Removed from the mobile app");
    }

    private ApiDtos.LearningPathDto findById(Long id, UserAccount viewer) {
        return learning.list(viewer).stream()
                .filter(view -> view.path().getId().equals(id))
                .findFirst()
                .map(this::toDto)
                .orElseThrow(() -> ApiException.notFound("That learning path is unavailable."));
    }

    private ApiDtos.LearningPathDto findByTitle(String title, UserAccount viewer) {
        return learning.list(viewer).stream()
                .filter(view -> view.path().getTitle().equals(title))
                .findFirst()
                .map(this::toDto)
                .orElseThrow(() -> ApiException.notFound("That learning path is unavailable."));
    }

    private java.time.LocalDate parseOptionalDate(String value, UserAccount viewer) {
        if (value == null || value.isBlank()) return null;
        return parseDate(value, viewer);
    }

    private ApiDtos.LearningPathDto toDto(LearningPathService.PathView view) {
        LearningPath path = view.path();
        UserAccount owner = path.getOwner();
        boolean admin = owner != null && owner.getRole() == UserAccount.Role.MASTER_ADMIN;
        List<ApiDtos.LearningTopicDto> topics = view.topics().stream()
                .map(topic -> new ApiDtos.LearningTopicDto(
                        topic.getId(),
                        topic.getTitle(),
                        topic.getStatus() == null ? null : topic.getStatus().name(),
                        topic.getPracticedMinutes(),
                        topic.getNotes()))
                .toList();
        return new ApiDtos.LearningPathDto(
                path.getId(),
                owner == null ? null : owner.getId(),
                owner == null ? null : owner.getDisplayName(),
                path.getTitle(),
                path.getDescription(),
                path.getCategory(),
                isoDate(path.getStartDate()),
                isoDate(path.getTargetDate()),
                path.getStatus() == null ? null : path.getStatus().name(),
                path.getGoal() == null ? null : path.getGoal().getId(),
                view.progress(),
                view.practiceMinutes(),
                topics,
                admin);
    }
}
