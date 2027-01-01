package com.tandem.mobile.data

import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import com.google.android.gms.tasks.Tasks
import com.google.firebase.messaging.FirebaseMessaging
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.UUID

class WorkspaceRepository(private val api: TandemApi, private val vault: SessionTokenStore, private val cache: AccountCache, private val pendingOperations: PendingOperations = PendingOperations(), private val onSessionEnded: () -> Unit = {}, private val pendingLogoutStore: PendingLogoutTokenStore? = vault as? PendingLogoutTokenStore, private val schedulePendingLogout: () -> Unit = {}) {
    private val gson = Gson()

    /**
     * True only while the account captured at request start is still the
     * signed-in account. Every cache merge/purge below is gated on this so
     * an account switch (or logout) mid-request discards the write instead
     * of merging the previous account's shared data under the new account
     * or resurrecting rows a logout purge removed.
     */
    private fun cacheWriteAllowed(capturedAccountId: Long?): Boolean =
        sameAccount(capturedAccountId, vault.read()?.accountId)

    /**
     * Runs one user action under a stable operation id: retries of the same
     * action (timeout, lost response, re-tap, 401-refresh resend) reuse the
     * id so the server replays the original result instead of writing twice.
     * The entry is cleared only when the outcome is definite; see
     * [PendingOperations]. Writes the server deliberately does not dedupe
     * (invitation creation, password reset/change, location/screen-time
     * telemetry) keep a fresh id per call.
     */
    private suspend fun <T> idempotent(key: String, block: suspend (String) -> T): T =
        idempotentAt(key) { operationId, _ -> block(operationId) }

