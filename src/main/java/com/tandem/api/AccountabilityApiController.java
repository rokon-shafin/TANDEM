package com.tandem.api;

import com.tandem.model.AccountabilityBlock;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AccountabilityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Accountability endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1/accountability")
public class AccountabilityApiController extends ApiController {
    private final AccountabilityService accountability;

    public AccountabilityApiController(UserAccountRepository users, AccountabilityService accountability) {
        super(users);
        this.accountability = accountability;
    }

    @GetMapping
    List<ApiDtos.AccountabilityDto> list(@RequestParam(required = false) String from,
                                         @RequestParam(required = false) String to,
                                         HttpServletRequest request) {
        UserAccount owner = actor(request);
        LocalDate start = parseDate(from, owner);
        LocalDate end = parseDate(to, owner);
        if (end.isBefore(start)) throw ApiException.badRequest("The end date must not precede the start date.");
        if (java.time.temporal.ChronoUnit.DAYS.between(start, end) > 120) {
            throw ApiException.badRequest("Request a range of 120 days or fewer.");
        }
        accountability.applyTimeouts(owner, zone(owner));
        return accountability.list(owner, start, end).stream().map(block -> dto(block, owner)).toList();
    }

    @GetMapping("/{id}/events")
    List<ApiDtos.AccountabilityEventDto> events(@PathVariable String id, HttpServletRequest request) {
        UserAccount owner = actor(request);
        AccountabilityBlock block = require(owner, id);
        return accountability.events(block).stream()
                .map(event -> new ApiDtos.AccountabilityEventDto(event.getType(), iso(event.getOccurredAt()),
                        event.getActor(), event.getBefore(), event.getAfter()))
                .toList();
    }

    @PostMapping("/{id}/response")
    ResponseEntity<ApiDtos.AccountabilityDto> respond(@PathVariable String id,
                                                      @RequestBody ApiRequests.AccountabilityResponse body,
                                                      HttpServletRequest request) {
        UserAccount owner = actor(request);
        if (body == null || body.outcome() == null || body.outcome().isBlank()) {
            throw ApiException.badRequest("Choose an outcome.");
        }
        AccountabilityBlock.Outcome outcome = parseEnum(AccountabilityBlock.Outcome.class, body.outcome(), null, "outcome");
        return ResponseEntity.ok(dto(accountability.respond(owner, id, outcome), owner));
    }

    @PostMapping("/{id}/cancel")
    ResponseEntity<ApiDtos.AccountabilityDto> cancel(@PathVariable String id, HttpServletRequest request) {
        UserAccount owner = actor(request);
        return ResponseEntity.ok(dto(accountability.cancel(owner, id), owner));
    }

    private AccountabilityBlock require(UserAccount owner, String id) {
        return accountability.list(owner, LocalDate.now(zone(owner)).minusDays(365),
                        LocalDate.now(zone(owner)).plusDays(365)).stream()
                .filter(block -> block.getBlockKey().equals(id))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("That accountability block could not be found."));
    }

    private ApiDtos.AccountabilityDto dto(AccountabilityBlock block, UserAccount owner) {
        return new ApiDtos.AccountabilityDto(block.getBlockKey(), block.getOwner().getId(),
                block.getBlockDate().toString(), isoTime(block.getStartTime()), isoTime(block.getEndTime()),
                block.getTitle(), block.getCategory(), block.getState().name(),
                iso(block.getResponseDeadline()), accountability.isTimedOut(block, zone(owner)));
    }
}
