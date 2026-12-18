# Android / Backend API Architecture Investigation

**Date:** 2026-12-18  
**Mode:** Read-only static source/configuration/documentation investigation. No application code, configuration, database, migration, Gradle, or existing documentation was changed. No build, test, HTTP request, or database connection was made.

## Scope and method

Inspected `android/app/src/main/java/com/tandem/mobile/data/TandemApi.kt`, `ApiClient.kt`, `AuthenticationFlow.kt`, `TokenVault.kt`, and `WorkspaceRepository.kt`; searched the complete backend Java source tree `src/main/java/**`, backend resource/configuration tree `src/main/resources/**`, Maven configuration (`pom.xml`), Android Gradle configuration (`android/*.gradle.kts`, `android/app/build.gradle.kts`), Android manifests, deployment documentation, and project documentation for API paths, mappings, proxies, gateways, hostnames, and service references. The method/mapping search covered all backend packages, not just `controller` (including config, security, service, web, and other Java packages).

The Android interface declares **74 endpoints**. No backend `@RestController`, `/api/v1` mapping, or API-specific controller was found in the searched backend source. This is a source-tree finding: it does not prove that an external deployment or another checkout lacks an API.

## Findings at a glance

- **Exact REST matches:** 0 of 74 `/api/v1` routes found in this workspace's backend source.
- **Related web routes:** many domain-equivalent routes exist, but they use paths without `/api/v1`, session/form authentication, form/model parameters, redirects, and Thymeleaf views. They are not contract-compatible implementations of the Android methods.
- **Android auth:** a global OkHttp interceptor adds `Authorization: Bearer …` when a token is stored, except for login and refresh. A 401 authenticator calls `/api/v1/auth/refresh` and updates the encrypted token vault.
- **Web auth:** `SecurityConfig.securityFilterChain` defines a form-login/session chain. No bearer-token authentication filter/provider or separate API chain was found. CSRF remains enabled by Spring Security defaults.
- **Deployment target:** Android debug and release both default to `https://tandem-8o56.onrender.com/` when `TANDEM_API_BASE_URL` is unset. No project evidence establishes a separate API service, reverse proxy, or gateway.

## Android API endpoint inventory and compatibility

`TandemApi.kt` does not declare a per-method auth annotation. “Bearer attached when token exists” below describes `ApiClient.authorizationHeader`; login and refresh are explicitly excluded. Login/refresh are intended to be credential endpoints; other methods are intended to use bearer auth. The client still attempts calls without a token if invoked that way. `X-Service-Operation-ID` is an idempotency/correlation-style header in the client contract, not an authentication mechanism.

Every row below has **no matching `/api/v1` backend route** in the searched source. A related legacy web route, where present, is discussed in the crosswalk below and does not change this result.

