package com.tandem.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tandem.mobile.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.net.SocketTimeoutException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import java.net.ConnectException
import retrofit2.HttpException
import android.util.Log

internal enum class DashboardLoadState { LOADING, ERROR, EMPTY, CONTENT }

internal fun dashboardLoadState(loading: Boolean, error: String?, data: OverviewDto?): DashboardLoadState = when {
    loading && data == null -> DashboardLoadState.LOADING
    data == null && !error.isNullOrBlank() -> DashboardLoadState.ERROR
    data == null -> DashboardLoadState.EMPTY
    else -> DashboardLoadState.CONTENT
}

internal fun completionFraction(summary: DashboardTaskSummary): Float =
    (summary.dueTodayCompletionPercent.coerceIn(0, 100) / 100f)

internal fun trendFraction(value: Long, maxValue: Long): Float =
    if (maxValue <= 0L) 0f else (value.toDouble() / maxValue.toDouble()).toFloat().coerceIn(0f, 1f)

internal fun requestErrorMessage(error: Throwable): String = when (error) {
    is TimeoutCancellationException -> "TANDEM took too long to respond. Check your connection and retry."
    is SocketTimeoutException -> "The TANDEM server did not respond in time. If this happened during sign-in, the app could not confirm the result; check your connection and retry once."
    is InterruptedIOException -> if (error.message?.contains("timeout", ignoreCase = true) == true) "The TANDEM request exceeded its time limit. The result was not confirmed; check your connection and retry once." else "The network request was interrupted. Check your connection and try again."
    is UnknownHostException, is ConnectException -> "TANDEM could not be reached. Check your internet connection and try again."
    is HttpException -> when {
        error.code() == 401 -> "Authentication was rejected (401). Check your credentials or sign in again."
        error.code() == 429 -> "Too many requests (429). Wait a moment before trying again."
        error.code() >= 500 -> "TANDEM returned a server error (${error.code()}). The service may be starting; retry shortly."
        else -> serverMessage(error) ?: "TANDEM request failed (${error.code()}). Please try again."
    }
    else -> error.message?.take(180) ?: "The request could not be completed. Please try again."
}

