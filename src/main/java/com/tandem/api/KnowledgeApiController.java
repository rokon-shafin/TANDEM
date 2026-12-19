package com.tandem.api;

import com.tandem.model.KnowledgeItem;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.KnowledgeService;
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

import java.util.List;

/**
 * Knowledge-base endpoints for the Android client.
 *
 * <p>Search is scoped to what the signed-in member may see, matching the web knowledge screen.
 */
@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeApiController extends ApiController {
    private final KnowledgeService knowledge;

    public KnowledgeApiController(UserAccountRepository users, KnowledgeService knowledge) {
        super(users);
        this.knowledge = knowledge;
    }

    @GetMapping
    List<ApiDtos.KnowledgeItemDto> search(HttpServletRequest request,
                                          @RequestParam(name = "q", defaultValue = "") String query) {
        UserAccount viewer = actor(request);
        return knowledge.search(viewer, query).stream()
                .map(item -> toDto(item, viewer))
                .toList();
    }

    @PostMapping
    ApiDtos.KnowledgeItemDto create(HttpServletRequest request, @RequestBody ApiRequests.KnowledgeCreate body) {
        UserAccount viewer = actor(request);
        KnowledgeItem.Type type = parseEnum(KnowledgeItem.Type.class, body.type(), KnowledgeItem.Type.NOTE, "knowledge type");
        String category = body.category() == null || body.category().isBlank() ? "General" : body.category();
        Long id = knowledge.create(viewer, requireTitle(body.title()), body.content(), type, category,
                body.tags(), body.url(), body.learningPathId(), body.taskId(), body.goalId());
        return findOne(id, viewer);
    }

    @PutMapping("/{id}")
    ApiDtos.KnowledgeItemDto update(HttpServletRequest request, @PathVariable Long id,
                                    @RequestBody ApiRequests.KnowledgeCreate body) {
        UserAccount viewer = actor(request);
        KnowledgeItem.Type type = parseEnum(KnowledgeItem.Type.class, body.type(), KnowledgeItem.Type.NOTE, "knowledge type");
        String category = body.category() == null || body.category().isBlank() ? "General" : body.category();
        knowledge.update(id, viewer, requireTitle(body.title()), body.content(), type, category,
                body.tags(), body.url(), body.learningPathId(), body.taskId(), body.goalId());
        return findOne(id, viewer);
    }

    @DeleteMapping("/{id}")
    void delete(HttpServletRequest request, @PathVariable Long id) {
        knowledge.delete(id, actor(request), "Removed from the mobile app");
    }

    private ApiDtos.KnowledgeItemDto findOne(Long id, UserAccount viewer) {
        return knowledge.search(viewer, "").stream()
                .filter(item -> item.getId().equals(id))
                .findFirst()
                .map(item -> toDto(item, viewer))
                .orElseThrow(() -> ApiException.notFound("That knowledge note is unavailable."));
    }

    private static String requireTitle(String title) {
        if (title == null || title.isBlank()) throw ApiException.badRequest("Add a title for the note.");
        if (title.length() > 200) throw ApiException.badRequest("Titles must be 200 characters or fewer.");
        return title.trim();
    }

    private static ApiDtos.KnowledgeItemDto toDto(KnowledgeItem item, UserAccount viewer) {
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        boolean owner = item.getOwner() != null && item.getOwner().getId().equals(viewer.getId());
        return new ApiDtos.KnowledgeItemDto(
                item.getId(),
                item.getOwner() == null ? null : item.getOwner().getId(),
                item.getOwner() == null ? null : item.getOwner().getDisplayName(),
                item.getTitle(),
                item.getContent(),
                item.getType() == null ? null : item.getType().name(),
                item.getCategory(),
                item.getTags(),
                item.getUrl(),
                item.getLearningPath() == null ? null : item.getLearningPath().getId(),
                item.getTask() == null ? null : item.getTask().getId(),
                item.getGoal() == null ? null : item.getGoal().getId(),
                admin || owner,
                admin,
                iso(item.getCreatedAt()));
    }
}
