package com.tandem.mobile.data

data class LoginRequest(val email: String, val password: String, val deviceName: String, val platform: String = "Android")
data class RefreshRequest(val refreshToken: String)
data class LogoutRequest(val refreshToken: String)
data class RegisterRequest(val email: String, val displayName: String, val password: String, val invitationCode: String)
data class DeviceSession(val sessionId: String, val deviceName: String, val platform: String, val createdAt: String, val lastUsedAt: String, val expiresAt: String, val current: Boolean)
data class ApiUser(val id: Long, val email: String, val displayName: String, val role: String, val timezone: String?, val mustChangePassword: Boolean = false)
data class TokenResponse(val accessToken: String, val refreshToken: String, val tokenType: String, val expiresIn: Long, val session: DeviceSession, val user: ApiUser)
data class ApiError(val timestamp: String? = null, val status: Int = 0, val code: String = "error", val message: String = "Request failed", val requestId: String? = null)
data class PageDto<T>(val items: List<T> = emptyList(), val page: Int = 0, val size: Int = 0, val totalElements: Long = 0, val totalPages: Int = 0)
data class TaskDto(val id: Long, val ownerId: Long, val ownerName: String, val title: String, val description: String?, val category: String, val priority: String, val status: String, val deadline: String?, val estimatedMinutes: Int?, val actualMinutes: Int, val createdAt: String, val updatedAt: String, val canEdit: Boolean = false, val canDelete: Boolean = false)
data class TaskCreate(val title: String, val description: String?, val category: String, val priority: String, val deadline: String?, val estimatedMinutes: Int?)
data class TaskUpdate(val title: String, val description: String?, val category: String, val priority: String, val deadline: String?, val estimatedMinutes: Int?)
data class StatusChange(val status: String)
data class PlannerDto(val id: Long, val ownerId: Long, val ownerName: String, val title: String, val description: String?, val date: String, val start: String?, val end: String?, val allDay: Boolean, val category: String, val priority: String, val status: String, val conflict: Boolean, val overdue: Boolean = false, val taskId: Long?, val goalId: Long?, val recurrence: String, val canEdit: Boolean = false, val canDelete: Boolean = false, val notes: String? = null, val recurrenceDays: String? = null, val recurrenceUntil: String? = null, val reminderMinutes: Int = -1)
data class PlannerCreate(val title: String, val description: String?, val date: String, val start: String?, val end: String?, val allDay: Boolean, val category: String, val priority: String, val notes: String?, val taskId: Long? = null, val goalId: Long? = null, val recurrence: String = "NONE", val recurrenceDays: String? = null, val recurrenceUntil: String? = null, val reminderMinutes: Int = -1)
data class PlannerOwnerOption(val id: Long, val label: String)
data class PlannerSuggestionDto(val taskId: Long, val title: String, val date: String, val start: String, val end: String, val reason: String)
data class PlannerSuggestionApprove(val taskId: Long, val date: String, val start: String, val end: String)
data class AccountabilityDto(val id: String, val ownerId: Long, val date: String, val start: String?, val end: String?, val title: String, val category: String, val state: String, val responseDeadline: String?, val timedOut: Boolean)
data class AccountabilityResponse(val outcome: String)
data class AccountabilityEventDto(val type: String, val occurredAt: String, val actor: String?, val before: String?, val after: String?)
data class HabitDto(val id: Long, val ownerId: Long, val ownerName: String, val name: String, val description: String?, val category: String, val frequency: String, val weeklyTarget: Int, val startDate: String, val reminderTime: String?, val selectedDays: List<String> = emptyList(), val todayDate: String = startDate, val paused: Boolean, val archived: Boolean, val completedDays: Set<String> = emptySet(), val currentStreak: Int = 0, val longestStreak: Int = 0, val weekCount: Int = 0, val completionPercent: Int = 0, val canEdit: Boolean = false, val canDelete: Boolean = false)
data class HabitCreate(val name: String, val description: String?, val category: String, val frequency: String, val selectedDays: List<String> = emptyList(), val weeklyTarget: Int = 7, val startDate: String?, val reminderTime: String?)
data class HabitCompletion(val date: String, val note: String?)
data class RoutineDto(val id: Long, val ownerId: Long, val ownerName: String, val weekday: String, val start: String, val end: String, val subject: String, val room: String?, val instructor: String?, val color: String, val canEdit: Boolean = false, val canDelete: Boolean = false)
data class RoutineWrite(val subject: String, val weekday: String, val start: String, val end: String, val room: String?, val instructor: String?, val color: String = "BLUE")
data class SnoozeRequest(val until: String)
data class PushTokenRequest(val token: String)
data class FocusDto(val id: Long, val ownerId: Long, val ownerName: String, val type: String, val plannedSeconds: Int, val elapsedSeconds: Int, val startedAt: String, val completedAt: String?, val pausedAt: String?, val pausedSeconds: Int, val taskId: Long?, val taskTitle: String?, val notes: String?, val interruptionCount: Int)
data class FocusInterruptionDto(val id: Long, val focusSessionId: Long?, val category: String, val durationMinutes: Int, val notes: String?, val occurredAt: String)
data class FocusSummary(val current: FocusDto?, val recent: List<FocusDto> = emptyList(), val totalFocusedSeconds: Long = 0, val todayFocusedSeconds: Long = 0, val interruptions: List<FocusInterruptionDto> = emptyList())
data class FocusStart(val type: String, val plannedSeconds: Int, val taskId: Long? = null, val notes: String? = null)
data class FocusInterruptionCreate(val category: String, val minutes: Int, val notes: String?)
data class NoticeDto(val id: Long, val title: String, val body: String, val link: String?, val type: String, val read: Boolean, val createdAt: String)
data class NoticePageDto(val items: List<NoticeDto> = emptyList(), val page: Int = 0, val size: Int = 20, val totalElements: Long = 0, val totalPages: Int = 0, val unread: Long = 0)
data class DashboardTaskSummary(val total: Long = 0, val completed: Long = 0, val pending: Long = 0, val inProgress: Long = 0, val overdue: Long = 0, val dueToday: Long = 0, val completedDueToday: Long = 0, val dueTodayCompletionPercent: Int = 0, val todayDeadlines: List<TaskDto> = emptyList(), val upcomingDeadlines: List<TaskDto> = emptyList())
data class DashboardGoalDto(val id: Long, val ownerId: Long, val ownerName: String, val title: String, val progress: Int, val targetDate: String?, val status: String)
data class GoalDto(val id: Long, val ownerId: Long, val ownerName: String, val title: String, val description: String?, val category: String, val goalType: String, val targetDate: String?, val progress: Int, val status: String, val canCreate: Boolean = false, val canEdit: Boolean = false, val canDelete: Boolean = false, val milestones: List<GoalMilestoneDto> = emptyList(), val progressMode: String? = null)
data class GoalMilestoneDto(val id: Long, val title: String, val description: String?, val targetDate: String?, val completed: Boolean, val canCreate: Boolean = false, val canEdit: Boolean = false, val canDelete: Boolean = false)
data class GoalMilestoneWrite(val title: String, val description: String?, val targetDate: String?)
data class GoalCreate(val title: String, val description: String?, val category: String, val goalType: String, val targetDate: String?, val shared: Boolean = false, val hiddenFromMembers: Boolean = false, val progressMode: String = "MANUAL")
data class GoalProgress(val value: Int)
data class DashboardDayDto(val date: String, val label: String, val completedTasks: Long, val focusMinutes: Long)
data class OverviewDto(val date: String, val timezone: String, val priorities: List<TaskDto>, val schedule: List<PlannerDto>, val habits: List<HabitDto>, val currentFocus: FocusDto?, val focusMinutes: Long, val unreadNotifications: Long, val taskSummary: DashboardTaskSummary? = null, val goals: List<DashboardGoalDto>? = null, val todayClasses: List<RoutineDto>? = null, val weeklyTrend: List<DashboardDayDto>? = null)
data class InsightTaskBucketDto(val start: String, val end: String, val created: Long, val completed: Long)
data class InsightFocusBucketDto(val start: String, val end: String, val focusMinutes: Long, val sessions: Long)
data class InsightHabitPointDto(val date: String, val completions: Long)
data class InsightDto(
    val from: String, val to: String, val timezone: String,
    val taskTotal: Long?, val pendingTasks: Long?, val inProgressTasks: Long?, val completedTaskRecords: Long?,
    val completionPercent: Int?, val createdTasks: Long?, val completedTasks: Long?, val overdueTasks: Long?,
    val estimatedMinutes: Int?, val actualMinutes: Int?, val activeGoals: Long?, val goalProgress: Int?,
    val focusMinutes: Long?, val focusSessions: Long?, val taskTrend: List<InsightTaskBucketDto>?, val focusTrend: List<InsightFocusBucketDto>?,
    val activeHabits: Long?, val habitCompletions: Long?, val habitConsistencyPercent: Int?, val habitTrend: List<InsightHabitPointDto>?,
    val learningProgress: Int?, val interruptions: Long?, val distractionTypes: Map<String, Long>?
)
data class SettingsDto(val userId: Long, val email: String, val displayName: String, val role: String, val timezone: String, val taskReminderMinutes: Int, val theme: String, val accent: String, val background: String, val compact: Boolean, val reduceMotion: Boolean, val quietHoursStart: String?, val quietHoursEnd: String?, val accountabilityEarlyReminderMinutes: Int = 15)
data class ProfileUpdate(val displayName: String, val timezone: String, val taskReminderMinutes: Int, val theme: String, val accent: String, val background: String, val compact: Boolean, val reduceMotion: Boolean, val quietHoursStart: String?, val quietHoursEnd: String?, val accountabilityEarlyReminderMinutes: Int = 15)
data class PasswordChange(val currentPassword: String, val newPassword: String)
data class AdminUserDto(val id: Long, val email: String, val displayName: String, val role: String, val active: Boolean, val timezone: String)
data class PermissionDto(val module: String, val label: String, val view: Boolean, val create: Boolean, val edit: Boolean, val delete: Boolean, val provenance: String)
data class PermissionUpdate(val ownerId: Long, val viewerId: Long, val view: List<String>, val create: List<String>, val edit: List<String>, val delete: List<String>)
data class ModuleAccessDto(val module: String, val view: Boolean, val create: Boolean, val edit: Boolean, val delete: Boolean)
data class InvitationDto(val id: Long, val expiresAt: String?, val usageLimit: Int, val usedCount: Int, val allowedFeatures: String, val usable: Boolean, val createdBy: String?)
data class CreatedInvitationDto(val id: Long, val code: String, val expiresAt: String?, val usageLimit: Int, val allowedFeatures: String)
data class InvitationCreate(val uses: Int, val expiryDays: Int?, val features: List<String>?)
data class FeatureAccessDto(val feature: String, val label: String, val enabled: Boolean)
data class FeatureAccessUpdate(val features: List<String>)
data class AdminPasswordReset(val temporaryPassword: String?)
data class TemporaryPasswordDto(val temporaryPassword: String, val mustChangePassword: Boolean)

