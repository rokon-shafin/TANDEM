package com.tandem.api;

import com.tandem.model.Goal;
import com.tandem.model.GoalMilestone;
import com.tandem.model.TaskCategory;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.GoalMilestoneRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.GoalService;
import com.tandem.service.MemberDataVisibilityService;
import com.tandem.service.TaskService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Task endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1/tasks")
public class TaskApiController extends ApiController {
    private final TaskRepository tasks;
    private final TaskService taskService;
    private final MemberDataVisibilityService visibility;

    public TaskApiController(UserAccountRepository users, TaskRepository tasks, TaskService taskService,
                             MemberDataVisibilityService visibility) {
        super(users);
        this.tasks = tasks;
        this.taskService = taskService;
        this.visibility = visibility;
    }

    @GetMapping
    ApiDtos.PageDto<ApiDtos.TaskDto> list(@RequestParam(defaultValue = "") String q,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "30") int size,
                                          HttpServletRequest request) {
        UserAccount viewer = actor(request);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;

        TaskRecord.Status statusFilter = status == null || status.isBlank()
                ? null : parseEnum(TaskRecord.Status.class, status, null, "status");
        String category = "";
        Page<TaskRecord> result = tasks.findVisiblePageTo(viewer.getId(), admin, statusFilter, category,
                q == null ? "" : q.trim(), PageRequest.of(safePage, safeSize, Sort.by("deadline", "id")));

        List<ApiDtos.TaskDto> items = result.getContent().stream().map(task -> dto(task, viewer)).toList();
        return new ApiDtos.PageDto<>(items, safePage, safeSize, result.getTotalElements(), result.getTotalPages());
    }

    @PostMapping
    ApiDtos.TaskDto create(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                           @RequestBody ApiRequests.TaskCreate body, HttpServletRequest request) {
        UserAccount owner = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a task title.");
        }
        TaskRecord task = taskService.create(body.title(), body.description(),
                categoryOf(body.category()), priorityOf(body.priority()), deadlineOf(body.deadline()),
                owner, false, body.estimatedMinutes());
        task.setDeadlineTime(deadlineTimeOf(body.deadline()));
        tasks.save(task);
        return dto(task, owner);
    }

    @PutMapping("/{id}")
    ApiDtos.TaskDto update(@PathVariable Long id,
                           @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                           @RequestBody ApiRequests.TaskUpdate body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        TaskRecord task = tasks.findWithOwnerById(id)
                .orElseThrow(() -> ApiException.notFound("That task could not be found."));
        requireWritable(task, actor);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a task title.");
        }
        task.setTitle(body.title().trim());
        task.setDescription(body.description());
        task.setCategory(categoryOf(body.category()));
        task.setPriority(priorityOf(body.priority()));
        task.setDeadline(deadlineOf(body.deadline()));
        task.setDeadlineTime(deadlineTimeOf(body.deadline()));
        task.setEstimatedMinutes(body.estimatedMinutes());
        tasks.save(task);
        return dto(task, actor);
    }

    @PatchMapping("/{id}/status")
    ResponseEntity<Void> updateStatus(@PathVariable Long id,
                                       @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                       @RequestBody ApiRequests.StatusChange body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.status() == null || body.status().isBlank()) {
            throw ApiException.badRequest("Choose a status.");
        }
        taskService.updateStatus(id, parseEnum(TaskRecord.Status.class, body.status(), null, "status"), actor);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                HttpServletRequest request) {
        UserAccount actor = actor(request);
        taskService.softDelete(id, "Removed from the mobile app", actor);
        return ResponseEntity.noContent().build();
    }

    ApiDtos.TaskDto dto(TaskRecord task, UserAccount viewer) {
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        boolean owner = task.getOwner() != null && task.getOwner().getId().equals(viewer.getId());
        boolean canEdit = owner || admin;
        return new ApiDtos.TaskDto(task.getId(),
                task.getOwner() == null ? null : task.getOwner().getId(),
                task.getOwner() == null ? "" : task.getOwner().getDisplayName(),
                task.getTitle(), task.getDescription(), task.getCategory(),
                task.getPriority().name(), task.getStatus().name(), deadlineText(task),
                task.getEstimatedMinutes(), task.getActualMinutes(),
                iso(task.getCreatedAt()), iso(task.getUpdatedAt()),
                canEdit, canEdit);
    }

    private void requireWritable(TaskRecord task, UserAccount actor) {
        boolean admin = actor.getRole() == UserAccount.Role.MASTER_ADMIN;
        boolean owner = task.getOwner() != null && task.getOwner().getId().equals(actor.getId());
        if (!owner && !admin) {
            throw ApiException.forbidden("Only the owner can change this task.");
        }
    }

    static String categoryOf(String value) {
        if (value == null || value.isBlank()) return TaskCategory.OTHER.getLabel();
        String trimmed = value.trim();
        for (TaskCategory category : TaskCategory.values()) {
            if (category.getLabel().equalsIgnoreCase(trimmed) || category.name().equalsIgnoreCase(trimmed)) {
                return category.getLabel();
            }
        }
        throw ApiException.badRequest("Unknown task category: " + value);
    }

    static TaskRecord.Priority priorityOf(String value) {
        if (value == null || value.isBlank()) return TaskRecord.Priority.MEDIUM;
        return parseEnum(TaskRecord.Priority.class, value, TaskRecord.Priority.MEDIUM, "priority");
    }

    /** Deadline may be a plain date (2026-01-31) or date+time (2026-01-31T19:30). */
    static LocalDate deadlineOf(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim().substring(0, 10));
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use an ISO date such as 2026-01-31.");
        }
    }

    static java.time.LocalTime deadlineTimeOf(String value) {
        if (value == null || value.isBlank() || value.trim().length() <= 10) return null;
        try {
            return java.time.LocalTime.parse(value.trim().substring(11, 16));
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use a time such as 19:30.");
        }
    }

    static String deadlineText(TaskRecord task) {
        if (task.getDeadline() == null) return null;
        return task.getDeadlineTime() == null ? task.getDeadline().toString()
                : task.getDeadline() + "T" + task.getDeadlineTime().toString().substring(0, 5);
    }
}
