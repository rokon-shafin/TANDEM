package com.tandem.api;

import com.tandem.model.DistractionEntry;
import com.tandem.model.FocusSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.FocusSessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** Focus-session endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1/focus")
public class FocusApiController extends ApiController {
    private final FocusSessionService focus;

    public FocusApiController(UserAccountRepository users, FocusSessionService focus) {
        super(users);
        this.focus = focus;
    }

    @GetMapping
    ApiDtos.FocusSummary summary(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        FocusSession current = focus.current(viewer.getId()).orElse(null);
        List<FocusSession> recent = focus.recent(viewer);
        ZoneId zone = zone(viewer);
        LocalDate today = LocalDate.now(zone);
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant();

        long todaySeconds = recent.stream()
                .filter(session -> session.getCompletedAt() != null
                        && !session.getCompletedAt().isBefore(dayStart)
                        && session.getCompletedAt().isBefore(dayEnd))
                .mapToLong(FocusSession::getElapsedSeconds)
                .sum();

        List<ApiDtos.FocusInterruptionDto> interruptions = focus.distractions(viewer.getId()).stream()
                .map(this::interruptionDto)
                .toList();

        return new ApiDtos.FocusSummary(current == null ? null : sessionDto(current, viewer),
                recent.stream().map(session -> sessionDto(session, viewer)).toList(),
                focus.totalFocusedSeconds(viewer.getId()), todaySeconds, interruptions);
    }

    @PostMapping("/sessions")
    Long start(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
               @RequestBody ApiRequests.FocusStart body, HttpServletRequest request) {
        UserAccount owner = actor(request);
        if (body == null) throw ApiException.badRequest("Choose a focus type and duration.");
        FocusSession.Type type = parseEnum(FocusSession.Type.class, body.type(), FocusSession.Type.FOCUS, "focus type");
        int seconds = body.plannedSeconds() == null ? 1500 : body.plannedSeconds();
        if (seconds < 0 || seconds > 14400) {
            throw ApiException.badRequest("The planned duration must be between 0 and 14400 seconds.");
        }
        FocusSession session = focus.start(owner, type, seconds, body.taskId(), body.notes());
        return session.getId();
    }

    @PostMapping("/sessions/{id}/finish")
    ResponseEntity<Void> finish(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                HttpServletRequest request) {
        focus.finish(id, actor(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sessions/{id}/pause")
    ResponseEntity<Void> pause(@PathVariable Long id,
                               @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                               HttpServletRequest request) {
        focus.pause(id, actor(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sessions/{id}/resume")
    ResponseEntity<Void> resume(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                HttpServletRequest request) {
        focus.resume(id, actor(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sessions/{id}/reset")
    ResponseEntity<Void> reset(@PathVariable Long id,
                               @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                               HttpServletRequest request) {
        focus.reset(id, actor(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sessions/{id}/interruptions")
    ResponseEntity<Void> recordInterruption(@PathVariable Long id,
                                            @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                            @RequestBody ApiRequests.FocusInterruptionCreate body,
                                            HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.category() == null || body.category().isBlank()) {
            throw ApiException.badRequest("Choose an interruption category.");
        }
        int minutes = body.minutes() == null ? 0 : body.minutes();
        if (minutes < 0 || minutes > 1440) {
            throw ApiException.badRequest("The interruption length must be between 0 and 1440 minutes.");
        }
        focus.recordInterruption(id, actor, body.category(), minutes, body.notes());
        return ResponseEntity.noContent().build();
    }

    private ApiDtos.FocusDto sessionDto(FocusSession session, UserAccount viewer) {
        return new ApiDtos.FocusDto(session.getId(),
                session.getOwner() == null ? null : session.getOwner().getId(),
                session.getOwner() == null ? "" : session.getOwner().getDisplayName(),
                session.getType().name(), session.getPlannedSeconds(), session.getElapsedSeconds(),
                iso(session.getStartedAt()), iso(session.getCompletedAt()), iso(session.getPausedAt()),
                session.getPausedSeconds(), session.getTask() == null ? null : session.getTask().getId(),
                session.getTask() == null ? null : session.getTask().getTitle(),
                session.getNotes(), session.getInterruptionCount());
    }

    private ApiDtos.FocusInterruptionDto interruptionDto(DistractionEntry entry) {
        return new ApiDtos.FocusInterruptionDto(entry.getId(),
                entry.getFocusSession() == null ? null : entry.getFocusSession().getId(),
                entry.getCategory(), entry.getDurationMinutes(), entry.getNotes(),
                iso(entry.getOccurredAt()));
    }
}