// ---- journal -----------------------------------------------------------------
data class JournalEntryDto(
    val id: Long, val ownerId: Long?, val ownerName: String?, val date: String,
    val title: String, val content: String, val mood: String?, val hiddenFromMembers: Boolean,
    val canEdit: Boolean = false, val canDelete: Boolean = false, val createdAt: String? = null
)
data class JournalCreate(val date: String, val title: String, val content: String, val mood: String?, val hiddenFromMembers: Boolean = true)
data class JournalUpdate(val date: String, val title: String, val content: String, val mood: String?)
data class JournalVisibility(val hidden: Boolean)

// ---- knowledge ----------------------------------------------------------------
data class KnowledgeItemDto(
    val id: Long, val ownerId: Long?, val ownerName: String?, val title: String, val content: String?,
    val type: String?, val category: String, val tags: String?, val url: String?,
    val learningPathId: Long?, val taskId: Long?, val goalId: Long?,
    val canEdit: Boolean = false, val canDelete: Boolean = false, val createdAt: String? = null
)
data class KnowledgeCreate(
    val title: String, val content: String?, val type: String?, val category: String?,
    val tags: String?, val url: String?, val learningPathId: Long? = null,
    val taskId: Long? = null, val goalId: Long? = null
)

// ---- time tracking ------------------------------------------------------------
data class TimeEntryDto(
    val id: Long, val ownerId: Long?, val taskId: String?, val taskTitle: String?,
    val activityId: Long?, val activityTitle: String?, val startedAt: String?, val stoppedAt: String?,
    val durationSeconds: Long = 0, val notes: String?, val active: Boolean = false
)
data class TimeTrackerDto(val active: TimeEntryDto?, val recent: List<TimeEntryDto> = emptyList())
data class TimeStart(val taskId: Long? = null, val activityId: Long? = null, val notes: String? = null)

