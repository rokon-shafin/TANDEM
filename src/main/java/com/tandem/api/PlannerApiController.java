package com.tandem.api;

import com.tandem.model.ScheduledActivity;
import com.tandem.model.SharingType;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.ScheduledActivityRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.ScheduleService;
import com.tandem.service.MemberDataVisibilityService;
import com.tandem.service.SharingService;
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
    private final SharingService sharing;
    private final MemberDataVisibilityService visibility;

    public PlannerApiController(UserAccountRepository users, ScheduleService schedule,
                                ScheduledActivityRepository activities, UserAccountRepository userRepository,
                                SharingService sharing, MemberDataVisibilityService visibility) {
        super(users);
        this.schedule = schedule;
        this.activities = activities;
        this.userRepository = userRepository;
        this.sharing = sharing;
        this.visibility = visibility;
    }

    @GetMapping
    List<ApiDtos.PlannerDto> day(@RequestParam(required = false) String date,
                                 @RequestParam(required = false) Long ownerId, HttpServletRequest request) {
        UserAccount viewer = actor(request);
        UserAccount subject = resolveViewableOwner(viewer, ownerId);
        LocalDate target = parseDate(date, subject == null ? viewer : subject);
        // Selecting another member used to be silently ignored and returned
        // the viewer's own day; now it returns that member's day when the
        // sharing rules allow it, and 403 when they do not.
        List<ScheduleService.DayItem> items = subject == null
                ? schedule.day(viewer, target)
                : schedule.dayForOwner(subject, target);
        return items.stream().map(item -> dto(item, viewer)).toList();
    }

    @GetMapping("/range")
    List<ApiDtos.PlannerDto> range(@RequestParam String from, @RequestParam String to,
                                   @RequestParam(required = false) Long ownerId, HttpServletRequest request) {
        UserAccount viewer = actor(request);
        UserAccount subject = resolveViewableOwner(viewer, ownerId);
        LocalDate start = parseDate(from, viewer);
        LocalDate end = parseDate(to, viewer);
        if (end.isBefore(start)) throw ApiException.badRequest("The end date must not precede the start date.");
        if (java.time.temporal.ChronoUnit.DAYS.between(start, end) > 120) {
            throw ApiException.badRequest("Request a range of 120 days or fewer.");
        }
        List<ApiDtos.PlannerDto> result = new ArrayList<>();
        for (LocalDate cursor = start; !cursor.isAfter(end); cursor = cursor.plusDays(1)) {
            List<ScheduleService.DayItem> items = subject == null
                    ? schedule.day(viewer, cursor)
                    : schedule.dayForOwner(subject, cursor);
            for (ScheduleService.DayItem item : items) {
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
        ScheduledActivity activity = schedule.create(owner, actor, body.title(), body.description(),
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
        boolean canEdit = visibility.allows(activity.getOwner(), viewer, "PLANNER", MemberDataVisibilityService.Operation.EDIT);
        boolean canDelete = visibility.allows(activity.getOwner(), viewer, "PLANNER", MemberDataVisibilityService.Operation.DELETE);
        return new ApiDtos.PlannerDto(activity.getId(),
                activity.getOwner() == null ? null : activity.getOwner().getId(),
                activity.getOwner() == null ? "" : activity.getOwner().getDisplayName(),
                activity.getTitle(), activity.getDescription(), isoDate(activity.getActivityDate()),
                isoTime(activity.getStartTime()), isoTime(activity.getEndTime()), activity.isAllDay(),
                activity.getCategory(), activity.getPriority().name(), status.name(), conflict, overdue,
                activity.getTask() == null ? null : activity.getTask().getId(),
                activity.getGoal() == null ? null : activity.getGoal().getId(),
                activity.getRecurrence().name(), canEdit, canDelete, activity.getNotes(),
                activity.getRecurrenceDays(), isoDate(activity.getRecurrenceUntil()),
                activity.getReminderMinutes());
    }

    /**
     * Owners the viewer may select: themselves plus every member whose
     * planner they may view under the sharing rules (the Master Admin:
     * onboarded members, and everyone for planning-for-owner). The old
     * filter only ever matched the viewer, so no other member could ever
     * be selected.
     */
    private List<UserAccount> visibleOwners(UserAccount viewer) {
        if (viewer.getRole() == UserAccount.Role.MASTER_ADMIN) return userRepository.findAll();
        Set<UserAccount> owners = new LinkedHashSet<>();
        owners.add(viewer);
        for (UserAccount candidate : userRepository.findAll()) {
            if (candidate.isActive() && !candidate.getId().equals(viewer.getId())
                    && sharing.canView(viewer, candidate, SharingType.PLANNER)) {
                owners.add(candidate);
            }
        }
        return new ArrayList<>(owners);
    }

    /** Null means "the viewer's own planner"; otherwise a permitted subject. */
    private UserAccount resolveViewableOwner(UserAccount viewer, Long ownerId) {
        if (ownerId == null || ownerId.equals(viewer.getId())) return null;
        UserAccount subject = userRepository.findById(ownerId)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> ApiException.notFound("That account could not be found."));
        if (!sharing.canView(viewer, subject, SharingType.PLANNER)) {
            throw ApiException.forbidden(
                    "You do not have permission to view that member's planner.");
        }
        return subject;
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