| Android method + path | Retrofit method | Request inputs | Declared response | Client auth expectation | Backend result |
|---|---|---|---|---|---|
| `POST /api/v1/auth/login` | `login` | body LoginRequest | `TokenResponse` | Public credential issue | No `/api/v1` backend mapping found |
| `POST /api/v1/auth/refresh` | `refresh` | body RefreshRequest | `TokenResponse` | Public credential issue | No `/api/v1` backend mapping found |
| `POST /api/v1/auth/logout` | `logout` | none | `Response<Unit>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/auth/logout-all` | `logoutAll` | none | `Response<Unit>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/auth/me` | `me` | none | `ApiUser` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/auth/sessions` | `sessions` | none | `List<DeviceSession>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `DELETE /api/v1/auth/sessions/{id}` | `revokeSession` | path id:String | `Response<Unit>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/dashboard` | `dashboard` | query date:String? | `OverviewDto` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/tasks` | `tasks` | query q:String; query status:String?; query page:Int; query size:Int | `PageDto<TaskDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/tasks` | `createTask` | body TaskCreate; header X-Service-Operation-ID:String | `TaskDto` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PUT /api/v1/tasks/{id}` | `updateTask` | body TaskUpdate; path id:Long; header X-Service-Operation-ID:String | `TaskDto` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PATCH /api/v1/tasks/{id}/status` | `updateTaskStatus` | body StatusChange; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `DELETE /api/v1/tasks/{id}` | `deleteTask` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/goals` | `goals` | none | `List<GoalDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/goals` | `createGoal` | body GoalCreate; header X-Service-Operation-ID:String | `retrofit2.Response<GoalDto>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PATCH /api/v1/goals/{id}/progress` | `updateGoalProgress` | body GoalProgress; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `DELETE /api/v1/goals/{id}` | `deleteGoal` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/goals/{id}/milestones` | `goalMilestones` | path id:Long | `List<GoalMilestoneDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/goals/{id}/milestones` | `createGoalMilestone` | body GoalMilestoneWrite; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PUT /api/v1/goals/milestones/{milestoneId}` | `updateGoalMilestone` | body GoalMilestoneWrite; path milestoneId:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PATCH /api/v1/goals/milestones/{milestoneId}/complete` | `completeGoalMilestone` | path milestoneId:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `DELETE /api/v1/goals/milestones/{milestoneId}` | `deleteGoalMilestone` | path milestoneId:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/planner` | `planner` | query date:String; query ownerId:Long? | `List<PlannerDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/planner/range` | `plannerRange` | query from:String; query to:String; query ownerId:Long? | `List<PlannerDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/planner/owners` | `plannerOwners` | none | `List<PlannerOwnerOption>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/planner/owners/{ownerId}` | `createPlannerForOwner` | body PlannerCreate; path ownerId:Long; header X-Service-Operation-ID:String | `Long` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/planner/suggestions` | `plannerSuggestions` | query date:String | `List<PlannerSuggestionDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/planner/suggestions` | `approvePlannerSuggestion` | body PlannerSuggestionApprove; header X-Service-Operation-ID:String | `PlannerDto` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/planner` | `createPlanner` | body PlannerCreate; header X-Service-Operation-ID:String | `PlannerDto` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PUT /api/v1/planner/{id}` | `updatePlanner` | body PlannerCreate; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PATCH /api/v1/planner/{id}/status` | `plannerStatus` | body StatusChange; path id:Long; query date:String; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `DELETE /api/v1/planner/{id}` | `deletePlanner` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/accountability` | `accountability` | query from:String; query to:String | `List<AccountabilityDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/accountability/{id}/events` | `accountabilityEvents` | path id:String | `List<AccountabilityEventDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/accountability/{id}/response` | `accountabilityResponse` | body AccountabilityResponse; path id:String | `Response<AccountabilityDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/accountability/{id}/cancel` | `accountabilityCancel` | path id:String | `Response<AccountabilityDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/habits` | `habits` | none | `List<HabitDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/habits/owners` | `habitOwners` | none | `List<PlannerOwnerOption>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/habits/owners/{ownerId}` | `createHabitForOwner` | body HabitCreate; path ownerId:Long; header X-Service-Operation-ID:String | `Long` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/habits` | `createHabit` | body HabitCreate; header X-Service-Operation-ID:String | `HabitDto` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/habits/{id}/completions` | `completeHabit` | body HabitCompletion; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PUT /api/v1/habits/{id}` | `updateHabit` | body HabitCreate; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PATCH /api/v1/habits/{id}/archive` | `archiveHabit` | path id:Long; query archived:Boolean; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PATCH /api/v1/habits/{id}/pause` | `pauseHabit` | path id:Long; query paused:Boolean; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `DELETE /api/v1/habits/{id}` | `deleteHabit` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/routines` | `routines` | none | `List<RoutineDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/routines/owners/{ownerId}` | `createRoutineForOwner` | body RoutineWrite; path ownerId:Long; header X-Service-Operation-ID:String | `Long` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/routines` | `createRoutine` | body RoutineWrite; header X-Service-Operation-ID:String | `RoutineDto` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PUT /api/v1/routines/{id}` | `updateRoutine` | body RoutineWrite; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `DELETE /api/v1/routines/{id}` | `deleteRoutine` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/focus` | `focus` | none | `FocusSummary` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/focus/sessions` | `startFocus` | body FocusStart; header X-Service-Operation-ID:String | `Long` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/focus/sessions/{id}/finish` | `finishFocus` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/focus/sessions/{id}/pause` | `pauseFocus` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/focus/sessions/{id}/resume` | `resumeFocus` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/focus/sessions/{id}/reset` | `resetFocus` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/focus/sessions/{id}/interruptions` | `recordFocusInterruption` | body FocusInterruptionCreate; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/insights` | `insights` | query range:String; query from:String?; query to:String? | `InsightDto` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/notifications` | `notifications` | none | `List<NoticeDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/notifications/center` | `notificationCenter` | query page:Int; query size:Int; query unread:Boolean?; query type:String? | `NoticePageDto` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/notifications/read-all` | `readAllNotifications` | header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/notifications/{id}/read` | `readNotification` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/notifications/{id}/dismiss` | `dismissNotification` | path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/notifications/{id}/snooze` | `snoozeNotification` | body SnoozeRequest; path id:Long; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PUT /api/v1/notifications/device-token` | `registerDeviceToken` | body PushTokenRequest | `Response<Unit>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `POST /api/v1/notifications/device-token/revoke` | `removeDeviceToken` | body PushTokenRequest | `Response<Unit>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/settings` | `settings` | none | `SettingsDto` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/access` | `access` | none | `List<ModuleAccessDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `PATCH /api/v1/settings` | `updateSettings` | body ProfileUpdate; header X-Service-Operation-ID:String | `SettingsDto` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `POST /api/v1/settings/password` | `changePassword` | body PasswordChange; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `GET /api/v1/admin/users` | `adminUsers` | none | `List<AdminUserDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `GET /api/v1/admin/permissions` | `permissions` | query ownerId:Long; query viewerId:Long | `List<PermissionDto>` | Bearer attached when token exists | No `/api/v1` backend mapping found |
| `PUT /api/v1/admin/permissions` | `updatePermissions` | body PermissionUpdate; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |
| `PATCH /api/v1/admin/users/{id}/active` | `setUserActive` | path id:Long; query active:Boolean; header X-Service-Operation-ID:String | `Response<Unit>` | Bearer attached when token exists; operation-ID header | No `/api/v1` backend mapping found |

## Backend endpoint inventory and legacy crosswalk

### Search result

The backend mapping inventory is in `src/main/java/com/tandem/controller/**` and `src/main/java/com/tandem/web/**`, with security in `src/main/java/com/tandem/config/SecurityConfig.java`. These are principally `@Controller` methods returning Thymeleaf view names or redirects. The search also found limited JSON/file endpoints, but none under `/api/v1`:

- `DashboardController.home` — `GET /` returns the web dashboard view; no `GET /api/v1/dashboard`.
- `TaskController` — `GET/POST /tasks`, `GET /tasks/{id}`, and POST actions such as `/{id}/status`, `/{id}/delete`, `/{id}/edit`; services include `TaskService`. There is no API paging DTO or JSON task controller at the Android paths.
- `GoalController` — `GET/POST /goals`, POST `/goals/{id}/progress`, `/goals/{id}/milestones`, `/goals/milestones/{id}/complete`, and deletion/visibility actions; delegates to `GoalService`. Milestone updates/completion/delete methods declared by Android have no matching API route.
- `PlannerController` — `GET/POST /planner`, POST edit/duplicate/status/suggestions-approve/delete; delegates to `ScheduleService`. No API range, owners, or JSON suggestion endpoints were found.
- `HabitController` — `GET/POST /habits`, POST edit/complete/pause/archive/delete; delegates to `HabitService`. Android uses PUT/PATCH/DELETE methods and completion subpath/body contracts that differ.
- `ClassRoutineController` — `GET/POST /routine`, POST edit/delete; delegates to `ClassRoutineService`. The Android `/routines` resource is not the same route or payload contract.
- `FocusController` — `GET /focus`; POST `/focus/start`, `/focus/interrupt/{id}`, `/focus/pause/{id}`, `/focus/resume/{id}`, `/focus/reset/{id}`, `/focus/finish/{id}`; delegates to `FocusSessionService`. These actions differ from Android `/focus/sessions/{id}/…` and start body/return types.
- `AnalyticsController.analytics` — `GET /analytics`, not `/api/v1/insights`.
- `NotificationController` — `GET /notifications` returns the Thymeleaf inbox, POST read/read-all actions redirect, and `GET /notifications/poll` returns a limited `PollResponse` for browser polling. Android `/api/v1/notifications` and `/center` expect JSON notice DTOs/pages; no device-token registration/revocation endpoints were found.
- `ProfileController` — `/profile` routes and `POST /profile/theme` (JSON `Map<String,String>`), not `/api/v1/settings` or `/api/v1/access`.
- `AdminController` — `/admin` UI and form actions for visibility, invitations, features, user active state, etc. It is not the JSON `/api/v1/admin/users` or `/api/v1/admin/permissions` contract.
- `ChallengeController` provides challenge pages/actions, not Android `/api/v1/accountability` and its events/response/cancel DTOs.
- `AuthController` provides `GET /login`, `GET/POST /register`; Spring Security handles the form login POST at `/login` and logout at `/logout`. There is no JSON `/api/v1/auth/login`, `/refresh`, `/me`, `/sessions`, `/logout-all` implementation.

Other backend controllers implement web features such as journal, learning, knowledge, reports/CSV, attachments, weekly planning, and daily review; they do not add an Android `/api/v1` namespace.

### Related route compatibility assessment

The API inventory table marks exact API route matching. Related paths above are only feature analogues. For example, `GET /tasks` returns a server-rendered page and binds query parameters into a `Model`; Android expects `PageDto<TaskDto>` JSON. `POST /tasks` binds a `TaskForm` using `@ModelAttribute` and redirects; Android sends a JSON `TaskCreate` and expects a `TaskDto`. The same distinction applies to goals, planner, habits, focus, notifications, and admin. Similar feature names do not establish compatible path, HTTP method, DTO, status code, or authorization semantics.

## Authentication architecture

### Android client

- `ApiClient.create(baseUrl, vault)` builds a raw OkHttp client for refresh and an authenticated client for Retrofit.
- The interceptor adds `X-Request-ID` and conditionally adds a bearer Authorization header through `authorizationHeader(path, token)`. `isCredentialIssuancePath` excludes paths ending `/auth/login` or `/auth/refresh`.
- On an authenticated 401, the OkHttp `Authenticator` serializes refresh calls under `synchronized(this)`, POSTs JSON `RefreshRequest` directly to `${baseUrl}/api/v1/auth/refresh`, and retries at most once (stops after response count 2). If the access token changed meanwhile, it retries with the newer token.
- Refresh responses with 400/401/403 clear the vault and become `InvalidSessionException`; other unsuccessful statuses become `IOException`. A successful refresh is persisted using `TokenVault.updateAccess`.
- `TokenVault` stores access/refresh token state encrypted with AES/GCM and an Android Keystore key in SharedPreferences. `AuthenticationFlow` wraps login/bootstrap in bounded coroutine timeouts (125 seconds for login and 90 seconds for post-login bootstrap) and returns Success/TimedOut/Failed outcomes.
- `WorkspaceRepository.login` calls `TandemApi.login`, validates a nonblank access/refresh token and user ID, then persists it. Logout best-effort revokes the FCM token and calls API logout, then clears account cache and local tokens. Many mutations attach a UUID `X-Service-Operation-ID`; repository methods otherwise pass request/response objects directly.

### Backend

`src/main/java/com/tandem/config/SecurityConfig.java`, `SecurityConfig.securityFilterChain`, configures one Spring Security filter chain with form login, session auth, remember-me, account status filtering, login throttling, and `anyRequest().authenticated()`. It does not configure an API-specific chain, bearer-token filter, JWT decoder, access/refresh token service, or JSON authentication entry point in the searched source. It leaves default CSRF protection enabled. The Android client sends bearer headers and no session cookie/CSRF token, so the two flows are implemented as separate client assumptions, but only the web session flow is present in this workspace's server source.

### Unmapped route security nuance

`SecurityConfig.securityFilterChain` has a custom matcher that calls `RequestMappingHandlerMapping.getHandler(request)` and permits requests when that returns null, before applying `anyRequest().authenticated()`. The code does not establish from static inspection alone whether an unknown `/api/v1/**` request resolves to a static-resource handler or null in this Spring Boot configuration. Therefore the exact anonymous behavior of an unmapped API request (permit-through to 404 versus authentication redirect) is **unverified**. There is no API handler to be “blocked” by security in the source inspected. If API controllers are added, the current chain would not authenticate bearer tokens; matching API requests would be governed by web session auth and CSRF unless an explicit API security flow is introduced.

## Backend URL and environment configuration

| Setting | Location | Observed behavior |
|---|---|---|
| Android API base URL | `android/app/build.gradle.kts` (`TANDEM_API_BASE_URL` Gradle property then environment variable) | Shared setting for debug/release; blank resolves in both to `https://tandem-8o56.onrender.com/`. |
| Android debug URL | `android/app/build.gradle.kts`, `debugApiBaseUrl` | Same live Render default; can be overridden with `TANDEM_API_BASE_URL`; generated as `BuildConfig.API_BASE_URL`. |
| Android release URL | `android/app/build.gradle.kts`, `releaseApiBaseUrl` | Same default; release task checks for HTTPS/public host and also requires Firebase configuration and signing values. This does not prove that host has the expected API. |
| Backend listening port | `src/main/resources/application.properties` | `server.port=${PORT:8080}`. No servlet context path or API prefix is configured. |
| Backend database | `src/main/resources/application.properties` | `DATABASE_URL` default is local PostgreSQL; unrelated to HTTP API host. |
| Production Spring profile | `src/main/resources/application-prod.properties` | Production security/forward-header properties; no Android API base URL or proxy mapping found. |
| Deployment | `Dockerfile`, `DEPLOYMENT.md`, `README.md` | Builds/runs this Spring Boot application; no API gateway or reverse-proxy route configuration found. Historical project docs mention Render and Neon, but do not prove a separate `/api/v1` service. |

Project-wide search for `/api/v1`, API hostnames, proxy/gateway configuration, and service URLs found Android endpoint declarations, historical roadmap/specification references, and the Render hostname above. No second backend source module, gateway/proxy config, or alternate API base URL is referenced in the inspected project. This cannot rule out infrastructure configured outside the workspace.

## Confirmed incompatibilities

1. **Route availability:** all 74 Android routes have no matching `/api/v1` backend mapping in the searched source tree.
2. **Login contract:** Android sends JSON `LoginRequest` and expects `TokenResponse`; the web flow uses form POST `/login`, Spring Security session/cookie auth, and redirects. There is no corresponding server JSON login/refresh implementation.
3. **Authorization:** Android expects bearer-token authorization. Backend config only establishes form/session authentication; no bearer validator is found.
4. **Request binding:** API client sends JSON DTOs and methods/verbs such as PUT/PATCH/DELETE. Web controllers predominantly bind `@ModelAttribute`/`@RequestParam` on POST and redirect.
5. **Response contracts:** Android expects typed JSON DTOs (`PageDto<TaskDto>`, `OverviewDto`, `TokenResponse`, etc.). Web handlers generally return view names or redirects; a successful HTML response cannot decode as those Gson DTOs.
6. **CSRF/error behavior:** web chain retains default CSRF and form-login redirect behavior; Android sends no CSRF token and expects Retrofit typed responses/HTTP exceptions. No API-specific JSON exception/authentication handling was found. Exact responses for unmapped requests were not exercised.
7. **Operation ID:** Android adds `X-Service-Operation-ID` on many writes, but no backend idempotency handler was found in the searched source. It should not be assumed to provide deduplication.
8. **Notifications:** browser JSON polling (`GET /notifications/poll`) is not the Android paginated notification center, and no FCM device-token endpoints were found.

## Other API-related model mismatches and unverified areas

- `TandemApi.kt` DTO class definitions are in `ApiModels.kt`; backend has no corresponding JSON DTO/controller package found, so field-by-field serialization compatibility cannot be confirmed.
- Date/time formats, enum casing, nullable fields, pagination metadata, status codes, empty response bodies, validation envelopes, and whether responses use HTTP 204 are not defined by a server API contract in this workspace.
- `WorkspaceRepository.tasks` falls back to Room cache on `IOException`; non-IO Retrofit `HttpException` is not treated as offline fallback there. This is client behavior, not proof of server sync.
- Other external Render/API infrastructure may exist outside the repository. No DNS, network, deployment, or production endpoint was contacted.

## Recommended corrective architecture (not implemented)

1. Keep existing web controllers and session/CSRF behavior as the web adapter.
2. Add explicit `/api/v1/**` REST controllers with validated request DTOs, response DTOs, stable JSON error envelopes, documented pagination/status semantics, and service-layer reuse rather than exposing JPA entities or Thymeleaf forms.
3. Add a dedicated API `SecurityFilterChain` (ordered before web chain) for stateless bearer access tokens, refresh rotation/revocation, JSON 401/403 errors, and API rate limits. Scope API CSRF policy deliberately to bearer-only endpoints without disabling CSRF for the web chain.
4. Define backend support for `X-Request-ID` and `X-Service-Operation-ID` (idempotency semantics, persistence/retention, replay response) or remove the implied idempotency expectation from the client contract.
5. Generate/validate OpenAPI or equivalent contract tests against all 74 Retrofit declarations, including owner/action authorization, linked-resource ownership, and cross-account cases.
6. Make backend base URL explicit by build variant/environment; default debug to a local/staging backend and require a deliberate release endpoint selection. Confirm the chosen host serves the expected API before publishing.
7. Add contract/integration tests for Retrofit decoding, status/error bodies, refresh/logout/session revocation, CSRF/session coexistence, route authorization, and representative CRUD using isolated synthetic data.

## Questions / limitations

- Is the Render hostname in `build.gradle.kts` expected to serve an API implemented by a separate deployment not included in this workspace?
- Does infrastructure outside this repository add `/api/v1` proxy routes or an API gateway?
- What exact DTO/error/status contract and authentication policy is deployed at that host?
- What is the intended anonymous behavior for unmapped API routes under the custom no-handler matcher, and does Spring's resource handler resolve those requests?

These questions require deployment/infrastructure evidence or isolated runtime tests. No external host was contacted and no claim is made about its current state.
