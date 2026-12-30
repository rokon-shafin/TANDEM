package com.tandem.service;

import com.tandem.model.AccountabilityBlock;
import com.tandem.model.AccountabilityEvent;
import com.tandem.model.UserAccount;
import com.tandem.model.ScheduledActivity;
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

    /**
     * Materialize one planner occurrence without duplicating an existing commitment.
     *
     * <p>The existence check below is only a fast path. Creation itself is a conflict-safe
     * insert against the V37 partial unique index, so if a concurrent planner mutation or
     * the hourly materializer creates the same occurrence between the check and the insert,
     * this call simply finds it already present instead of raising a unique violation that
     * would roll back the caller's whole transaction. The SCHEDULED event is recorded only
     * by the call that actually inserted the block.
     */
    @Transactional
    public void scheduleForActivity(ScheduledActivity activity, LocalDate date) {
        if (activity.getId() == null || !activity.occursOn(date)) return;
        if (blocks.findBySourceActivityIdAndBlockDate(activity.getId(), date).isPresent()) return;
        String title = activity.getTitle();
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Enter a title.");
        LocalTime start = activity.getStartTime();
        LocalTime end = activity.getEndTime();
        if (start != null && end != null && !end.isAfter(start)) {
            throw new IllegalArgumentException("The end time must be after the start time.");
        }
        String category = activity.getCategory();
        int inserted = blocks.insertOccurrenceIfAbsent(UUID.randomUUID().toString(),
                activity.getOwner().getId(), activity.getId(), date, start, end, title.trim(),
                category == null || category.isBlank() ? "Personal" : category.trim(), Instant.now());
        if (inserted == 0) return;
        AccountabilityBlock block = blocks.findBySourceActivityIdAndBlockDate(activity.getId(), date)
                .orElseThrow(() -> new IllegalStateException(
                        "The accountability block could not be loaded after it was created."));
        record(block, "SCHEDULED", activity.getOwner().getDisplayName(), null, block.getState().name());
    }

    /** Update future pending commitments after a series edit, preserving recorded outcomes. */
    @Transactional
    public void syncActivity(ScheduledActivity activity) {
        LocalDate today = LocalDate.now(ZoneId.of(activity.getOwner().getTimezone()));
        for (AccountabilityBlock block : blocks.findAllBySourceActivityId(activity.getId())) {
            if (block.getBlockDate().isBefore(today) || !pending(block)) continue;
            if (!activity.occursOn(block.getBlockDate())) {
                cancelPending(block);
            } else {
                block.updateScheduledDetails(activity.getTitle(), activity.getCategory(),
                        activity.getStartTime(), activity.getEndTime());
                blocks.save(block);
            }
        }
        if (!activity.getActivityDate().isBefore(today)) scheduleForActivity(activity, activity.getActivityDate());
    }

    @Transactional
    public void cancelActivity(Long activityId) {
        for (AccountabilityBlock block : blocks.findAllBySourceActivityId(activityId)) {
            if (pending(block)) cancelPending(block);
        }
    }

    @Transactional
    public void activityStatus(ScheduledActivity activity, LocalDate date, ScheduledActivity.Status status) {
        if (status != ScheduledActivity.Status.COMPLETED && status != ScheduledActivity.Status.SKIPPED) return;
        scheduleForActivity(activity, date);
        var found = blocks.findBySourceActivityIdAndBlockDate(activity.getId(), date);
        if (found.isEmpty() || !pending(found.get())) return;
        AccountabilityBlock block = found.get();
        if (status == ScheduledActivity.Status.COMPLETED) {
            String before = block.getState().name();
            block.respond(AccountabilityBlock.Outcome.COMPLETED, Instant.now());
            blocks.save(block);
            record(block, "RESPONDED", null, before, block.getState().name());
        } else if (status == ScheduledActivity.Status.SKIPPED) {
            cancelPending(block);
        }
    }

    @Transactional
    public void activityReopened(ScheduledActivity activity, LocalDate date,
                                 ScheduledActivity.Status previous) {
        var found = blocks.findBySourceActivityIdAndBlockDate(activity.getId(), date);
        if (found.isEmpty()) return;
        AccountabilityBlock block = found.get();
        boolean matching = previous == ScheduledActivity.Status.COMPLETED
                && block.getState() == AccountabilityBlock.State.COMPLETED
                || previous == ScheduledActivity.Status.SKIPPED
                && block.getState() == AccountabilityBlock.State.CANCELLED;
        if (!matching) return;
        String before = block.getState().name();
        block.reopen();
        blocks.save(block);
        record(block, "REOPENED", null, before, block.getState().name());
    }

    private boolean pending(AccountabilityBlock block) {
        return block.getState() == AccountabilityBlock.State.SCHEDULED
                || block.getState() == AccountabilityBlock.State.IN_PROGRESS
                || block.getState() == AccountabilityBlock.State.AWAITING_RESPONSE;
    }

    private void cancelPending(AccountabilityBlock block) {
        String before = block.getState().name();
        block.cancel();
        blocks.save(block);
        record(block, "CANCELLED", null, before, block.getState().name());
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

    /** Process pending blocks periodically, even when no member opens the list. */
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60_000)
    @Transactional
    public void processTimeouts() {
        for (AccountabilityBlock block : blocks.findAllByStateIn(List.of(
                AccountabilityBlock.State.SCHEDULED, AccountabilityBlock.State.IN_PROGRESS,
                AccountabilityBlock.State.AWAITING_RESPONSE))) {
            ZoneId zone;
            try {
                zone = ZoneId.of(block.getOwner().getTimezone());
            } catch (java.time.DateTimeException | NullPointerException invalidZone) {
                zone = ZoneId.of("Asia/Dhaka");
            }
            applyTimeout(block, zone, Instant.now());
        }
    }

    /** Also refresh state when a list is requested. */
    @Transactional
    public void applyTimeouts(UserAccount owner, ZoneId zone) {
        Instant now = Instant.now();
        for (AccountabilityBlock block : blocks.findAllByOwnerIdAndBlockDateBetweenOrderByBlockDateAscStartTimeAsc(
                owner.getId(), LocalDate.now(zone).minusDays(30), LocalDate.now(zone).plusDays(30))) {
            applyTimeout(block, zone, now);
        }
    }

    private void applyTimeout(AccountabilityBlock block, ZoneId zone, Instant now) {
        if (block.getState() != AccountabilityBlock.State.SCHEDULED
                && block.getState() != AccountabilityBlock.State.IN_PROGRESS
                && block.getState() != AccountabilityBlock.State.AWAITING_RESPONSE) return;
        LocalTime end = block.getEndTime();
        if (end == null) return;
        Instant deadline = block.getBlockDate().atTime(end).atZone(zone).toInstant().plus(RESPONSE_WINDOW);
        if (now.isBefore(deadline)) return;
        String before = block.getState().name();
        block.timeOut(deadline);
        blocks.save(block);
        record(block, "TIMED_OUT", null, before, block.getState().name());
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
