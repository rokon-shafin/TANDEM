package com.tandem.api;

import com.tandem.model.Habit;
import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.HabitRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.HabitService;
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

/** Habit endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1/habits")
public class HabitApiController extends ApiController {
    private final HabitService habitService;
    private final HabitRepository habits;
    private final UserAccountRepository userRepository;
    private final SharingService sharing;
    private final MemberDataVisibilityService visibility;

    public HabitApiController(UserAccountRepository users, HabitService habitService, HabitRepository habits,
                              UserAccountRepository userRepository, SharingService sharing,
                              MemberDataVisibilityService visibility) {
        super(users);
        this.habitService = habitService;
        this.habits = habits;
        this.userRepository = userRepository;
        this.sharing = sharing;
        this.visibility = visibility;
    }

    @GetMapping
    List<ApiDtos.HabitDto> list(@RequestParam(required = false) Long ownerId,
                                HttpServletRequest request) {
        UserAccount viewer = actor(request);
        if (ownerId == null || ownerId.equals(viewer.getId())) {
            LocalDate today = LocalDate.now(zone(viewer));
            return habitService.list(viewer).stream().map(view -> dto(view, viewer, today)).toList();
        }
        UserAccount subject = userRepository.findById(ownerId)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> ApiException.notFound("That account could not be found."));
        if (!sharing.canView(viewer, subject, SharingType.HABITS)) {
            throw ApiException.forbidden("You do not have permission to view that member's habits.");
        }
        LocalDate today = LocalDate.now(zone(subject));
        return habitService.list(subject).stream()
                .filter(view -> view.habit().getOwner() != null
                        && view.habit().getOwner().getId().equals(subject.getId()))
                .map(view -> dto(view, viewer, today)).toList();
    }

    @GetMapping("/owners")
    List<ApiDtos.PlannerOwnerOption> owners(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        // Themselves plus every member whose habits they may view under
        // the sharing rules; the old filter only ever matched the viewer.
        Set<UserAccount> owners = new LinkedHashSet<>();
        owners.add(viewer);
        for (UserAccount candidate : userRepository.findAll()) {
            if (candidate.isActive() && !candidate.getId().equals(viewer.getId())
                    && (viewer.getRole() == UserAccount.Role.MASTER_ADMIN
                        || sharing.canView(viewer, candidate, SharingType.HABITS))) {
                owners.add(candidate);
            }
        }
        return owners.stream()
                .map(user -> new ApiDtos.PlannerOwnerOption(user.getId(), user.getDisplayName()))
                .toList();
    }

    @PostMapping
    ApiDtos.HabitDto create(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                            @RequestBody ApiRequests.HabitCreate body, HttpServletRequest request) {
        UserAccount owner = actor(request);
        if (body == null || body.name() == null || body.name().isBlank()) {
            throw ApiException.badRequest("Enter a habit name.");
        }
        Habit habit = habitService.create(owner, body.name(), body.description(), categoryOf(body.category()),
                parseEnum(Habit.Frequency.class, body.frequency(), Habit.Frequency.DAILY, "frequency"),
                daysOf(body.selectedDays()), targetOf(body.weeklyTarget()),
                dateOf(body.startDate(), owner), timeOf(body.reminderTime()));
        return dto(habitService.list(owner).stream()
                .filter(view -> view.habit().getId().equals(habit.getId()))
                .findFirst().orElseThrow(() -> ApiException.notFound("That habit could not be found.")),
                owner, LocalDate.now(zone(owner)));
    }

    @PostMapping("/owners/{ownerId}")
    Long createForOwner(@PathVariable Long ownerId,
                        @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                        @RequestBody ApiRequests.HabitCreate body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        UserAccount owner = resolveOwner(actor, ownerId);
        if (body == null || body.name() == null || body.name().isBlank()) {
            throw ApiException.badRequest("Enter a habit name.");
        }
        Habit habit = habitService.create(owner, body.name(), body.description(), categoryOf(body.category()),
                parseEnum(Habit.Frequency.class, body.frequency(), Habit.Frequency.DAILY, "frequency"),
                daysOf(body.selectedDays()), targetOf(body.weeklyTarget()),
                dateOf(body.startDate(), owner), timeOf(body.reminderTime()));
        return habit.getId();
    }

    @PutMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                @RequestBody ApiRequests.HabitCreate body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.name() == null || body.name().isBlank()) {
            throw ApiException.badRequest("Enter a habit name.");
        }
        habitService.edit(id, actor, body.name(), body.description(), categoryOf(body.category()),
                parseEnum(Habit.Frequency.class, body.frequency(), Habit.Frequency.DAILY, "frequency"),
                daysOf(body.selectedDays()), targetOf(body.weeklyTarget()),
                dateOf(body.startDate(), actor), timeOf(body.reminderTime()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/completions")
    ResponseEntity<Void> complete(@PathVariable Long id,
                                  @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                  @RequestBody ApiRequests.HabitCompletion body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.date() == null || body.date().isBlank()) {
            throw ApiException.badRequest("Choose a date.");
        }
        habitService.toggle(id, actor, dateOf(body.date(), actor), body.note());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/archive")
    ResponseEntity<Void> archive(@PathVariable Long id,
                                 @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                 @RequestParam boolean archived, HttpServletRequest request) {
        UserAccount actor = actor(request);
        habitService.archive(id, actor, archived);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/pause")
    ResponseEntity<Void> pause(@PathVariable Long id,
                               @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                               @RequestParam boolean paused, HttpServletRequest request) {
        UserAccount actor = actor(request);
        habitService.pause(id, actor, paused);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                HttpServletRequest request) {
        UserAccount actor = actor(request);
        habitService.delete(id, actor, "Removed from the mobile app");
        return ResponseEntity.noContent().build();
    }

    private ApiDtos.HabitDto dto(HabitService.HabitView view, UserAccount viewer, LocalDate today) {
        Habit habit = view.habit();
        boolean canEdit = visibility.allows(habit.getOwner(), viewer, "HABITS", MemberDataVisibilityService.Operation.EDIT);
        boolean canDelete = visibility.allows(habit.getOwner(), viewer, "HABITS", MemberDataVisibilityService.Operation.DELETE);
        Set<String> completedDays = new LinkedHashSet<>();
        for (LocalDate date : view.completedDays()) completedDays.add(date.toString());
        List<String> selectedDays = new ArrayList<>();
        if (habit.getSelectedDays() != null) {
            for (String day : habit.getSelectedDays().split(",")) {
                if (!day.isBlank()) selectedDays.add(day.trim());
            }
        }
        return new ApiDtos.HabitDto(habit.getId(),
                habit.getOwner() == null ? null : habit.getOwner().getId(),
                habit.getOwner() == null ? "" : habit.getOwner().getDisplayName(),
                habit.getName(), habit.getDescription(), habit.getCategory(), habit.getFrequency().name(),
                habit.getWeeklyTarget(), isoDate(habit.getStartDate()), isoTime(habit.getReminderTime()),
                selectedDays, today.toString(), habit.isPaused(), habit.isArchived(), completedDays,
                view.currentStreak(), view.longestStreak(), view.weekCount(), view.completionPercent(),
                canEdit, canDelete);
    }

    private UserAccount resolveOwner(UserAccount actor, Long ownerId) {
        if (actor.getRole() == UserAccount.Role.MASTER_ADMIN || ownerId.equals(actor.getId())) {
            return userRepository.findById(ownerId)
                    .orElseThrow(() -> ApiException.notFound("That account could not be found."));
        }
        throw ApiException.forbidden("You can only manage habits for your own account.");
    }

    private static List<String> daysOf(List<String> days) {
        return days == null ? List.of() : days;
    }

    private static int targetOf(Integer target) {
        if (target == null) return 7;
        if (target < 1 || target > 7) throw ApiException.badRequest("The weekly target must be between 1 and 7.");
        return target;
    }

    private static String categoryOf(String value) {
        return value == null || value.isBlank() ? "Personal" : value.trim();
    }

    private static LocalDate dateOf(String value, UserAccount user) {
        if (value == null || value.isBlank()) return LocalDate.now(zone(user));
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use an ISO date such as 2026-01-31.");
        }
    }

    private static LocalTime timeOf(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalTime.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use a 24-hour time such as 09:30.");
        }
    }
}