    private suspend fun <T> idempotentAt(key: String, block: suspend (String, Long) -> T): T {
        val fullKey = "${vault.read()?.accountId ?: 0L}:$key"
        val entry = pendingOperations.begin(fullKey)
        try {
            val result = block(entry.operationId, entry.startedAtMillis)
            val ambiguous = result is retrofit2.Response<*> && !result.isSuccessful &&
                (result.code() == 409 || result.code() >= 500)
            if (!ambiguous) pendingOperations.finish(fullKey, entry)
            return result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: retrofit2.HttpException) {
            if (failure.code() != 409 && failure.code() < 500) pendingOperations.finish(fullKey, entry)
            throw failure
        } catch (failure: ApiCallException) {
            if (failure.code != 409 && failure.code < 500) pendingOperations.finish(fullKey, entry)
            throw failure
        }
        // IOException and anything else: the write may have committed, so the
        // pending id is kept for the retry.
    }
    suspend fun login(email: String, password: String): TokenResponse {
        val span = AuthDiagnostics.start("login_response_parse")
        val tokens = try {
            api.login(LoginRequest(email.trim(), password, android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android device"))
                .also { AuthDiagnostics.complete(span) }
        } catch (failure: Throwable) {
            AuthDiagnostics.fail(span, failure)
            throw failure
        }
        AuthDiagnostics.event("authentication_response", "token_obtained")
        require(tokens.accessToken.isNotBlank() && tokens.refreshToken.isNotBlank() && tokens.user.id > 0L) {
            "Authentication response did not contain a usable session."
        }
        AuthDiagnostics.event("login_profile", "profile_received_with_login_response")
        val storage = AuthDiagnostics.start("token_persistence")
        try {
            vault.write(tokens)
            AuthDiagnostics.complete(storage)
            AuthDiagnostics.event("token_persistence", "session_persisted")
        } catch (failure: Throwable) {
            AuthDiagnostics.fail(storage, failure)
            throw failure
        }
        return tokens
    }
    suspend fun register(email: String, displayName: String, password: String, invitationCode: String) {
        val response = api.register(RegisterRequest(email.trim(), displayName.trim(), password, invitationCode.trim()))
        if (!response.isSuccessful) {
            val message = runCatching {
                response.errorBody()?.string()?.let { gson.fromJson(it, ApiError::class.java)?.message }
            }.getOrNull()
            throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "Unable to register with these details.")
        }
    }
    suspend fun logout() {
        val saved = vault.read()
        val pendingId = saved?.let { pendingLogoutStore?.queueLogout(it) }
        if (pendingId != null) runCatching { schedulePendingLogout() }
        if (saved != null) {
            // Best-effort server-side token revocation while the authenticated session still exists.
            // Logout remains bounded and local credentials are always removed even if FCM/network is unavailable.
            try {
                withTimeout(5_000) {
                    val token = withContext(Dispatchers.IO) {
                        Tasks.await(FirebaseMessaging.getInstance().token, 4, TimeUnit.SECONDS)
                    }
                    api.removeDeviceToken(PushTokenRequest(token))
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { }
        }
        try {
            val response = api.logout(LogoutRequest(saved?.refreshToken.orEmpty()))
            if (response.isSuccessful) {
                if (pendingId != null) pendingLogoutStore?.completeLogout(pendingId)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { }
        saved?.accountId?.let { cache.clearAccount(it) }
        // Cancel alarms/notifications/sounds and delete stored reminders so
        // nothing of this account surfaces after logout.
        runCatching { onSessionEnded() }
        vault.clear()
    }
    suspend fun me(): ApiUser = api.me()
    suspend fun dashboard(): OverviewDto {
        // Capture the account before the network call, never after it:
        // reading it afterwards merged the previous account's shared rows
        // under whichever account signed in while the request ran.
        val account = vault.read()?.accountId
        return api.dashboard().also { result ->
            if (account != null && cacheWriteAllowed(account)) {
                // Dashboard lists are partial, so own rows are retained, but
                // other members' rows are replaced exactly: a member whose
                // sharing was revoked or who paused consent is absent here
                // and their cached rows are purged, not merged over.
                cache.refreshModule(account, CACHE_TASKS, result.priorities, { it.ownerId }, { it.id })
                cache.refreshModule(account, CACHE_PLANNER, result.schedule, { it.ownerId }, { "${it.date}:${it.id}" })
                cache.refreshModule(account, CACHE_HABITS, result.habits, { it.ownerId }, { it.id })
            }
        }
    }
    suspend fun tasks(query: String = "", status: String? = null, page: Int = 0): PageDto<TaskDto> = withContext(Dispatchers.IO) {
        val account = vault.read()?.accountId ?: throw IllegalStateException("Sign in again to continue.")
        offlineFallback(
            remote = {
                api.tasks(query, status, page.coerceAtLeast(0)).also { result ->
                    if (cacheWriteAllowed(account)) {
                        if (page <= 0 && result.items.size.toLong() == result.totalElements) {
                            // Complete result: own rows outside the query
                            // scope are retained, own rows in scope and all
                            // other members' rows are replaced exactly.
                            cache.refreshModule(account, CACHE_TASKS, result.items, { it.ownerId }, { it.id }) { record ->
                                !taskMatches(gson.fromJson(record.payload, TaskDto::class.java), query, status)
                            }
                        } else {
                            // Partial page: own rows merge, other members'
                            // rows are replaced exactly so a revoked or
                            // deleted shared task cannot survive in cache.
                            cache.refreshModule(account, CACHE_TASKS, result.items, { it.ownerId }, { it.id })
                        }
                    }
                }
            },
            cached = {
                if (!cacheWriteAllowed(account)) throw IllegalStateException("Sign in again to continue.")
                val rows = cache.read(account, CACHE_TASKS).map { gson.fromJson(it.payload, TaskDto::class.java) }
                offlineTaskPage(rows, query, status, page)
            },
        )
    }
    suspend fun planner(date: String): List<PlannerDto> {
        val account = vault.read()?.accountId
        return offlineFallback(
            remote = {
                api.planner(date).also { rows ->
                    if (account != null && cacheWriteAllowed(account)) {
                        // Own rows on other dates are retained; other
                        // members' rows on every date are replaced exactly,
                        // so a scoped refresh cannot leave a revoked
                        // member's other-date blocks in cache.
                        cache.refreshModule(account, CACHE_PLANNER, rows, { it.ownerId }, { "${it.date}:${it.id}" }) {
                            gson.fromJson(it.payload, PlannerDto::class.java).date != date
                        }
                    }
                }
            },
            cached = {
                if (account == null || !cacheWriteAllowed(account)) throw IllegalStateException("Sign in again to continue.")
                plannerForDate(cache.read(account, CACHE_PLANNER).map { gson.fromJson(it.payload, PlannerDto::class.java) }, date)
            },
        )
    }
    // Alarm reconciliation requires a complete live snapshot. Cached reads
    // may be partial and must never authorize cancellation of local alarms.
    suspend fun tasksForReminderSync(page: Int): PageDto<TaskDto> =
        api.tasks("", null, page.coerceAtLeast(0))

    suspend fun plannerRangeForReminderSync(from: String, to: String): List<PlannerDto> =
        api.plannerRange(from, to)

    suspend fun plannerRange(from: String, to: String): List<PlannerDto> {
        val account = vault.read()?.accountId
        return offlineFallback(
            remote = {
                api.plannerRange(from, to).also { rows ->
                    if (account != null && cacheWriteAllowed(account)) {
                        cache.refreshModule(account, CACHE_PLANNER, rows, { it.ownerId }, { "${it.date}:${it.id}" }) {
                            gson.fromJson(it.payload, PlannerDto::class.java).date !in from..to
                        }
                    }
                }
            },
            cached = {
                if (account == null || !cacheWriteAllowed(account)) throw IllegalStateException("Sign in again to continue.")
                plannerForRange(cache.read(account, CACHE_PLANNER).map { gson.fromJson(it.payload, PlannerDto::class.java) }, from, to)
            },
        )
    }
    suspend fun accountability(from: String, to: String): List<AccountabilityDto> = api.accountability(from, to)
    suspend fun accountabilityEvents(id: String): List<AccountabilityEventDto> = api.accountabilityEvents(id)
    suspend fun respondAccountability(id: String, outcome: String) =
        idempotent("respondAccountability:$id:$outcome") { op -> api.accountabilityResponse(op, id, AccountabilityResponse(outcome)) }
    suspend fun cancelAccountability(id: String) =
        idempotent("cancelAccountability:$id") { op -> api.accountabilityCancel(op, id) }
    suspend fun plannerOwners(): List<PlannerOwnerOption> = api.plannerOwners()
    suspend fun plannerSuggestions(date: String): List<PlannerSuggestionDto> = api.plannerSuggestions(date)
    suspend fun habits(): List<HabitDto> {
        val account = vault.read()?.accountId
        return offlineFallback(
            remote = {
                api.habits().also { rows ->
                    if (account != null && cacheWriteAllowed(account)) {
                        // Habits is an unscoped authoritative list: replace
                        // own and other members' rows exactly.
                        cache.refreshModule(account, CACHE_HABITS, rows, { r -> r.ownerId }, { r -> r.id }) { false }
                    }
                }
            },
            cached = {
                if (account == null || !cacheWriteAllowed(account)) throw IllegalStateException("Sign in again to continue.")
                cache.read(account, CACHE_HABITS).map { gson.fromJson(it.payload, HabitDto::class.java) }.distinctBy { it.id }
            },
        )
    }
    suspend fun habitOwners(): List<PlannerOwnerOption> = api.habitOwners()
    suspend fun routines(): List<RoutineDto> = api.routines()
    suspend fun apiFocus(): FocusSummary = api.focus()
    suspend fun createTask(request: TaskCreate) = idempotent("createTask:$request") { op -> api.createTask(op, request) }
    suspend fun updateTask(id: Long, request: TaskUpdate) = idempotent("updateTask:$id:$request") { op -> api.updateTask(op, id, request) }
    /** Reuses the durable notification operation ID on every retry. */
    suspend fun completeReminderTask(operationId: String, id: Long) =
        api.updateTaskStatus(operationId, id, StatusChange("COMPLETED"))
    suspend fun completeReminderPlanner(operationId: String, id: Long, date: String) =
        api.plannerStatus(operationId, id, date, StatusChange("COMPLETED"))
    suspend fun setTaskStatus(id: Long, status: String) = idempotent("setTaskStatus:$id:$status") { op -> api.updateTaskStatus(op, id, StatusChange(status)) }
    suspend fun removeTask(id: Long) = idempotent("removeTask:$id") { op -> api.deleteTask(op, id) }
    suspend fun goals(): List<GoalDto> = api.goals()
    suspend fun createGoal(request: GoalCreate) = idempotent("createGoal:$request") { op -> api.createGoal(op, request) }
    suspend fun updateGoalProgress(id: Long, value: Int) = idempotent("updateGoalProgress:$id:$value") { op -> api.updateGoalProgress(op, id, GoalProgress(value)) }
    suspend fun deleteGoal(id: Long) = idempotent("deleteGoal:$id") { op -> api.deleteGoal(op, id) }
    suspend fun createGoalMilestone(goalId: Long, request: GoalMilestoneWrite) = idempotent("createGoalMilestone:$goalId:$request") { op -> api.createGoalMilestone(op, goalId, request) }
    suspend fun updateGoalMilestone(id: Long, request: GoalMilestoneWrite) = idempotent("updateGoalMilestone:$id:$request") { op -> api.updateGoalMilestone(op, id, request) }
    suspend fun completeGoalMilestone(id: Long) = idempotent("completeGoalMilestone:$id") { op -> api.completeGoalMilestone(op, id) }
    suspend fun deleteGoalMilestone(id: Long) = idempotent("deleteGoalMilestone:$id") { op -> api.deleteGoalMilestone(op, id) }
    suspend fun createPlanner(request: PlannerCreate) = idempotent("createPlanner:$request") { op -> api.createPlanner(op, request) }
    suspend fun createPlannerForOwner(ownerId: Long, request: PlannerCreate) = idempotent("createPlannerForOwner:$ownerId:$request") { op -> api.createPlannerForOwner(op, ownerId, request) }
    suspend fun approvePlannerSuggestion(request: PlannerSuggestionApprove) = idempotent("approvePlannerSuggestion:$request") { op -> api.approvePlannerSuggestion(op, request) }
    suspend fun updatePlanner(id: Long, request: PlannerCreate) = idempotent("updatePlanner:$id:$request") { op -> api.updatePlanner(op, id, request) }
    suspend fun setPlannerStatus(id: Long, date: String, status: String) = idempotent("setPlannerStatus:$id:$date:$status") { op -> api.plannerStatus(op, id, date, StatusChange(status)) }
    suspend fun deletePlanner(id: Long) = idempotent("deletePlanner:$id") { op -> api.deletePlanner(op, id) }
    suspend fun createHabit(request: HabitCreate) = idempotent("createHabit:$request") { op -> api.createHabit(op, request) }
    suspend fun createHabitForOwner(ownerId: Long, request: HabitCreate) = idempotent("createHabitForOwner:$ownerId:$request") { op -> api.createHabitForOwner(op, ownerId, request) }
    suspend fun updateHabit(id: Long, request: HabitCreate) = idempotent("updateHabit:$id:$request") { op -> api.updateHabit(op, id, request) }
    suspend fun toggleHabit(id: Long, date: String) = idempotent("toggleHabit:$id:$date") { op -> api.completeHabit(op, id, HabitCompletion(date, null)) }
    suspend fun pauseHabit(id: Long, paused: Boolean) = idempotent("pauseHabit:$id:$paused") { op -> api.pauseHabit(op, id, paused) }
    suspend fun archiveHabit(id: Long, archived: Boolean) = idempotent("archiveHabit:$id:$archived") { op -> api.archiveHabit(op, id, archived) }
    suspend fun deleteHabit(id: Long) = idempotent("deleteHabit:$id") { op -> api.deleteHabit(op, id) }
    suspend fun createRoutine(request: RoutineWrite) = idempotent("createRoutine:$request") { op -> api.createRoutine(op, request) }
    suspend fun createRoutineForOwner(ownerId: Long, request: RoutineWrite) = idempotent("createRoutineForOwner:$ownerId:$request") { op -> api.createRoutineForOwner(op, ownerId, request) }
    suspend fun updateRoutine(id: Long, request: RoutineWrite) = idempotent("updateRoutine:$id:$request") { op -> api.updateRoutine(op, id, request) }
    suspend fun deleteRoutine(id: Long) = idempotent("deleteRoutine:$id") { op -> api.deleteRoutine(op, id) }
    suspend fun completeHabit(id: Long, date: String) = idempotent("completeHabit:$id:$date") { op -> api.completeHabit(op, id, HabitCompletion(date, null)) }
    suspend fun startFocus(request: FocusStart) = idempotent("startFocus:$request") { op -> api.startFocus(op, request) }
    suspend fun finishFocus(id: Long) = idempotent("finishFocus:$id") { op -> api.finishFocus(op, id) }
    suspend fun pauseFocus(id: Long) = idempotent("pauseFocus:$id") { op -> api.pauseFocus(op, id) }
    suspend fun resumeFocus(id: Long) = idempotent("resumeFocus:$id") { op -> api.resumeFocus(op, id) }
    suspend fun resetFocus(id: Long) = idempotent("resetFocus:$id") { op -> api.resetFocus(op, id) }
    suspend fun recordFocusInterruption(id: Long, value: FocusInterruptionCreate) = idempotent("recordFocusInterruption:$id:$value") { op -> api.recordFocusInterruption(op, id, value) }
    suspend fun insights(range: String = "last7", from: String? = null, to: String? = null) = api.insights(range, from, to)
    suspend fun notifications() = api.notifications()
    suspend fun notificationCenter(page: Int = 0, unread: Boolean? = null, type: String? = null) = api.notificationCenter(page, 20, unread, type)
    suspend fun markAllNotificationsRead() = idempotent("markAllNotificationsRead") { op -> api.readAllNotifications(op) }
    suspend fun markRead(id: Long) = idempotent("markRead:$id") { op -> api.readNotification(op, id) }
    suspend fun dismissNotification(id: Long) = idempotent("dismissNotification:$id") { op -> api.dismissNotification(op, id) }
    suspend fun snoozeNotification(id: Long, hours: Int = 1) =
        // The snooze target is derived from when the action started, so a
        // retry sends a byte-identical body under the same operation id.
        idempotentAt("snoozeNotification:$id:$hours") { op, startedAt ->
            api.snoozeNotification(op, id, SnoozeRequest(
                java.time.Instant.ofEpochMilli(startedAt).plusSeconds(hours.coerceIn(1, 720) * 3600L).toString()))
        }
    suspend fun registerPushToken(token: String) = api.registerDeviceToken(PushTokenRequest(token))
    suspend fun removePushToken(token: String) = api.removeDeviceToken(PushTokenRequest(token))
    suspend fun settings() = api.settings()
    suspend fun access() = api.access()
    suspend fun updateSettings(value: ProfileUpdate) = idempotent("updateSettings:$value") { op -> api.updateSettings(op, value) }
    suspend fun changePassword(value: PasswordChange) = requireSuccess(api.changePassword(UUID.randomUUID().toString(), value), "Password could not be changed.")
    suspend fun sessions() = api.sessions()
    suspend fun revokeSession(id: String) = api.revokeSession(id)
    suspend fun users() = api.adminUsers()
    suspend fun permissions(ownerId: Long, viewerId: Long) = api.permissions(ownerId, viewerId)
    suspend fun updatePermissions(value: PermissionUpdate) {
        val account = vault.read()?.accountId
        idempotent("updatePermissions:$value") { op -> requireSuccess(api.updatePermissions(op, value), "Access rules could not be saved.") }
        // Observable revocation: when this account is the viewer, modules no
        // longer viewable for that owner are purged from cache at once.
        if (account != null && value.viewerId == account && cacheWriteAllowed(account)) {
            val viewable = value.view.mapNotNull { sharedCacheModuleForType(it) }.toSet()
            cache.purgeOwner(account, value.ownerId, SHARED_CACHE_MODULES.filter { it !in viewable })
        }
    }
    suspend fun updateActive(id: Long, active: Boolean) {
        val account = vault.read()?.accountId
        idempotent("updateActive:$id:$active") { op -> requireSuccess(api.setUserActive(op, id, active), "Account status could not be changed.") }
        if (!active && account != null && cacheWriteAllowed(account)) {
            cache.purgeOwner(account, id, SHARED_CACHE_MODULES)
        }
    }
    suspend fun invitations() = api.invitations()
    suspend fun createInvitation(value: InvitationCreate) = api.createInvitation(UUID.randomUUID().toString(), value)
    suspend fun revokeInvitation(id: Long) = idempotent("revokeInvitation:$id") { op -> requireSuccess(api.revokeInvitation(op, id), "Invitation could not be revoked.") }
    suspend fun userFeatures(id: Long) = api.userFeatures(id)
    suspend fun updateUserFeatures(id: Long, features: List<String>) {
        val account = vault.read()?.accountId
        idempotent("updateUserFeatures:$id:$features") { op -> requireSuccess(api.updateUserFeatures(op, id, FeatureAccessUpdate(features)), "Module access could not be saved.") }
        // Losing module access on this account purges other members' cached
        // rows for that module; own rows are preserved.
        if (account != null && id == account && cacheWriteAllowed(account)) {
            val enabled = features.mapNotNull { sharedCacheModuleForType(it) }.toSet()
            cache.purgeCrossUser(account, SHARED_CACHE_MODULES.filter { it !in enabled })
        }
    }
    suspend fun resetUserPassword(id: Long, temporaryPassword: String?) = api.resetUserPassword(UUID.randomUUID().toString(), id, AdminPasswordReset(temporaryPassword))

    private fun requireSuccess(response: retrofit2.Response<Unit>, fallback: String) {
        if (!response.isSuccessful) {
            val message = runCatching {
                response.errorBody()?.string()?.let { gson.fromJson(it, ApiError::class.java)?.message }
            }.getOrNull()
            throw ApiCallException(response.code(), message?.takeIf { it.isNotBlank() } ?: fallback)
        }
    }

    // ---- journal ---------------------------------------------------------------
    suspend fun journal(): List<JournalEntryDto> = api.journal()
    suspend fun createJournalEntry(value: JournalCreate) = idempotent("createJournalEntry:$value") { op -> api.createJournalEntry(op, value) }
    suspend fun updateJournalEntry(id: Long, value: JournalUpdate) = idempotent("updateJournalEntry:$id:$value") { op -> api.updateJournalEntry(op, id, value) }
    suspend fun setJournalVisibility(id: Long, hidden: Boolean) = idempotent("setJournalVisibility:$id:$hidden") { op -> api.setJournalVisibility(op, id, JournalVisibility(hidden)) }
    suspend fun deleteJournalEntry(id: Long) = idempotent("deleteJournalEntry:$id") { op -> api.deleteJournalEntry(op, id) }

    // ---- knowledge -------------------------------------------------------------
    suspend fun knowledge(query: String = ""): List<KnowledgeItemDto> = api.knowledge(query)
    suspend fun createKnowledgeItem(value: KnowledgeCreate) = idempotent("createKnowledgeItem:$value") { op -> api.createKnowledgeItem(op, value) }
    suspend fun updateKnowledgeItem(id: Long, value: KnowledgeCreate) = idempotent("updateKnowledgeItem:$id:$value") { op -> api.updateKnowledgeItem(op, id, value) }
    suspend fun deleteKnowledgeItem(id: Long) = idempotent("deleteKnowledgeItem:$id") { op -> api.deleteKnowledgeItem(op, id) }

    // ---- time tracking --------------------------------------------------------
    suspend fun timeTracker(): TimeTrackerDto = api.timeTracker()
    suspend fun startTimer(taskId: Long? = null, notes: String? = null) = idempotent("startTimer:$taskId:$notes") { op -> api.startTimer(op, TimeStart(taskId, null, notes)) }
    suspend fun stopTimer() = idempotent("stopTimer") { op -> api.stopTimer(op) }

    // ---- quick capture --------------------------------------------------------
    suspend fun quickCaptures(): List<QuickCaptureItemDto> = api.quickCaptures()
    suspend fun createQuickCapture(value: QuickCaptureCreate) = idempotent("createQuickCapture:$value") { op -> api.createQuickCapture(op, value) }
    suspend fun convertQuickCapture(id: Long, target: String) = idempotent("convertQuickCapture:$id:$target") { op -> api.convertQuickCapture(op, id, QuickCaptureConvert(target)) }

    // ---- weekly plan ----------------------------------------------------------
    suspend fun weeklyPlan(week: String? = null, ownerId: Long? = null): WeeklyPlanDto = api.weeklyPlan(week, ownerId)
    suspend fun saveWeeklyPlan(value: WeeklyPlanSave) = idempotent("saveWeeklyPlan:$value") { op -> api.saveWeeklyPlan(op, value) }
    suspend fun allocateWeeklyTask(value: WeeklyAllocationWrite) = idempotent("allocateWeeklyTask:$value") { op -> api.allocateWeeklyTask(op, value) }

    // ---- learning paths -------------------------------------------------------
    suspend fun learningPaths(): List<LearningPathDto> = api.learningPaths()
    suspend fun createLearningPath(value: LearningPathCreate) = idempotent("createLearningPath:$value") { op -> api.createLearningPath(op, value) }
    suspend fun addLearningTopic(pathId: Long, title: String) = idempotent("addLearningTopic:$pathId:$title") { op -> api.addLearningTopic(op, pathId, LearningTopicCreate(title)) }
    suspend fun updateLearningTopic(pathId: Long, topicId: Long, value: LearningTopicUpdate) = idempotent("updateLearningTopic:$pathId:$topicId:$value") { op -> api.updateLearningTopic(op, pathId, topicId, value) }
    suspend fun setLearningPathStatus(pathId: Long, status: String) = idempotent("setLearningPathStatus:$pathId:$status") { op -> api.setLearningPathStatus(op, pathId, LearningPathStatus(status)) }
    suspend fun deleteLearningPath(pathId: Long) = idempotent("deleteLearningPath:$pathId") { op -> api.deleteLearningPath(op, pathId) }

    // ---- attachments ----------------------------------------------------------
    suspend fun taskAttachments(taskId: Long): List<AttachmentDto> = api.taskAttachments(taskId)
    suspend fun uploadAttachment(taskId: Long, fileName: String, mediaType: String, bytes: ByteArray): AttachmentDto {
        val body = bytes.toRequestBody(mediaType.toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("file", fileName, body)
        return api.uploadAttachment(taskId, part)
    }
    suspend fun deleteAttachment(id: Long) = idempotent("deleteAttachment:$id") { op -> api.deleteAttachment(op, id) }

    // ---- calendar -------------------------------------------------------------
    suspend fun calendar(month: String? = null, view: String = "month"): CalendarMonthDto = api.calendar(month, view)

    // ---- achievements ---------------------------------------------------------
    suspend fun achievements(): AchievementSummaryDto = api.achievements()

    // ---- challenges -----------------------------------------------------------
    suspend fun challenges(): List<ChallengeDto> = api.challenges()
    suspend fun createChallenge(value: ChallengeCreate) = idempotent("createChallenge:$value") { op -> api.createChallenge(op, value) }
    suspend fun joinChallenge(id: Long) = idempotent("joinChallenge:$id") { op -> api.joinChallenge(op, id) }
    suspend fun updateChallengeProgress(id: Long, progress: Int) = idempotent("updateChallengeProgress:$id:$progress") { op -> api.updateChallengeProgress(op, id, ChallengeProgress(progress.toString())) }
    suspend fun setChallengeHidden(id: Long, hidden: Boolean) = idempotent("setChallengeHidden:$id:$hidden") { op -> api.setChallengeHidden(op, id, hidden) }
    suspend fun deleteChallenge(id: Long) = idempotent("deleteChallenge:$id") { op -> api.deleteChallenge(op, id) }

    // ---- study notebook -------------------------------------------------------
    suspend fun studyNotebooks(): List<StudyNotebookDto> = api.studyNotebooks()
    suspend fun createStudyNotebook(title: String) = idempotent("createStudyNotebook:$title") { op -> api.createStudyNotebook(op, StudyNotebookTitleRequest(title)) }
    suspend fun studyPages(notebookId: String): List<StudyPageRevisionDto> = api.studyPages(notebookId)
    suspend fun createStudyPage(notebookId: String, date: String, zone: String) = idempotent("createStudyPage:$notebookId:$date:$zone") { op -> api.createStudyPage(op, notebookId, StudyCreatePageRequest(date, zone)) }
    suspend fun studyPlanner(date: String?): List<StudyPlannerCardDto> = api.studyPlanner(date)
    suspend fun addStudyTopic(pageId: String, revision: Long, title: String, notes: String?) =
        idempotent("addStudyTopic:$pageId:$revision:$title:$notes") { op ->
            api.addStudyTopic(op, pageId, StudyTopicDetailsRequest(revision, title, notes))
        }
    suspend fun editStudyTopic(pageId: String, topicId: String, revision: Long, title: String, notes: String?) =
        idempotent("editStudyTopic:$pageId:$topicId:$revision:$title:$notes") { op ->
            api.editStudyTopic(op, pageId, topicId, StudyTopicDetailsRequest(revision, title, notes))
        }
    // The caller-supplied operationId is superseded by the pending-operation
    // id, used for both the header and the body so retries dedupe on both.
    suspend fun transitionStudyTopic(pageId: String, topicId: String, revision: Long, operationId: String, action: String) =
        idempotent("transitionStudyTopic:$pageId:$topicId:$revision:$action") { op ->
            api.transitionStudyTopic(op, pageId, topicId, StudyTransitionRequest(revision, op, action))
        }

    // ---- sharing: live location + screen time (opt-in per member) ----------
    suspend fun sharingMe(): SharingMeDto {
        val account = vault.read()?.accountId
        return api.sharingMe().also { me ->
            // canView is the authoritative effectively-viewable list: a
            // member absent from it, or missing a type, has had visibility
            // revoked or consent paused/withdrawn, so their cached rows for
            // the missing modules are purged now instead of at TTL expiry.
            if (account != null && cacheWriteAllowed(account)) {
                val viewable = me.safeCanView()
                    .filter { it.userId != account }
                    .associate { person ->
                        person.userId to person.safeTypes()
                            .mapNotNull { sharedCacheModuleForType(it) }.toSet()
                    }
                cache.retainCrossOwners(account, SHARED_CACHE_MODULES, viewable)
            }
        }
    }
    suspend fun updateSharingConsent(locationEnabled: Boolean, screenTimeEnabled: Boolean): SharingConsentDto =
        idempotent("updateSharingConsent:$locationEnabled:$screenTimeEnabled") { op ->
            api.updateSharingConsent(op, SharingConsentRequest(locationEnabled, screenTimeEnabled))
        }
    suspend fun adminUserDataCounts(userId: Long): AdminDataCountsDto =
        api.adminUserDataCounts(userId)
    suspend fun adminDeleteUserData(userId: Long, category: String): AdminDataDeleteResultDto {
        val account = vault.read()?.accountId
        val result = idempotent("adminDeleteUserData:$userId:$category") { op -> api.adminDeleteUserData(op, userId, category) }
        purgeDeletedOwnerCache(account, userId, category)
        return result
    }
    suspend fun adminDeleteUserDataItem(userId: Long, category: String, itemId: String): AdminDataDeleteResultDto {
        val account = vault.read()?.accountId
        val result = idempotent("adminDeleteUserDataItem:$userId:$category:$itemId") { op ->
            api.adminDeleteUserDataItem(op, userId, category, itemId)
        }
        purgeDeletedOwnerCache(account, userId, category)
        return result
    }

    /** Deleted member data must not survive in this device's offline cache. */
    private suspend fun purgeDeletedOwnerCache(account: Long?, userId: Long, category: String) {
        if (account != null && cacheWriteAllowed(account)) {
            val module = sharedCacheModuleForType(category)
            cache.purgeOwner(account, userId, if (module != null) listOf(module) else SHARED_CACHE_MODULES)
        }
    }

    suspend fun sharingMembers(): List<SharingMemberDto> {
        val account = vault.read()?.accountId
        return api.sharingMembers().also { members ->
            // viewableTypes is what this account may read right now, after
            // grants, onboarding and consent: purge cached rows for every
            // member/module no longer viewable.
            if (account != null && cacheWriteAllowed(account)) {
                val viewable = members
                    .filter { !it.self && it.userId != account }
                    .associate { member ->
                        member.userId to member.safeViewableTypes()
                            .mapNotNull { sharedCacheModuleForType(it) }.toSet()
                    }
                cache.retainCrossOwners(account, SHARED_CACHE_MODULES, viewable)
            }
        }
    }
    suspend fun sharingMemberData(subjectId: Long, types: String? = null, date: String? = null, days: Int? = null): SharingMemberDataDto {
        val account = vault.read()?.accountId
        return api.sharingMemberData(subjectId, types, date, days).also { data ->
            if (account != null && cacheWriteAllowed(account)) {
                if (!data.blockedReason.isNullOrBlank()) {
                    cache.purgeOwner(account, subjectId, SHARED_CACHE_MODULES)
                } else {
                    val denied = data.safeDeniedTypes()
                        .mapNotNull { sharedCacheModuleForType(it) }
                    cache.purgeOwner(account, subjectId, denied)
                }
            }
        }
    }
    suspend fun sharingPermissions(): SharingPermissionsDto = api.sharingPermissions()
    suspend fun updateSharingPermission(viewerId: Long, subjectId: Long, type: String, allowed: Boolean): SharingPermissionDto {
        val account = vault.read()?.accountId
        val result = idempotent("updateSharingPermission:$viewerId:$subjectId:$type:$allowed") { op ->
            api.updateSharingPermission(op, SharingPermissionRequest(viewerId, subjectId, type, allowed))
        }
        // Revoking this account's own view of a subject purges that
        // subject's cached rows for the type immediately. Revoking another
        // viewer's grant does not change what this (admin) account may see.
        if (!allowed && account != null && viewerId == account && cacheWriteAllowed(account)) {
            sharedCacheModuleForType(type)?.let { module ->
                cache.purgeOwner(account, subjectId, listOf(module))
            }
        }
        return result
    }
    suspend fun uploadLocation(points: List<LocationPointRequest>): LocationAcceptedDto =
        api.uploadLocation(UUID.randomUUID().toString(), LocationUploadRequest(points))
    suspend fun liveLocations(): List<LiveLocationDto> = api.liveLocations()
    suspend fun locationHistory(subjectId: Long?, hours: Int): List<LiveLocationDto> =
        api.locationHistory(subjectId, hours)
    suspend fun uploadScreenTime(value: ScreenTimeUploadRequest): ScreenTimeDayDto =
        api.uploadScreenTime(UUID.randomUUID().toString(), value)
    suspend fun screenTime(subjectId: Long?, days: Int): List<ScreenTimeDayDto> =
        api.screenTime(subjectId, days)

    // ---- staged app updates -------------------------------------------------
    // Member check returns only the Master-Admin-approved build (or nothing);
    // admin routes are Master Admin only on the server.
    suspend fun appUpdateCheck(currentVersionCode: Long): MemberUpdateCheckDto =
        api.appUpdateCheck(currentVersionCode)
    suspend fun adminAppUpdateStatus(refresh: Boolean): AdminUpdateStatusDto =
        api.adminAppUpdate(refresh)
    suspend fun approveAppUpdate(versionCode: Long): AdminUpdateStatusDto =
        api.approveAppUpdate(AppUpdateVersionRequest(versionCode))
    suspend fun holdAppUpdate(versionCode: Long): AdminUpdateStatusDto =
        api.holdAppUpdate(AppUpdateVersionRequest(versionCode))

    // People / member selectors read only through the unified sharing
    // contract above (members + members/{id}/data): the server decides
    // viewable vs denied per category, so no per-module ownerId reads and
    // no client-side owner filtering are involved.
}

/** A definite HTTP error from the API, carrying its status for retry decisions. */
private class ApiCallException(val code: Int, message: String) : IllegalStateException(message)
