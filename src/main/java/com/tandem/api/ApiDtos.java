package com.tandem.api;

import java.util.List;

/**
 * Response payloads for /api/v1. Field names and types must match the Android
 * {@code ApiModels.kt} data classes exactly.
 */
public final class ApiDtos {
    private ApiDtos() { }

    // ---- auth ----------------------------------------------------------------

    public record DeviceSession(String sessionId, String deviceName, String platform,
                                String createdAt, String lastUsedAt, String expiresAt, boolean current) { }

    public record ApiUser(Long id, String email, String displayName, String role, String timezone, boolean mustChangePassword) { }

    public record TokenResponse(String accessToken, String refreshToken, String tokenType,
                                long expiresIn, DeviceSession session, ApiUser user) { }

    // ---- generic paging ------------------------------------------------------

    public record PageDto<T>(List<T> items, int page, int size, long totalElements, int totalPages) { }

    // ---- tasks ---------------------------------------------------------------

    public record TaskDto(Long id, Long ownerId, String ownerName, String title, String description,
                          String category, String priority, String status, String deadline,
                          Integer estimatedMinutes, int actualMinutes, String createdAt, String updatedAt,
                          boolean canEdit, boolean canDelete) { }

    public record TaskCreate(String title, String description, String category, String priority,
                             String deadline, Integer estimatedMinutes) { }

    public record TaskUpdate(String title, String description, String category, String priority,
                             String deadline, Integer estimatedMinutes) { }

    public record StatusChange(String status) { }

    // ---- goals ---------------------------------------------------------------

    public record GoalMilestoneDto(Long id, String title, String description, String targetDate,
                                   boolean completed, boolean canCreate, boolean canEdit, boolean canDelete) { }

    public record GoalDto(Long id, Long ownerId, String ownerName, String title, String description,
                          String category, String goalType, String targetDate, int progress, String status,
                          boolean canCreate, boolean canEdit, boolean canDelete,
                          List<GoalMilestoneDto> milestones) { }

    public record GoalCreate(String title, String description, String category, String goalType,
                             String targetDate, boolean shared, boolean hiddenFromMembers) { }

    public record GoalMilestoneWrite(String title, String description, String targetDate) { }

    public record GoalProgress(int value) { }

    public record DashboardGoalDto(Long id, Long ownerId, String ownerName, String title,
                                   int progress, String targetDate, String status) { }

    // ---- planner -------------------------------------------------------------

    public record PlannerDto(Long id, Long ownerId, String ownerName, String title, String description,
                             String date, String start, String end, boolean allDay, String category,
                             String priority, String status, boolean conflict, boolean overdue,
                             Long taskId, Long goalId, String recurrence, boolean canEdit, boolean canDelete,
                             String notes, String recurrenceDays, String recurrenceUntil, int reminderMinutes) { }

    public record PlannerCreate(String title, String description, String date, String start, String end,
                                boolean allDay, String category, String priority, String notes,
                                Long taskId, Long goalId, String recurrence, String recurrenceDays,
                                String recurrenceUntil, int reminderMinutes) { }

    public record PlannerOwnerOption(Long id, String label) { }

    public record PlannerSuggestionDto(Long taskId, String title, String date, String start,
                                       String end, String reason) { }

    public record PlannerSuggestionApprove(Long taskId, String date, String start, String end) { }

    // ---- accountability ------------------------------------------------------

    public record AccountabilityDto(String id, Long ownerId, String date, String start, String end,
                                    String title, String category, String state,
                                    String responseDeadline, boolean timedOut) { }

    public record AccountabilityResponse(String outcome) { }

    public record AccountabilityEventDto(String type, String occurredAt, String actor,
                                         String before, String after) { }

    // ---- habits --------------------------------------------------------------

    public record HabitDto(Long id, Long ownerId, String ownerName, String name, String description,
                           String category, String frequency, int weeklyTarget, String startDate,
                           String reminderTime, List<String> selectedDays, String todayDate,
                           boolean paused, boolean archived, java.util.Set<String> completedDays,
                           int currentStreak, int longestStreak, int weekCount, int completionPercent,
                           boolean canEdit, boolean canDelete) { }

    public record HabitCreate(String name, String description, String category, String frequency,
                              List<String> selectedDays, int weeklyTarget, String startDate,
                              String reminderTime) { }

    public record HabitCompletion(String date, String note) { }

    // ---- routines ------------------------------------------------------------

    public record RoutineDto(Long id, Long ownerId, String ownerName, String weekday, String start,
                             String end, String subject, String room, String instructor, String color,
                             boolean canEdit, boolean canDelete) { }

    public record RoutineWrite(String subject, String weekday, String start, String end,
                               String room, String instructor, String color) { }

    // ---- focus ---------------------------------------------------------------

