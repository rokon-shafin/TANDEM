# Business API contract inventory

Generated from the Android Retrofit declarations and Java MVC mapping annotations.
This is a source inventory. Authentication, administration and account settings require
separate authorized review. Runtime behavior and response compatibility remain unverified.

## Android business endpoints

| Method and URL | Android method | Request inputs | Expected response | Exact backend route |
|---|---|---|---|---|
| GET `/api/v1/dashboard` | `dashboard` (line 15) | `@Query("date") date: String? = null` | `OverviewDto` | No matching MVC mapping |
| GET `/api/v1/tasks` | `tasks` (line 16) | `@Query("q") query: String = "", @Query("status") status: String? = null, @Query("page") page: Int = 0, @Query("size") size: Int = 30` | `PageDto<TaskDto>` | No matching MVC mapping |
| POST `/api/v1/tasks` | `createTask` (line 17) | `@Header("X-Service-Operation-ID") operationId: String, @Body request: TaskCreate` | `TaskDto` | No matching MVC mapping |
| PUT `/api/v1/tasks/{id}` | `updateTask` (line 18) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: TaskUpdate` | `TaskDto` | No matching MVC mapping |
| PATCH `/api/v1/tasks/{id}/status` | `updateTaskStatus` (line 19) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: StatusChange` | `Response<Unit>` | No matching MVC mapping |
| DELETE `/api/v1/tasks/{id}` | `deleteTask` (line 20) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| GET `/api/v1/goals` | `goals` (line 22) | `none` | `List<GoalDto>` | No matching MVC mapping |
| POST `/api/v1/goals` | `createGoal` (line 23) | `@Header("X-Service-Operation-ID") operationId: String, @Body request: GoalCreate` | `retrofit2.Response<GoalDto>` | No matching MVC mapping |
| PATCH `/api/v1/goals/{id}/progress` | `updateGoalProgress` (line 24) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: GoalProgress` | `Response<Unit>` | No matching MVC mapping |
| DELETE `/api/v1/goals/{id}` | `deleteGoal` (line 25) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| GET `/api/v1/goals/{id}/milestones` | `goalMilestones` (line 26) | `@Path("id") id: Long` | `List<GoalMilestoneDto>` | No matching MVC mapping |
| POST `/api/v1/goals/{id}/milestones` | `createGoalMilestone` (line 27) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: GoalMilestoneWrite` | `Response<Unit>` | No matching MVC mapping |
| PUT `/api/v1/goals/milestones/{milestoneId}` | `updateGoalMilestone` (line 28) | `@Header("X-Service-Operation-ID") operationId: String, @Path("milestoneId") id: Long, @Body request: GoalMilestoneWrite` | `Response<Unit>` | No matching MVC mapping |
| PATCH `/api/v1/goals/milestones/{milestoneId}/complete` | `completeGoalMilestone` (line 29) | `@Header("X-Service-Operation-ID") operationId: String, @Path("milestoneId") id: Long` | `Response<Unit>` | No matching MVC mapping |
| DELETE `/api/v1/goals/milestones/{milestoneId}` | `deleteGoalMilestone` (line 30) | `@Header("X-Service-Operation-ID") operationId: String, @Path("milestoneId") id: Long` | `Response<Unit>` | No matching MVC mapping |
| GET `/api/v1/planner` | `planner` (line 32) | `@Query("date") date: String, @Query("ownerId") ownerId: Long? = null` | `List<PlannerDto>` | No matching MVC mapping |
| GET `/api/v1/planner/range` | `plannerRange` (line 33) | `@Query("from") from: String, @Query("to") to: String, @Query("ownerId") ownerId: Long? = null` | `List<PlannerDto>` | No matching MVC mapping |
| GET `/api/v1/planner/owners` | `plannerOwners` (line 34) | `none` | `List<PlannerOwnerOption>` | No matching MVC mapping |
| POST `/api/v1/planner/owners/{ownerId}` | `createPlannerForOwner` (line 35) | `@Header("X-Service-Operation-ID") operationId: String, @Path("ownerId") ownerId: Long, @Body request: PlannerCreate` | `Long` | No matching MVC mapping |
| GET `/api/v1/planner/suggestions` | `plannerSuggestions` (line 36) | `@Query("date") date: String` | `List<PlannerSuggestionDto>` | No matching MVC mapping |
| POST `/api/v1/planner/suggestions` | `approvePlannerSuggestion` (line 37) | `@Header("X-Service-Operation-ID") operationId: String, @Body request: PlannerSuggestionApprove` | `PlannerDto` | No matching MVC mapping |
| POST `/api/v1/planner` | `createPlanner` (line 38) | `@Header("X-Service-Operation-ID") operationId: String, @Body request: PlannerCreate` | `PlannerDto` | No matching MVC mapping |
| PUT `/api/v1/planner/{id}` | `updatePlanner` (line 39) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: PlannerCreate` | `Response<Unit>` | No matching MVC mapping |
| PATCH `/api/v1/planner/{id}/status` | `plannerStatus` (line 40) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Query("date") date: String, @Body request: StatusChange` | `Response<Unit>` | No matching MVC mapping |
| DELETE `/api/v1/planner/{id}` | `deletePlanner` (line 41) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| GET `/api/v1/accountability` | `accountability` (line 42) | `@Query("from") from: String, @Query("to") to: String` | `List<AccountabilityDto>` | No matching MVC mapping |
| GET `/api/v1/accountability/{id}/events` | `accountabilityEvents` (line 43) | `@Path("id") id: String` | `List<AccountabilityEventDto>` | No matching MVC mapping |
| POST `/api/v1/accountability/{id}/response` | `accountabilityResponse` (line 44) | `@Path("id") id: String, @Body request: AccountabilityResponse` | `Response<AccountabilityDto>` | No matching MVC mapping |
| POST `/api/v1/accountability/{id}/cancel` | `accountabilityCancel` (line 45) | `@Path("id") id: String` | `Response<AccountabilityDto>` | No matching MVC mapping |
| GET `/api/v1/habits` | `habits` (line 46) | `none` | `List<HabitDto>` | No matching MVC mapping |
| GET `/api/v1/habits/owners` | `habitOwners` (line 47) | `none` | `List<PlannerOwnerOption>` | No matching MVC mapping |
| POST `/api/v1/habits/owners/{ownerId}` | `createHabitForOwner` (line 48) | `@Header("X-Service-Operation-ID") operationId: String, @Path("ownerId") ownerId: Long, @Body request: HabitCreate` | `Long` | No matching MVC mapping |
| POST `/api/v1/habits` | `createHabit` (line 49) | `@Header("X-Service-Operation-ID") operationId: String, @Body request: HabitCreate` | `HabitDto` | No matching MVC mapping |
| POST `/api/v1/habits/{id}/completions` | `completeHabit` (line 50) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: HabitCompletion` | `Response<Unit>` | No matching MVC mapping |
| PUT `/api/v1/habits/{id}` | `updateHabit` (line 51) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: HabitCreate` | `Response<Unit>` | No matching MVC mapping |
| PATCH `/api/v1/habits/{id}/archive` | `archiveHabit` (line 52) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Query("archived") archived: Boolean` | `Response<Unit>` | No matching MVC mapping |
| PATCH `/api/v1/habits/{id}/pause` | `pauseHabit` (line 53) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Query("paused") paused: Boolean` | `Response<Unit>` | No matching MVC mapping |
| DELETE `/api/v1/habits/{id}` | `deleteHabit` (line 54) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| GET `/api/v1/routines` | `routines` (line 55) | `none` | `List<RoutineDto>` | No matching MVC mapping |
| POST `/api/v1/routines/owners/{ownerId}` | `createRoutineForOwner` (line 56) | `@Header("X-Service-Operation-ID") operationId: String, @Path("ownerId") ownerId: Long, @Body request: RoutineWrite` | `Long` | No matching MVC mapping |
| POST `/api/v1/routines` | `createRoutine` (line 57) | `@Header("X-Service-Operation-ID") operationId: String, @Body request: RoutineWrite` | `RoutineDto` | No matching MVC mapping |
| PUT `/api/v1/routines/{id}` | `updateRoutine` (line 58) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: RoutineWrite` | `Response<Unit>` | No matching MVC mapping |
| DELETE `/api/v1/routines/{id}` | `deleteRoutine` (line 59) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| GET `/api/v1/focus` | `focus` (line 60) | `none` | `FocusSummary` | No matching MVC mapping |
| POST `/api/v1/focus/sessions` | `startFocus` (line 61) | `@Header("X-Service-Operation-ID") operationId: String, @Body request: FocusStart` | `Long` | No matching MVC mapping |
| POST `/api/v1/focus/sessions/{id}/finish` | `finishFocus` (line 62) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| POST `/api/v1/focus/sessions/{id}/pause` | `pauseFocus` (line 63) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| POST `/api/v1/focus/sessions/{id}/resume` | `resumeFocus` (line 64) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| POST `/api/v1/focus/sessions/{id}/reset` | `resetFocus` (line 65) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| POST `/api/v1/focus/sessions/{id}/interruptions` | `recordFocusInterruption` (line 66) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: FocusInterruptionCreate` | `Response<Unit>` | No matching MVC mapping |
| GET `/api/v1/insights` | `insights` (line 67) | `@Query("range") range: String = "last7", @Query("from") from: String? = null, @Query("to") to: String? = null` | `InsightDto` | No matching MVC mapping |
| GET `/api/v1/notifications` | `notifications` (line 68) | `none` | `List<NoticeDto>` | No matching MVC mapping |
| GET `/api/v1/notifications/center` | `notificationCenter` (line 69) | `@Query("page") page: Int = 0, @Query("size") size: Int = 20, @Query("unread") unread: Boolean? = null, @Query("type") type: String? = null` | `NoticePageDto` | No matching MVC mapping |
| POST `/api/v1/notifications/read-all` | `readAllNotifications` (line 70) | `@Header("X-Service-Operation-ID") operationId: String` | `Response<Unit>` | No matching MVC mapping |
| POST `/api/v1/notifications/{id}/read` | `readNotification` (line 71) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| POST `/api/v1/notifications/{id}/dismiss` | `dismissNotification` (line 72) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long` | `Response<Unit>` | No matching MVC mapping |
| POST `/api/v1/notifications/{id}/snooze` | `snoozeNotification` (line 73) | `@Header("X-Service-Operation-ID") operationId: String, @Path("id") id: Long, @Body request: SnoozeRequest` | `Response<Unit>` | No matching MVC mapping |

## Backend business MVC routes

| Method | URL | Source |
|---|---|---|
| GET | `/` | `src/main/java/com/tandem/controller/DashboardController.java:57` |
| GET | `/achievements` | `src/main/java/com/tandem/controller/AchievementController.java:2` |
| GET | `/analytics` | `src/main/java/com/tandem/controller/AnalyticsController.java:9` |
| GET | `/appearance` | `src/main/java/com/tandem/controller/AppearanceController.java:3` |
| GET | `/attachments/{id}` | `src/main/java/com/tandem/controller/AttachmentController.java:6` |
| POST | `/attachments/{id}/delete` | `src/main/java/com/tandem/controller/AttachmentController.java:7` |
| GET | `/calendar` | `src/main/java/com/tandem/controller/CalendarController.java:50` |
| GET | `/capture` | `src/main/java/com/tandem/controller/QuickCaptureController.java:5` |
| POST | `/capture` | `src/main/java/com/tandem/controller/QuickCaptureController.java:6` |
| POST | `/capture/{id}/convert` | `src/main/java/com/tandem/controller/QuickCaptureController.java:7` |
| GET | `/challenges` | `src/main/java/com/tandem/controller/ChallengeController.java:6` |
| POST | `/challenges` | `src/main/java/com/tandem/controller/ChallengeController.java:7` |
| POST | `/challenges/{id}/join` | `src/main/java/com/tandem/controller/ChallengeController.java:9` |
| POST | `/challenges/{id}/progress` | `src/main/java/com/tandem/controller/ChallengeController.java:10` |
| POST | `/challenges/{id}/visibility` | `src/main/java/com/tandem/controller/ChallengeController.java:8` |
| GET | `/focus` | `src/main/java/com/tandem/controller/FocusController.java:5` |
| POST | `/focus/finish/{id}` | `src/main/java/com/tandem/controller/FocusController.java:11` |
| POST | `/focus/interrupt/{id}` | `src/main/java/com/tandem/controller/FocusController.java:7` |
| POST | `/focus/pause/{id}` | `src/main/java/com/tandem/controller/FocusController.java:8` |
| POST | `/focus/reset/{id}` | `src/main/java/com/tandem/controller/FocusController.java:10` |
| POST | `/focus/resume/{id}` | `src/main/java/com/tandem/controller/FocusController.java:9` |
| POST | `/focus/start` | `src/main/java/com/tandem/controller/FocusController.java:6` |
| GET | `/goals` | `src/main/java/com/tandem/controller/GoalController.java:11` |
| POST | `/goals` | `src/main/java/com/tandem/controller/GoalController.java:39` |
| POST | `/goals/milestones/{id}/complete` | `src/main/java/com/tandem/controller/GoalController.java:44` |
| POST | `/goals/{id}/delete` | `src/main/java/com/tandem/controller/GoalController.java:41` |
| POST | `/goals/{id}/milestones` | `src/main/java/com/tandem/controller/GoalController.java:43` |
| POST | `/goals/{id}/progress` | `src/main/java/com/tandem/controller/GoalController.java:42` |
| POST | `/goals/{id}/visibility` | `src/main/java/com/tandem/controller/GoalController.java:40` |
| GET | `/habits` | `src/main/java/com/tandem/controller/HabitController.java:36` |
| POST | `/habits` | `src/main/java/com/tandem/controller/HabitController.java:44` |
| POST | `/habits/{id}/archive` | `src/main/java/com/tandem/controller/HabitController.java:63` |
| POST | `/habits/{id}/complete` | `src/main/java/com/tandem/controller/HabitController.java:61` |
| POST | `/habits/{id}/delete` | `src/main/java/com/tandem/controller/HabitController.java:64` |
| POST | `/habits/{id}/edit` | `src/main/java/com/tandem/controller/HabitController.java:53` |
| POST | `/habits/{id}/pause` | `src/main/java/com/tandem/controller/HabitController.java:62` |
| GET | `/journal` | `src/main/java/com/tandem/controller/JournalController.java:6` |
| POST | `/journal` | `src/main/java/com/tandem/controller/JournalController.java:7` |
| POST | `/journal/{id}` | `src/main/java/com/tandem/controller/JournalController.java:8` |
| POST | `/journal/{id}/delete` | `src/main/java/com/tandem/controller/JournalController.java:9` |
| POST | `/journal/{id}/visibility` | `src/main/java/com/tandem/controller/JournalController.java:10` |
| GET | `/knowledge` | `src/main/java/com/tandem/controller/KnowledgeController.java:5` |
| POST | `/knowledge` | `src/main/java/com/tandem/controller/KnowledgeController.java:6` |
| POST | `/knowledge/{id}/delete` | `src/main/java/com/tandem/controller/KnowledgeController.java:8` |
| POST | `/knowledge/{id}/edit` | `src/main/java/com/tandem/controller/KnowledgeController.java:7` |
| GET | `/learn` | `src/main/java/com/tandem/controller/LearningController.java:5` |
| POST | `/learn` | `src/main/java/com/tandem/controller/LearningController.java:6` |
| POST | `/learn/{id}/delete` | `src/main/java/com/tandem/controller/LearningController.java:10` |
| POST | `/learn/{id}/status` | `src/main/java/com/tandem/controller/LearningController.java:9` |
| POST | `/learn/{id}/topics` | `src/main/java/com/tandem/controller/LearningController.java:7` |
| POST | `/learn/{id}/topics/{topicId}` | `src/main/java/com/tandem/controller/LearningController.java:8` |
| GET | `/notifications` | `src/main/java/com/tandem/controller/NotificationController.java:5` |
| GET | `/notifications/poll` | `src/main/java/com/tandem/controller/NotificationController.java:8` |
| POST | `/notifications/read-all` | `src/main/java/com/tandem/controller/NotificationController.java:7` |
| POST | `/notifications/{id}/read` | `src/main/java/com/tandem/controller/NotificationController.java:6` |
| GET | `/planner` | `src/main/java/com/tandem/controller/PlannerController.java:25` |
| POST | `/planner` | `src/main/java/com/tandem/controller/PlannerController.java:26` |
| POST | `/planner/suggestions/approve` | `src/main/java/com/tandem/controller/PlannerController.java:73` |
| POST | `/planner/{id}/delete` | `src/main/java/com/tandem/controller/PlannerController.java:74` |
| POST | `/planner/{id}/duplicate` | `src/main/java/com/tandem/controller/PlannerController.java:71` |
| POST | `/planner/{id}/edit` | `src/main/java/com/tandem/controller/PlannerController.java:46` |
| POST | `/planner/{id}/status` | `src/main/java/com/tandem/controller/PlannerController.java:72` |
| GET | `/reports` | `src/main/java/com/tandem/controller/ReportController.java:31` |
| GET | `/reports/activity.csv` | `src/main/java/com/tandem/controller/ReportController.java:79` |
| GET | `/reports/goals.csv` | `src/main/java/com/tandem/controller/ReportController.java:63` |
| GET | `/reports/tasks.csv` | `src/main/java/com/tandem/controller/ReportController.java:47` |
| GET | `/routine` | `src/main/java/com/tandem/controller/ClassRoutineController.java:22` |
| POST | `/routine` | `src/main/java/com/tandem/controller/ClassRoutineController.java:23` |
| POST | `/routine/{id}/delete` | `src/main/java/com/tandem/controller/ClassRoutineController.java:25` |
| POST | `/routine/{id}/edit` | `src/main/java/com/tandem/controller/ClassRoutineController.java:24` |
| GET | `/shutdown` | `src/main/java/com/tandem/controller/DailyReviewController.java:7` |
| POST | `/shutdown` | `src/main/java/com/tandem/controller/DailyReviewController.java:8` |
| GET | `/study` | `src/main/java/com/tandem/controller/StudyNotebookController.java:26` |
| POST | `/study` | `src/main/java/com/tandem/controller/StudyNotebookController.java:33` |
| GET | `/tasks` | `src/main/java/com/tandem/controller/TaskController.java:43` |
| POST | `/tasks` | `src/main/java/com/tandem/controller/TaskController.java:85` |
| GET | `/tasks/{id}` | `src/main/java/com/tandem/controller/TaskController.java:73` |
| POST | `/tasks/{id}/delete` | `src/main/java/com/tandem/controller/TaskController.java:92` |
| POST | `/tasks/{id}/edit` | `src/main/java/com/tandem/controller/TaskController.java:95` |
| POST | `/tasks/{id}/member-edit` | `src/main/java/com/tandem/controller/TaskController.java:93` |
| POST | `/tasks/{id}/status` | `src/main/java/com/tandem/controller/TaskController.java:91` |
| POST | `/tasks/{id}/visibility` | `src/main/java/com/tandem/controller/TaskController.java:94` |
| POST | `/tasks/{taskId}/attachments` | `src/main/java/com/tandem/controller/AttachmentController.java:5` |
| GET | `/time` | `src/main/java/com/tandem/controller/TimeTrackingController.java:7` |
| POST | `/time/start` | `src/main/java/com/tandem/controller/TimeTrackingController.java:8` |
| POST | `/time/stop` | `src/main/java/com/tandem/controller/TimeTrackingController.java:9` |
| GET | `/weekly` | `src/main/java/com/tandem/controller/WeeklyPlanController.java:5` |
| POST | `/weekly` | `src/main/java/com/tandem/controller/WeeklyPlanController.java:6` |
| POST | `/weekly/tasks` | `src/main/java/com/tandem/controller/WeeklyPlanController.java:7` |

## Interpretation

MVC routes commonly return HTML or redirects and bind form inputs. A similar
business name does not establish a matching JSON contract. Android expects
the listed response types. Study Notebook DTOs exist separately and are not
declared in the Retrofit interface. Their transport remains pending.

Reproduce with `python3 tools/recovery/business_api_inventory.py`.
