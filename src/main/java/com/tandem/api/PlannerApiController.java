package com.tandem.api;

import com.tandem.model.ScheduledActivity;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.ScheduledActivityRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.ScheduleService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Planner (scheduled activity) endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1/planner")
public class PlannerApiController extends ApiController {
    private final ScheduleService schedule;
    private final ScheduledActivityRepository activities;
    private final UserAccountRepository userRepository;

    public PlannerApiController(UserAccountRepository users, ScheduleService schedule,
                                ScheduledActivityRepository activities, UserAccountRepository userRepository) {
        super(users);
        this.schedule = schedule;
        this.activities = activities;
        this.userRepository = userRepository;
    }

    @GetMapping
    List<ApiDtos.PlannerDto> day(@RequestParam(required = false) String date,
                                 @RequestParam(required = false) Long ownerId, HttpServletRequest request) {
        UserAccount viewer = actor(request);
        LocalDate target = parseDate(date, viewer);
        List<ScheduleService.DayItem> items = schedule.day(viewer, target);
        return items.stream().map(item -> dto(item, viewer)).toList();
    }

    @GetMapping("/range")
    List<ApiDtos.PlannerDto> range(@RequestParam String from, @RequestParam String to,
                                   @RequestParam(required = false) Long ownerId, HttpServletRequest request) {
        UserAccount viewer = actor(request);
        LocalDate start = parseDate(from, viewer);
        LocalDate end = parseDate(to, viewer);
        if (end.isBefore(start)) throw ApiException.badRequest("The end date must not precede the start date.");
        if (java.time.temporal.ChronoUnit.DAYS.between(start, end) > 120) {
            throw ApiException.badRequest("Request a range of 120 days or fewer.");
        }
        List<ApiDtos.PlannerDto> result = new ArrayList<>();
        for (LocalDate cursor = start; !cursor.isAfter(end); cursor = cursor.plusDays(1)) {
            for (ScheduleService.DayItem item : schedule.day(viewer, cursor)) {
                result.add(dto(item, viewer));
            }
        }
        return result;
    }

    @GetMapping("/owners")
    List<ApiDtos.PlannerOwnerOption> owners(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        return visibleOwners(viewer).stream()
                .map(user -> new ApiDtos.PlannerOwnerOption(user.getId(), user.getDisplayName()))
                .toList();
    }

    @GetMapping("/suggestions")
    List<ApiDtos.PlannerSuggestionDto> suggestions(@RequestParam(required = false) String date,
                                                   HttpServletRequest request) {
        UserAccount viewer = actor(request);
        LocalDate target = parseDate(date, viewer);
        return schedule.suggestions(viewer, target).stream()
                .map(suggestion -> new ApiDtos.PlannerSuggestionDto(
                        suggestion.task().getId(), suggestion.task().getTitle(),
                        isoDate(suggestion.date()), isoTime(suggestion.start()),
                        isoTime(suggestion.end()), suggestion.reason()))
                .toList();
    }

    @PostMapping("/suggestions")
    ApiDtos.PlannerDto approveSuggestion(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                         @RequestBody ApiRequests.PlannerSuggestionApprove body,
                                         HttpServletRequest request) {
        UserAccount viewer = actor(request);
        if (body == null || body.taskId() == null) throw ApiException.badRequest("Choose a task to schedule.");
        ScheduledActivity activity = schedule.approveSuggestion(viewer, body.taskId(),
                parseDate(body.date(), viewer), parseTime(body.start()), parseTime(body.end()));
        return activityDto(activity, ScheduledActivity.Status.PENDING, false, false, viewer);
    }

