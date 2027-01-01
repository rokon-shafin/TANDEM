package com.tandem.api;

import com.tandem.model.ClassRoutine;
import com.tandem.model.UserAccount;
import com.tandem.repository.ClassRoutineRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.ClassRoutineService;
import com.tandem.service.MemberDataVisibilityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;

/** Class-routine endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1/routines")
public class RoutineApiController extends ApiController {
    private final ClassRoutineService routineService;
    private final ClassRoutineRepository routines;
    private final UserAccountRepository userRepository;
    private final MemberDataVisibilityService visibility;

    public RoutineApiController(UserAccountRepository users, ClassRoutineService routineService,
                                ClassRoutineRepository routines, UserAccountRepository userRepository,
                                MemberDataVisibilityService visibility) {
        super(users);
        this.routineService = routineService;
        this.routines = routines;
        this.userRepository = userRepository;
        this.visibility = visibility;
    }

    @GetMapping
    List<ApiDtos.RoutineDto> list(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        return routineService.list(viewer).stream().map(routine -> dto(routine, viewer)).toList();
    }

    @PostMapping
    ApiDtos.RoutineDto create(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                              @RequestBody ApiRequests.RoutineWrite body, HttpServletRequest request) {
        UserAccount owner = actor(request);
        if (body == null || body.subject() == null || body.subject().isBlank()) {
            throw ApiException.badRequest("Enter a subject.");
        }
        ClassRoutine routine = routineService.create(owner, weekdayOf(body.weekday()), timeOf(body.start()),
                timeOf(body.end()), body.subject(), body.room(), body.instructor(), colorOf(body.color()));
        return dto(routine, owner);
    }

    @PostMapping("/owners/{ownerId}")
    Long createForOwner(@PathVariable Long ownerId,
                        @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                        @RequestBody ApiRequests.RoutineWrite body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        UserAccount owner = resolveOwner(actor, ownerId);
        if (body == null || body.subject() == null || body.subject().isBlank()) {
            throw ApiException.badRequest("Enter a subject.");
        }
        ClassRoutine routine = routineService.create(owner, weekdayOf(body.weekday()), timeOf(body.start()),
                timeOf(body.end()), body.subject(), body.room(), body.instructor(), colorOf(body.color()));
        return routine.getId();
    }

    @PutMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                @RequestBody ApiRequests.RoutineWrite body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.subject() == null || body.subject().isBlank()) {
            throw ApiException.badRequest("Enter a subject.");
        }
        routineService.update(id, actor, weekdayOf(body.weekday()), timeOf(body.start()), timeOf(body.end()),
                body.subject(), body.room(), body.instructor(), colorOf(body.color()));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                HttpServletRequest request) {
        UserAccount actor = actor(request);
        routineService.delete(id, actor, "Removed from the mobile app");
        return ResponseEntity.noContent().build();
    }

    private ApiDtos.RoutineDto dto(ClassRoutine routine, UserAccount viewer) {
        boolean canEdit = visibility.allows(routine.getOwner(), viewer, "ROUTINE", MemberDataVisibilityService.Operation.EDIT);
        boolean canDelete = visibility.allows(routine.getOwner(), viewer, "ROUTINE", MemberDataVisibilityService.Operation.DELETE);
        return new ApiDtos.RoutineDto(routine.getId(),
                routine.getOwner() == null ? null : routine.getOwner().getId(),
                routine.getOwner() == null ? "" : routine.getOwner().getDisplayName(),
                routine.getWeekday().name(), isoTime(routine.getStartTime()), isoTime(routine.getEndTime()),
                routine.getSubject(), routine.getRoom(), routine.getInstructor(), routine.getColor().name(),
                canEdit, canDelete);
    }

    private UserAccount resolveOwner(UserAccount actor, Long ownerId) {
        if (actor.getRole() == UserAccount.Role.MASTER_ADMIN || ownerId.equals(actor.getId())) {
            return userRepository.findById(ownerId)
                    .orElseThrow(() -> ApiException.notFound("That account could not be found."));
        }
        throw ApiException.forbidden("You can only manage routines for your own account.");
    }

    private static DayOfWeek weekdayOf(String value) {
        if (value == null || value.isBlank()) throw ApiException.badRequest("Choose a weekday.");
        try {
            return DayOfWeek.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Use a weekday such as MONDAY.");
        }
    }

    private static LocalTime timeOf(String value) {
        if (value == null || value.isBlank()) throw ApiException.badRequest("Choose a start and end time.");
        try {
            return LocalTime.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use a 24-hour time such as 09:30.");
        }
    }

    private static ClassRoutine.Color colorOf(String value) {
        if (value == null || value.isBlank()) return ClassRoutine.Color.BLUE;
        try {
            return ClassRoutine.Color.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Use a colour such as BLUE.");
        }
    }
}
