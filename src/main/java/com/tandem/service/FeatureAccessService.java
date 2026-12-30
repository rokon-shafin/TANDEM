package com.tandem.service;

import com.tandem.model.UserAccount;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class FeatureAccessService {
    public enum Feature {
        TASKS("Tasks"), ATTACHMENTS("Task Attachments"), GOALS("Goals"), CALENDAR("Calendar"), PLANNER("24-Hour Planner"),
        WEEKLY_PLAN("Weekly Plan"), CLASS_ROUTINE("Class Routine"), HABITS("Habits"),
        FOCUS("Focus Mode"), TIME_TRACKING("Time Tracking"), LEARNING("Learning Paths"),
        KNOWLEDGE("Knowledge Library"), JOURNAL("Journal"), DAILY_REVIEW("Daily Review"),
        CHALLENGES("Challenges"), NOTIFICATIONS("Notifications"), ACHIEVEMENTS("Achievements"),
        ANALYTICS("Analytics"), REPORTS("Reports"), QUICK_CAPTURE("Quick Capture"),
        LOCATION("Live Location"), SCREEN_TIME("Screen Time"),
        SETTINGS("Settings"), USER_MANAGEMENT("User Management");

        private final String label;
        Feature(String label) { this.label = label; }
        public String id() { return name(); }
        public String label() { return label; }
    }

    public record FeatureOption(String id, String label) {}

    public List<FeatureOption> options() {
        return Arrays.stream(Feature.values()).map(f -> new FeatureOption(f.id(), f.label())).toList();
    }

    public boolean enabled(UserAccount user, Feature feature) {
        if (user == null || feature == null) return false;
        // Personal settings belong to every signed-in account, so they are not part of the
        // administrator-managed feature grant list.
        if (feature == Feature.SETTINGS) return true;
        // User management is an administrator-only area regardless of the grant list.
        if (feature == Feature.USER_MANAGEMENT) return user.getRole() == UserAccount.Role.MASTER_ADMIN;
        if (user.getRole() == UserAccount.Role.MASTER_ADMIN) return true;
        String value = user.getFeatureAccess() == null ? "" : user.getFeatureAccess().trim();
        // Blank is the legacy "never backfilled" state, not a restriction:
        // existing members with a blank value keep every module (V39 also
        // backfills them to ALL). An admin who explicitly restricts a
        // member to nothing stores the NONE sentinel from encode(), which
        // matches no feature, so explicit restriction still works.
        if (value.isEmpty()) return true;
        return "ALL".equalsIgnoreCase(value)
                || Arrays.stream(value.split(",")).map(String::trim).anyMatch(feature.name()::equalsIgnoreCase);
    }

    public Set<String> enabledIds(UserAccount user) {
        Set<String> result = new LinkedHashSet<>();
        for (Feature feature : Feature.values()) if (enabled(user, feature)) result.add(feature.id());
        return Collections.unmodifiableSet(result);
    }

    /**
     * Modules a member needs before sharing can work at all: without them
     * the member's own location / screen-time uploads are rejected and the
     * account looks permanently invisible, even after consent and grants.
     */
    public static final List<Feature> SHARING_MODULES = List.of(Feature.LOCATION, Feature.SCREEN_TIME);

    /**
     * Modules every explicit invitation list gains: the sharing modules plus
     * NOTIFICATIONS, without which a member's reminders and alarms are
     * rejected by the API (403) and silently never arrive.
     */
    public static final List<Feature> ESSENTIAL_MODULES =
            List.of(Feature.LOCATION, Feature.SCREEN_TIME, Feature.NOTIFICATIONS);

    /** Stored value for an explicit admin restriction to no optional modules. */
    public static final String NONE = "NONE";

    /**
     * Normalises a stored feature list for a newly registered member.
     * Blank (an invitation created with no feature selection) and ALL mean
     * every module; an explicit list — typically chosen before the sharing
     * modules existed — gains LOCATION, SCREEN_TIME and NOTIFICATIONS so
     * consenting to sharing and receiving reminders are never silently
     * blocked by module access. The Master Admin can still revoke any of
     * them afterwards per member; that explicit later choice is stored
     * as-is and not re-added here.
     */
    public static String ensureSharingModules(String encoded) {
        if (encoded == null || encoded.isBlank() || "ALL".equalsIgnoreCase(encoded.trim())) {
            return "ALL";
        }
        EnumSet<Feature> parsed = EnumSet.noneOf(Feature.class);
        if (!NONE.equalsIgnoreCase(encoded.trim())) {
            for (String value : encoded.split(",")) {
                try {
                    parsed.add(Feature.valueOf(value.trim().toUpperCase(Locale.ROOT)));
                } catch (RuntimeException ignored) {
                    // Drop unknown names rather than failing registration.
                }
            }
        }
        parsed.addAll(ESSENTIAL_MODULES);
        return String.join(",", parsed.stream().map(Feature::name).toList());
    }

    public String encode(Collection<String> selected) {
        // Explicit empty selection = restrict to nothing. It must not be
        // stored blank: blank is the legacy all-modules state (see enabled).
        if (selected == null || selected.isEmpty()) return NONE;
        EnumSet<Feature> parsed = EnumSet.noneOf(Feature.class);
        for (String value : selected) {
            try { parsed.add(Feature.valueOf(value.trim().toUpperCase(Locale.ROOT))); }
            catch (RuntimeException ex) { throw new IllegalArgumentException("Unknown feature selection."); }
        }
        return String.join(",", parsed.stream().map(Feature::name).toList());
    }

    /** Module required for an /api/v1 path, mirroring the web mapping. Empty = always allowed. */
    public Optional<Feature> requiredForApiPath(String path) {
        if (path == null || !path.startsWith("/api/v1/")) return Optional.empty();
        String rest = path.substring("/api/v1/".length());
        String head = rest.split("/")[0];
        if (head.equals("sharing")) return requiredForSharingPath(rest);
        return switch (head) {
            case "tasks" -> Optional.of(Feature.TASKS);
            case "attachments" -> Optional.of(Feature.ATTACHMENTS);
            case "goals" -> Optional.of(Feature.GOALS);
            case "calendar" -> Optional.of(Feature.CALENDAR);
            case "planner", "accountability" -> Optional.of(Feature.PLANNER);
            case "weekly" -> Optional.of(Feature.WEEKLY_PLAN);
            case "routines" -> Optional.of(Feature.CLASS_ROUTINE);
            case "habits" -> Optional.of(Feature.HABITS);
            case "focus" -> Optional.of(Feature.FOCUS);
            case "time" -> Optional.of(Feature.TIME_TRACKING);
            case "learning", "study" -> Optional.of(Feature.LEARNING);
            case "knowledge" -> Optional.of(Feature.KNOWLEDGE);
            case "journal" -> Optional.of(Feature.JOURNAL);
            case "challenges" -> Optional.of(Feature.CHALLENGES);
            case "notifications" -> Optional.of(Feature.NOTIFICATIONS);
            case "achievements" -> Optional.of(Feature.ACHIEVEMENTS);
            case "insights" -> Optional.of(Feature.ANALYTICS);
            case "capture" -> Optional.of(Feature.QUICK_CAPTURE);
            case "admin" -> Optional.of(Feature.USER_MANAGEMENT);
            case "auth", "settings", "dashboard", "access" -> Optional.empty();
            default -> Optional.empty();
        };
    }

    /**
     * Sharing sub-routes: data reads and uploads need the matching module
     * grant (on top of subject consent, enforced in SharingService), while
     * /sharing/me, the consent switch and the admin permission matrix stay
     * reachable for every signed-in account so a member whose module was
     * revoked can still pause/stop sharing, and the admin can still manage
     * grants. Consent off blocks reads and uploads immediately, admin included.
     * The member picker and unified member-data reads are likewise gated by
     * consent + admin grant (SharingService), not by module access, so a
     * granted category is never hidden behind a second, invisible switch.
     */
    private Optional<Feature> requiredForSharingPath(String rest) {
        String[] segments = rest.split("/");
        if (segments.length < 2) return Optional.empty();
        return switch (segments[1]) {
            case "location" -> Optional.of(Feature.LOCATION);
            case "screen-time" -> Optional.of(Feature.SCREEN_TIME);
            default -> Optional.empty();
        };
    }

    public Optional<Feature> requiredForPath(String path) {
        if (path.equals("/attachments") || path.startsWith("/attachments/")
                || path.matches("/tasks/\\d+/attachments(?:/.*)?")) return Optional.of(Feature.ATTACHMENTS);
        if (path.equals("/tasks") || path.startsWith("/tasks/")) return Optional.of(Feature.TASKS);
        if (path.equals("/goals") || path.startsWith("/goals/")) return Optional.of(Feature.GOALS);
        if (path.equals("/calendar") || path.startsWith("/calendar/")) return Optional.of(Feature.CALENDAR);
        if (path.equals("/planner") || path.startsWith("/planner/")) return Optional.of(Feature.PLANNER);
        if (path.equals("/weekly") || path.startsWith("/weekly/")) return Optional.of(Feature.WEEKLY_PLAN);
        if (path.equals("/routine") || path.startsWith("/routine/")) return Optional.of(Feature.CLASS_ROUTINE);
        if (path.equals("/habits") || path.startsWith("/habits/")) return Optional.of(Feature.HABITS);
        if (path.equals("/focus") || path.startsWith("/focus/")) return Optional.of(Feature.FOCUS);
        if (path.equals("/time") || path.startsWith("/time/")) return Optional.of(Feature.TIME_TRACKING);
        if (path.equals("/learn") || path.startsWith("/learn/")) return Optional.of(Feature.LEARNING);
        if (path.equals("/knowledge") || path.startsWith("/knowledge/")) return Optional.of(Feature.KNOWLEDGE);
        if (path.equals("/journal") || path.startsWith("/journal/")) return Optional.of(Feature.JOURNAL);
        if (path.equals("/shutdown") || path.startsWith("/shutdown/")) return Optional.of(Feature.DAILY_REVIEW);
        if (path.equals("/challenges") || path.startsWith("/challenges/")) return Optional.of(Feature.CHALLENGES);
        if (path.equals("/notifications") || path.startsWith("/notifications/")) return Optional.of(Feature.NOTIFICATIONS);
        if (path.equals("/achievements") || path.startsWith("/achievements/")) return Optional.of(Feature.ACHIEVEMENTS);
        if (path.equals("/analytics") || path.startsWith("/analytics/")) return Optional.of(Feature.ANALYTICS);
        if (path.equals("/reports") || path.startsWith("/reports/")) return Optional.of(Feature.REPORTS);
        if (path.equals("/capture") || path.startsWith("/capture/")) return Optional.of(Feature.QUICK_CAPTURE);
        return Optional.empty();
    }
}
