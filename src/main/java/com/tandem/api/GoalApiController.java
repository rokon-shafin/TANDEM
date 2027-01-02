package com.tandem.api;

import com.tandem.model.Goal;
import com.tandem.model.GoalMilestone;
import com.tandem.model.UserAccount;
import com.tandem.repository.GoalMilestoneRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.GoalService;
import com.tandem.service.MemberDataVisibilityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Goal and goal-milestone endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1/goals")
public class GoalApiController extends ApiController {
    private final GoalRepository goals;
    private final GoalMilestoneRepository milestones;
    private final GoalService goalService;
    private final MemberDataVisibilityService visibility;

    public GoalApiController(UserAccountRepository users, GoalRepository goals,
                             GoalMilestoneRepository milestones, GoalService goalService,
                             MemberDataVisibilityService visibility) {
        super(users);
        this.goals = goals;
        this.milestones = milestones;
        this.goalService = goalService;
        this.visibility = visibility;
    }

    @GetMapping
    List<ApiDtos.GoalDto> list(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        return goals.findVisibleTo(viewer.getId(), admin).stream()
                .filter(goal -> goal.getDeletedAt() == null)
                .map(goal -> dto(goal, viewer))
                .toList();
    }

    @PostMapping
    ApiDtos.GoalDto create(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                           @RequestBody ApiRequests.GoalCreate body, HttpServletRequest request) {
        UserAccount owner = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a goal title.");
        }
        Goal.GoalType type = parseEnum(Goal.GoalType.class, body.goalType(), Goal.GoalType.CUSTOM, "goal type");
        Goal goal = goalService.create(body.title(), body.description(), type, dateOf(body.targetDate()),
                categoryOf(body.category()), Boolean.TRUE.equals(body.shared()), owner,
                Boolean.TRUE.equals(body.hiddenFromMembers()));
        return dto(goal, owner);
    }

    @PatchMapping("/{id}/progress")
    ResponseEntity<Void> updateProgress(@PathVariable Long id,
                                         @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                         @RequestBody ApiRequests.GoalProgress body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null) throw ApiException.badRequest("A progress value is required.");
        goalService.updateProgress(id, body.value(), actor);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                HttpServletRequest request) {
        UserAccount actor = actor(request);
        goalService.softDelete(id, "Removed from the mobile app", actor);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/milestones")
    List<ApiDtos.GoalMilestoneDto> goalMilestones(@PathVariable Long id, HttpServletRequest request) {
        UserAccount viewer = actor(request);
        Goal goal = goals.findWithOwnerById(id)
                .orElseThrow(() -> ApiException.notFound("That goal could not be found."));
        requireReadable(goal, viewer);
        return milestones.findAllByGoalIdOrderByTargetDateAsc(id).stream()
                .map(milestone -> milestoneDto(milestone, goal, viewer))
                .toList();
    }

    @PostMapping("/{id}/milestones")
    ResponseEntity<Void> createMilestone(@PathVariable Long id,
                                         @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                         @RequestBody ApiRequests.GoalMilestoneWrite body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a milestone title.");
        }
        goalService.addMilestone(id, body.title(), body.description(), dateOf(body.targetDate()), actor);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/milestones/{milestoneId}")
    ResponseEntity<Void> updateMilestone(@PathVariable Long milestoneId,
                                         @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                         @RequestBody ApiRequests.GoalMilestoneWrite body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        GoalMilestone milestone = milestones.findById(milestoneId)
                .orElseThrow(() -> ApiException.notFound("That milestone could not be found."));
        requireWritable(milestone.getGoal(), actor, MemberDataVisibilityService.Operation.EDIT);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a milestone title.");
        }
        Goal goal = milestone.getGoal();
        milestone.replaceDetails(body.title().trim(), body.description(), dateOf(body.targetDate()));
        milestones.save(milestone);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/milestones/{milestoneId}/complete")
    ResponseEntity<Void> completeMilestone(@PathVariable Long milestoneId,
                                           @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                           HttpServletRequest request) {
        UserAccount actor = actor(request);
        goalService.completeMilestone(milestoneId, actor);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/milestones/{milestoneId}")
    ResponseEntity<Void> deleteMilestone(@PathVariable Long milestoneId,
                                         @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                         HttpServletRequest request) {
        UserAccount actor = actor(request);
        GoalMilestone milestone = milestones.findById(milestoneId)
                .orElseThrow(() -> ApiException.notFound("That milestone could not be found."));
        requireWritable(milestone.getGoal(), actor, MemberDataVisibilityService.Operation.DELETE);
        milestones.delete(milestone);
        return ResponseEntity.noContent().build();
    }

    ApiDtos.GoalDto dto(Goal goal, UserAccount viewer) {
        boolean canCreate = visibility.allows(goal.getOwner(), viewer, "GOALS", MemberDataVisibilityService.Operation.CREATE);
        boolean canEdit = visibility.allows(goal.getOwner(), viewer, "GOALS", MemberDataVisibilityService.Operation.EDIT);
        boolean canDelete = visibility.allows(goal.getOwner(), viewer, "GOALS", MemberDataVisibilityService.Operation.DELETE);
        List<ApiDtos.GoalMilestoneDto> milestoneDtos = milestones
                .findAllByGoalIdOrderByTargetDateAsc(goal.getId()).stream()
                .map(milestone -> milestoneDto(milestone, goal, viewer))
                .toList();
        return new ApiDtos.GoalDto(goal.getId(),
                goal.getOwner() == null ? null : goal.getOwner().getId(),
                goal.getOwner() == null ? "" : goal.getOwner().getDisplayName(),
                goal.getTitle(), goal.getDescription(), goal.getCategory(), goal.getGoalType().name(),
                isoDate(goal.getTargetDate()), goal.getProgress(), goal.getStatus().name(),
                canCreate, canEdit, canDelete, milestoneDtos);
    }

    private ApiDtos.GoalMilestoneDto milestoneDto(GoalMilestone milestone, Goal goal, UserAccount viewer) {
        boolean canCreate = visibility.allows(goal.getOwner(), viewer, "GOALS", MemberDataVisibilityService.Operation.CREATE);
        boolean canEdit = visibility.allows(goal.getOwner(), viewer, "GOALS", MemberDataVisibilityService.Operation.EDIT);
        boolean canDelete = visibility.allows(goal.getOwner(), viewer, "GOALS", MemberDataVisibilityService.Operation.DELETE);
        return new ApiDtos.GoalMilestoneDto(milestone.getId(), milestone.getTitle(), milestone.getDescription(),
                isoDate(milestone.getTargetDate()), milestone.isCompleted(), canCreate, canEdit, canDelete);
    }

    private void requireReadable(Goal goal, UserAccount viewer) {
        if (!visibility.allows(goal.getOwner(), viewer, "GOALS", MemberDataVisibilityService.Operation.VIEW)) {
            throw ApiException.forbidden("That goal is hidden from members.");
        }
    }

    private void requireWritable(Goal goal, UserAccount actor) {
        requireWritable(goal, actor, MemberDataVisibilityService.Operation.EDIT);
    }

    private void requireWritable(Goal goal, UserAccount actor, MemberDataVisibilityService.Operation operation) {
        if (!visibility.allows(goal.getOwner(), actor, "GOALS", operation)) {
            throw ApiException.forbidden("Only the owner can change this goal.");
        }
    }

    private static LocalDate dateOf(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use an ISO date such as 2026-01-31.");
        }
    }

    private static String categoryOf(String value) {
        return value == null || value.isBlank() ? "Personal" : value.trim();
    }
}
