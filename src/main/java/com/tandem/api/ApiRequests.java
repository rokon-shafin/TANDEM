package com.tandem.api;

/** Request payloads accepted by /api/v1 endpoints. */
public final class ApiRequests {
    private ApiRequests() { }

    public record LoginRequest(String email, String password, String deviceName, String platform) { }

    public record RefreshRequest(String refreshToken) { }

    public record TaskCreate(String title, String description, String category, String priority,
                             String deadline, Integer estimatedMinutes) { }

    public record TaskUpdate(String title, String description, String category, String priority,
                             String deadline, Integer estimatedMinutes) { }

    public record StatusChange(String status) { }

    public record GoalCreate(String title, String description, String category, String goalType,
                             String targetDate, Boolean shared, Boolean hiddenFromMembers) { }

    public record GoalMilestoneWrite(String title, String description, String targetDate) { }

    public record GoalProgress(int value) { }

    public record PlannerCreate(String title, String description, String date, String start, String end,
                                Boolean allDay, String category, String priority, String notes,
                                Long taskId, Long goalId, String recurrence, String recurrenceDays,
                                String recurrenceUntil, Integer reminderMinutes) { }

    public record PlannerSuggestionApprove(Long taskId, String date, String start, String end) { }

    public record AccountabilityResponse(String outcome) { }

    public record HabitCreate(String name, String description, String category, String frequency,
                              java.util.List<String> selectedDays, Integer weeklyTarget,
                              String startDate, String reminderTime) { }

    public record HabitCompletion(String date, String note) { }

    public record RoutineWrite(String subject, String weekday, String start, String end,
                               String room, String instructor, String color) { }

    public record FocusStart(String type, Integer plannedSeconds, Long taskId, String notes) { }

    public record FocusInterruptionCreate(String category, Integer minutes, String notes) { }

    public record SnoozeRequest(String until) { }

    public record PushTokenRequest(String token) { }

    public record ProfileUpdate(String displayName, String timezone, Integer taskReminderMinutes, String theme,
                                String accent, String background, Boolean compact, Boolean reduceMotion,
                                String quietHoursStart, String quietHoursEnd,
                                Integer accountabilityEarlyReminderMinutes) { }

    public record PasswordChange(String currentPassword, String newPassword) { }

    public record PermissionUpdate(Long ownerId, Long viewerId, java.util.List<String> view,
                                   java.util.List<String> create, java.util.List<String> edit,
                                   java.util.List<String> delete) { }
}
