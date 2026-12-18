package com.tandem.service;

import com.tandem.model.AccountabilityBlock;
import com.tandem.model.AccountabilityEvent;
import com.tandem.model.UserAccount;
import com.tandem.repository.AccountabilityBlockRepository;
import com.tandem.repository.AccountabilityEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/**
 * Manages accountability blocks: the commitment window, the automatic timeout, and the
 * member's recorded outcome.
 */
@Service
public class AccountabilityService {
    /** How long after the block ends the member may still record an outcome. */
    private static final Duration RESPONSE_WINDOW = Duration.ofHours(12);

    private final AccountabilityBlockRepository blocks;
    private final AccountabilityEventRepository events;

    public AccountabilityService(AccountabilityBlockRepository blocks, AccountabilityEventRepository events) {
        this.blocks = blocks;
        this.events = events;
    }

    @Transactional
    public AccountabilityBlock schedule(UserAccount owner, LocalDate date, LocalTime start, LocalTime end,
                                        String title, String category) {
        if (date == null) throw new IllegalArgumentException("Choose a date for the accountability block.");
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Enter a title.");
        if (start != null && end != null && !end.isAfter(start)) {
            throw new IllegalArgumentException("The end time must be after the start time.");
        }
        AccountabilityBlock block = new AccountabilityBlock();
        block.setBlockKeyForCreation(UUID.randomUUID().toString());
        block.setOwnerForCreation(owner);
        block.setBlockDateForCreation(date);
        block.setStartTimeForCreation(start);
        block.setEndTimeForCreation(end);
        block.setTitleForCreation(title.trim());
        block.setCategoryForCreation(category == null || category.isBlank() ? "Personal" : category.trim());
        blocks.save(block);
        record(block, "SCHEDULED", owner.getDisplayName(), null, block.getState().name());
        return block;
    }

    @Transactional(readOnly = true)
    public List<AccountabilityBlock> list(UserAccount owner, LocalDate from, LocalDate to) {
        return blocks.findAllByOwnerIdAndBlockDateBetweenOrderByBlockDateAscStartTimeAsc(owner.getId(), from, to);
    }

    @Transactional(readOnly = true)
    public List<AccountabilityEvent> events(AccountabilityBlock block) {
        return events.findAllByBlockIdOrderByOccurredAtAsc(block.getId());
    }

    /** Moves a block into its response window and records the member's outcome. */
    @Transactional
    public AccountabilityBlock respond(UserAccount owner, String blockKey, AccountabilityBlock.Outcome outcome) {
        AccountabilityBlock block = require(owner, blockKey);
        if (outcome == null) throw new IllegalArgumentException("Choose an outcome.");
        if (block.getState() == AccountabilityBlock.State.CANCELLED) {
            throw new IllegalStateException("This accountability block was cancelled.");
        }
        String before = block.getState().name();
        block.respond(outcome, Instant.now());
        blocks.save(block);
        record(block, "RESPONDED", owner.getDisplayName(), before, outcome.name());
        return block;
    }

    @Transactional
    public AccountabilityBlock cancel(UserAccount owner, String blockKey) {
        AccountabilityBlock block = require(owner, blockKey);
        String before = block.getState().name();
        block.cancel();
        blocks.save(block);
        record(block, "CANCELLED", owner.getDisplayName(), before, block.getState().name());
        return block;
    }

    /**
     * Advances blocks whose response window has closed, marking them as timed out.
     * Called before the list is served so the client always sees current state.
     */
    @Transactional
    public void applyTimeouts(UserAccount owner, ZoneId zone) {
        Instant now = Instant.now();
        for (AccountabilityBlock block : blocks.findAllByOwnerIdAndBlockDateBetweenOrderByBlockDateAscStartTimeAsc(
                owner.getId(), LocalDate.now(zone).minusDays(30), LocalDate.now(zone).plusDays(30))) {
            if (block.getState() != AccountabilityBlock.State.SCHEDULED
                    && block.getState() != AccountabilityBlock.State.IN_PROGRESS
                    && block.getState() != AccountabilityBlock.State.AWAITING_RESPONSE) {
                continue;
            }
            LocalTime end = block.getEndTime();
            if (end == null) continue;
            Instant deadline = block.getBlockDate().atTime(end).atZone(zone).toInstant().plus(RESPONSE_WINDOW);
            if (now.isBefore(deadline)) continue;
            String before = block.getState().name();
            block.awaitResponse(deadline);
            blocks.save(block);
            record(block, "TIMED_OUT", null, before, block.getState().name());
        }
    }

    /** True when the block passed its response deadline without a recorded outcome. */
    public boolean isTimedOut(AccountabilityBlock block, ZoneId zone) {
        if (block.getRespondedAt() != null) return false;
        LocalTime end = block.getEndTime();
        if (end == null) return false;
        Instant deadline = block.getBlockDate().atTime(end).atZone(zone).toInstant().plus(RESPONSE_WINDOW);
        return Instant.now().isAfter(deadline);
    }

    private AccountabilityBlock require(UserAccount owner, String blockKey) {
        AccountabilityBlock block = blocks.findByBlockKey(blockKey)
                .orElseThrow(() -> new java.util.NoSuchElementException("That accountability block could not be found."));
        if (!block.getOwner().getId().equals(owner.getId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "That accountability block belongs to another member.");
        }
        return block;
    }

    private void record(AccountabilityBlock block, String type, String actor, String before, String after) {
        events.save(new AccountabilityEvent(block, type, actor, before, after));
    }
}
