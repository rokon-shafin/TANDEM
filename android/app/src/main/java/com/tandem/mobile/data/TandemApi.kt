package com.tandem.mobile.data

import retrofit2.Response
import retrofit2.http.*

interface TandemApi {
    @POST("api/v1/auth/login") suspend fun login(@Body request: LoginRequest): TokenResponse
    @POST("api/v1/auth/refresh") suspend fun refresh(@Body request: RefreshRequest): TokenResponse
    @POST("api/v1/auth/logout") suspend fun logout(): Response<Unit>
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
    @POST("api/v1/accountability/{id}/response") suspend fun accountabilityResponse(@Path("id") id: String, @Body request: AccountabilityResponse): Response<AccountabilityDto>
    @POST("api/v1/accountability/{id}/cancel") suspend fun accountabilityCancel(@Path("id") id: String): Response<AccountabilityDto>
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
}
