package com.tandem.mobile.data

import retrofit2.Response
import retrofit2.http.*

interface TandemApi {
    @POST("api/v1/auth/login") suspend fun login(@Body request: LoginRequest): TokenResponse
    @POST("api/v1/auth/refresh") suspend fun refresh(@Body request: RefreshRequest): TokenResponse
    @POST("api/v1/auth/register") suspend fun register(@Body request: RegisterRequest): Response<Unit>
    @POST("api/v1/auth/logout") suspend fun logout(@Body request: LogoutRequest): Response<Unit>
    @POST("api/v1/auth/logout-all") suspend fun logoutAll(): Response<Unit>
    @GET("api/v1/auth/me") suspend fun me(): ApiUser
    @GET("api/v1/auth/sessions") suspend fun sessions(): List<DeviceSession>
    @DELETE("api/v1/auth/sessions/{id}") suspend fun revokeSession(@Path("id") id: String): Response<Unit>

    @GET("api/v1/dashboard") suspend fun dashboard(@Query("date") date: String? = null): OverviewDto
    @GET("api/v1/tasks") suspend fun tasks(@Query("q") query: String = "", @Query("status") status: String? = null, @Query("page") page: Int = 0, @Query("size") size: Int = 30): PageDto<TaskDto>
    @POST("api/v1/tasks") suspend fun createTask(@Header("X-Service-Operation-ID") operationId: String, @Body request: TaskCreate): TaskDto
    @PUT("api/v1/tasks/{id}") suspend fun updateTask(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: TaskUpdate): TaskDto
    @PATCH("api/v1/tasks/{id}/status") suspend fun updateTaskStatus(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: StatusChange): Response<Unit>
    @DELETE("api/v1/tasks/{id}") suspend fun deleteTask(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>

    @GET("api/v1/goals") suspend fun goals(): List<GoalDto>
    @POST("api/v1/goals") suspend fun createGoal(@Header("X-Service-Operation-ID") operationId: String, @Body request: GoalCreate): retrofit2.Response<GoalDto>
    @PATCH("api/v1/goals/{id}/progress") suspend fun updateGoalProgress(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: GoalProgress): Response<Unit>
    @DELETE("api/v1/goals/{id}") suspend fun deleteGoal(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @GET("api/v1/goals/{id}/milestones") suspend fun goalMilestones(@Path("id") id: Long): List<GoalMilestoneDto>
    @POST("api/v1/goals/{id}/milestones") suspend fun createGoalMilestone(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: GoalMilestoneWrite): Response<Unit>
    @PUT("api/v1/goals/milestones/{milestoneId}") suspend fun updateGoalMilestone(@Header("X-Service-Operation-ID") operationId: String, @Path("milestoneId") id: Long, @Body request: GoalMilestoneWrite): Response<Unit>
    @PATCH("api/v1/goals/milestones/{milestoneId}/complete") suspend fun completeGoalMilestone(@Header("X-Service-Operation-ID") operationId: String, @Path("milestoneId") id: Long): Response<Unit>
    @DELETE("api/v1/goals/milestones/{milestoneId}") suspend fun deleteGoalMilestone(@Header("X-Service-Operation-ID") operationId: String, @Path("milestoneId") id: Long): Response<Unit>

    @GET("api/v1/planner") suspend fun planner(@Query("date") date: String, @Query("ownerId") ownerId: Long? = null): List<PlannerDto>
    @GET("api/v1/planner/range") suspend fun plannerRange(@Query("from") from: String, @Query("to") to: String, @Query("ownerId") ownerId: Long? = null): List<PlannerDto>
    @GET("api/v1/planner/owners") suspend fun plannerOwners(): List<PlannerOwnerOption>
    @POST("api/v1/planner/owners/{ownerId}") suspend fun createPlannerForOwner(@Header("X-Service-Operation-ID") operationId: String, @Path("ownerId") ownerId: Long, @Body request: PlannerCreate): Long
    @GET("api/v1/planner/suggestions") suspend fun plannerSuggestions(@Query("date") date: String): List<PlannerSuggestionDto>
    @POST("api/v1/planner/suggestions") suspend fun approvePlannerSuggestion(@Header("X-Service-Operation-ID") operationId: String, @Body request: PlannerSuggestionApprove): PlannerDto
    @POST("api/v1/planner") suspend fun createPlanner(@Header("X-Service-Operation-ID") operationId: String, @Body request: PlannerCreate): PlannerDto
    @PUT("api/v1/planner/{id}") suspend fun updatePlanner(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: PlannerCreate): Response<Unit>
    @PATCH("api/v1/planner/{id}/status") suspend fun plannerStatus(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Query("date") date: String, @Body request: StatusChange): Response<Unit>
    @DELETE("api/v1/planner/{id}") suspend fun deletePlanner(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @GET("api/v1/accountability") suspend fun accountability(@Query("from") from: String, @Query("to") to: String): List<AccountabilityDto>
    @GET("api/v1/accountability/{id}/events") suspend fun accountabilityEvents(@Path("id") id: String): List<AccountabilityEventDto>
    @POST("api/v1/accountability/{id}/response") suspend fun accountabilityResponse(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: String, @Body request: AccountabilityResponse): Response<AccountabilityDto>
    @POST("api/v1/accountability/{id}/cancel") suspend fun accountabilityCancel(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: String): Response<AccountabilityDto>
    @GET("api/v1/habits") suspend fun habits(): List<HabitDto>
    @GET("api/v1/habits/owners") suspend fun habitOwners(): List<PlannerOwnerOption>
    @POST("api/v1/habits/owners/{ownerId}") suspend fun createHabitForOwner(@Header("X-Service-Operation-ID") operationId: String, @Path("ownerId") ownerId: Long, @Body request: HabitCreate): Long
    @POST("api/v1/habits") suspend fun createHabit(@Header("X-Service-Operation-ID") operationId: String, @Body request: HabitCreate): HabitDto
    @POST("api/v1/habits/{id}/completions") suspend fun completeHabit(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: HabitCompletion): Response<Unit>
    @PUT("api/v1/habits/{id}") suspend fun updateHabit(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: HabitCreate): Response<Unit>
    @PATCH("api/v1/habits/{id}/archive") suspend fun archiveHabit(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Query("archived") archived: Boolean): Response<Unit>
    @PATCH("api/v1/habits/{id}/pause") suspend fun pauseHabit(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Query("paused") paused: Boolean): Response<Unit>
    @DELETE("api/v1/habits/{id}") suspend fun deleteHabit(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @GET("api/v1/routines") suspend fun routines(): List<RoutineDto>
    @POST("api/v1/routines/owners/{ownerId}") suspend fun createRoutineForOwner(@Header("X-Service-Operation-ID") operationId: String, @Path("ownerId") ownerId: Long, @Body request: RoutineWrite): Long
    @POST("api/v1/routines") suspend fun createRoutine(@Header("X-Service-Operation-ID") operationId: String, @Body request: RoutineWrite): RoutineDto
    @PUT("api/v1/routines/{id}") suspend fun updateRoutine(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: RoutineWrite): Response<Unit>
    @DELETE("api/v1/routines/{id}") suspend fun deleteRoutine(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @GET("api/v1/focus") suspend fun focus(): FocusSummary
    @POST("api/v1/focus/sessions") suspend fun startFocus(@Header("X-Service-Operation-ID") operationId: String, @Body request: FocusStart): Long
    @POST("api/v1/focus/sessions/{id}/finish") suspend fun finishFocus(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @POST("api/v1/focus/sessions/{id}/pause") suspend fun pauseFocus(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @POST("api/v1/focus/sessions/{id}/resume") suspend fun resumeFocus(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @POST("api/v1/focus/sessions/{id}/reset") suspend fun resetFocus(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @POST("api/v1/focus/sessions/{id}/interruptions") suspend fun recordFocusInterruption(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: FocusInterruptionCreate): Response<Unit>
    @GET("api/v1/insights") suspend fun insights(@Query("range") range: String = "last7", @Query("from") from: String? = null, @Query("to") to: String? = null): InsightDto
    @GET("api/v1/notifications") suspend fun notifications(): List<NoticeDto>
    @GET("api/v1/notifications/center") suspend fun notificationCenter(@Query("page") page: Int = 0, @Query("size") size: Int = 20, @Query("unread") unread: Boolean? = null, @Query("type") type: String? = null): NoticePageDto
    @POST("api/v1/notifications/read-all") suspend fun readAllNotifications(@Header("X-Service-Operation-ID") operationId: String): Response<Unit>
    @POST("api/v1/notifications/{id}/read") suspend fun readNotification(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @POST("api/v1/notifications/{id}/dismiss") suspend fun dismissNotification(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @POST("api/v1/notifications/{id}/snooze") suspend fun snoozeNotification(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: SnoozeRequest): Response<Unit>
    @PUT("api/v1/notifications/device-token") suspend fun registerDeviceToken(@Body request: PushTokenRequest): Response<Unit>
    @POST("api/v1/notifications/device-token/revoke") suspend fun removeDeviceToken(@Body request: PushTokenRequest): Response<Unit>
    @GET("api/v1/settings") suspend fun settings(): SettingsDto
    @GET("api/v1/access") suspend fun access(): List<ModuleAccessDto>
    @PATCH("api/v1/settings") suspend fun updateSettings(@Header("X-Service-Operation-ID") operationId: String, @Body request: ProfileUpdate): SettingsDto
    @POST("api/v1/settings/password") suspend fun changePassword(@Header("X-Service-Operation-ID") operationId: String, @Body request: PasswordChange): Response<Unit>
    @GET("api/v1/admin/users") suspend fun adminUsers(): List<AdminUserDto>
    @GET("api/v1/admin/permissions") suspend fun permissions(@Query("ownerId") ownerId: Long, @Query("viewerId") viewerId: Long): List<PermissionDto>
    @PUT("api/v1/admin/permissions") suspend fun updatePermissions(@Header("X-Service-Operation-ID") operationId: String, @Body request: PermissionUpdate): Response<Unit>
    @PATCH("api/v1/admin/users/{id}/active") suspend fun setUserActive(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Query("active") active: Boolean): Response<Unit>
    @GET("api/v1/admin/invitations") suspend fun invitations(): List<InvitationDto>
    @POST("api/v1/admin/invitations") suspend fun createInvitation(@Header("X-Service-Operation-ID") operationId: String, @Body request: InvitationCreate): CreatedInvitationDto
    @DELETE("api/v1/admin/invitations/{id}") suspend fun revokeInvitation(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @GET("api/v1/admin/users/{id}/features") suspend fun userFeatures(@Path("id") id: Long): List<FeatureAccessDto>
    @PUT("api/v1/admin/users/{id}/features") suspend fun updateUserFeatures(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: FeatureAccessUpdate): Response<Unit>
    @POST("api/v1/admin/users/{id}/reset-password") suspend fun resetUserPassword(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: AdminPasswordReset): TemporaryPasswordDto

    // ---- journal ---------------------------------------------------------------
    @GET("api/v1/journal") suspend fun journal(): List<JournalEntryDto>
    @POST("api/v1/journal") suspend fun createJournalEntry(@Header("X-Service-Operation-ID") operationId: String, @Body request: JournalCreate): JournalEntryDto
    @PUT("api/v1/journal/{id}") suspend fun updateJournalEntry(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: JournalUpdate): JournalEntryDto
    @PATCH("api/v1/journal/{id}/visibility") suspend fun setJournalVisibility(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: JournalVisibility): JournalEntryDto
    @DELETE("api/v1/journal/{id}") suspend fun deleteJournalEntry(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>

    // ---- knowledge -------------------------------------------------------------
    @GET("api/v1/knowledge") suspend fun knowledge(@Query("q") query: String = ""): List<KnowledgeItemDto>
    @POST("api/v1/knowledge") suspend fun createKnowledgeItem(@Header("X-Service-Operation-ID") operationId: String, @Body request: KnowledgeCreate): KnowledgeItemDto
    @PUT("api/v1/knowledge/{id}") suspend fun updateKnowledgeItem(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: KnowledgeCreate): KnowledgeItemDto
    @DELETE("api/v1/knowledge/{id}") suspend fun deleteKnowledgeItem(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>

    // ---- time tracking --------------------------------------------------------
    @GET("api/v1/time") suspend fun timeTracker(): TimeTrackerDto
    @POST("api/v1/time/start") suspend fun startTimer(@Header("X-Service-Operation-ID") operationId: String, @Body request: TimeStart): TimeEntryDto
    @POST("api/v1/time/stop") suspend fun stopTimer(@Header("X-Service-Operation-ID") operationId: String): TimeEntryDto

    // ---- quick capture --------------------------------------------------------
    @GET("api/v1/capture") suspend fun quickCaptures(): List<QuickCaptureItemDto>
    @POST("api/v1/capture") suspend fun createQuickCapture(@Header("X-Service-Operation-ID") operationId: String, @Body request: QuickCaptureCreate): QuickCaptureItemDto
    @POST("api/v1/capture/{id}/convert") suspend fun convertQuickCapture(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: QuickCaptureConvert): QuickCaptureItemDto

    // ---- weekly plan ----------------------------------------------------------
    @GET("api/v1/weekly") suspend fun weeklyPlan(@Query("week") week: String? = null, @Query("ownerId") ownerId: Long? = null): WeeklyPlanDto
    @POST("api/v1/weekly") suspend fun saveWeeklyPlan(@Header("X-Service-Operation-ID") operationId: String, @Body request: WeeklyPlanSave): WeeklyPlanDto
    @POST("api/v1/weekly/tasks") suspend fun allocateWeeklyTask(@Header("X-Service-Operation-ID") operationId: String, @Body request: WeeklyAllocationWrite): WeeklyPlanDto

    // ---- learning paths -------------------------------------------------------
    @GET("api/v1/learning") suspend fun learningPaths(): List<LearningPathDto>
    @POST("api/v1/learning") suspend fun createLearningPath(@Header("X-Service-Operation-ID") operationId: String, @Body request: LearningPathCreate): LearningPathDto
    @POST("api/v1/learning/{id}/topics") suspend fun addLearningTopic(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: LearningTopicCreate): LearningPathDto
    @PUT("api/v1/learning/{id}/topics/{topicId}") suspend fun updateLearningTopic(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Path("topicId") topicId: Long, @Body request: LearningTopicUpdate): LearningPathDto
    @PATCH("api/v1/learning/{id}/status") suspend fun setLearningPathStatus(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: LearningPathStatus): LearningPathDto
    @DELETE("api/v1/learning/{id}") suspend fun deleteLearningPath(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>

    // ---- attachments ----------------------------------------------------------
    @GET("api/v1/tasks/{taskId}/attachments") suspend fun taskAttachments(@Path("taskId") taskId: Long): List<AttachmentDto>
    @Multipart @POST("api/v1/tasks/{taskId}/attachments") suspend fun uploadAttachment(@Path("taskId") taskId: Long, @Part file: okhttp3.MultipartBody.Part): AttachmentDto
    @DELETE("api/v1/attachments/{id}") suspend fun deleteAttachment(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>

    // ---- calendar -------------------------------------------------------------
    @GET("api/v1/calendar") suspend fun calendar(@Query("month") month: String? = null, @Query("view") view: String = "month", @Query("ownerId") ownerId: Long? = null): CalendarMonthDto

    // ---- achievements ---------------------------------------------------------
    @GET("api/v1/achievements") suspend fun achievements(): AchievementSummaryDto

    // ---- challenges -----------------------------------------------------------
    @GET("api/v1/challenges") suspend fun challenges(): List<ChallengeDto>
    @POST("api/v1/challenges") suspend fun createChallenge(@Header("X-Service-Operation-ID") operationId: String, @Body request: ChallengeCreate): ChallengeDto
    @POST("api/v1/challenges/{id}/join") suspend fun joinChallenge(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>
    @POST("api/v1/challenges/{id}/progress") suspend fun updateChallengeProgress(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: ChallengeProgress): Response<Unit>
    @PATCH("api/v1/challenges/{id}/hidden") suspend fun setChallengeHidden(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Query("hidden") hidden: Boolean): Response<Unit>
    @DELETE("api/v1/challenges/{id}") suspend fun deleteChallenge(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long): Response<Unit>

    // ---- study notebook -------------------------------------------------------
    @GET("api/v1/study/notebooks") suspend fun studyNotebooks(): List<StudyNotebookDto>
    @POST("api/v1/study/notebooks") suspend fun createStudyNotebook(@Header("X-Service-Operation-ID") operationId: String, @Body request: StudyNotebookTitleRequest): StudyNotebookDto
    @GET("api/v1/study/notebooks/{id}/pages") suspend fun studyPages(@Path("id") id: String): List<StudyPageRevisionDto>
    @POST("api/v1/study/notebooks/{id}/pages") suspend fun createStudyPage(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: String, @Body request: StudyCreatePageRequest): StudyPageRevisionDto
    @GET("api/v1/study/planner") suspend fun studyPlanner(@Query("date") date: String? = null): List<StudyPlannerCardDto>
    @POST("api/v1/study/pages/{id}/topics") suspend fun addStudyTopic(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: String, @Body request: StudyTopicDetailsRequest): StudyPageRevisionDto
    @PUT("api/v1/study/pages/{id}/topics/{topicId}") suspend fun editStudyTopic(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: String, @Path("topicId") topicId: String, @Body request: StudyTopicDetailsRequest): StudyPageRevisionDto
    @PUT("api/v1/study/pages/{id}/topics/{topicId}/transition") suspend fun transitionStudyTopic(@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: String, @Path("topicId") topicId: String, @Body request: StudyTransitionRequest): StudyPageRevisionDto

    // ---- sharing: live location + screen time (opt-in per member) ----------
    @GET("api/v1/sharing/me") suspend fun sharingMe(): SharingMeDto
    @PUT("api/v1/sharing/me/consent") suspend fun updateSharingConsent(@Header("X-Service-Operation-ID") operationId: String, @Body request: SharingConsentRequest): SharingConsentDto
    // Admin moderation: exact counts, clear a member's category, delete one item.
    @GET("api/v1/admin/users/{userId}/data/counts") suspend fun adminUserDataCounts(@Path("userId") userId: Long): AdminDataCountsDto
    @DELETE("api/v1/admin/users/{userId}/data/{category}") suspend fun adminDeleteUserData(@Header("X-Service-Operation-ID") operationId: String, @Path("userId") userId: Long, @Path("category") category: String): AdminDataDeleteResultDto
    @DELETE("api/v1/admin/users/{userId}/data/{category}/{itemId}") suspend fun adminDeleteUserDataItem(@Header("X-Service-Operation-ID") operationId: String, @Path("userId") userId: Long, @Path("category") category: String, @Path("itemId") itemId: String): AdminDataDeleteResultDto
    @GET("api/v1/sharing/members") suspend fun sharingMembers(): List<SharingMemberDto>
    @GET("api/v1/sharing/members/{subjectId}/data") suspend fun sharingMemberData(@Path("subjectId") subjectId: Long, @Query("types") types: String? = null, @Query("date") date: String? = null, @Query("days") days: Int? = null): SharingMemberDataDto
    @GET("api/v1/sharing/permissions") suspend fun sharingPermissions(): SharingPermissionsDto
    @PUT("api/v1/sharing/permissions") suspend fun updateSharingPermission(@Header("X-Service-Operation-ID") operationId: String, @Body request: SharingPermissionRequest): SharingPermissionDto
    @POST("api/v1/sharing/location") suspend fun uploadLocation(@Header("X-Service-Operation-ID") operationId: String, @Body request: LocationUploadRequest): LocationAcceptedDto
    @GET("api/v1/sharing/location/live") suspend fun liveLocations(): List<LiveLocationDto>
    @GET("api/v1/sharing/location/history") suspend fun locationHistory(@Query("subjectId") subjectId: Long?, @Query("hours") hours: Int): List<LiveLocationDto>
    @POST("api/v1/sharing/screen-time") suspend fun uploadScreenTime(@Header("X-Service-Operation-ID") operationId: String, @Body request: ScreenTimeUploadRequest): ScreenTimeDayDto
    @GET("api/v1/sharing/screen-time") suspend fun screenTime(@Query("subjectId") subjectId: Long?, @Query("days") days: Int): List<ScreenTimeDayDto>

    // ---- staged app updates: members only ever receive the approved build --
    @GET("api/v1/app-update/check") suspend fun appUpdateCheck(@Query("currentVersionCode") currentVersionCode: Long): MemberUpdateCheckDto
    @GET("api/v1/admin/app-update") suspend fun adminAppUpdate(@Query("refresh") refresh: Boolean): AdminUpdateStatusDto
    @POST("api/v1/admin/app-update/approve") suspend fun approveAppUpdate(@Body request: AppUpdateVersionRequest): AdminUpdateStatusDto
    @POST("api/v1/admin/app-update/hold") suspend fun holdAppUpdate(@Body request: AppUpdateVersionRequest): AdminUpdateStatusDto
}