    public record FocusDto(Long id, Long ownerId, String ownerName, String type, int plannedSeconds,
                           int elapsedSeconds, String startedAt, String completedAt, String pausedAt,
                           int pausedSeconds, Long taskId, String taskTitle, String notes,
                           int interruptionCount) { }

    public record FocusInterruptionDto(Long id, Long focusSessionId, String category, int durationMinutes,
                                       String notes, String occurredAt) { }

    public record FocusSummary(FocusDto current, List<FocusDto> recent, long totalFocusedSeconds,
                               long todayFocusedSeconds, List<FocusInterruptionDto> interruptions) { }

    public record FocusStart(String type, int plannedSeconds, Long taskId, String notes) { }

    public record FocusInterruptionCreate(String category, int minutes, String notes) { }

    // ---- insights ------------------------------------------------------------

    public record InsightTaskBucketDto(String start, String end, long created, long completed) { }

    public record InsightFocusBucketDto(String start, String end, long focusMinutes, long sessions) { }

    public record InsightHabitPointDto(String date, long completions) { }

    public record InsightDto(String from, String to, String timezone,
                             Long taskTotal, Long pendingTasks, Long inProgressTasks, Long completedTaskRecords,
                             Integer completionPercent, Long createdTasks, Long completedTasks, Long overdueTasks,
                             Integer estimatedMinutes, Integer actualMinutes, Long activeGoals, Integer goalProgress,
                             Long focusMinutes, Long focusSessions, List<InsightTaskBucketDto> taskTrend,
                             List<InsightFocusBucketDto> focusTrend, Long activeHabits, Long habitCompletions,
                             Integer habitConsistencyPercent, List<InsightHabitPointDto> habitTrend,
                             Integer learningProgress, Long interruptions, java.util.Map<String, Long> distractionTypes) { }

    // ---- notifications -------------------------------------------------------

    public record NoticeDto(Long id, String title, String body, String link, String type,
                             boolean read, String createdAt) { }

    public record NoticePageDto(List<NoticeDto> items, int page, int size, long totalElements,
                                int totalPages, long unread) { }

    public record SnoozeRequest(String until) { }

    public record PushTokenRequest(String token) { }

    // ---- settings ------------------------------------------------------------

    public record SettingsDto(Long userId, String email, String displayName, String role, String timezone,
                              int taskReminderMinutes, String theme, String accent, String background,
                              boolean compact, boolean reduceMotion, String quietHoursStart,
                              String quietHoursEnd, int accountabilityEarlyReminderMinutes) { }

    public record ProfileUpdate(String displayName, String timezone, int taskReminderMinutes, String theme,
                                String accent, String background, boolean compact, boolean reduceMotion,
                                String quietHoursStart, String quietHoursEnd,
                                int accountabilityEarlyReminderMinutes) { }

    public record PasswordChange(String currentPassword, String newPassword) { }

    // ---- admin ---------------------------------------------------------------

    public record AdminUserDto(Long id, String email, String displayName, String role,
                               boolean active, String timezone) { }

    public record PermissionDto(String module, String label, boolean view, boolean create,
                                boolean edit, boolean delete, String provenance) { }

    public record PermissionUpdate(Long ownerId, Long viewerId, List<String> view, List<String> create,
                                   List<String> edit, List<String> delete) { }

    public record ModuleAccessDto(String module, boolean view, boolean create, boolean edit, boolean delete) { }

    public record InvitationDto(Long id, String expiresAt, int usageLimit, int usedCount,
                                String allowedFeatures, boolean usable, String createdBy) { }

    public record CreatedInvitationDto(Long id, String code, String expiresAt, int usageLimit,
                                       String allowedFeatures) { }

    public record FeatureAccessDto(String feature, String label, boolean enabled) { }

    public record TemporaryPasswordDto(String temporaryPassword, boolean mustChangePassword) { }

    /** Primary-row counts per moderation category; numbers only, never content. */
    public record AdminDataCountsDto(Long userId, java.util.Map<String, Long> counts) { }

    /** Result of an admin category clear or single-item delete. */
    public record AdminDataDeleteDto(Long userId, String category, String itemId,
                                     long deletedCount) { }

    // ---- overview ------------------------------------------------------------

    public record DashboardTaskSummary(long total, long completed, long pending, long inProgress,
                                       long overdue, long dueToday, long completedDueToday,
                                       int dueTodayCompletionPercent, List<TaskDto> todayDeadlines,
                                       List<TaskDto> upcomingDeadlines) { }

    public record DashboardDayDto(String date, String label, long completedTasks, long focusMinutes) { }

    public record OverviewDto(String date, String timezone, List<TaskDto> priorities, List<PlannerDto> schedule,
                              List<HabitDto> habits, FocusDto currentFocus, long focusMinutes,
                              long unreadNotifications, DashboardTaskSummary taskSummary,
                              List<DashboardGoalDto> goals, List<RoutineDto> todayClasses,
                              List<DashboardDayDto> weeklyTrend) { }

