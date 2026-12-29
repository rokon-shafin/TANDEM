package com.tandem.service;

import com.tandem.model.AuditLog;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * Master Admin moderation: hard-delete a member's stored data by category or
 * by individual item.
 *
 * <p>Rules enforced here (the controller also checks the admin role):
 * <ul>
 *   <li>Only a Master Admin may clear or delete; a member can never delete
 *       another member's data through this service.</li>
 *   <li>A Master Admin account's data is protected: it cannot be cleared or
 *       item-deleted here, including by the admin themself. The account
 *       itself is never deleted by this service.</li>
 *   <li>Location / screen-time consent gates <em>viewing</em> (see
 *       {@link SharingService}); it does not block moderation deletion of the
 *       stored history. This service never reads consent rows and never
 *       returns stored content — counts are numbers only.</li>
 *   <li>Every clear / item delete writes an audit row with actor, subject,
 *       category and deleted count, and no record content.</li>
 * </ul>
 *
 * <p>Deletes are hard deletes (including previously soft-deleted rows) done
 * with bulk SQL inside one transaction, children before parents where the
 * schema has no {@code ON DELETE CASCADE}. {@code deletedCount} is the number
 * of primary rows removed from the category's own table; child rows removed
 * with them (history, entries, participants, per-app screen-time rows, …)
 * are not counted separately. Attachment files belonging to removed
 * attachment rows are deleted from disk after commit.
 *
 * <p>There is deliberately no {@code calendar} category: calendar entries are
 * derived from tasks, planner activities, goals and routines, so clearing
 * those categories clears the calendar. Account records, audit logs,
 * sessions/device tokens and sharing consent/permissions are also not
 * categories here.
 */
@Service
public class AdminModerationService {

    /** Supported category ids, in the order counts are reported. */
    public static final List<String> CATEGORIES = List.of(
            "tasks", "planner", "accountability", "routines", "focus", "habits",
            "goals", "weekly-plans", "learning", "knowledge", "journal",
            "daily-reviews", "time-tracking", "distractions", "challenges",
            "study-notebooks", "notifications", "quick-capture", "location",
            "screen-time", "attachments", "achievements", "activity-history");

    /** Primary-table count query per category; the single parameter is the subject user id. */
    private static final Map<String, String> COUNT_SQL = Map.ofEntries(
            Map.entry("tasks", "SELECT COUNT(*) FROM tasks WHERE owner_id = ?"),
            Map.entry("planner", "SELECT COUNT(*) FROM scheduled_activities WHERE owner_id = ?"),
            Map.entry("accountability", "SELECT COUNT(*) FROM accountability_blocks WHERE owner_id = ?"),
            Map.entry("routines", "SELECT COUNT(*) FROM class_routines WHERE owner_id = ?"),
            Map.entry("focus", "SELECT COUNT(*) FROM focus_sessions WHERE owner_id = ?"),
            Map.entry("habits", "SELECT COUNT(*) FROM habits WHERE owner_id = ?"),
            Map.entry("goals", "SELECT COUNT(*) FROM goals WHERE owner_id = ?"),
            Map.entry("weekly-plans", "SELECT COUNT(*) FROM weekly_plans WHERE owner_id = ?"),
            Map.entry("learning", "SELECT COUNT(*) FROM learning_paths WHERE owner_id = ?"),
            Map.entry("knowledge", "SELECT COUNT(*) FROM knowledge_items WHERE owner_id = ?"),
            Map.entry("journal", "SELECT COUNT(*) FROM journal_entries WHERE owner_id = ?"),
            Map.entry("daily-reviews", "SELECT COUNT(*) FROM daily_reviews WHERE owner_id = ?"),
            Map.entry("time-tracking", "SELECT COUNT(*) FROM time_entries WHERE owner_id = ?"),
            Map.entry("distractions", "SELECT COUNT(*) FROM distraction_entries WHERE owner_id = ?"),
            Map.entry("challenges", "SELECT COUNT(*) FROM challenges WHERE created_by = ?"),
            Map.entry("study-notebooks", "SELECT COUNT(*) FROM study_notebooks WHERE owner_id = ?"),
            Map.entry("notifications", "SELECT COUNT(*) FROM notifications WHERE user_id = ?"),
            Map.entry("quick-capture", "SELECT COUNT(*) FROM quick_capture_items WHERE owner_id = ?"),
            Map.entry("location", "SELECT COUNT(*) FROM location_point WHERE user_id = ?"),
            Map.entry("screen-time", "SELECT COUNT(*) FROM screen_time_day WHERE user_id = ?"),
            Map.entry("attachments", "SELECT COUNT(*) FROM attachments WHERE owner_id = ?"),
            Map.entry("achievements", "SELECT COUNT(*) FROM user_achievements WHERE user_id = ?"),
            Map.entry("activity-history", "SELECT COUNT(*) FROM activities WHERE actor_id = ?"));