/** Extracts the backend's own validation message (e.g. schedule conflicts) from an error body. */
internal fun serverMessage(error: HttpException): String? = runCatching {
    val body = error.response()?.errorBody()?.string().orEmpty()
    Regex("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(body)?.groupValues?.get(1)
        ?.replace("\\\"", "\"")?.replace("\\\\", "\\")?.take(220)?.takeIf { it.isNotBlank() }
}.getOrNull()

internal data class DashboardSections(val tasks: Boolean, val planner: Boolean, val habits: Boolean, val focus: Boolean, val notifications: Boolean, val insights: Boolean)

internal fun dashboardSections(access: Map<String, ModuleAccessDto>) = DashboardSections(
    tasks = access["TASKS"]?.view == true,
    planner = access["PLANNER"]?.view == true,
    habits = access["HABITS"]?.view == true,
    focus = access["FOCUS"]?.view == true,
    notifications = access["NOTIFICATIONS"]?.view == true,
    insights = access["ANALYTICS"]?.view == true
)

internal data class DashboardQuickActions(val task: Boolean, val planner: Boolean, val focus: Boolean)

internal fun dashboardQuickActions(access: Map<String, ModuleAccessDto>) = DashboardQuickActions(
    task = access["TASKS"]?.create == true,
    planner = access["PLANNER"]?.create == true,
    focus = access["FOCUS"]?.create == true
)

internal data class AppState(
    val signedIn: Boolean = false, val authenticating: Boolean = false, val accountId: Long? = null, val displayName: String = "", val role: String = "USER",
    val timezone: String? = null, val mustChangePassword: Boolean = false,
    val module: String = "Today", val navigationModule: String = "Today", val loading: Boolean = false, val error: String? = null,
    val deviceAppearance: DeviceAppearance = DeviceAppearance(),
    val loadedScreens: Set<String> = emptySet(),
    val accessLoaded: Boolean = false,
    val overview: OverviewDto? = null, val tasks: List<TaskDto> = emptyList(), val goals: List<GoalDto> = emptyList(), val planner: List<PlannerDto> = emptyList(),
    val taskQuery: String = "", val taskStatus: String? = null, val taskPage: Int = 0, val taskTotalPages: Int = 0,
    val plannerDate: String = LocalDate.now().toString(), val calendarDate: String = LocalDate.now().toString(),
    val plannerLoadedDate: String? = null, val calendarLoadedMonth: String? = null,
    val calendarPlanner: List<PlannerDto> = emptyList(), val calendarAccountability: List<AccountabilityDto> = emptyList(),
    val habits: List<HabitDto> = emptyList(), val focus: FocusSummary? = null,
    val focusTasks: List<TaskDto> = emptyList(),
    val plannerMode: String = "DAY",
    val routines: List<RoutineDto> = emptyList(),
    val routinesLoaded: Boolean = false,
    val routineOwners: List<PlannerOwnerOption> = emptyList(),
    val routineOwnersLoaded: Boolean = false,
    val plannerOwners: List<PlannerOwnerOption> = emptyList(),
    val plannerOwnersLoaded: Boolean = false,
    val plannerSuggestions: List<PlannerSuggestionDto> = emptyList(),
    val accountability: List<AccountabilityDto> = emptyList(),
    val accountabilityEvents: Map<String,List<AccountabilityEventDto>> = emptyMap(),
    val insight: InsightDto? = null, val notifications: List<NoticeDto> = emptyList(), val settings: SettingsDto? = null,
    val notificationPage: Int = 0, val notificationTotalPages: Int = 0, val notificationUnread: Long = 0,
    val notificationReadFilter: String = "ALL", val notificationTypeFilter: String = "ALL",
    val insightRange: String = "last7", val insightFrom: String? = null, val insightTo: String? = null,
    val sessions: List<DeviceSession> = emptyList(), val users: List<AdminUserDto> = emptyList(),
    val moduleAccess: Map<String, ModuleAccessDto> = emptyMap(), val adminNotice: String? = null,
    val toast: ToastMessage? = null,
    val permissionOwner: Long? = null, val permissionViewer: Long? = null, val permissions: List<PermissionDto> = emptyList(),
    val invitations: List<InvitationDto> = emptyList(), val createdInvitation: CreatedInvitationDto? = null,
    val featureAccessUserId: Long? = null, val featureAccessRows: List<FeatureAccessDto> = emptyList(),
    val temporaryPasswordFor: String? = null, val temporaryPassword: String? = null,
    val studyPlannerCards: List<StudyPlannerCardDto>? = null,
    // Newly exposed modules.
    val journalEntries: List<JournalEntryDto> = emptyList(),
    val knowledgeItems: List<KnowledgeItemDto> = emptyList(), val knowledgeQuery: String = "",
    val timeTracker: TimeTrackerDto? = null,
    val captures: List<QuickCaptureItemDto> = emptyList(),
    val weeklyPlan: WeeklyPlanDto? = null, val weeklyOwnerId: Long? = null,
    val learningPaths: List<LearningPathDto> = emptyList(),
    val achievements: AchievementSummaryDto? = null,
    val challenges: List<ChallengeDto> = emptyList(),
    val calendarMonth: CalendarMonthDto? = null,
    val studyNotebooks: List<StudyNotebookDto> = emptyList(),
    val selectedNotebookId: String? = null, val studyPages: List<StudyPageRevisionDto> = emptyList(),
    // Opt-in sharing: live location + screen time.
    val sharingMe: SharingMeDto? = null,
    val sharingMembers: List<SharingMemberDto> = emptyList(),
    val sharingPermissions: SharingPermissionsDto? = null,
    val liveLocations: List<LiveLocationDto> = emptyList(),
    val locationHistory: List<LiveLocationDto> = emptyList(),
    val locationHistorySubjectId: Long? = null,
    val locationHistoryHours: Int = 24,
    val screenTimeDays: List<ScreenTimeDayDto> = emptyList(),
    val screenTimeSubjectId: Long? = null,
    val screenTimeRangeDays: Int = 7,
    // Last sharing load failure, shown in place instead of an empty state
    // that looks like "nobody is sharing".
    val sharingError: String? = null,
    // People: unified read-only detail for the selected subject. Denied
    // categories arrive null in peopleData; permitted-but-empty are [].
    val peopleSubjectId: Long? = null,
    val peopleLoading: Boolean = false,
    val peopleData: SharingMemberDataDto? = null,
    val peopleError: String? = null,
    // Member data (admin): exact per-category counts for the selected
    // deletable member, from GET admin/users/{id}/data/counts. Counts are
    // only ever shown for [adminDataCountsSubjectId]; a stale subject's
    // numbers must never confirm a delete for someone else.
    val adminDataCountsSubjectId: Long? = null,
    val adminDataCounts: Map<String, Long> = emptyMap(),
    val adminDataCountsLoading: Boolean = false,
    val adminDataCountsError: String? = null
)

internal fun canApplyRemoteSettings(
    requestedRevision: Int,
    currentRevision: Int,
    requestedAccountId: Long?,
    currentAccountId: Long?
): Boolean = requestedRevision == currentRevision && requestedAccountId == currentAccountId

internal fun shouldLoadScreen(screen: String, loaded: Set<String>, pending: Set<String>): Boolean =
    screen !in loaded && screen !in pending

internal fun clearWorkspaceCaches(state: AppState): AppState = state.copy(
    loadedScreens = emptySet(), overview = null, tasks = emptyList(), goals = emptyList(), planner = emptyList(),
    calendarPlanner = emptyList(), calendarAccountability = emptyList(),
    habits = emptyList(), focus = null, focusTasks = emptyList(), routines = emptyList(), routinesLoaded = false,
    routineOwners = emptyList(), routineOwnersLoaded = false, plannerOwners = emptyList(), plannerOwnersLoaded = false,
    plannerSuggestions = emptyList(), accountability = emptyList(), accountabilityEvents = emptyMap(), insight = null,
    notifications = emptyList(), sessions = emptyList(), users = emptyList(), permissions = emptyList(), invitations = emptyList(), createdInvitation = null, featureAccessRows = emptyList(), temporaryPassword = null, temporaryPasswordFor = null,
    sharingMe = null, sharingMembers = emptyList(), sharingPermissions = null, liveLocations = emptyList(),
    locationHistory = emptyList(), locationHistorySubjectId = null,
    screenTimeDays = emptyList(), screenTimeSubjectId = null, sharingError = null,
    peopleSubjectId = null, peopleLoading = false, peopleData = null, peopleError = null,
    adminDataCountsSubjectId = null, adminDataCounts = emptyMap(),
    adminDataCountsLoading = false, adminDataCountsError = null
)

internal fun preserveServerAppearance(edited: SettingsDto, server: SettingsDto): SettingsDto = edited.copy(
    theme = server.theme, accent = server.accent, background = server.background,
    compact = server.compact, reduceMotion = server.reduceMotion
)

internal fun restoredSessionState(saved: TokenState?, appearance: DeviceAppearance = DeviceAppearance()): AppState = saved?.let {
    AppState(signedIn = true, accountId = it.accountId, displayName = it.displayName, role = it.role,
        timezone = it.timezone, deviceAppearance = appearance)
} ?: AppState(deviceAppearance = appearance)

internal fun applyPostLoginBootstrap(state: AppState, outcome: BootstrapOutcome): AppState = when (outcome) {
    BootstrapOutcome.Ready -> state
    BootstrapOutcome.TimedOut -> state.copy(error = "You are signed in, but account access is taking too long. Retry.")
    is BootstrapOutcome.Failed -> if (outcome.cause is InvalidSessionException) {
        AppState(error = "Your session expired. Please sign in again.", deviceAppearance = state.deviceAppearance)
    } else {
        state.copy(error = "You are signed in, but account data could not be loaded. Retry.")
    }
}

private data class PlannerWindowData(
    val rows: List<PlannerDto>,
    val accountability: List<AccountabilityDto>,
    val routines: List<RoutineDto>,
    val owners: List<PlannerOwnerOption>,
    val suggestions: List<PlannerSuggestionDto>
)

internal class AppViewModel(
    private val repository: WorkspaceRepository,
    private val tokens: SessionTokenStore,
    /**
     * Explicit reopen hook (item key, planner occurrence date or null for a
     * task): supersedes any old Done completion for the item before the
     * reopen request, so its queued worker cannot complete the reopened
     * item. Supplied by the activity, which owns the Android context.
     */
    private val onItemReopened: (String, String?) -> Unit = { _, _ -> }
) : ViewModel() {
    private val mutable = MutableStateFlow(AppState())
    private val plannerRequests = WindowRequests()
    private val calendarRequests = WindowRequests()
    private val settingsMutex = Mutex()
    private var settingsRevision = 0
    private var settingsLoadInFlightGeneration: Int? = null
    private var accountGeneration = 0
    private val pendingScreenLoads = mutableSetOf<String>()
    val state: StateFlow<AppState> = mutable.asStateFlow()
    init {
        val saved = tokens.read()
        val deviceAppearance = tokens.readDeviceAppearance() ?: DeviceAppearance()
        mutable.value = restoredSessionState(saved, deviceAppearance)
        saved?.let { session ->
            if (session.timezone.isNullOrBlank()) viewModelScope.launch {
                try {
                    val span = AuthDiagnostics.start("profile_request_and_parse")
                    val profile = repository.me()
                    AuthDiagnostics.complete(span)
                    mutable.value = mutable.value.copy(displayName = profile.displayName, timezone = profile.timezone, mustChangePassword = profile.mustChangePassword)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Log.w("TandemAuth", "session_profile_restore_failed type=${failure.javaClass.simpleName}")
                }
                refresh("Today")
            } else refresh("Today")
        }
    }

    fun login(email: String, password: String) {
        if (state.value.authenticating) return
        mutable.value = state.value.copy(authenticating = true, loading = false, error = null)
        viewModelScope.launch {
            val attemptSpan = AuthDiagnostics.start("login_attempt")
            try {
                AuthDiagnostics.event("login_attempt", "login_request_started")
                when (val attempt = runAuthenticationAttempt { repository.login(email, password) }) {
                    is AuthenticationAttempt.Success -> {
                        AuthDiagnostics.complete(attemptSpan)
                        val user = attempt.value.user
                        if (mutable.value.accountId != user.id || !mutable.value.signedIn) {
                            invalidateAccountSettings()
                            // Same phone, different account: never carry the
                            // previous account's tasks/sharing/people state
                            // into this session, even briefly.
                            mutable.value = clearWorkspaceCaches(mutable.value)
                                .copy(moduleAccess = emptyMap())
                        }
                        mutable.value = mutable.value.copy(signedIn = true, authenticating = false, accountId = user.id,
                            displayName = user.displayName, role = user.role, timezone = user.timezone, mustChangePassword = user.mustChangePassword,
                            accessLoaded = false, loading = true, error = null, module = "Today", navigationModule = "Today", settings = null,
                            deviceAppearance = tokens.readDeviceAppearance() ?: mutable.value.deviceAppearance)
                        AuthDiagnostics.event("authentication", "authentication_succeeded")
                        val bootstrapSpan = AuthDiagnostics.start("post_login_bootstrap")
                        val bootstrap = runPostLoginBootstrap(POST_LOGIN_BOOTSTRAP_TIMEOUT_MILLIS) { load("Today") }
                        when (bootstrap) {
                            BootstrapOutcome.Ready -> AuthDiagnostics.complete(bootstrapSpan)
                            BootstrapOutcome.TimedOut -> AuthDiagnostics.fail(bootstrapSpan, DiagnosticTimeoutException())
                            is BootstrapOutcome.Failed -> AuthDiagnostics.fail(bootstrapSpan, bootstrap.cause)
                        }
                        if (bootstrap != BootstrapOutcome.Ready) mutable.value = applyPostLoginBootstrap(mutable.value, bootstrap)
                    }
                    AuthenticationAttempt.TimedOut -> {
                        AuthDiagnostics.fail(attemptSpan, java.net.SocketTimeoutException())
                        mutable.value = mutable.value.copy(signedIn = false, accessLoaded = false,
                            error = requestErrorMessage(java.net.SocketTimeoutException()))
                    }
                    is AuthenticationAttempt.Failed -> {
                        AuthDiagnostics.fail(attemptSpan, attempt.cause)
                        mutable.value = mutable.value.copy(signedIn = false, accessLoaded = false,
                            error = requestErrorMessage(attempt.cause))
                    }
                }
            } catch (cancelled: CancellationException) {
                AuthDiagnostics.event("login_attempt", "login_coroutine_cancelled")
                if (mutable.value.authenticating) mutable.value = mutable.value.copy(error = "Sign-in was interrupted. Please try again.")
                throw cancelled
            } finally {
                mutable.value = mutable.value.copy(authenticating = false, loading = false)
            }
        }
    }
    fun register(email: String, displayName: String, password: String, invitationCode: String) {
        if (state.value.authenticating) return
        mutable.value = state.value.copy(authenticating = true, loading = false, error = null)
        viewModelScope.launch {
            try {
                repository.register(email, displayName, password, invitationCode)
                mutable.value = mutable.value.copy(authenticating = false)
                login(email, password)
            } catch (cancelled: CancellationException) {
                mutable.value = mutable.value.copy(authenticating = false, error = "Registration was interrupted. Please try again.")
                throw cancelled
            } catch (failure: Exception) {
                mutable.value = mutable.value.copy(authenticating = false, signedIn = false,
                    error = failure.message?.takeIf { it.isNotBlank() } ?: requestErrorMessage(failure))
            }
        }
    }
    fun logout() {
        invalidateAccountSettings()
        work { repository.logout(); mutable.value = AppState(deviceAppearance = tokens.readDeviceAppearance() ?: mutable.value.deviceAppearance) }
    }
    fun registerPushToken(token: String) = work { repository.registerPushToken(token) }
    fun refresh(module: String = state.value.navigationModule) = work {
        val key = module
        if (module == "Calendar") load("Planner", "CALENDAR", mutable.value.calendarDate)
        else if (module == "Planner") loadPlannerWindow(mutable.value.plannerDate, "DAY")
        else load(canonicalModuleLabel(module))
        mutable.value = mutable.value.copy(loadedScreens = mutable.value.loadedScreens + key)
    }
    fun select(module: String) {
        if (!canOpenWorkspaceModule(module, state.value.role, state.value.moduleAccess)) return
        val canonical = canonicalModuleLabel(module)
        mutable.value = state.value.copy(module = canonical, navigationModule = module, error = null)
        if (!shouldLoadScreen(module, mutable.value.loadedScreens, pendingScreenLoads)) return
        pendingScreenLoads.add(module)
        val selectedCalendarDate = if (module == "Calendar") calendarOpeningDate(state.value.timezone) else null
        work {
            try {
                if (module == "Calendar") load(canonical, "CALENDAR", selectedCalendarDate ?: mutable.value.calendarDate)
                else load(canonical)
                mutable.value = mutable.value.copy(loadedScreens = mutable.value.loadedScreens + module)
            } finally { pendingScreenLoads.remove(module) }
        }
    }
    fun openCalendarDate(date: String?) {
        val validDate = date?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
        mutable.value = state.value.copy(module = "Planner", navigationModule = "Calendar", error = null)
        work { load("Planner", "CALENDAR", validDate ?: mutable.value.calendarDate); mutable.value = mutable.value.copy(loadedScreens = mutable.value.loadedScreens + "Calendar") }
    }
    fun openPlannerDate(date: String?) {
        val validDate = date?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
        mutable.value = state.value.copy(module = "Planner", navigationModule = "Planner", error = null)
        work { load("Planner", "DAY", validDate); mutable.value = mutable.value.copy(loadedScreens = mutable.value.loadedScreens + "Planner") }
    }
    fun plannerDay(date: String) = plannerWindow(date, "DAY")
    fun calendarMonth(date: String) {
        val target = runCatching { LocalDate.parse(date) }.getOrElse { accountToday(state.value.timezone) }
        val current = state.value
        val month = java.time.YearMonth.from(target).toString()
        if (current.calendarLoadedMonth == month) {
            mutable.value = current.copy(module = "Planner", navigationModule = "Calendar", calendarDate = target.toString(), error = null)
            return
        }
        mutable.value = current.copy(module = "Planner", navigationModule = "Calendar", calendarDate = target.toString(),
            calendarLoadedMonth = null, calendarPlanner = emptyList(), calendarAccountability = emptyList())
        work { loadCalendarWindow(target.toString()); mutable.value = mutable.value.copy(calendarMonth = repository.calendar(calendarMonthKey()), loadedScreens = mutable.value.loadedScreens + "Calendar") }
    }
    fun plannerWindow(date: String, mode: String) {
        val current = state.value
        val nav = plannerNavigationAfterDateSelection(current.navigationModule)
        val target = runCatching { LocalDate.parse(date) }.getOrElse { accountToday(current.timezone) }
        if (nav == "Calendar") { calendarMonth(target.toString()); return }
        mutable.value = current.copy(module = "Planner", navigationModule = nav, plannerDate = target.toString(),
            plannerLoadedDate = if (current.plannerLoadedDate == target.toString()) current.plannerLoadedDate else null,
            planner = if (current.plannerLoadedDate == target.toString()) current.planner else emptyList(),
            accountability = if (current.plannerLoadedDate == target.toString()) current.accountability else emptyList(),
            plannerSuggestions = if (current.plannerLoadedDate == target.toString()) current.plannerSuggestions else emptyList())
        if (current.plannerLoadedDate == target.toString()) return
        work { loadPlannerWindow(target.toString(), "DAY"); mutable.value = mutable.value.copy(loadedScreens = mutable.value.loadedScreens + "Planner") }
    }
    fun loadPlannerOwners() = work {
        // Keep already-loaded owners so the Add button never disables itself
        // while a refetch is in flight or fails on a cold-starting server.
        val options = repository.plannerOwners()
        mutable.value = mutable.value.copy(plannerOwners = options, plannerOwnersLoaded = true)
    }
    fun createTask(title: String, category: String, priority: String, deadline: String?, refreshModule: String = "Tasks & Projects", onSaved: (Long) -> Unit = {}) = work { val saved = repository.createTask(TaskCreate(title, null, category, priority, deadline, null)); onSaved(saved.id); mutable.value = mutable.value.copy(taskPage = 0); load(refreshModule); notify("Task added", ToastTone.Success) }
    fun updateTask(id: Long, value: TaskUpdate, onSaved: (Long) -> Unit = {}) = work { val saved = repository.updateTask(id, value); onSaved(saved.id); load(if (mutable.value.navigationModule == "Today") "Today" else "Tasks & Projects"); notify("Task updated", ToastTone.Success) }
    fun updateTaskStatus(id: Long, status: String) {
        if (status != "COMPLETED") runCatching { onItemReopened("task:$id", null) }
            .onFailure { Log.w("TandemReminder", "reopen_supersede_failed type=${it.javaClass.simpleName}") }
        work { repository.setTaskStatus(id, status); load(if (mutable.value.navigationModule == "Today") "Today" else "Tasks & Projects"); notify(if (status == "COMPLETED") "Task completed" else "Task reopened", ToastTone.Success) }
    }
    fun deleteTask(id: Long) = work { repository.removeTask(id); load(if (mutable.value.navigationModule == "Today") "Today" else "Tasks & Projects"); notify("Task deleted", ToastTone.Info) }
    fun createGoal(value: GoalCreate) = work { repository.createGoal(value); load("Goals"); notify("Goal created", ToastTone.Success) }
    fun updateGoalProgress(id: Long, value: Int) = work { repository.updateGoalProgress(id, value); load("Goals") }
    fun deleteGoal(id: Long) = work { repository.deleteGoal(id); load("Goals") }
    fun createGoalMilestone(goalId: Long, value: GoalMilestoneWrite) = work { repository.createGoalMilestone(goalId, value); load("Goals") }
    fun updateGoalMilestone(id: Long, value: GoalMilestoneWrite) = work { repository.updateGoalMilestone(id, value); load("Goals") }
    fun completeGoalMilestone(id: Long) = work { repository.completeGoalMilestone(id); load("Goals") }
    fun deleteGoalMilestone(id: Long) = work { repository.deleteGoalMilestone(id); load("Goals") }
    fun taskSearch(query: String) = work { mutable.value = mutable.value.copy(taskQuery = query, taskPage = 0); load("Tasks & Projects") }
    fun taskFilter(status: String?) = work { mutable.value = mutable.value.copy(taskStatus = status, taskPage = 0); load("Tasks & Projects") }
    fun taskPage(page: Int) = work { mutable.value = mutable.value.copy(taskPage = page.coerceAtLeast(0)); load("Tasks & Projects") }
    fun savePlanner(id: Long?, request: PlannerCreate, ownerId: Long?, refreshModule: String = "Planner", onSaved: (Long) -> Unit = {}) = work {
        val savedId = if (id != null) {
            val response = repository.updatePlanner(id, request)
            if (!response.isSuccessful) throw HttpException(response)
            id
        } else if (ownerId != null) repository.createPlannerForOwner(ownerId, request)
        else repository.createPlanner(request).id
        onSaved(savedId)
        if (refreshModule == "Today") load("Today")
        refreshPlannerViews(if (refreshModule == "Planner") request.date else null)
    }
    fun updatePlannerStatus(id: Long, date: String, status: String) {
        if (status != "COMPLETED") runCatching { onItemReopened("planner:$id", date) }
            .onFailure { Log.w("TandemReminder", "reopen_supersede_failed type=${it.javaClass.simpleName}") }
        work { repository.setPlannerStatus(id, date, status); refreshPlannerViews(); if (mutable.value.navigationModule == "Today") load("Today") }
    }
    fun deletePlanner(id: Long) = work { repository.deletePlanner(id); refreshPlannerViews(); if (mutable.value.navigationModule == "Today") load("Today") }
    fun updateRoutineFromPlanner(id: Long, value: RoutineWrite, onSaved: (Long) -> Unit = {}) = work {
        val response = repository.updateRoutine(id, value)
        if (!response.isSuccessful) throw HttpException(response)
        onSaved(id)
        mutable.value = mutable.value.copy(routinesLoaded = false); refreshPlannerViews() }
    fun deleteRoutineFromPlanner(id: Long, onDeleted: () -> Unit = {}) = work {
        val response = repository.deleteRoutine(id)
        if (!response.isSuccessful) throw HttpException(response)
        onDeleted()
        mutable.value = mutable.value.copy(routinesLoaded = false); refreshPlannerViews() }
    fun duplicatePlanner(item: PlannerDto, date: String) = work {
        repository.createPlannerForOwner(item.ownerId, PlannerCreate(item.title, item.description, date, item.start, item.end, item.allDay, item.category, item.priority, item.notes,
            item.taskId, item.goalId, "NONE", null, null, item.reminderMinutes))
        refreshPlannerViews(date)
    }
    fun respondAccountability(id: String, outcome: String) = work { repository.respondAccountability(id, outcome); refreshPlannerViews() }
    fun cancelAccountability(id: String) = work { repository.cancelAccountability(id); refreshPlannerViews() }
    fun loadAccountabilityEvents(id: String) = work { mutable.value = mutable.value.copy(accountabilityEvents = mutable.value.accountabilityEvents + (id to repository.accountabilityEvents(id))) }
    fun approvePlannerSuggestion(suggestion: PlannerSuggestionDto) = work {
        repository.approvePlannerSuggestion(PlannerSuggestionApprove(suggestion.taskId, suggestion.date, suggestion.start, suggestion.end))
        refreshPlannerViews(suggestion.date)
    }
    fun createHabit(request: HabitCreate, ownerId: Long? = null) = work {
        val owner = ownerId ?: state.value.accountId
        if (owner != null && owner != state.value.accountId) repository.createHabitForOwner(owner, request) else repository.createHabit(request)
        load("Habits & Routines")
    }
    fun updateHabit(id: Long, request: HabitCreate) = work { repository.updateHabit(id, request); load("Habits & Routines") }
    fun toggleHabit(id: Long, date: String, refreshModule: String = "Habits & Routines") = work { repository.toggleHabit(id, date); load(refreshModule) }
    fun pauseHabit(id: Long, paused: Boolean) = work { repository.pauseHabit(id, paused); load("Habits & Routines") }
    fun archiveHabit(id: Long, archived: Boolean) = work { repository.archiveHabit(id, archived); load("Habits & Routines") }
    fun deleteHabit(id: Long) = work { repository.deleteHabit(id); load("Habits & Routines") }
    fun createRoutine(value: RoutineWrite, ownerId: Long? = null, onSaved: (Long) -> Unit = {}) = work {
        val owner = ownerId ?: state.value.accountId
        val id = if (owner != null && owner != state.value.accountId) repository.createRoutineForOwner(owner, value)
            else repository.createRoutine(value).id
        onSaved(id)
        load("Habits & Routines")
        refreshPlannerViews()
    }
    fun updateRoutine(id: Long, value: RoutineWrite, onSaved: (Long) -> Unit = {}) = work {
        val response = repository.updateRoutine(id, value)
        if (!response.isSuccessful) throw HttpException(response)
        onSaved(id)
        load("Habits & Routines"); refreshPlannerViews()
    }
    fun deleteRoutine(id: Long, onDeleted: () -> Unit = {}) = work {
        val response = repository.deleteRoutine(id)
        if (!response.isSuccessful) throw HttpException(response)
        onDeleted()
        load("Habits & Routines"); refreshPlannerViews()
    }
    fun completeHabit(id: Long) = work { repository.toggleHabit(id, accountToday(state.value.timezone).toString()); load("Today") }
    fun startFocus(type: String, seconds: Int, taskId: Long? = null, notes: String? = null) = work { repository.startFocus(FocusStart(type, seconds, taskId, notes)); load(if (mutable.value.navigationModule == "Today") "Today" else "Focus") }
    fun finishFocus(id: Long) = work { repository.finishFocus(id); load("Focus") }
    fun toggleFocusPause(id: Long, paused: Boolean) = work { if (paused) repository.resumeFocus(id) else repository.pauseFocus(id); load("Focus") }
    fun resetFocus(id: Long) = work { repository.resetFocus(id); load("Focus") }
    fun recordFocusInterruption(id: Long, category: String, minutes: Int, notes: String?) = work { repository.recordFocusInterruption(id, FocusInterruptionCreate(category, minutes, notes)); load("Focus") }
    fun notificationFilters(readFilter: String = state.value.notificationReadFilter, type: String = state.value.notificationTypeFilter) = work {
        mutable.value = mutable.value.copy(notificationPage = 0, notificationReadFilter = readFilter, notificationTypeFilter = type)
        loadNotificationPage(0)
    }
    fun notificationPage(page: Int) = work { loadNotificationPage(page.coerceAtLeast(0)) }
    fun markRead(id: Long) = work { repository.markRead(id); loadNotificationPage(state.value.notificationPage) }
    fun markAllNotificationsRead() = work { repository.markAllNotificationsRead(); loadNotificationPage(0) }
    fun dismissNotification(id: Long) = work { repository.dismissNotification(id); loadNotificationPage(state.value.notificationPage) }
    fun snoozeNotification(id: Long, hours: Int) = work { repository.snoozeNotification(id, hours); loadNotificationPage(state.value.notificationPage) }
    fun selectInsightRange(range: String, from: String? = null, to: String? = null) = work {
        mutable.value = mutable.value.copy(insightRange = range, insightFrom = from, insightTo = to, insight = null)
        val result = repository.insights(range, from, to)
        mutable.value = mutable.value.copy(insight = result)
    }
    fun saveSettings(value: SettingsDto) {
        val ownerId = state.value.accountId ?: return
        val generation = accountGeneration
        val revision = ++settingsRevision
        // Android appearance is device-local. Keep the server's web appearance values out of Android edits.
        val serverAppearance = state.value.settings ?: value
        val profileValue = preserveServerAppearance(value, serverAppearance)
        applySettingsSnapshot(profileValue, revision, ownerId, generation)
        viewModelScope.launch {
            settingsMutex.withLock {
                if (revision != settingsRevision || ownerId != mutable.value.accountId || generation != accountGeneration) return@withLock
                mutable.value = mutable.value.copy(loading = true)
                try {
                    // Read the newest optimistic snapshot so rapid appearance selections
                    // cannot persist an older full-profile value over a newer one.
                    val latest = mutable.value.settings ?: profileValue
                    val updated = ProfileUpdate(latest.displayName, latest.timezone, latest.taskReminderMinutes, latest.theme, latest.accent, latest.background, latest.compact, latest.reduceMotion, latest.quietHoursStart, latest.quietHoursEnd, latest.accountabilityEarlyReminderMinutes)
                    val saved = repository.updateSettings(updated)
                    if (ownerId == mutable.value.accountId && generation == accountGeneration && revision == settingsRevision) {
                        applySettingsSnapshot(saved, revision, ownerId, generation)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Throwable) {
                    if (revision == settingsRevision && ownerId == mutable.value.accountId && generation == accountGeneration) {
                        // Keep the selected theme locally; surface the sync failure without reverting it.
                        mutable.value = mutable.value.copy(error = failure.message?.take(180) ?: "Preferences could not be saved. Your appearance choice is kept on this device.")
                    }
                } finally {
                    if (revision == settingsRevision && ownerId == mutable.value.accountId && generation == accountGeneration) mutable.value = mutable.value.copy(loading = false)
                }
            }
        }
    }
    fun updateAppearance(theme: String? = null, accent: String? = null, background: String? = null, compact: Boolean? = null, reduceMotion: Boolean? = null, indigoPromptDismissed: Boolean? = null, useSystemFont: Boolean? = null) {
        val current = state.value.deviceAppearance
        val next = current.copy(
            theme = theme ?: current.theme,
            accent = accent ?: current.accent,
            background = background ?: current.background,
            compact = compact ?: current.compact,
            reduceMotion = reduceMotion ?: current.reduceMotion,
            indigoPromptDismissed = indigoPromptDismissed ?: current.indigoPromptDismissed,
            useSystemFont = useSystemFont ?: current.useSystemFont
        )
        tokens.writeDeviceAppearance(next)
        mutable.value = state.value.copy(deviceAppearance = next)
    }
    fun changePassword(current: String, next: String) = work { repository.changePassword(PasswordChange(current, next)); repository.logout(); mutable.value = AppState(error = "Password changed. Sign in again.", deviceAppearance = tokens.readDeviceAppearance() ?: mutable.value.deviceAppearance) }
    fun revokeSession(id: String) = work { repository.revokeSession(id); load("Settings") }
    fun setUserActive(id: Long, active: Boolean) = work { repository.updateActive(id, active); load("User Management"); mutable.value = mutable.value.copy(adminNotice = if (active) "Account activated." else "Account deactivated.") }
    fun loadPermissions(owner: Long, viewer: Long) = work { val rows = repository.permissions(owner, viewer); mutable.value = mutable.value.copy(permissionOwner = owner, permissionViewer = viewer, permissions = rows, adminNotice = null) }
    fun savePermissions(view: List<String>, create: List<String>, edit: List<String>, delete: List<String>) = work {
        val owner = state.value.permissionOwner ?: return@work; val viewer = state.value.permissionViewer ?: return@work
        repository.updatePermissions(PermissionUpdate(owner, viewer, view, create, edit, delete))
        val rows = repository.permissions(owner, viewer)
        mutable.value = mutable.value.copy(permissionOwner = owner, permissionViewer = viewer, permissions = rows, adminNotice = "Permissions saved and effective access refreshed.")
    }
    fun createInvitation(uses: Int, expiryDays: Int?) = work {
        val created = repository.createInvitation(InvitationCreate(uses, expiryDays, null))
        mutable.value = mutable.value.copy(createdInvitation = created, invitations = repository.invitations(), adminNotice = "Invitation created. Copy the code now — it will not be shown again.")
    }
    fun dismissCreatedInvitation() { mutable.value = mutable.value.copy(createdInvitation = null) }
    fun revokeInvitation(id: Long) = work {
        repository.revokeInvitation(id)
        mutable.value = mutable.value.copy(invitations = repository.invitations(), adminNotice = "Invitation revoked.")
    }
    fun loadUserFeatures(id: Long) = work {
        mutable.value = mutable.value.copy(featureAccessUserId = id, featureAccessRows = repository.userFeatures(id), adminNotice = null)
    }
    fun saveUserFeatures(id: Long, features: List<String>) = work {
        repository.updateUserFeatures(id, features)
        mutable.value = mutable.value.copy(featureAccessUserId = id, featureAccessRows = repository.userFeatures(id), adminNotice = "Module access saved. It applies to the app and web.")
    }
    fun resetUserPassword(user: AdminUserDto, temporaryPassword: String?) = work {
        val result = repository.resetUserPassword(user.id, temporaryPassword?.takeIf { it.isNotBlank() })
        mutable.value = mutable.value.copy(temporaryPasswordFor = user.displayName, temporaryPassword = result.temporaryPassword,
            adminNotice = "Temporary password set for ${user.displayName}. Their other sessions were signed out.")
    }
    fun dismissTemporaryPassword() { mutable.value = mutable.value.copy(temporaryPassword = null, temporaryPasswordFor = null) }
    // ---- sharing: live location + screen time ------------------------------
    // Consent is per member and revocable at any time; the screens start or
    // stop the device-side service/worker to match what the server saved.

    /**
     * Saves the sensitive switches. The first save also completes server
     * onboarding (even both off), which is what makes module data visible
     * per the agreement copy. [onSaved] runs only after the server confirms,
     * so onboarding never marks itself done on a failed save.
     */
    fun setSharingConsent(
        locationEnabled: Boolean,
        screenTimeEnabled: Boolean,
        onSaved: () -> Unit = {}
    ) = work {
        val accountId = mutable.value.accountId
        val saved = repository.updateSharingConsent(locationEnabled, screenTimeEnabled)
        // Re-read sharing/me + members so "who can see me" and the member
        // selectors are fresh, and never copy consent onto a previous
        // account's cached sharingMe.
        val fresh = runCatching { repository.sharingMe() }.getOrNull()
            ?.takeIf { it.userId == accountId }
        val members = runCatching { repository.sharingMembers() }.getOrNull()
        val me = mutable.value.sharingMe?.takeIf { it.userId == accountId }
        if (mutable.value.accountId == accountId) {
            mutable.value = mutable.value.copy(
                sharingMe = fresh ?: me?.copy(
                    consent = saved,
                    onboardingCompleted = saved.onboardingCompleted
                ),
                sharingMembers = members ?: mutable.value.sharingMembers,
                sharingError = null
            )
        }
        notify(
            when {
                locationEnabled && screenTimeEnabled -> "Location and screen-time sharing are on."
                locationEnabled -> "Location sharing is on. Screen-time sharing is off."
                screenTimeEnabled -> "Screen-time sharing is on. Location sharing is off."
                else -> "Sharing paused. Nobody can see your location or screen time."
            },
            ToastTone.Success
        )
        if (mutable.value.navigationModule == "Location" && mutable.value.accountId == accountId) {
            mutable.value = mutable.value.copy(liveLocations = repository.liveLocations())
        }
        if (mutable.value.accountId == accountId) onSaved()
    }

    /** Refreshes the unified member list for selectors; account-checked. */
    fun refreshSharingMembers() {
        val accountId = mutable.value.accountId ?: return
        viewModelScope.launch {
            try {
                val members = repository.sharingMembers()
                if (mutable.value.signedIn && mutable.value.accountId == accountId) {
                    mutable.value = mutable.value.copy(sharingMembers = members)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (mutable.value.accountId == accountId) {
                    mutable.value = mutable.value.copy(
                        sharingError = "Members could not be loaded. " +
                            requestErrorMessage(failure)
                    )
                }
            }
        }
    }

    fun refreshSharingMe() {
        val accountId = mutable.value.accountId ?: return
        viewModelScope.launch {
            try {
                val me = repository.sharingMe()
                if (mutable.value.signedIn && mutable.value.accountId == accountId &&
                    me.userId == accountId
                ) {
                    mutable.value = mutable.value.copy(sharingMe = me, sharingError = null)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (mutable.value.accountId == accountId) {
                    mutable.value = mutable.value.copy(
                        sharingError = "Sharing choices could not be loaded. " +
                            requestErrorMessage(failure)
                    )
                }
            }
        }
    }

    private var livePollInFlight = false

    /** 10-second poll for the map; failures surface in place, not as empty. */
    fun pollLiveLocations() {
        if (livePollInFlight || !mutable.value.signedIn) return
        val accountId = mutable.value.accountId
        livePollInFlight = true
        viewModelScope.launch {
            try {
                val live = repository.liveLocations()
                if (mutable.value.signedIn && mutable.value.accountId == accountId &&
                    (live != mutable.value.liveLocations || mutable.value.sharingError != null)
                ) {
                    mutable.value = mutable.value.copy(liveLocations = live, sharingError = null)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("TandemSharing", "live_poll_failed type=${failure.javaClass.simpleName}")
                if (mutable.value.accountId == accountId) {
                    mutable.value = mutable.value.copy(
                        sharingError = "Live locations could not be refreshed. " +
                            requestErrorMessage(failure)
                    )
                }
            } finally {
                livePollInFlight = false
            }
        }
    }

    fun loadLocationHistory(subjectId: Long, hours: Int) {
        val accountId = mutable.value.accountId
        mutable.value = mutable.value.copy(
            locationHistorySubjectId = subjectId,
            locationHistoryHours = hours
        )
        viewModelScope.launch {
            try {
                val history = repository.locationHistory(subjectId, hours)
                if (mutable.value.accountId == accountId &&
                    mutable.value.locationHistorySubjectId == subjectId &&
                    mutable.value.locationHistoryHours == hours
                ) {
                    mutable.value = mutable.value.copy(locationHistory = history)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (mutable.value.accountId == accountId) {
                    mutable.value = mutable.value.copy(
                        locationHistory = emptyList(),
                        sharingError = requestErrorMessage(failure)
                    )
                    notify(requestErrorMessage(failure), ToastTone.Error)
                }
            }
        }
    }

    fun loadScreenTime(subjectId: Long, days: Int) {
        val accountId = mutable.value.accountId
        mutable.value = mutable.value.copy(
            screenTimeSubjectId = subjectId,
            screenTimeRangeDays = days
        )
        viewModelScope.launch {
            try {
                // Unified member data: denied SCREEN_TIME arrives null with
                // a blocked reason instead of a 403 or an empty list.
                val data = repository.sharingMemberData(
                    subjectId, types = "SCREEN_TIME", days = days
                )
                if (mutable.value.accountId == accountId &&
                    mutable.value.screenTimeSubjectId == subjectId &&
                    mutable.value.screenTimeRangeDays == days
                ) {
                    val member = data.subject
                    mutable.value = mutable.value.copy(
                        screenTimeDays = data.screenTime.orEmpty(),
                        sharingError = if (data.screenTime == null && member != null) {
                            peopleBlockedMessage(
                                buildPeople(
                                    listOf(member),
                                    mutable.value.role == "MASTER_ADMIN"
                                ).first(),
                                "SCREEN_TIME"
                            )
                        } else {
                            null
                        }
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (mutable.value.accountId == accountId) {
                    mutable.value = mutable.value.copy(
                        screenTimeDays = emptyList(),
                        sharingError = "Screen time could not be loaded. " +
                            requestErrorMessage(failure)
                    )
                    notify(requestErrorMessage(failure), ToastTone.Error)
                }
            }
        }
    }

    /** Uploads days collected on this phone, then refreshes the own view. */
    fun uploadScreenTimeNow(days: List<ScreenTimeUploadRequest>) = work {
        days.forEach { day -> repository.uploadScreenTime(day) }
        val subjectId = mutable.value.screenTimeSubjectId ?: mutable.value.accountId
        if (subjectId != null && subjectId == mutable.value.accountId) {
            mutable.value = mutable.value.copy(
                screenTimeDays = repository.sharingMemberData(
                    subjectId, types = "SCREEN_TIME",
                    days = mutable.value.screenTimeRangeDays
                ).screenTime.orEmpty()
            )
        }
        notify("Screen time updated.", ToastTone.Success)
    }

    fun loadSharingPermissions() = work {
        val accountId = mutable.value.accountId
        val permissions = repository.sharingPermissions()
        val me = runCatching { repository.sharingMe() }.getOrNull()
            ?.takeIf { it.userId == accountId }
        if (mutable.value.accountId == accountId) {
            mutable.value = mutable.value.copy(
                sharingPermissions = permissions,
                sharingMe = me ?: mutable.value.sharingMe?.takeIf { it.userId == accountId },
                sharingError = null
            )
        }
    }

    /**
     * Saves one matrix cell immediately. Direction is viewer -> subject:
     * [viewerId] receives access to [subjectId]'s [type]. The saved row is
     * verified against the request so a reversed or dropped save is shown
     * as an error instead of silently flipping the switch back.
     */
    fun setSharingPermission(viewerId: Long, subjectId: Long, type: String, allowed: Boolean) = work {
        val saved = repository.updateSharingPermission(viewerId, subjectId, type, allowed)
        check(
            saved.viewerId == viewerId && saved.subjectId == subjectId &&
                saved.type.equals(type, ignoreCase = true) && saved.allowed == allowed
        ) { "Sharing access was not saved as requested. Reload and try again." }
        val current = mutable.value.sharingPermissions
        val users = current?.safeUsers().orEmpty()
        val viewerName = users.firstOrNull { it.id == viewerId }?.safeName() ?: "Viewer"
        val subjectName = users.firstOrNull { it.id == subjectId }?.safeName() ?: "member"
        val notice = sharingPermissionNotice(
            viewerName, subjectName, type, allowed, saved.effectiveAllowed
        )
        if (current != null) {
            val rows = current.safePermissions().toMutableList()
            val index = rows.indexOfFirst {
                it.viewerId == viewerId && it.subjectId == subjectId &&
                    it.type.equals(type, ignoreCase = true)
            }
            if (index >= 0) rows[index] = saved else rows += saved
            mutable.value = mutable.value.copy(
                sharingPermissions = current.copy(permissions = rows),
                adminNotice = notice
            )
        }
        notify(notice, ToastTone.Success)
        val accountId = mutable.value.accountId
        val me = runCatching { repository.sharingMe() }.getOrNull()
            ?.takeIf { it.userId == accountId }
        val members = runCatching { repository.sharingMembers() }.getOrNull()
        if (mutable.value.accountId == accountId) {
            mutable.value = mutable.value.copy(
                sharingMe = me ?: mutable.value.sharingMe,
                sharingMembers = members ?: mutable.value.sharingMembers
            )
        }
    }

    /**
     * Loads the People detail for one subject from the unified
     * members/{id}/data endpoint: permitted categories carry data (empty
     * list = none yet), denied categories arrive null with deniedTypes and
     * a blockedReason the UI explains. No per-module ownerId reads.
     */
    fun loadPeople(person: PeoplePerson) {
        val accountId = mutable.value.accountId ?: return
        mutable.value = mutable.value.copy(
            peopleSubjectId = person.userId,
            peopleLoading = true,
            peopleData = null,
            peopleError = null
        )
        viewModelScope.launch {
            val today = accountToday(mutable.value.timezone)
            try {
                coroutineScope {
                    val dataDeferred = async {
                        repository.sharingMemberData(
                            person.userId,
                            types = sharingTypeKeys.joinToString(","),
                            date = today.toString(),
                            days = 7
                        )
                    }
                    val meDeferred = async {
                        runCatching { repository.sharingMe() }.getOrNull()
                            ?.takeIf { it.userId == accountId }
                    }
                    val membersDeferred = async {
                        runCatching { repository.sharingMembers() }.getOrNull()
                    }
                    val data = dataDeferred.await()
                    val me = meDeferred.await()
                    val members = membersDeferred.await()
                    if (mutable.value.accountId != accountId ||
                        mutable.value.peopleSubjectId != person.userId
                    ) return@coroutineScope
                    check(data.subject?.userId == person.userId) {
                        "Shared data for another member was returned. Reload and try again."
                    }
                    mutable.value = mutable.value.copy(
                        peopleLoading = false,
                        peopleData = data,
                        peopleError = null,
                        sharingMe = me ?: mutable.value.sharingMe,
                        sharingMembers = members ?: mutable.value.sharingMembers
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (mutable.value.accountId == accountId &&
                    mutable.value.peopleSubjectId == person.userId
                ) {
                    mutable.value = mutable.value.copy(
                        peopleLoading = false,
                        peopleError = requestErrorMessage(failure)
                    )
                }
            }
        }
    }

    /**
     * Loads the exact per-category counts for the Member data subject.
     * Runs outside [work] so it never flips the global loading/error state;
     * a failure is shown in the section with a retry, and delete buttons
     * stay disabled until exact counts are in. A late response for a
     * subject the admin has already switched away from is dropped.
     */
    fun loadAdminDataCounts(subjectId: Long) {
        if (mutable.value.role != "MASTER_ADMIN") return
        val accountId = mutable.value.accountId
        mutable.value = mutable.value.copy(
            adminDataCountsSubjectId = subjectId,
            adminDataCounts = if (
                mutable.value.adminDataCountsSubjectId == subjectId
            ) {
                mutable.value.adminDataCounts
            } else {
                emptyMap()
            },
            adminDataCountsLoading = true,
            adminDataCountsError = null
        )
        viewModelScope.launch {
            try {
                val result = repository.adminUserDataCounts(subjectId)
                if (mutable.value.accountId != accountId ||
                    mutable.value.adminDataCountsSubjectId != subjectId
                ) return@launch
                check(result.userId == subjectId) {
                    "Counts for another member were returned. Reload and try again."
                }
                mutable.value = mutable.value.copy(
                    adminDataCounts = result.safeCounts(),
                    adminDataCountsLoading = false,
                    adminDataCountsError = null
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (mutable.value.accountId == accountId &&
                    mutable.value.adminDataCountsSubjectId == subjectId
                ) {
                    mutable.value = mutable.value.copy(
                        adminDataCountsLoading = false,
                        adminDataCountsError = requestErrorMessage(failure)
                    )
                }
            }
        }
    }

    /**
     * Master Admin moderation: deletes one item ([itemId] set) or clears a
     * whole category of a member. Refreshes People/member selectors and the
     * live/screen-time views afterwards; errors surface as a toast and the
     * admin notice, never as a silent no-op.
     */
    fun adminDeleteMemberData(
        subjectId: Long,
        subjectName: String,
        category: String,
        itemId: String? = null,
        itemLabel: String? = null
    ) = work {
        check(mutable.value.role == "MASTER_ADMIN") {
            "Only the Master Admin can delete another member's data."
        }
        val result = if (itemId != null) {
            repository.adminDeleteUserDataItem(subjectId, category, itemId)
        } else {
            repository.adminDeleteUserData(subjectId, category)
        }
        val notice = adminDeleteSuccessText(
            subjectName, category, itemLabel, result.deletedCount
        )
        val accountId = mutable.value.accountId
        val members = runCatching { repository.sharingMembers() }.getOrNull()
        val live = runCatching { repository.liveLocations() }.getOrNull()
        // Member data shows exact counts: refresh them after the delete so
        // the cleared category reads back from the server, not from a
        // locally decremented guess.
        val counts = if (mutable.value.adminDataCountsSubjectId == subjectId) {
            runCatching { repository.adminUserDataCounts(subjectId) }
                .getOrNull()?.takeIf { it.userId == subjectId }?.safeCounts()
        } else {
            null
        }
        if (mutable.value.accountId == accountId) {
            mutable.value = mutable.value.copy(
                adminNotice = notice,
                sharingMembers = members ?: mutable.value.sharingMembers,
                liveLocations = live ?: mutable.value.liveLocations,
                adminDataCounts = counts ?: mutable.value.adminDataCounts,
                adminDataCountsError = when {
                    counts != null -> null
                    mutable.value.adminDataCountsSubjectId == subjectId ->
                        "Deleted, but the exact counts could not be " +
                            "refreshed. Reload the counts before deleting more."
                    else -> mutable.value.adminDataCountsError
                },
                locationHistory = if (adminDataCategoryKey(category) == "location" &&
                    mutable.value.locationHistorySubjectId == subjectId
                ) {
                    emptyList()
                } else {
                    mutable.value.locationHistory
                }
            )
        }
        notify(notice, ToastTone.Success)
        // Refresh whatever view is showing this member's data.
        if (mutable.value.peopleSubjectId == subjectId) {
            val person = buildPeople(
                mutable.value.sharingMembers, viewerIsMasterAdmin = true
            ).firstOrNull { it.userId == subjectId }
            if (person != null) loadPeople(person)
        }
        if (mutable.value.screenTimeSubjectId == subjectId &&
            adminDataCategoryKey(category) == "screen-time"
        ) {
            loadScreenTime(subjectId, mutable.value.screenTimeRangeDays)
        }
    }

    fun dismissError() { mutable.value = mutable.value.copy(error = null) }

    /**
     * Shows a toast message over the interface.
     *
     * <p>Each message replaces the previous one, so a burst of finished requests leaves a single
     * readable message rather than a stack of overlapping ones.
     */
    internal fun notify(text: String, tone: ToastTone = ToastTone.Info, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        mutable.value = mutable.value.copy(toast = ToastMessage(toastSequence++, text, tone, actionLabel, onAction))
    }

    internal fun dismissToast() { mutable.value = mutable.value.copy(toast = null) }

    private suspend fun load(module: String, preferredPlannerMode: String? = null, preferredPlannerDate: String? = null) {
        if (!mutable.value.signedIn) return
        if (module != "Settings") loadSettingsInBackgroundIfMissing()
        val requestedModule = canonicalModuleLabel(module)
        val accessAndPrefetch = try {
            coroutineScope {
                val accessRequest = async {
                    measuredAuthStage("module_access_response_parse") { repository.access() }
                }
                // These read endpoints enforce the current account's server-side permissions.
                // Fetch them alongside the matrix, but keep their responses local until the fresh
                // matrix confirms that this screen remains viewable.
                val tasksRequest = if (requestedModule == "Tasks & Projects") async {
                    runCatching {
                        measuredAuthStage("task_list_response_parse") {
                            repository.tasks(mutable.value.taskQuery, mutable.value.taskStatus, mutable.value.taskPage)
                        }
                    }
                } else null
                val dashboardRequest = if (requestedModule == "Today") async {
                    runCatching { measuredAuthStage("dashboard_response_parse") { repository.dashboard() } }
                } else null
                val access = accessRequest.await().associateBy { it.module }
                Triple(access, tasksRequest?.await(), dashboardRequest?.await())
            }
        } catch (failure: Throwable) {
            if (failure is CancellationException) throw failure
            mutable.value = mutable.value.copy(moduleAccess = emptyMap(), accessLoaded = false)
            throw failure
        }
        val access = accessAndPrefetch.first
        if (mutable.value.accessLoaded && mutable.value.moduleAccess != access) {
            mutable.value = clearWorkspaceCaches(mutable.value)
        }
        val selected = availableWorkspaceModules(mutable.value.role, access)
            .firstOrNull { it.label == module }
            ?: availableWorkspaceModules(mutable.value.role, access).firstOrNull()
        val requestedNavigation = mutable.value.navigationModule
        val resolvedNavigation = if (selected != null && selected.label != module && canonicalModuleLabel(requestedNavigation) == module) selected.label else requestedNavigation
        mutable.value = mutable.value.copy(
            moduleAccess = access,
            accessLoaded = true,
            module = selected?.label ?: module,
            navigationModule = resolvedNavigation
        )
        val settingsRequestRevision = settingsRevision
        val settingsRequestAccount = mutable.value.accountId
        val settingsRequestGeneration = accountGeneration
        val selectedModule = selected?.label ?: return
        when (selectedModule) {
            "Today" -> coroutineScope {
                // Independent calls in parallel, one state copy at the end:
                // serial awaits were 3 round trips + 3 whole-screen
                // recompositions on every Today load.
                val prefetched = accessAndPrefetch.third
                val dataDeferred = async {
                    prefetched?.getOrThrow()
                        ?: measuredAuthStage("dashboard_response_parse") { repository.dashboard() }
                }
                val focusDeferred = if (access["FOCUS"]?.view == true) async { repository.apiFocus() } else null
                val meDeferred = async { runCatching { repository.sharingMe() }.getOrNull() }
                val data = dataDeferred.await()
                val focusSummary = focusDeferred?.await()
                val me = meDeferred.await()
                mutable.value = mutable.value.copy(
                    overview = data,
                    focus = focusSummary ?: mutable.value.focus,
                    sharingMe = me ?: mutable.value.sharingMe
                )
            }
            "Tasks & Projects" -> {
                val result = accessAndPrefetch.second?.getOrThrow()
                    ?: repository.tasks(mutable.value.taskQuery, mutable.value.taskStatus, mutable.value.taskPage)
                mutable.value = mutable.value.copy(tasks = result.items, taskTotalPages = result.totalPages)
            }
            "Goals" -> mutable.value=mutable.value.copy(goals=repository.goals())
            "Planner" -> {
                val date = preferredPlannerDate ?: if (preferredPlannerMode != null) mutable.value.plannerDate else accountToday(mutable.value.timezone).toString()
                mutable.value = mutable.value.copy(plannerOwners = emptyList(), plannerOwnersLoaded = false)
                if (preferredPlannerMode == "CALENDAR") loadCalendarWindow(date) else loadPlannerWindow(date, "DAY")
            }
            "Habits & Routines" -> coroutineScope {
                val habitsDeferred = async { repository.habits() }
                val routinesDeferred = async { repository.routines() }
                val ownersDeferred = async { repository.habitOwners() }
                mutable.value = mutable.value.copy(
                    habits = habitsDeferred.await(), routines = routinesDeferred.await(),
                    routinesLoaded = true, routineOwners = ownersDeferred.await(),
                    routineOwnersLoaded = true
                )
            }
            "Focus" -> {
                val summary = repository.apiFocus()
                val ownTasks = if (access["TASKS"]?.view == true) repository.tasks().items.filter { it.ownerId == mutable.value.accountId } else emptyList()
                mutable.value = mutable.value.copy(focus = summary, focusTasks = ownTasks)
            }
            "Insights" -> mutable.value = mutable.value.copy(insight = repository.insights(mutable.value.insightRange, mutable.value.insightFrom, mutable.value.insightTo))
            "Notifications" -> loadNotificationPage(mutable.value.notificationPage)
            "Journal" -> mutable.value = mutable.value.copy(journalEntries = repository.journal())
            "Knowledge" -> mutable.value = mutable.value.copy(knowledgeItems = repository.knowledge(mutable.value.knowledgeQuery))
            "Time Tracking" -> mutable.value = mutable.value.copy(timeTracker = repository.timeTracker())
            "Quick Capture" -> mutable.value = mutable.value.copy(captures = repository.quickCaptures())
            "Weekly Plan" -> mutable.value = mutable.value.copy(weeklyPlan = repository.weeklyPlan(weeklyWeekStart(), mutable.value.weeklyOwnerId))
            "Learning" -> mutable.value = mutable.value.copy(learningPaths = repository.learningPaths())
            "Achievements" -> mutable.value = mutable.value.copy(achievements = repository.achievements())
            "Challenges" -> mutable.value = mutable.value.copy(challenges = repository.challenges())
            "Calendar" -> mutable.value = mutable.value.copy(calendarMonth = repository.calendar(calendarMonthKey()))
            "Study Notebook" -> mutable.value = mutable.value.copy(studyNotebooks = repository.studyNotebooks())
            "Location" -> coroutineScope {
                val meDeferred = async { repository.sharingMe() }
                val liveDeferred = async { repository.liveLocations() }
                val membersDeferred = async {
                    runCatching { repository.sharingMembers() }.getOrNull()
                }
                mutable.value = mutable.value.copy(
                    sharingMe = meDeferred.await(), liveLocations = liveDeferred.await(),
                    sharingMembers = membersDeferred.await()
                        ?: mutable.value.sharingMembers
                )
            }
            "Screen Time" -> coroutineScope {
                val meDeferred = async { repository.sharingMe() }
                val membersDeferred = async {
                    runCatching { repository.sharingMembers() }.getOrNull()
                }
                val me = meDeferred.await()
                val members = membersDeferred.await()
                    ?: mutable.value.sharingMembers
                // Keep the selected subject only while they are still a
                // pickable member (self included); blocked subjects stay
                // selectable so their blocked reason can be shown.
                val subjectId = mutable.value.screenTimeSubjectId
                    ?.takeIf { id -> members.any { it.userId == id } }
                    ?: me.userId
                val days = mutable.value.screenTimeRangeDays
                val result = runCatching {
                    repository.sharingMemberData(
                        subjectId, types = "SCREEN_TIME", days = days
                    )
                }
                val data = result.getOrNull()
                mutable.value = mutable.value.copy(
                    sharingMe = me,
                    sharingMembers = members,
                    screenTimeSubjectId = subjectId,
                    screenTimeDays = data?.screenTime.orEmpty(),
                    sharingError = result.exceptionOrNull()?.let {
                        "Screen time could not be loaded. " + requestErrorMessage(it)
                    } ?: if (data != null && data.screenTime == null &&
                        data.subject != null
                    ) {
                        peopleBlockedMessage(
                            buildPeople(
                                listOf(data.subject),
                                mutable.value.role == "MASTER_ADMIN"
                            ).first(),
                            "SCREEN_TIME"
                        )
                    } else {
                        null
                    }
                )
            }
            "People" -> coroutineScope {
                val meDeferred = async { repository.sharingMe() }
                val membersDeferred = async {
                    runCatching { repository.sharingMembers() }
                }
                val members = membersDeferred.await()
                mutable.value = mutable.value.copy(
                    sharingMe = meDeferred.await(),
                    sharingMembers = members.getOrDefault(
                        mutable.value.sharingMembers
                    ),
                    sharingError = members.exceptionOrNull()?.let {
                        "Members could not be loaded. " + requestErrorMessage(it)
                    }
                )
            }
            "User Management" -> if (mutable.value.role == "MASTER_ADMIN") coroutineScope {
                val usersDeferred = async { repository.users() }
                val invitationsDeferred = async { repository.invitations() }
                val meDeferred = async { runCatching { repository.sharingMe() }.getOrNull() }
                val permissionsDeferred = async { runCatching { repository.sharingPermissions() }.getOrNull() }
                mutable.value = mutable.value.copy(
                    users = usersDeferred.await(),
                    invitations = invitationsDeferred.await(),
                    sharingMe = meDeferred.await() ?: mutable.value.sharingMe,
                    sharingPermissions = permissionsDeferred.await() ?: mutable.value.sharingPermissions
                )
            }
            "Settings" -> {
                val settings = mutable.value.settings ?: repository.settings()
                if (canApplyRemoteSettings(settingsRequestRevision, settingsRevision, settingsRequestAccount, mutable.value.accountId) &&
                    settingsRequestGeneration == accountGeneration) {
                    applySettingsSnapshot(settings, settingsRequestRevision, settingsRequestAccount, settingsRequestGeneration)
                }
                mutable.value = mutable.value.copy(sessions = repository.sessions())
                // Sharing consent stays reachable from Settings even when the
                // Location / Screen Time modules are not granted, so it can
                // always be paused.
                runCatching { repository.sharingMe() }.getOrNull()?.let { me ->
                    mutable.value = mutable.value.copy(sharingMe = me)
                }
            }
        }
        val visibleScreen = mutable.value.navigationModule
        if (canonicalModuleLabel(visibleScreen) == selectedModule) {
            mutable.value = mutable.value.copy(loadedScreens = mutable.value.loadedScreens + visibleScreen)
        }
    }

    /** Appearance/timezone is optional to a workspace screen; fetch it without holding up tab content. */
    private fun loadSettingsInBackgroundIfMissing() {
        val accountId = mutable.value.accountId ?: return
        if (mutable.value.settings != null) return
        val generation = accountGeneration
        if (settingsLoadInFlightGeneration == generation) return
        settingsLoadInFlightGeneration = generation
        val revision = settingsRevision
        viewModelScope.launch {
            try {
                val saved = measuredAuthStage("appearance_settings_response_parse") { repository.settings() }
                if (canApplyRemoteSettings(revision, settingsRevision, accountId, mutable.value.accountId) &&
                    generation == accountGeneration) {
                    applySettingsSnapshot(saved, revision, accountId, generation)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (canApplyRemoteSettings(revision, settingsRevision, accountId, mutable.value.accountId) &&
                    generation == accountGeneration) {
                    mutable.value = mutable.value.copy(error = "Signed in, but appearance settings could not be loaded. Retry to sync settings.")
                }
            } finally {
                if (settingsLoadInFlightGeneration == generation) settingsLoadInFlightGeneration = null
            }
        }
    }

    /** Applies the account timezone and invalidates cached screens anchored to the prior account date. */
    private fun applySettingsSnapshot(saved: SettingsDto, revision: Int, accountId: Long?, generation: Int) {
        if (!canApplyRemoteSettings(revision, settingsRevision, accountId, mutable.value.accountId) ||
            generation != accountGeneration) return

        val before = mutable.value
        val plan = accountTimezoneRefreshPlan(before, saved.timezone)
        var updated = before.copy(
            settings = saved,
            timezone = saved.timezone,
            plannerDate = plan.plannerDate,
            calendarDate = plan.calendarDate
        )
        if ("Today" in plan.screensToReload) {
            updated = updated.copy(loadedScreens = updated.loadedScreens - "Today")
        }
        if ("Planner" in plan.screensToReload) {
            updated = updated.copy(
                loadedScreens = updated.loadedScreens - "Planner",
                plannerLoadedDate = null,
                planner = emptyList(),
                accountability = emptyList(),
                plannerSuggestions = emptyList()
            )
        }
        if ("Calendar" in plan.screensToReload) {
            updated = updated.copy(
                loadedScreens = updated.loadedScreens - "Calendar",
                calendarLoadedMonth = null,
                calendarPlanner = emptyList(),
                calendarAccountability = emptyList()
            )
        }
        mutable.value = updated

        val activeScreen = before.navigationModule
        if (activeScreen in plan.screensToReload) {
            viewModelScope.launch {
                if (generation != accountGeneration || accountId != mutable.value.accountId) return@launch
                work {
                    when (activeScreen) {
                        "Today" -> load("Today")
                        "Planner" -> loadPlannerWindow(plan.plannerDate, "DAY")
                        "Calendar" -> load("Planner", "CALENDAR", plan.calendarDate)
                    }
                }
            }
        }
    }

    /** Monday of the week that contains the current calendar selection, as an ISO date. */
    private fun weeklyWeekStart(): String {
        val selected = runCatching { LocalDate.parse(mutable.value.calendarDate) }.getOrNull()
            ?: LocalDate.now(zoneId())
        return selected.with(java.time.DayOfWeek.MONDAY).toString()
    }

    /** Year-month key for the calendar selection, as the backend expects it. */
    private fun calendarMonthKey(): String {
        val selected = runCatching { LocalDate.parse(mutable.value.calendarDate) }.getOrNull()
            ?: LocalDate.now(zoneId())
        return java.time.YearMonth.from(selected).toString()
    }

    private fun zoneId(): java.time.ZoneId = runCatching { java.time.ZoneId.of(mutable.value.timezone ?: "Asia/Dhaka") }
        .getOrDefault(java.time.ZoneId.of("Asia/Dhaka"))

    private suspend fun loadNotificationPage(page: Int) {
        val unread = when (mutable.value.notificationReadFilter) { "UNREAD" -> true; "READ" -> false; else -> null }
        val type = mutable.value.notificationTypeFilter.takeIf { it != "ALL" }
        val result = repository.notificationCenter(page, unread, type)
        mutable.value = mutable.value.copy(notifications = result.items, notificationPage = result.page,
            notificationTotalPages = result.totalPages, notificationUnread = result.unread)
    }
    private suspend fun loadPlannerWindow(date: String, mode: String) {
        val request = plannerRequests.begin()
        val current = mutable.value
        if (current.plannerDate != date) {
            mutable.value = current.copy(plannerDate = date, plannerLoadedDate = null,
                planner = emptyList(), accountability = emptyList(), plannerSuggestions = emptyList())
        }
        try {
            val range = plannerDateRange(LocalDate.parse(date), "DAY")
            val canViewRoutines = mutable.value.moduleAccess["HABITS"]?.view == true
            val canCreatePlanner = mutable.value.moduleAccess["PLANNER"]?.create == true
            val canViewPlanner = mutable.value.moduleAccess["PLANNER"]?.view == true
            val loaded = coroutineScope {
                val rowsDeferred = async { repository.plannerRange(range.from.toString(), range.to.toString()) }
                val accountabilityDeferred = async {
                    if (canViewPlanner) repository.accountability(range.from.toString(), range.to.toString()) else emptyList()
                }
                val routinesDeferred = async {
                    when { !canViewRoutines -> emptyList(); mutable.value.routinesLoaded -> mutable.value.routines; else -> repository.routines() }
                }
                val ownersDeferred = async {
                    if (canCreatePlanner && !mutable.value.plannerOwnersLoaded) repository.plannerOwners() else mutable.value.plannerOwners
                }
                val suggestionsDeferred = async {
                    if (canViewPlanner) repository.plannerSuggestions(date) else emptyList()
                }
                PlannerWindowData(
                    rowsDeferred.await(), accountabilityDeferred.await(), routinesDeferred.await(),
                    ownersDeferred.await(), suggestionsDeferred.await()
                )
            }
            val rows = loaded.rows
            val accountability = loaded.accountability
            val routines = loaded.routines
            val owners = loaded.owners
            val suggestions = loaded.suggestions
            if (!plannerRequests.isCurrent(request)) return
            mutable.value = mutable.value.copy(plannerDate = date, plannerLoadedDate = date, plannerMode = "DAY", planner = rows, accountability = accountability, routines = routines, routinesLoaded = canViewRoutines, plannerOwners = owners, plannerOwnersLoaded = canCreatePlanner, plannerSuggestions = suggestions)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (plannerRequests.isCurrent(request)) throw failure
        }
    }
    private suspend fun loadCalendarWindow(date: String) {
        val request = calendarRequests.begin()
        val selected = runCatching { LocalDate.parse(date) }.getOrElse { accountToday(mutable.value.timezone) }
        val month = java.time.YearMonth.from(selected).toString()
        val current = mutable.value
        if (current.calendarLoadedMonth != month) {
            mutable.value = current.copy(calendarDate = selected.toString(), calendarLoadedMonth = null,
                calendarPlanner = emptyList(), calendarAccountability = emptyList())
        } else {
            mutable.value = current.copy(calendarDate = selected.toString())
        }
        try {
            val range = plannerDateRange(selected, "MONTH")
            val rows = repository.plannerRange(range.from.toString(), range.to.toString())
            val accountability = if (mutable.value.moduleAccess["PLANNER"]?.view == true) repository.accountability(range.from.toString(), range.to.toString()) else emptyList()
            val canViewRoutines = mutable.value.moduleAccess["HABITS"]?.view == true
            val routines = when { !canViewRoutines -> emptyList(); mutable.value.routinesLoaded -> mutable.value.routines; else -> repository.routines() }
            val canCreatePlanner = mutable.value.moduleAccess["PLANNER"]?.create == true
            val owners = if (canCreatePlanner && !mutable.value.plannerOwnersLoaded) repository.plannerOwners() else mutable.value.plannerOwners
            if (!calendarRequests.isCurrent(request)) return
            val selectedNow = runCatching { LocalDate.parse(mutable.value.calendarDate) }.getOrDefault(selected)
            val displayDate = calendarSelectionAfterLoad(selected, selectedNow)
            mutable.value = mutable.value.copy(calendarDate = displayDate.toString(), calendarLoadedMonth = month, calendarPlanner = rows, calendarAccountability = accountability,
                routines = routines, routinesLoaded = canViewRoutines, plannerOwners = owners, plannerOwnersLoaded = canCreatePlanner)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (calendarRequests.isCurrent(request)) throw failure
        }
    }
    private suspend fun refreshPlannerViews(preferredPlannerDate: String? = null) {
        val current = mutable.value
        val refreshPlanner = "Planner" in current.loadedScreens || current.navigationModule == "Planner"
        val refreshCalendar = "Calendar" in current.loadedScreens || current.navigationModule == "Calendar"
        if (refreshPlanner) loadPlannerWindow(preferredPlannerDate ?: current.plannerDate, "DAY")
        if (refreshCalendar) {
            loadCalendarWindow(current.calendarDate)
            // Calendar screen renders calendarMonth; without this reload a
            // newly added event stays invisible until the app restarts.
            mutable.value = mutable.value.copy(calendarMonth = repository.calendar(calendarMonthKey()))
        }
    }
    // ---- journal ---------------------------------------------------------------
    fun createJournalEntry(date: String, title: String, content: String, mood: String?, hidden: Boolean) = work {
        repository.createJournalEntry(JournalCreate(date, title, content, mood, hidden))
        mutable.value = mutable.value.copy(journalEntries = repository.journal())
        notify("Journal entry saved", ToastTone.Success)
    }
    fun updateJournalEntry(id: Long, date: String, title: String, content: String, mood: String?) = work {
        repository.updateJournalEntry(id, JournalUpdate(date, title, content, mood))
        mutable.value = mutable.value.copy(journalEntries = repository.journal())
        notify("Journal entry updated", ToastTone.Success)
    }
    fun setJournalVisibility(id: Long, hidden: Boolean) = work {
        repository.setJournalVisibility(id, hidden)
        mutable.value = mutable.value.copy(journalEntries = repository.journal())
        notify(if (hidden) "Entry hidden from members" else "Entry shared with members", ToastTone.Info)
    }
    fun deleteJournalEntry(id: Long) = work {
        repository.deleteJournalEntry(id)
        mutable.value = mutable.value.copy(journalEntries = repository.journal())
        notify("Journal entry deleted", ToastTone.Info)
    }

    // ---- knowledge -------------------------------------------------------------
    fun searchKnowledge(query: String) = work {
        mutable.value = mutable.value.copy(knowledgeQuery = query)
        mutable.value = mutable.value.copy(knowledgeItems = repository.knowledge(query))
    }
    fun createKnowledgeItem(value: KnowledgeCreate) = work {
        repository.createKnowledgeItem(value)
        mutable.value = mutable.value.copy(knowledgeItems = repository.knowledge(mutable.value.knowledgeQuery))
        notify("Note added to the library", ToastTone.Success)
    }
    fun updateKnowledgeItem(id: Long, value: KnowledgeCreate) = work {
        repository.updateKnowledgeItem(id, value)
        mutable.value = mutable.value.copy(knowledgeItems = repository.knowledge(mutable.value.knowledgeQuery))
        notify("Note updated", ToastTone.Success)
    }
    fun deleteKnowledgeItem(id: Long) = work {
        repository.deleteKnowledgeItem(id)
        mutable.value = mutable.value.copy(knowledgeItems = repository.knowledge(mutable.value.knowledgeQuery))
        notify("Note deleted", ToastTone.Info)
    }

    // ---- time tracking --------------------------------------------------------
    fun startTimer(taskId: Long?, notes: String?) = work {
        repository.startTimer(taskId, notes)
        mutable.value = mutable.value.copy(timeTracker = repository.timeTracker())
        notify("Timer started", ToastTone.Success)
    }
    fun stopTimer() = work {
        repository.stopTimer()
        mutable.value = mutable.value.copy(timeTracker = repository.timeTracker())
        notify("Timer stopped and recorded", ToastTone.Success)
    }

    // ---- quick capture --------------------------------------------------------
    fun createQuickCapture(type: String, title: String, details: String?) = work {
        repository.createQuickCapture(QuickCaptureCreate(type, title, details))
        mutable.value = mutable.value.copy(captures = repository.quickCaptures())
        notify("Idea captured", ToastTone.Success)
    }
    fun convertQuickCapture(id: Long, target: String) = work {
        repository.convertQuickCapture(id, target)
        mutable.value = mutable.value.copy(captures = repository.quickCaptures())
        notify("Moved into $target", ToastTone.Success)
    }

    // ---- weekly plan ----------------------------------------------------------
    fun saveWeeklyPlan(value: WeeklyPlanSave) = work {
        repository.saveWeeklyPlan(value)
        mutable.value = mutable.value.copy(weeklyPlan = repository.weeklyPlan(value.weekStart, mutable.value.weeklyOwnerId))
        notify("Weekly plan saved", ToastTone.Success)
    }
    fun allocateWeeklyTask(weekStart: String, taskId: Long, plannedDay: String) = work {
        repository.allocateWeeklyTask(WeeklyAllocationWrite(weekStart, taskId, plannedDay))
        mutable.value = mutable.value.copy(weeklyPlan = repository.weeklyPlan(weekStart, mutable.value.weeklyOwnerId))
        notify("Task allocated", ToastTone.Success)
    }
    fun selectWeeklyOwner(ownerId: Long?) = work {
        mutable.value = mutable.value.copy(weeklyOwnerId = ownerId)
        mutable.value = mutable.value.copy(weeklyPlan = repository.weeklyPlan(weeklyWeekStart(), ownerId))
    }

    // ---- learning paths -------------------------------------------------------
    fun createLearningPath(value: LearningPathCreate) = work {
        repository.createLearningPath(value)
        mutable.value = mutable.value.copy(learningPaths = repository.learningPaths())
        notify("Learning path created", ToastTone.Success)
    }
    fun addLearningTopic(pathId: Long, title: String) = work {
        repository.addLearningTopic(pathId, title)
        mutable.value = mutable.value.copy(learningPaths = repository.learningPaths())
        notify("Topic added", ToastTone.Success)
    }
    fun updateLearningTopic(pathId: Long, topicId: Long, value: LearningTopicUpdate) = work {
        repository.updateLearningTopic(pathId, topicId, value)
        mutable.value = mutable.value.copy(learningPaths = repository.learningPaths())
    }
    fun setLearningPathStatus(pathId: Long, status: String) = work {
        repository.setLearningPathStatus(pathId, status)
        mutable.value = mutable.value.copy(learningPaths = repository.learningPaths())
    }
    fun deleteLearningPath(pathId: Long) = work {
        repository.deleteLearningPath(pathId)
        mutable.value = mutable.value.copy(learningPaths = repository.learningPaths())
    }

    // ---- achievements / challenges --------------------------------------------
    fun createChallenge(value: ChallengeCreate) = work {
        repository.createChallenge(value)
        mutable.value = mutable.value.copy(challenges = repository.challenges())
        notify("Challenge created", ToastTone.Success)
    }
    fun joinChallenge(id: Long) = work {
        repository.joinChallenge(id)
        mutable.value = mutable.value.copy(challenges = repository.challenges())
        notify("You joined the challenge", ToastTone.Success)
    }
    fun updateChallengeProgress(id: Long, progress: Int) = work {
        repository.updateChallengeProgress(id, progress)
        mutable.value = mutable.value.copy(challenges = repository.challenges())
        notify("Progress updated", ToastTone.Success)
    }
    fun deleteChallenge(id: Long) = work {
        repository.deleteChallenge(id)
        mutable.value = mutable.value.copy(challenges = repository.challenges())
        notify("Challenge deleted", ToastTone.Info)
    }

    // ---- study notebook -------------------------------------------------------
    fun createStudyNotebook(title: String) = work {
        repository.createStudyNotebook(title)
        mutable.value = mutable.value.copy(studyNotebooks = repository.studyNotebooks())
        notify("Notebook created", ToastTone.Success)
    }
    fun openNotebook(notebookId: String) = work {
        mutable.value = mutable.value.copy(selectedNotebookId = notebookId)
        mutable.value = mutable.value.copy(studyPages = repository.studyPages(notebookId))
    }
    fun createStudyPage(notebookId: String, date: String) = work {
        repository.createStudyPage(notebookId, date, zoneId().id)
        mutable.value = mutable.value.copy(studyPages = repository.studyPages(notebookId))
        notify("Page added", ToastTone.Success)
    }
    fun addStudyTopic(pageId: String, revision: Long, title: String, notes: String?) = work {
        repository.addStudyTopic(pageId, revision, title, notes)
        mutable.value = mutable.value.copy(studyPages = repository.studyPages(mutable.value.selectedNotebookId ?: return@work))
    }
    fun transitionStudyTopic(pageId: String, topicId: String, revision: Long, action: String) = work {
        repository.transitionStudyTopic(pageId, topicId, revision, java.util.UUID.randomUUID().toString(), action)
        mutable.value = mutable.value.copy(studyPages = repository.studyPages(mutable.value.selectedNotebookId ?: return@work))
    }

    private fun work(block: suspend () -> Unit) = viewModelScope.launch {
        if (!mutable.value.loading || mutable.value.error != null) {
            mutable.value = mutable.value.copy(loading = true, error = null)
        }
        try { block() } catch (cancelled: CancellationException) { throw cancelled } catch (e: Exception) {
            if (e is InvalidSessionException) mutable.value = AppState(error = "Your session expired. Please sign in again.", deviceAppearance = tokens.readDeviceAppearance() ?: mutable.value.deviceAppearance)
            else {
                val message = requestErrorMessage(e)
                mutable.value = mutable.value.copy(error = message, toast = ToastMessage(toastSequence++, message, ToastTone.Error))
            }
        } finally {
            if (mutable.value.loading) mutable.value = mutable.value.copy(loading = false)
        }
    }

    private fun invalidateAccountSettings() {
        accountGeneration++
        settingsRevision++
        pendingScreenLoads.clear()
        mutable.value = mutable.value.copy(loadedScreens = emptySet())
        // Device appearance is intentionally retained across account sessions.
    }

    private var toastSequence = 0L

    private companion object { const val AUTH_LOG_TAG = "TandemAuth" }
}

class AppViewModelFactory(
    private val repository: WorkspaceRepository,
    private val tokens: SessionTokenStore,
    private val onItemReopened: (String, String?) -> Unit = { _, _ -> }
) : androidx.lifecycle.ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(repository, tokens, onItemReopened) as T
}