    // ---- achievements --------------------------------------------------------

    public record AchievementDto(Long id, String code, String title, String description,
                                 boolean earned, String earnedAt) { }

    public record StreakDto(int current, int longest) { }

    public record AchievementSummaryDto(List<AchievementDto> achievements, StreakDto streak,
                                        long earnedCount, long totalCount) { }

    // ---- challenges ----------------------------------------------------------

    public record ChallengeDto(Long id, Long creatorId, String creatorName, String title, String description,
                               int targetValue, String unit, String startDate, String endDate,
                               boolean active, boolean hiddenFromMembers, boolean joined,
                               int progress, boolean canEdit, boolean canDelete) { }

    // ---- journal -------------------------------------------------------------

    public record JournalEntryDto(Long id, Long ownerId, String ownerName, String date, String title,
                                   String content, String mood, boolean hiddenFromMembers,
                                   boolean canEdit, boolean canDelete, String createdAt) { }

    // ---- knowledge -----------------------------------------------------------

    public record KnowledgeItemDto(Long id, Long ownerId, String ownerName, String title, String content,
                                   String type, String category, String tags, String url,
                                   Long learningPathId, Long taskId, Long goalId,
                                   boolean canEdit, boolean canDelete, String createdAt) { }

    // ---- time tracking -------------------------------------------------------

    public record TimeEntryDto(Long id, Long ownerId, String taskId, String taskTitle,
                               Long activityId, String activityTitle, String startedAt, String stoppedAt,
                               long durationSeconds, String notes, boolean active) { }

    public record TimeTrackerDto(TimeEntryDto active, List<TimeEntryDto> recent) { }

    // ---- weekly plan ---------------------------------------------------------

    public record WeeklyOwnerDto(Long id, String label) { }

    public record WeeklyAllocationDto(Long id, Long taskId, String taskTitle, String plannedDay) { }

    public record WeeklyReviewDto(int completedTasks, int unfinishedTasks, int goalsProgress,
                                  int focusMinutes, int scheduledMinutes, int habitChecks) { }

    public record WeeklyPlanDto(String weekStart, String weekEnd, Long ownerId, String ownerName,
                                String priorities, String reflection, String nextWeekNotes,
                                int targetTasks, int plannedFocusMinutes, boolean editable,
                                List<WeeklyOwnerDto> owners, List<WeeklyAllocationDto> allocations,
                                WeeklyReviewDto review) { }

    // ---- learning paths -------------------------------------------------------

    public record LearningTopicDto(Long id, String title, String status, int practicedMinutes,
                                   String notes) { }

    public record LearningPathDto(Long id, Long ownerId, String ownerName, String title,
                                  String description, String category, String startDate,
                                  String targetDate, String status, Long goalId, int progress,
                                  int practiceMinutes, List<LearningTopicDto> topics,
                                  boolean adminOnly) { }

    // ---- study notebook -------------------------------------------------------

    public record StudyCompletionDto(String operationId, String action, String at) { }

    public record StudyTopicDto(String id, String title, String notes, boolean archived,
                                 List<StudyCompletionDto> history) { }

    public record StudyPageDto(String id, String notebookId, String date, String zone,
                                List<StudyTopicDto> topics) { }

    public record StudyPageRevisionDto(StudyPageDto page, long version, String archivedAt) { }

    public record StudyNotebookDto(String id, String title, String archivedAt) { }

    public record StudyPlannerSummaryDto(String pageId, String notebookId, String date,
                                         long completed, long total) { }

    public record StudyPlannerTopicDto(String id, String title, boolean completed) { }

    public record StudyPlannerCardDto(String notebookTitle, StudyPlannerSummaryDto summary,
                                      List<StudyPlannerTopicDto> topics) { }

    // ---- calendar -------------------------------------------------------------

    public record CalendarEntryDto(String type, Long id, String title, Long ownerId, String ownerName,
                                    String startTime, String endTime, Integer progress) { }

    public record CalendarDaySummary(List<CalendarEntryDto> tasks, List<CalendarEntryDto> goals,
                                     List<CalendarEntryDto> activities, List<CalendarEntryDto> classes) { }

    public record CalendarDayDto(String date, boolean today, CalendarDaySummary mine,
                                 CalendarDaySummary shared) { }

    public record CalendarMonthDto(String month, String start, String end, String today,
                                   String previousMonth, String nextMonth,
                                   List<CalendarDayDto> days) { }

    // ---- quick capture -------------------------------------------------------

    public record QuickCaptureItemDto(Long id, String type, String title, String details,
                                      boolean converted, String convertedType, Long convertedId,
                                      String createdAt) { }

    // ---- attachments ---------------------------------------------------------

    public record AttachmentDto(Long id, Long taskId, Long goalId, String originalName, String mediaType,
                                long sizeBytes, String createdAt) { }
}
