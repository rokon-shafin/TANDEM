package com.tandem.api;

import com.tandem.model.Challenge;
import com.tandem.model.ChallengeParticipant;
import com.tandem.model.UserAccount;
import com.tandem.repository.ChallengeParticipantRepository;
import com.tandem.repository.ChallengeRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.ChallengeService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Challenge endpoints for the Android client.
 *
 * <p>Challenges are workspace-shared, so visibility follows the same member-visibility rules as the
 * web screens. The signed-in account's own progress is reported alongside each challenge.
 */
@RestController
@RequestMapping("/api/v1/challenges")
public class ChallengeApiController extends ApiController {
    private final ChallengeRepository challenges;
    private final ChallengeParticipantRepository participants;
    private final ChallengeService challengeService;

    public ChallengeApiController(UserAccountRepository users, ChallengeRepository challenges,
                                  ChallengeParticipantRepository participants, ChallengeService challengeService) {
        super(users);
        this.challenges = challenges;
        this.participants = participants;
        this.challengeService = challengeService;
    }

    @GetMapping
    List<ApiDtos.ChallengeDto> list(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        return challenges.findVisibleTo(viewer.getId(), admin).stream()
                .map(challenge -> dto(challenge, viewer))
                .toList();
    }

    @PostMapping
    ApiDtos.ChallengeDto create(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                @RequestBody ApiRequests.ChallengeCreate body, HttpServletRequest request) {
        UserAccount creator = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a challenge title.");
        }
        if (body.targetValue() == null || body.targetValue() < 1) {
            throw ApiException.badRequest("Set a target of at least one.");
        }
        Challenge challenge = challengeService.create(creator, body.title(), body.description(),
                body.targetValue(), body.unit(), dateOf(body.startDate()), dateOf(body.endDate()),
                Boolean.TRUE.equals(body.hiddenFromMembers()));
        return dto(challenge, creator);
    }

    @PostMapping("/{id}/join")
    ResponseEntity<Void> join(@PathVariable Long id,
                              @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                              HttpServletRequest request) {
        UserAccount actor = actor(request);
        challengeService.join(id, actor);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/progress")
    ResponseEntity<Void> progress(@PathVariable Long id,
                                  @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                  @RequestBody ApiRequests.ChallengeProgress body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.progress() == null) {
            throw ApiException.badRequest("Enter the progress reached.");
        }
        int value;
        try {
            value = Integer.parseInt(body.progress().trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("Progress must be a whole number.");
        }
        challengeService.updateProgress(id, value, actor);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/hidden")
    ResponseEntity<Void> hidden(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                @RequestParam boolean hidden, HttpServletRequest request) {
        UserAccount actor = actor(request);
        challengeService.setHidden(id, hidden, actor);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                HttpServletRequest request) {
        UserAccount actor = actor(request);
        challengeService.softDelete(id, "Removed from the mobile app", actor);
        return ResponseEntity.noContent().build();
    }

    private ApiDtos.ChallengeDto dto(Challenge challenge, UserAccount viewer) {
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        boolean owner = challenge.getCreator() != null && challenge.getCreator().getId().equals(viewer.getId());
        ChallengeParticipant participation = participants
                .findByChallengeIdAndUserId(challenge.getId(), viewer.getId()).orElse(null);
        return new ApiDtos.ChallengeDto(challenge.getId(),
                challenge.getCreator() == null ? null : challenge.getCreator().getId(),
                challenge.getCreator() == null ? "" : challenge.getCreator().getDisplayName(),
                challenge.getTitle(), challenge.getDescription(), challenge.getTargetValue(),
                challenge.getUnit(), isoDate(challenge.getStartDate()), isoDate(challenge.getEndDate()),
                challenge.isActive(), challenge.isHiddenFromMembers(), participation != null,
                participation == null ? 0 : participation.getProgress(),
                owner || admin, admin);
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
