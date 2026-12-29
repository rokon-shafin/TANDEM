package com.tandem.mobile.data

import com.google.gson.Gson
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

/**
 * Local cache buckets for the offline store.
 *
 * <p>These are deliberately prefixed so they can never be mistaken for the server's access-matrix
 * feature ids (TASKS, PLANNER, HABITS), which use a different vocabulary entirely.
 */
private const val CACHE_TASKS = "cache:tasks"
private const val CACHE_PLANNER = "cache:planner"
private const val CACHE_HABITS = "cache:habits"

class WorkspaceRepository(private val api: TandemApi, private val vault: SessionTokenStore, private val cache: AccountCache) {
    private val gson = Gson()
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
        try { api.logout() } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch (_: Exception) { }
        saved?.accountId?.let { cache.clearAccount(it) }
        vault.clear()
    }
    suspend fun me(): ApiUser = api.me()
    suspend fun dashboard(): OverviewDto = api.dashboard().also { result ->
        val account = vault.read()?.accountId ?: return@also
        cache.replaceModule(account, CACHE_TASKS, result.priorities, { it.ownerId }, { it.id })
        cache.replaceModule(account, CACHE_PLANNER, result.schedule, { it.ownerId }, { it.id })
        cache.replaceModule(account, CACHE_HABITS, result.habits, { it.ownerId }, { it.id })
    }
    suspend fun tasks(query: String = "", status: String? = null, page: Int = 0): PageDto<TaskDto> = withContext(Dispatchers.IO) {
        val account = vault.read()?.accountId ?: throw IllegalStateException("Sign in again to continue.")
        runCatching { api.tasks(query, status, page).also { cache.replaceModule(account, CACHE_TASKS, it.items, { r -> r.ownerId }, { r -> r.id }) } }
            .getOrElse { failure ->
                if (failure !is IOException) throw failure
                val cached = cache.read(account, CACHE_TASKS).map { gson.fromJson(it.payload, TaskDto::class.java) }.filter { query.isBlank() || it.title.contains(query, true) || it.category.contains(query, true) }
                PageDto(cached, page, cached.size, cached.size.toLong(), if (cached.isEmpty()) 0 else 1)
            }
    }
    suspend fun planner(date: String): List<PlannerDto> = api.planner(date).also { rows -> vault.read()?.accountId?.let { account -> cache.replaceModule(account, CACHE_PLANNER, rows, { it.ownerId }, { it.id }) } }
    suspend fun plannerRange(from: String, to: String): List<PlannerDto> = api.plannerRange(from, to).also { rows -> vault.read()?.accountId?.let { account -> cache.replaceModule(account, CACHE_PLANNER, rows, { it.ownerId }, { "${it.id}:${it.date}" }) } }
    suspend fun accountability(from: String, to: String): List<AccountabilityDto> = api.accountability(from, to)
    suspend fun accountabilityEvents(id: String): List<AccountabilityEventDto> = api.accountabilityEvents(id)
    suspend fun respondAccountability(id: String, outcome: String) = api.accountabilityResponse(id, AccountabilityResponse(outcome))
    suspend fun cancelAccountability(id: String) = api.accountabilityCancel(id)
    suspend fun plannerOwners(): List<PlannerOwnerOption> = api.plannerOwners()
    suspend fun plannerSuggestions(date: String): List<PlannerSuggestionDto> = api.plannerSuggestions(date)
    suspend fun habits(): List<HabitDto> = api.habits().also { rows -> vault.read()?.accountId?.let { account -> cache.replaceModule(account, CACHE_HABITS, rows, { it.ownerId }, { it.id }) } }
    suspend fun habitOwners(): List<PlannerOwnerOption> = api.habitOwners()
    suspend fun routines(): List<RoutineDto> = api.routines()
    suspend fun apiFocus(): FocusSummary = api.focus()
    suspend fun createTask(request: TaskCreate) = api.createTask(UUID.randomUUID().toString(), request)
    suspend fun updateTask(id: Long, request: TaskUpdate) = api.updateTask(UUID.randomUUID().toString(), id, request)
    suspend fun setTaskStatus(id: Long, status: String) = api.updateTaskStatus(UUID.randomUUID().toString(), id, StatusChange(status))
    suspend fun removeTask(id: Long) = api.deleteTask(UUID.randomUUID().toString(), id)
    suspend fun goals(): List<GoalDto> = api.goals()
    suspend fun createGoal(request: GoalCreate) = api.createGoal(UUID.randomUUID().toString(), request)
    suspend fun updateGoalProgress(id: Long, value: Int) = api.updateGoalProgress(UUID.randomUUID().toString(), id, GoalProgress(value))
    suspend fun deleteGoal(id: Long) = api.deleteGoal(UUID.randomUUID().toString(), id)
    suspend fun createGoalMilestone(goalId: Long, request: GoalMilestoneWrite) = api.createGoalMilestone(UUID.randomUUID().toString(), goalId, request)
    suspend fun updateGoalMilestone(id: Long, request: GoalMilestoneWrite) = api.updateGoalMilestone(UUID.randomUUID().toString(), id, request)
    suspend fun completeGoalMilestone(id: Long) = api.completeGoalMilestone(UUID.randomUUID().toString(), id)
    suspend fun deleteGoalMilestone(id: Long) = api.deleteGoalMilestone(UUID.randomUUID().toString(), id)
    suspend fun createPlanner(request: PlannerCreate) = api.createPlanner(UUID.randomUUID().toString(), request)
    suspend fun createPlannerForOwner(ownerId: Long, request: PlannerCreate) = api.createPlannerForOwner(UUID.randomUUID().toString(), ownerId, request)
    suspend fun approvePlannerSuggestion(request: PlannerSuggestionApprove) = api.approvePlannerSuggestion(UUID.randomUUID().toString(), request)
    suspend fun updatePlanner(id: Long, request: PlannerCreate) = api.updatePlanner(UUID.randomUUID().toString(), id, request)
    suspend fun setPlannerStatus(id: Long, date: String, status: String) = api.plannerStatus(UUID.randomUUID().toString(), id, date, StatusChange(status))
    suspend fun deletePlanner(id: Long) = api.deletePlanner(UUID.randomUUID().toString(), id)
    suspend fun createHabit(request: HabitCreate) = api.createHabit(UUID.randomUUID().toString(), request)
    suspend fun createHabitForOwner(ownerId: Long, request: HabitCreate) = api.createHabitForOwner(UUID.randomUUID().toString(), ownerId, request)
    suspend fun updateHabit(id: Long, request: HabitCreate) = api.updateHabit(UUID.randomUUID().toString(), id, request)
    suspend fun toggleHabit(id: Long, date: String) = api.completeHabit(UUID.randomUUID().toString(), id, HabitCompletion(date, null))
    suspend fun pauseHabit(id: Long, paused: Boolean) = api.pauseHabit(UUID.randomUUID().toString(), id, paused)
    suspend fun archiveHabit(id: Long, archived: Boolean) = api.archiveHabit(UUID.randomUUID().toString(), id, archived)
    suspend fun deleteHabit(id: Long) = api.deleteHabit(UUID.randomUUID().toString(), id)
    suspend fun createRoutine(request: RoutineWrite) = api.createRoutine(UUID.randomUUID().toString(), request)
    suspend fun createRoutineForOwner(ownerId: Long, request: RoutineWrite) = api.createRoutineForOwner(UUID.randomUUID().toString(), ownerId, request)
    suspend fun updateRoutine(id: Long, request: RoutineWrite) = api.updateRoutine(UUID.randomUUID().toString(), id, request)
    suspend fun deleteRoutine(id: Long) = api.deleteRoutine(UUID.randomUUID().toString(), id)
    suspend fun completeHabit(id: Long, date: String) = api.completeHabit(UUID.randomUUID().toString(), id, HabitCompletion(date, null))
    suspend fun startFocus(request: FocusStart) = api.startFocus(UUID.randomUUID().toString(), request)
    suspend fun finishFocus(id: Long) = api.finishFocus(UUID.randomUUID().toString(), id)
    suspend fun pauseFocus(id: Long) = api.pauseFocus(UUID.randomUUID().toString(), id)
    suspend fun resumeFocus(id: Long) = api.resumeFocus(UUID.randomUUID().toString(), id)
    suspend fun resetFocus(id: Long) = api.resetFocus(UUID.randomUUID().toString(), id)
    suspend fun recordFocusInterruption(id: Long, value: FocusInterruptionCreate) = api.recordFocusInterruption(UUID.randomUUID().toString(), id, value)
    suspend fun insights(range: String = "last7", from: String? = null, to: String? = null) = api.insights(range, from, to)
    suspend fun notifications() = api.notifications()
    suspend fun notificationCenter(page: Int = 0, unread: Boolean? = null, type: String? = null) = api.notificationCenter(page, 20, unread, type)
    suspend fun markAllNotificationsRead() = api.readAllNotifications(UUID.randomUUID().toString())
    suspend fun markRead(id: Long) = api.readNotification(UUID.randomUUID().toString(), id)
    suspend fun dismissNotification(id: Long) = api.dismissNotification(UUID.randomUUID().toString(), id)
    suspend fun snoozeNotification(id: Long, hours: Int = 1) = api.snoozeNotification(UUID.randomUUID().toString(), id, SnoozeRequest(java.time.Instant.now().plusSeconds(hours.coerceIn(1, 720) * 3600L).toString()))
    suspend fun registerPushToken(token: String) = api.registerDeviceToken(PushTokenRequest(token))
    suspend fun settings() = api.settings()
    suspend fun access() = api.access()
    suspend fun updateSettings(value: ProfileUpdate) = api.updateSettings(UUID.randomUUID().toString(), value)
    suspend fun changePassword(value: PasswordChange) = requireSuccess(api.changePassword(UUID.randomUUID().toString(), value), "Password could not be changed.")
    suspend fun sessions() = api.sessions()
    suspend fun revokeSession(id: String) = api.revokeSession(id)
    suspend fun users() = api.adminUsers()
    suspend fun permissions(ownerId: Long, viewerId: Long) = api.permissions(ownerId, viewerId)
    suspend fun updatePermissions(value: PermissionUpdate) = requireSuccess(api.updatePermissions(UUID.randomUUID().toString(), value), "Access rules could not be saved.")
    suspend fun updateActive(id: Long, active: Boolean) = requireSuccess(api.setUserActive(UUID.randomUUID().toString(), id, active), "Account status could not be changed.")
    suspend fun invitations() = api.invitations()
    suspend fun createInvitation(value: InvitationCreate) = api.createInvitation(UUID.randomUUID().toString(), value)
    suspend fun revokeInvitation(id: Long) = requireSuccess(api.revokeInvitation(UUID.randomUUID().toString(), id), "Invitation could not be revoked.")
    suspend fun userFeatures(id: Long) = api.userFeatures(id)
    suspend fun updateUserFeatures(id: Long, features: List<String>) = requireSuccess(api.updateUserFeatures(UUID.randomUUID().toString(), id, FeatureAccessUpdate(features)), "Module access could not be saved.")
    suspend fun resetUserPassword(id: Long, temporaryPassword: String?) = api.resetUserPassword(UUID.randomUUID().toString(), id, AdminPasswordReset(temporaryPassword))

    private fun requireSuccess(response: retrofit2.Response<Unit>, fallback: String) {
        if (!response.isSuccessful) {
            val message = runCatching {
                response.errorBody()?.string()?.let { gson.fromJson(it, ApiError::class.java)?.message }
            }.getOrNull()
            throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: fallback)
        }
    }

    // ---- journal ---------------------------------------------------------------
    suspend fun journal(): List<JournalEntryDto> = api.journal()
    suspend fun createJournalEntry(value: JournalCreate) = api.createJournalEntry(UUID.randomUUID().toString(), value)
    suspend fun updateJournalEntry(id: Long, value: JournalUpdate) = api.updateJournalEntry(UUID.randomUUID().toString(), id, value)
    suspend fun setJournalVisibility(id: Long, hidden: Boolean) = api.setJournalVisibility(UUID.randomUUID().toString(), id, JournalVisibility(hidden))
    suspend fun deleteJournalEntry(id: Long) = api.deleteJournalEntry(UUID.randomUUID().toString(), id)

    // ---- knowledge -------------------------------------------------------------
    suspend fun knowledge(query: String = ""): List<KnowledgeItemDto> = api.knowledge(query)
    suspend fun createKnowledgeItem(value: KnowledgeCreate) = api.createKnowledgeItem(UUID.randomUUID().toString(), value)
    suspend fun updateKnowledgeItem(id: Long, value: KnowledgeCreate) = api.updateKnowledgeItem(UUID.randomUUID().toString(), id, value)
    suspend fun deleteKnowledgeItem(id: Long) = api.deleteKnowledgeItem(UUID.randomUUID().toString(), id)

    // ---- time tracking --------------------------------------------------------
    suspend fun timeTracker(): TimeTrackerDto = api.timeTracker()
    suspend fun startTimer(taskId: Long? = null, notes: String? = null) = api.startTimer(UUID.randomUUID().toString(), TimeStart(taskId, null, notes))
    suspend fun stopTimer() = api.stopTimer(UUID.randomUUID().toString())

    // ---- quick capture --------------------------------------------------------
    suspend fun quickCaptures(): List<QuickCaptureItemDto> = api.quickCaptures()
    suspend fun createQuickCapture(value: QuickCaptureCreate) = api.createQuickCapture(UUID.randomUUID().toString(), value)
    suspend fun convertQuickCapture(id: Long, target: String) = api.convertQuickCapture(UUID.randomUUID().toString(), id, QuickCaptureConvert(target))

    // ---- weekly plan ----------------------------------------------------------
    suspend fun weeklyPlan(week: String? = null, ownerId: Long? = null): WeeklyPlanDto = api.weeklyPlan(week, ownerId)
    suspend fun saveWeeklyPlan(value: WeeklyPlanSave) = api.saveWeeklyPlan(UUID.randomUUID().toString(), value)
    suspend fun allocateWeeklyTask(value: WeeklyAllocationWrite) = api.allocateWeeklyTask(UUID.randomUUID().toString(), value)

    // ---- learning paths -------------------------------------------------------
    suspend fun learningPaths(): List<LearningPathDto> = api.learningPaths()
    suspend fun createLearningPath(value: LearningPathCreate) = api.createLearningPath(UUID.randomUUID().toString(), value)
    suspend fun addLearningTopic(pathId: Long, title: String) = api.addLearningTopic(UUID.randomUUID().toString(), pathId, LearningTopicCreate(title))
    suspend fun updateLearningTopic(pathId: Long, topicId: Long, value: LearningTopicUpdate) = api.updateLearningTopic(UUID.randomUUID().toString(), pathId, topicId, value)
    suspend fun setLearningPathStatus(pathId: Long, status: String) = api.setLearningPathStatus(UUID.randomUUID().toString(), pathId, LearningPathStatus(status))
    suspend fun deleteLearningPath(pathId: Long) = api.deleteLearningPath(UUID.randomUUID().toString(), pathId)

    // ---- attachments ----------------------------------------------------------
    suspend fun taskAttachments(taskId: Long): List<AttachmentDto> = api.taskAttachments(taskId)
    suspend fun uploadAttachment(taskId: Long, fileName: String, mediaType: String, bytes: ByteArray): AttachmentDto {
        val body = bytes.toRequestBody(mediaType.toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("file", fileName, body)
        return api.uploadAttachment(taskId, part)
    }
    suspend fun deleteAttachment(id: Long) = api.deleteAttachment(UUID.randomUUID().toString(), id)

    // ---- calendar -------------------------------------------------------------
    suspend fun calendar(month: String? = null, view: String = "month"): CalendarMonthDto = api.calendar(month, view)

    // ---- achievements ---------------------------------------------------------
    suspend fun achievements(): AchievementSummaryDto = api.achievements()

    // ---- challenges -----------------------------------------------------------
    suspend fun challenges(): List<ChallengeDto> = api.challenges()
    suspend fun createChallenge(value: ChallengeCreate) = api.createChallenge(UUID.randomUUID().toString(), value)
    suspend fun joinChallenge(id: Long) = api.joinChallenge(UUID.randomUUID().toString(), id)
    suspend fun updateChallengeProgress(id: Long, progress: Int) = api.updateChallengeProgress(UUID.randomUUID().toString(), id, ChallengeProgress(progress.toString()))
    suspend fun setChallengeHidden(id: Long, hidden: Boolean) = api.setChallengeHidden(UUID.randomUUID().toString(), id, hidden)
    suspend fun deleteChallenge(id: Long) = api.deleteChallenge(UUID.randomUUID().toString(), id)

    // ---- study notebook -------------------------------------------------------
    suspend fun studyNotebooks(): List<StudyNotebookDto> = api.studyNotebooks()
    suspend fun createStudyNotebook(title: String) = api.createStudyNotebook(UUID.randomUUID().toString(), StudyNotebookTitleRequest(title))
    suspend fun studyPages(notebookId: String): List<StudyPageRevisionDto> = api.studyPages(notebookId)
    suspend fun createStudyPage(notebookId: String, date: String, zone: String) = api.createStudyPage(UUID.randomUUID().toString(), notebookId, StudyCreatePageRequest(date, zone))
    suspend fun studyPlanner(date: String?): List<StudyPlannerCardDto> = api.studyPlanner(date)
    suspend fun addStudyTopic(pageId: String, revision: Long, title: String, notes: String?) =
        api.addStudyTopic(UUID.randomUUID().toString(), pageId, StudyTopicDetailsRequest(revision, title, notes))
    suspend fun editStudyTopic(pageId: String, topicId: String, revision: Long, title: String, notes: String?) =
        api.editStudyTopic(UUID.randomUUID().toString(), pageId, topicId, StudyTopicDetailsRequest(revision, title, notes))
    suspend fun transitionStudyTopic(pageId: String, topicId: String, revision: Long, operationId: String, action: String) =
        api.transitionStudyTopic(UUID.randomUUID().toString(), pageId, topicId, StudyTransitionRequest(revision, operationId, action))

    // ---- sharing: live location + screen time (opt-in per member) ----------
    suspend fun sharingMe(): SharingMeDto = api.sharingMe()
    suspend fun updateSharingConsent(locationEnabled: Boolean, screenTimeEnabled: Boolean): SharingConsentDto =
        api.updateSharingConsent(
            UUID.randomUUID().toString(),
            SharingConsentRequest(locationEnabled, screenTimeEnabled)
        )
    suspend fun adminUserDataCounts(userId: Long): AdminDataCountsDto =
        api.adminUserDataCounts(userId)
    suspend fun adminDeleteUserData(userId: Long, category: String): AdminDataDeleteResultDto =
        api.adminDeleteUserData(UUID.randomUUID().toString(), userId, category)
    suspend fun adminDeleteUserDataItem(userId: Long, category: String, itemId: String): AdminDataDeleteResultDto =
        api.adminDeleteUserDataItem(UUID.randomUUID().toString(), userId, category, itemId)
    suspend fun sharingMembers(): List<SharingMemberDto> = api.sharingMembers()
    suspend fun sharingMemberData(subjectId: Long, types: String? = null, date: String? = null, days: Int? = null): SharingMemberDataDto =
        api.sharingMemberData(subjectId, types, date, days)
    suspend fun sharingPermissions(): SharingPermissionsDto = api.sharingPermissions()
    suspend fun updateSharingPermission(viewerId: Long, subjectId: Long, type: String, allowed: Boolean): SharingPermissionDto =
        api.updateSharingPermission(
            UUID.randomUUID().toString(),
            SharingPermissionRequest(viewerId, subjectId, type, allowed)
        )
    suspend fun uploadLocation(points: List<LocationPointRequest>): LocationAcceptedDto =
        api.uploadLocation(UUID.randomUUID().toString(), LocationUploadRequest(points))
    suspend fun liveLocations(): List<LiveLocationDto> = api.liveLocations()
    suspend fun locationHistory(subjectId: Long?, hours: Int): List<LiveLocationDto> =
        api.locationHistory(subjectId, hours)
    suspend fun uploadScreenTime(value: ScreenTimeUploadRequest): ScreenTimeDayDto =
        api.uploadScreenTime(UUID.randomUUID().toString(), value)
    suspend fun screenTime(subjectId: Long?, days: Int): List<ScreenTimeDayDto> =
        api.screenTime(subjectId, days)

    // People / member selectors read only through the unified sharing
    // contract above (members + members/{id}/data): the server decides
    // viewable vs denied per category, so no per-module ownerId reads and
    // no client-side owner filtering are involved.
}