// ---- quick capture ------------------------------------------------------------
data class QuickCaptureItemDto(
    val id: Long, val type: String?, val title: String, val details: String?,
    val converted: Boolean = false, val convertedType: String?, val convertedId: Long?,
    val createdAt: String? = null
)
data class QuickCaptureCreate(val type: String?, val title: String, val details: String?)
data class QuickCaptureConvert(val target: String)

// ---- weekly plan --------------------------------------------------------------
data class WeeklyOwnerDto(val id: Long, val label: String)
data class WeeklyAllocationDto(val id: Long, val taskId: Long?, val taskTitle: String?, val plannedDay: String)
data class WeeklyReviewDto(
    val completedTasks: Int = 0, val unfinishedTasks: Int = 0, val goalsProgress: Int = 0,
    val focusMinutes: Int = 0, val scheduledMinutes: Int = 0, val habitChecks: Int = 0
)
data class WeeklyPlanDto(
    val weekStart: String, val weekEnd: String, val ownerId: Long, val ownerName: String,
    val priorities: String?, val reflection: String?, val nextWeekNotes: String?,
    val targetTasks: Int = 0, val plannedFocusMinutes: Int = 0, val editable: Boolean = false,
    val owners: List<WeeklyOwnerDto> = emptyList(),
    val allocations: List<WeeklyAllocationDto> = emptyList(),
    val review: WeeklyReviewDto? = null
)
data class WeeklyPlanSave(
    val weekStart: String, val priorities: String?, val reflection: String?, val nextWeekNotes: String?,
    val targetTasks: Int = 0, val plannedFocusMinutes: Int = 0
)
data class WeeklyAllocationWrite(val weekStart: String, val taskId: Long, val plannedDay: String)