    private final JdbcTemplate jdbc;
    private final AuditLogRepository audit;
    private final AttachmentService attachments;

    public AdminModerationService(JdbcTemplate jdbc, AuditLogRepository audit,
                                  AttachmentService attachments) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.attachments = attachments;
    }

    public record ModerationResult(String category, long deletedCount) { }

    /**
     * Normalises a category id, or throws when it is not supported. The
     * canonical ids are kebab-case; upper-case underscore spellings such as
     * {@code SCREEN_TIME} (as sent by the Android client) are accepted as
     * aliases and normalised to the canonical id.
     */
    public static String requireCategory(String category) {
        String normalised = category == null ? ""
                : category.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        if (!CATEGORIES.contains(normalised)) {
            throw new IllegalArgumentException("Unsupported data category: " + category);
        }
        return normalised;
    }

    /** Primary-row counts for every category. Numbers only, never content. */
    public Map<String, Long> counts(UserAccount actor, UserAccount target) {
        requireAdmin(actor);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String category : CATEGORIES) {
            Long count = jdbc.queryForObject(COUNT_SQL.get(category), Long.class, target.getId());
            counts.put(category, count == null ? 0L : count);
        }
        return counts;
    }

    /** Clears every stored row of one category for the subject member. */
    @Transactional
    public ModerationResult clearCategory(UserAccount actor, UserAccount target, String category) {
        requireAdmin(actor);
        requireDeletableTarget(target);
        String normalised = requireCategory(category);
        long deleted = deleteCategory(target.getId(), normalised);
        audit.save(new AuditLog(actor, target, "ADMIN_DATA_MODERATION", target.getId(),
                "CLEAR_CATEGORY", null,
                "category=" + normalised + ", deletedCount=" + deleted,
                "Master Admin cleared a member data category"));
        return new ModerationResult(normalised, deleted);
    }

    /**
     * Deletes one item of a category belonging to the subject member.
     * {@code itemId} is the numeric id for most categories, the notebook UUID
     * for {@code study-notebooks}, and an ISO date ({@code yyyy-MM-dd}) for
     * {@code screen-time} (one day, including its per-app rows).
     */
    @Transactional
    public ModerationResult deleteItem(UserAccount actor, UserAccount target, String category,
                                       String itemId) {
        requireAdmin(actor);
        requireDeletableTarget(target);
        String normalised = requireCategory(category);
        long deleted = deleteOne(target.getId(), normalised, itemId);
        audit.save(new AuditLog(actor, target, "ADMIN_DATA_MODERATION", target.getId(),
                "DELETE_ITEM", null,
                "category=" + normalised + ", itemId=" + itemId + ", deletedCount=" + deleted,
                "Master Admin deleted a member data item"));
        return new ModerationResult(normalised, deleted);
    }

    private static void requireAdmin(UserAccount actor) {
        if (actor == null || actor.getRole() != UserAccount.Role.MASTER_ADMIN) {
            throw new AccessDeniedException("Only the Master Admin can moderate member data.");
        }
    }

    private static void requireDeletableTarget(UserAccount target) {
        if (target.getRole() == UserAccount.Role.MASTER_ADMIN) {
            throw new AccessDeniedException("Master Admin data cannot be cleared or deleted here.");
        }
    }

    // ---- category clears -----------------------------------------------------
    // Child rows without ON DELETE CASCADE are removed first; rows whose
    // foreign keys are ON DELETE SET NULL (focus/knowledge/planner/time links
    // to tasks and goals) keep their own data with the link cleared.

    private long deleteCategory(long userId, String category) {
        return switch (category) {
            case "tasks" -> {
                deleteAttachmentRows("task_id IN (SELECT id FROM tasks WHERE owner_id = ?)", userId);
                jdbc.update("DELETE FROM task_history WHERE task_id IN "
                        + "(SELECT id FROM tasks WHERE owner_id = ?)", userId);
                // weekly_plan_tasks rows cascade with the task.
                yield jdbc.update("DELETE FROM tasks WHERE owner_id = ?", userId);
            }
            case "goals" -> {
                deleteAttachmentRows("goal_id IN (SELECT id FROM goals WHERE owner_id = ?)", userId);
                jdbc.update("DELETE FROM goal_milestones WHERE goal_id IN "
                        + "(SELECT id FROM goals WHERE owner_id = ?)", userId);
                jdbc.update("DELETE FROM goal_progress_history WHERE goal_id IN "
                        + "(SELECT id FROM goals WHERE owner_id = ?)", userId);
                yield jdbc.update("DELETE FROM goals WHERE owner_id = ?", userId);
            }
            case "challenges" -> {
                // Participants of the member's challenges, plus the member's
                // own participation in other members' challenges.
                jdbc.update("DELETE FROM challenge_participants WHERE user_id = ? "
                        + "OR challenge_id IN (SELECT id FROM challenges WHERE created_by = ?)",
                        userId, userId);
                yield jdbc.update("DELETE FROM challenges WHERE created_by = ?", userId);
            }
            case "study-notebooks" -> {
                deleteStudyRows("notebook_id IN (SELECT id FROM study_notebooks WHERE owner_id = ?)",
                        userId);
                yield jdbc.update("DELETE FROM study_notebooks WHERE owner_id = ?", userId);
            }
            case "screen-time" -> {
                jdbc.update("DELETE FROM screen_time_app WHERE user_id = ?", userId);
                yield jdbc.update("DELETE FROM screen_time_day WHERE user_id = ?", userId);
            }
            case "attachments" -> {
                List<String> storedNames = jdbc.queryForList(
                        "SELECT stored_name FROM attachments WHERE owner_id = ?",
                        String.class, userId);
                long deleted = jdbc.update("DELETE FROM attachments WHERE owner_id = ?", userId);
                attachments.deleteStoredFilesAfterCommit(storedNames);
                yield deleted;
            }
            // Single-table categories (children cascade in the schema):
            // planner occurrences, accountability events, habit entries,
            // weekly-plan tasks and learning topics all ON DELETE CASCADE.
            case "planner" -> jdbc.update(
                    "DELETE FROM scheduled_activities WHERE owner_id = ?", userId);
            case "accountability" -> jdbc.update(
                    "DELETE FROM accountability_blocks WHERE owner_id = ?", userId);
            case "routines" -> jdbc.update(
                    "DELETE FROM class_routines WHERE owner_id = ?", userId);
            case "focus" -> jdbc.update(
                    "DELETE FROM focus_sessions WHERE owner_id = ?", userId);
            case "habits" -> jdbc.update("DELETE FROM habits WHERE owner_id = ?", userId);
            case "weekly-plans" -> jdbc.update(
                    "DELETE FROM weekly_plans WHERE owner_id = ?", userId);
            case "learning" -> jdbc.update(
                    "DELETE FROM learning_paths WHERE owner_id = ?", userId);
            case "knowledge" -> jdbc.update(
                    "DELETE FROM knowledge_items WHERE owner_id = ?", userId);
            case "journal" -> jdbc.update(
                    "DELETE FROM journal_entries WHERE owner_id = ?", userId);
            case "daily-reviews" -> jdbc.update(
                    "DELETE FROM daily_reviews WHERE owner_id = ?", userId);
            case "time-tracking" -> jdbc.update(
                    "DELETE FROM time_entries WHERE owner_id = ?", userId);
            case "distractions" -> jdbc.update(
                    "DELETE FROM distraction_entries WHERE owner_id = ?", userId);
            case "notifications" -> jdbc.update(
                    "DELETE FROM notifications WHERE user_id = ?", userId);
            case "quick-capture" -> jdbc.update(
                    "DELETE FROM quick_capture_items WHERE owner_id = ?", userId);
            case "location" -> jdbc.update(
                    "DELETE FROM location_point WHERE user_id = ?", userId);
            case "achievements" -> jdbc.update(
                    "DELETE FROM user_achievements WHERE user_id = ?", userId);
            case "activity-history" -> jdbc.update(
                    "DELETE FROM activities WHERE actor_id = ?", userId);
            default -> throw new IllegalArgumentException("Unsupported data category: " + category);
        };
    }

    // ---- single-item deletes ---------------------------------------------------

    private long deleteOne(long userId, String category, String itemId) {
        if (itemId == null || itemId.isBlank()) {
            throw new IllegalArgumentException("An item id is required.");
        }
        String id = itemId.trim();
        return switch (category) {
            case "study-notebooks" -> {
                UUID notebookId = parseUuid(id);
                requireExists("SELECT COUNT(*) FROM study_notebooks WHERE id = ? AND owner_id = ?",
                        notebookId, userId);
                deleteStudyRows("notebook_id = ?", notebookId);
                yield jdbc.update("DELETE FROM study_notebooks WHERE id = ? AND owner_id = ?",
                        notebookId, userId);
            }
            case "screen-time" -> {
                LocalDate day = parseDate(id);
                requireExists("SELECT COUNT(*) FROM screen_time_day WHERE user_id = ? AND date = ?",
                        userId, Date.valueOf(day));
                jdbc.update("DELETE FROM screen_time_app WHERE user_id = ? AND date = ?",
                        userId, Date.valueOf(day));
                yield jdbc.update("DELETE FROM screen_time_day WHERE user_id = ? AND date = ?",
                        userId, Date.valueOf(day));
            }
            case "tasks" -> {
                long taskId = parseId(id);
                requireExists("SELECT COUNT(*) FROM tasks WHERE id = ? AND owner_id = ?",
                        taskId, userId);
                deleteAttachmentRows("task_id = ?", taskId);
                jdbc.update("DELETE FROM task_history WHERE task_id = ?", taskId);
                yield jdbc.update("DELETE FROM tasks WHERE id = ? AND owner_id = ?", taskId, userId);
            }
            case "goals" -> {
                long goalId = parseId(id);
                requireExists("SELECT COUNT(*) FROM goals WHERE id = ? AND owner_id = ?",
                        goalId, userId);
                deleteAttachmentRows("goal_id = ?", goalId);
                jdbc.update("DELETE FROM goal_milestones WHERE goal_id = ?", goalId);
                jdbc.update("DELETE FROM goal_progress_history WHERE goal_id = ?", goalId);
                yield jdbc.update("DELETE FROM goals WHERE id = ? AND owner_id = ?", goalId, userId);
            }
            case "challenges" -> {
                long challengeId = parseId(id);
                requireExists("SELECT COUNT(*) FROM challenges WHERE id = ? AND created_by = ?",
                        challengeId, userId);
                jdbc.update("DELETE FROM challenge_participants WHERE challenge_id = ?", challengeId);
                yield jdbc.update("DELETE FROM challenges WHERE id = ? AND created_by = ?",
                        challengeId, userId);
            }
            case "attachments" -> {
                long attachmentId = parseId(id);
                List<String> storedNames = jdbc.queryForList(
                        "SELECT stored_name FROM attachments WHERE id = ? AND owner_id = ?",
                        String.class, attachmentId, userId);
                if (storedNames.isEmpty()) throw new NoSuchElementException("No such item.");
                long deleted = jdbc.update(
                        "DELETE FROM attachments WHERE id = ? AND owner_id = ?", attachmentId, userId);
                attachments.deleteStoredFilesAfterCommit(storedNames);
                yield deleted;
            }
            default -> {
                String[] tableAndOwner = simpleTable(category);
                long rowId = parseId(id);
                requireExists("SELECT COUNT(*) FROM " + tableAndOwner[0]
                        + " WHERE id = ? AND " + tableAndOwner[1] + " = ?", rowId, userId);
                yield jdbc.update("DELETE FROM " + tableAndOwner[0]
                        + " WHERE id = ? AND " + tableAndOwner[1] + " = ?", rowId, userId);
            }
        };
    }

    /** Table and owner column for categories whose item is one owned row. */
    private static String[] simpleTable(String category) {
        return switch (category) {
            case "planner" -> new String[] {"scheduled_activities", "owner_id"};
            case "accountability" -> new String[] {"accountability_blocks", "owner_id"};
            case "routines" -> new String[] {"class_routines", "owner_id"};
            case "focus" -> new String[] {"focus_sessions", "owner_id"};
            case "habits" -> new String[] {"habits", "owner_id"};
            case "weekly-plans" -> new String[] {"weekly_plans", "owner_id"};
            case "learning" -> new String[] {"learning_paths", "owner_id"};
            case "knowledge" -> new String[] {"knowledge_items", "owner_id"};
            case "journal" -> new String[] {"journal_entries", "owner_id"};
            case "daily-reviews" -> new String[] {"daily_reviews", "owner_id"};
            case "time-tracking" -> new String[] {"time_entries", "owner_id"};
            case "distractions" -> new String[] {"distraction_entries", "owner_id"};
            case "notifications" -> new String[] {"notifications", "user_id"};
            case "quick-capture" -> new String[] {"quick_capture_items", "owner_id"};
            case "location" -> new String[] {"location_point", "user_id"};
            case "achievements" -> new String[] {"user_achievements", "user_id"};
            case "activity-history" -> new String[] {"activities", "actor_id"};
            default -> throw new IllegalArgumentException("Unsupported data category: " + category);
        };
    }

    /** Removes attachment rows matching a task/goal scope, files after commit. */
    private void deleteAttachmentRows(String scope, Object... params) {
        List<String> storedNames = jdbc.queryForList(
                "SELECT stored_name FROM attachments WHERE " + scope, String.class, params);
        if (storedNames.isEmpty()) return;
        jdbc.update("DELETE FROM attachments WHERE " + scope, params);
        attachments.deleteStoredFilesAfterCommit(storedNames);
    }

    /** Removes study completion events, topics and pages for a notebook scope. */
    private void deleteStudyRows(String notebookScope, Object... params) {
        String pages = "SELECT id FROM study_pages WHERE " + notebookScope;
        jdbc.update("DELETE FROM study_completion_events WHERE topic_id IN "
                + "(SELECT id FROM study_topics WHERE page_id IN (" + pages + "))", params);
        jdbc.update("DELETE FROM study_topics WHERE page_id IN (" + pages + ")", params);
        jdbc.update("DELETE FROM study_pages WHERE " + notebookScope, params);
    }

    private void requireExists(String countSql, Object... params) {
        Long count = jdbc.queryForObject(countSql, Long.class, params);
        if (count == null || count == 0) throw new NoSuchElementException("No such item.");
    }

    private static long parseId(String itemId) {
        try {
            return Long.parseLong(itemId);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Item id must be a number for this category.");
        }
    }

    private static UUID parseUuid(String itemId) {
        try {
            return UUID.fromString(itemId);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Item id must be a notebook UUID for this category.");
        }
    }

    private static LocalDate parseDate(String itemId) {
        try {
            return LocalDate.parse(itemId);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException(
                    "Item id must be an ISO date (yyyy-MM-dd) for screen-time.");
        }
    }
}