    @PostMapping
    ApiDtos.PlannerDto create(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                              @RequestBody ApiRequests.PlannerCreate body, HttpServletRequest request) {
        UserAccount owner = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a title.");
        }
        ScheduledActivity activity = schedule.create(owner, body.title(), body.description(),
                parseDate(body.date(), owner), parseTime(body.start()), parseTime(body.end()),
                Boolean.TRUE.equals(body.allDay()), categoryOf(body.category()), priorityOf(body.priority()),
                body.notes(), body.taskId(), body.goalId(), recurrenceOf(body.recurrence()),
                body.recurrenceDays(), dateOf(body.recurrenceUntil()), reminderOf(body.reminderMinutes()));
        return activityDto(activity, ScheduledActivity.Status.PENDING, false, false, owner);
    }

    @PostMapping("/owners/{ownerId}")
    Long createForOwner(@PathVariable Long ownerId,
                        @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                        @RequestBody ApiRequests.PlannerCreate body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        UserAccount owner = resolveOwner(actor, ownerId);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a title.");
        }
        ScheduledActivity activity = schedule.create(owner, body.title(), body.description(),
                parseDate(body.date(), owner), parseTime(body.start()), parseTime(body.end()),
                Boolean.TRUE.equals(body.allDay()), categoryOf(body.category()), priorityOf(body.priority()),
                body.notes(), body.taskId(), body.goalId(), recurrenceOf(body.recurrence()),
                body.recurrenceDays(), dateOf(body.recurrenceUntil()), reminderOf(body.reminderMinutes()));
        return activity.getId();
    }

    @PutMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                @RequestBody ApiRequests.PlannerCreate body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a title.");
        }
        schedule.update(id, actor, body.title(), body.description(), parseDate(body.date(), actor),
                parseTime(body.start()), parseTime(body.end()), Boolean.TRUE.equals(body.allDay()),
                categoryOf(body.category()), priorityOf(body.priority()), body.notes(), body.taskId(), body.goalId(),
                recurrenceOf(body.recurrence()), body.recurrenceDays(), dateOf(body.recurrenceUntil()),
                reminderOf(body.reminderMinutes()));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/status")
    ResponseEntity<Void> status(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                @RequestParam String date, @RequestBody ApiRequests.StatusChange body,
                                HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.status() == null) throw ApiException.badRequest("Choose a status.");
        schedule.status(id, actor, parseDate(date, actor),
                parseEnum(ScheduledActivity.Status.class, body.status(), null, "status"));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                HttpServletRequest request) {
        UserAccount actor = actor(request);
        schedule.delete(id, actor);
        return ResponseEntity.noContent().build();
    }

    private ApiDtos.PlannerDto dto(ScheduleService.DayItem item, UserAccount viewer) {
        return activityDto(item.activity(), item.status(), item.conflict(), item.overdue(), viewer);
    }

    private ApiDtos.PlannerDto activityDto(ScheduledActivity activity, ScheduledActivity.Status status,
                                          boolean conflict, boolean overdue, UserAccount viewer) {
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        boolean owner = activity.getOwner() != null && activity.getOwner().getId().equals(viewer.getId());
        boolean canEdit = owner || admin;
        return new ApiDtos.PlannerDto(activity.getId(),
                activity.getOwner() == null ? null : activity.getOwner().getId(),
                activity.getOwner() == null ? "" : activity.getOwner().getDisplayName(),
                activity.getTitle(), activity.getDescription(), isoDate(activity.getActivityDate()),
                isoTime(activity.getStartTime()), isoTime(activity.getEndTime()), activity.isAllDay(),
                activity.getCategory(), activity.getPriority().name(), status.name(), conflict, overdue,
                activity.getTask() == null ? null : activity.getTask().getId(),
                activity.getGoal() == null ? null : activity.getGoal().getId(),
                activity.getRecurrence().name(), canEdit, canEdit, activity.getNotes(),
                activity.getRecurrenceDays(), isoDate(activity.getRecurrenceUntil()),
                activity.getReminderMinutes());
    }

    private List<UserAccount> visibleOwners(UserAccount viewer) {
        if (viewer.getRole() == UserAccount.Role.MASTER_ADMIN) return userRepository.findAll();
        Set<UserAccount> owners = new LinkedHashSet<>();
        owners.add(viewer);
        activities.findAll().stream()
                .map(ScheduledActivity::getOwner)
                .filter(owner -> owner != null && owner.getId().equals(viewer.getId()))
                .forEach(owners::add);
        return new ArrayList<>(owners);
    }

    private UserAccount resolveOwner(UserAccount actor, Long ownerId) {
        if (actor.getRole() == UserAccount.Role.MASTER_ADMIN || ownerId.equals(actor.getId())) {
            return userRepository.findById(ownerId)
                    .orElseThrow(() -> ApiException.notFound("That account could not be found."));
        }
        throw ApiException.forbidden("You can only plan for your own account.");
    }

    private static String categoryOf(String value) {
        return value == null || value.isBlank() ? "Personal" : value.trim();
    }

    private static TaskRecord.Priority priorityOf(String value) {
        return TaskApiController.priorityOf(value);
    }

    private static ScheduledActivity.Recurrence recurrenceOf(String value) {
        return parseEnum(ScheduledActivity.Recurrence.class, value, ScheduledActivity.Recurrence.NONE, "recurrence");
    }

    private static int reminderOf(Integer value) {
        if (value == null) return ScheduledActivity.NO_REMINDER;
        return value;
    }

    private static LocalDate dateOf(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use an ISO date such as 2026-01-31.");
        }
    }
}