// ---- learning paths -----------------------------------------------------------
data class LearningTopicDto(
    val id: Long, val title: String, val status: String?, val practicedMinutes: Int = 0, val notes: String?
)
data class LearningPathDto(
    val id: Long, val ownerId: Long?, val ownerName: String?, val title: String, val description: String?,
    val category: String?, val startDate: String?, val targetDate: String?, val status: String?,
    val goalId: Long?, val progress: Int = 0, val practiceMinutes: Int = 0,
    val topics: List<LearningTopicDto> = emptyList(), val adminOnly: Boolean = false
)
data class LearningPathCreate(
    val title: String, val description: String?, val category: String?,
    val startDate: String?, val targetDate: String?, val goalId: Long? = null
)
data class LearningPathStatus(val status: String)
data class LearningTopicCreate(val title: String)
data class LearningTopicUpdate(val status: String, val practicedMinutes: Int = 0, val notes: String?)

// ---- attachments --------------------------------------------------------------
data class AttachmentDto(
    val id: Long, val taskId: Long?, val goalId: Long?, val originalName: String,
    val mediaType: String?, val sizeBytes: Long = 0, val createdAt: String? = null
)

// ---- calendar -----------------------------------------------------------------
data class CalendarEntryDto(
    val type: String, val id: Long, val title: String, val ownerName: String?,
    val startTime: String?, val endTime: String?, val progress: Int? = null,
    // Stable member identity for the month dots; null on payloads from older backends.
    val ownerId: Long? = null
)
data class CalendarDaySummary(
    val tasks: List<CalendarEntryDto> = emptyList(), val goals: List<CalendarEntryDto> = emptyList(),
    val activities: List<CalendarEntryDto> = emptyList(), val classes: List<CalendarEntryDto> = emptyList()
)
data class CalendarDayDto(
    val date: String, val today: Boolean = false,
    val mine: CalendarDaySummary? = null, val shared: CalendarDaySummary? = null
)
data class CalendarMonthDto(
    val month: String, val start: String, val end: String, val today: String,
    val previousMonth: String, val nextMonth: String, val days: List<CalendarDayDto> = emptyList()
)

// ---- achievements / challenges ------------------------------------------------
data class StreakDto(val current: Int = 0, val longest: Int = 0)
data class AchievementDto(
    val id: Long, val code: String, val title: String, val description: String?,
    val earned: Boolean = false, val earnedAt: String? = null
)
data class AchievementSummaryDto(
    val achievements: List<AchievementDto> = emptyList(), val streak: StreakDto? = null,
    val earnedCount: Long = 0, val totalCount: Long = 0
)
data class ChallengeDto(
    val id: Long, val creatorId: Long?, val creatorName: String?, val title: String, val description: String?,
    val targetValue: Int = 0, val unit: String?, val startDate: String?, val endDate: String?,
    val active: Boolean = false, val hiddenFromMembers: Boolean = false, val joined: Boolean = false,
    val progress: Int = 0, val canEdit: Boolean = false, val canDelete: Boolean = false
)
data class ChallengeCreate(
    val title: String, val description: String?, val targetValue: Int = 1, val unit: String? = null,
    val startDate: String? = null, val endDate: String? = null, val hiddenFromMembers: Boolean = false
)
data class ChallengeProgress(val progress: String)
