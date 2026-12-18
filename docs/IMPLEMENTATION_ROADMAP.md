# TANDEM — Phase 1 Implementation Roadmap

**Planning baseline:** Render `main` commit `2ee3ec7`, Flyway V1–V12, PostgreSQL schema version 12.  
**Status:** Plan only. This document does not authorize implementation, production/Neon access, or migrations.  
**Product authority:** [PHASE_1_SPECIFICATION.md](archive/PHASE_1_SPECIFICATION.md). The Phase 0 audit and prior technical plan are historical source assessments; approved decisions in the specification supersede their open product questions.

## 1. Delivery strategy

Build an additive server-first platform in vertical slices. Keep the existing web application and login operational. First establish a reliable migration/test baseline and central authorization model, then add API authentication and APIs, then Android modules, cache and notifications. Do not start Android screens against unstable or unauthenticated endpoints.

Recommended fastest safe order:

1. Freeze and prove the V1–V12 baseline in an isolated PostgreSQL test environment.
2. Build the cross-cutting data foundation: permissions, owner/actor attribution, audit and Trash semantics. These affect every feature and are more expensive to retrofit.
3. Add token/device-session authentication and shared API infrastructure.
4. Deliver a small end-to-end slice: Dashboard + Tasks/Projects + Planner, including ownership/permission tests.
5. Deliver Habits, Focus and Insights.
6. Add unified notifications (server records, FCM, local scheduling, snooze/dismiss).
7. Complete admin/settings/Trash and remaining module navigation/security.
8. Add Room cache and revocation expiry behavior, then harden and release progressively.

Phase completion gates are reviewed before moving to the next phase. Migration SQL stays immutable after first deployment. Existing deferred module data and web behavior are preserved throughout.

## 2. API conventions and authorization contract

### 2.1 Common conventions

- Base path `/api/v1`; JSON DTOs only, never JPA entity serialization.
- Bearer access token on authenticated API routes. Refresh token is submitted only to auth refresh/logout routes and is rotated on each refresh.
- Request body identity fields `createdBy`, `updatedBy`, `role`, and permission flags are ignored/rejected; server derives actor and validates target owner.
- For a personal-resource route, owner defaults to the authenticated user's ID. Cross-user operations use a validated `ownerId` path/query field and a module/action grant. Admin may specify any active owner.
- A 404 may be used for inaccessible record IDs to avoid existence disclosure. A 403 is appropriate for a known module/action denial where revealing that policy is safe.
- Audit every administrative or cross-user operation, including reads, mutations, account changes and permission changes. Store actor/owner/resource/action/outcome metadata without sensitive record bodies or credentials.
- Successful cross-user Create/Edit/Delete without View returns `204 No Content`; never echo resource IDs/content in those cases. With View, create can return `201` and a DTO; read/list return DTOs only after View is checked.
- List endpoints have a bounded default page (recommended 25, hard maximum 100), stable ordering, and typed filters. Use a server-enforced upper date range for Insights and Planner.
- Mutation endpoints use optimistic concurrency (`ETag`/`If-Match` or a DTO version) when persistence supports it. Return `409` for stale writes.
- Errors use a stable problem response: `type`, `title`, `status`, `code`, `detail` (safe, no record contents), `fieldErrors`, `traceId`.
- Browser routes keep session auth and CSRF. Do not disable CSRF globally to support bearer APIs.

### 2.2 Endpoint inventory

| Method and path | Request/response DTO (key fields) | Authorization / behavior |
|---|---|---|
| `POST /auth/login` | `LoginRequest(email,password,deviceName,deviceId)` → `TokenPairResponse(accessToken,expiresAt,refreshToken,session)` | Public, rate-limited; generic credential errors; establish revocable device session. |
| `POST /auth/refresh` | `RefreshRequest(refreshToken,deviceId)` → rotated `TokenPairResponse` | Public to the refresh credential; single-use rotation/reuse detection. Revoke token family on reuse. |
| `POST /auth/logout` | `LogoutRequest(refreshToken,deviceId)` → 204 | Revoke current device session; idempotent. |
| `POST /auth/logout-all` | empty → 204 | Authenticated; revoke all refresh sessions for current account. |
| `GET /auth/sessions` | paged `DeviceSessionDTO(id,deviceName,createdAt,lastUsedAt,current)` | Current account only; exclude token material. |
| `DELETE /auth/sessions/{sessionId}` | 204 | Current account or admin; revoke target device session. |
| `GET /me` | `UserProfileDTO(id,email,displayName,timezone,preferences,...)` | Own profile; admin may use admin endpoint for another account. |
| `PATCH /me` | `UpdateProfileRequest(displayName,timezone,dateFormat,timeFormat,theme,...)` → `UserProfileDTO` | Own profile, validated; password changes use a dedicated endpoint and revoke refresh sessions per approved security policy. |
| `GET /dashboard/today?ownerId=&date=` | `TodayDashboardDTO(schedule,overdue,upcoming,priorities,habits,focusSummary,progress)` | View `INSIGHTS` and each underlying module for cross-user owner; no private aggregate leakage. |
| `GET /tasks?ownerId=&status=&priority=&projectId=&q=&sort=&page=&size=` | page of `TaskDTO(id,ownerId,title,description,priority,status,startAt,dueAt,category,tags,projectId,subtasks,version,...)` | View `TASKS_PROJECTS`; active rows only. |
| `POST /tasks?ownerId=` | `CreateTaskRequest(title,description,priority,startAt,dueAt,category,tags,projectId,recurrence,subtasks)` → 201 DTO or 204 | Create `TASKS_PROJECTS`; validate project/subtask parents belong to target owner or are explicitly permitted. |
| `GET /tasks/{taskId}?ownerId=` | `TaskDTO` | View at module and record level; attachment/history fields independently filtered if needed. |
| `PATCH /tasks/{taskId}?ownerId=` | `UpdateTaskRequest(fields...,version)` → DTO or 204 | Edit `TASKS_PROJECTS`; owner/action check in transaction; update actor set by server. |
| `POST /tasks/{taskId}/complete?ownerId=` | `CompleteTaskRequest(completed,version)` → DTO or 204 | Edit permission; idempotent state transition and task history actor. |
| `DELETE /tasks/{taskId}?ownerId=` | optional `DeleteReason` → 204 | Delete `TASKS_PROJECTS`; soft-delete only. No View needed; audit cross-user action. |
| `GET /projects?ownerId=&q=&page=` | page `ProjectDTO(id,ownerId,name,description,color,...)` | View `TASKS_PROJECTS`. |
| `POST /projects?ownerId=` | `CreateProjectRequest(name,description,color)` → 201 DTO or 204 | Create `TASKS_PROJECTS`. |
| `GET/PATCH/DELETE /projects/{projectId}?ownerId=` | `ProjectDTO` / `UpdateProjectRequest` / 204 | View/Edit/Delete `TASKS_PROJECTS`; project deletion must define task handling and use recoverable dependency semantics. |
| `GET /planner?ownerId=&from=&to=&view=` | `PlannerDTO(range,activities,classRoutines,linkedTaskSummaries,overlaps)` | View `PLANNER`; linked tasks/details require task View; bounded date range. |
| `POST /planner/activities?ownerId=` | `CreateActivityRequest(title,date,startTime,endTime,allDay,recurrence,reminder,taskId,...)` → 201 DTO or 204 | Create `PLANNER`; linked target IDs validated against owner and grants. |
| `GET/PATCH/DELETE /planner/activities/{id}?ownerId=` | `ActivityDTO` / `UpdateActivityRequest` / 204 | View/Edit/Delete `PLANNER`. Delete enters Trash. |
| `GET /class-routines?ownerId=` | `ClassRoutineDTO[](id,weekday,startTime,endTime,subject,room,instructor,color)` | View `PLANNER`; classes project into recurring calendar blocks without copied event rows. |
| `POST /class-routines?ownerId=` | `CreateClassRoutineRequest(...)` → 201 DTO or 204 | Create `PLANNER`; validate weekday and `endTime > startTime`. |
| `PATCH/DELETE /class-routines/{id}?ownerId=` | `UpdateClassRoutineRequest` / 204 | Edit/Delete `PLANNER`; delete is soft-delete. |
| `GET /habits?ownerId=&active=&page=` | page `HabitDTO(id,name,frequency,selectedDays,target,streak,...)` | View `HABITS_ROUTINES`. |
| `POST /habits?ownerId=` | `CreateHabitRequest(name,frequency,selectedDays,weeklyTarget,reminderTime)` → 201 DTO or 204 | Create `HABITS_ROUTINES`. |
| `GET/PATCH/DELETE /habits/{habitId}?ownerId=` | `HabitDTO` / `UpdateHabitRequest` / 204 | View/Edit/Delete `HABITS_ROUTINES`; history and child entries follow parent visibility/Trash policy. |
| `PUT /habits/{habitId}/entries/{date}?ownerId=` | `HabitEntryRequest(completed,note)` → entry DTO or 204 | Edit `HABITS_ROUTINES`; unique owner/habit/date; idempotent retry. |
| `GET /habits/{habitId}/history?ownerId=&from=&to=` | paged `HabitHistoryDTO` | View `HABITS_ROUTINES`; bounded date range. |
| `GET /focus/sessions?ownerId=&from=&to=&page=` | page `FocusSessionDTO(id,taskId,startedAt,completedAt,duration,interruptions,...)` | View `FOCUS`; task title requires task permission. |
| `POST /focus/sessions?ownerId=` | `StartFocusRequest(taskId,plannedSeconds,breakSeconds)` → 201 DTO or 204 | Create `FOCUS`; validate linked task separately. |
| `PATCH /focus/sessions/{id}?ownerId=` | `UpdateFocusRequest(action,pauseState,elapsed,...)` → DTO or 204 | Edit `FOCUS`; valid state transitions only. |
| `POST /focus/sessions/{id}/interruptions?ownerId=` | `InterruptionRequest(category,duration,notes)` → DTO or 204 | Create `FOCUS`; actor and owner attributed separately. |
| `GET /insights?ownerId=&from=&to=&granularity=` | `InsightsDTO(taskStats,planCompletion,habitConsistency,focusTotals,trends)` | View `INSIGHTS` plus access to modules aggregated; do not return exact values derived from inaccessible module data. |
| `GET /notifications?cursor=&unread=` | page `NotificationDTO(id,title,body,link,type,createdAt,readAt,snoozedUntil)` | Own account only; admin read of another account must be audited. |
| `POST /notifications/{id}/snooze` | `SnoozeRequest(until)` → updated DTO | Own notification; enforce supported maximum and quiet hours. |
| `POST /notifications/{id}/dismiss` | empty → 204 | Own notification; idempotent. |
| `GET/PATCH /notification-preferences` | `NotificationPreferencesDTO` / `UpdateNotificationPreferencesRequest(quietStart,quietEnd,timezone,channels,reminderDefaults)` | Own account. Validate IANA zone and quiet-hours ranges. |
| `POST /devices/fcm` | `RegisterDeviceRequest(fcmToken,deviceId,platform,appVersion)` → `DeviceDTO` | Authenticated account; replace/revoke token safely; never return raw token. |
| `DELETE /devices/{deviceId}/fcm` | 204 | Own account/device; revoke registration. |
| `GET /admin/users?query=&status=&page=` | page `AdminUserDTO(id,email,displayName,role,status,createdAt)` | `MASTER_ADMIN` only. |
| `POST /admin/users` | `CreateUserRequest(email,displayName,setupMethod)` → `AdminUserDTO` | `MASTER_ADMIN`; direct managed account workflow; invitations deferred unless dependency requires them. Use a one-time setup flow; never accept or return a password in the admin response. |
| `PATCH /admin/users/{userId}` | `UpdateUserStatusRequest(active,displayName)` → DTO | `MASTER_ADMIN`; deactivation revokes sessions/device access and is audited. |
| `GET /admin/permissions?ownerId=&viewerId=` | `PermissionSetDTO(ownerId,viewerId,modules[{module,view,create,edit,delete}])` | `MASTER_ADMIN` only. |
| `PUT /admin/permissions/{ownerId}/{viewerId}` | `UpdatePermissionSetRequest(modules[{module,view,create,edit,delete}])` → DTO | `MASTER_ADMIN`; missing grants deny; preserve existing explicit `can_view` as View during migration; audit before/after. |
| `GET /trash?ownerId=&type=&page=` | page `TrashEntryDTO(type,id,ownerId,label,deletedAt,deletedBy,restoreEligible)` | Owner sees own; admin can select any owner. Other users denied. |
| `POST /trash/{type}/{id}/restore?ownerId=` | empty → 204 | Record owner or `MASTER_ADMIN` only; restore only if eligible; audit. |
| `DELETE /trash/{type}/{id}/permanent?ownerId=` | `PermanentDeleteRequest(confirmToken,reason)` → 204 | Owner or admin; explicit confirmation, indefinite retention means no automatic purge; safe dependency/file cleanup and audit. |

Endpoints are a planning contract, not committed route definitions. Final OpenAPI schemas and API names should be frozen before Android integration tests begin.

### 2.3 Core DTOs

- `TaskDTO`: server ID, `ownerId`, title/description, priority/status, start/due timestamps with zone semantics, category, tags, project and child summaries, estimate/actual duration, version, timestamps. No actor IDs are client-writable.
- `ProjectDTO`: ID, owner, name/description/color, task counts filtered to authorized tasks.
- `PlannerDTO`: requested range, activities/class routines, occurrence IDs and local times, overlap warnings, only authorized linked-resource summaries.
- `PermissionSetDTO`: owner, viewer and fixed module/action booleans. No wildcard or implied actions; invalid module/action values reject.
- `TrashEntryDTO`: resource kind, ID, owner, safe display label, deletion time/actor, dependency summary and restore eligibility. Do not expose deleted contents to an unviewing actor unless owner/admin.
- `NotificationDTO`: stable ID/dedup key opaque to client, kind, generic/safe text, link, timestamps, read/snooze/dismiss state. Device tokens never appear.
- `ApiProblem`: status/code/title/trace ID plus safe field errors. Do not echo submitted credentials or protected record contents.

## 3. Migration strategy from verified V1–V12

### 3.1 Immutability and starting state

- Treat V1–V12 as immutable and verified for Render commit `2ee3ec7`. Do not edit, renumber, baseline over, repair, or re-run them on production.
- Create a disposable PostgreSQL 18.x test environment seeded by the exact V1–V12 chain and sanitized representative rows; test clean install and upgrade path independently.
- Keep database migration changes additive, transactionally safe where PostgreSQL permits, and forward-only once released. Back up PostgreSQL plus upload storage and rehearse restore before production rollout (which requires separate approval).
- New permissions preserve existing explicit `member_data_visibility.can_view=true` as View; all new Create/Edit/Delete values are false. No legacy hidden flag is converted into a grant. Existing admin module View overrides those item flags at runtime.
- Add `created_by` and `updated_by` as nullable for old records where actor cannot be verified. Populate only from verified history; leave unknown values null/UNKNOWN. New writes always set server-derived actor IDs.
- Add soft-delete state and actor/reason for in-scope resources without dropping legacy columns. Backfill existing deleted rows as deleted and preserve them in Trash. Do not invent historical deleter identity.
- Keep upload bytes untouched during migrations. Permanent-delete worker must be separate, retryable and run only after an explicit owner/admin action.

### 3.2 V13–V17 individual review

These migrations exist on another Git lineage and are not in the verified Render history. Inspect the exact SQL, source-code dependency, indexes/constraints, lock behavior, rollback implications, and data effects separately. Adopting one migration is not automatic approval to adopt the others.

| Existing migration | Current scope fit | Proposed decision/check before adoption |
|---|---|---|
| V13 invitation code hashing/revocation | Invitations are deferred unless essential. | Defer unless direct account creation cannot satisfy admin onboarding. If required, test legacy plaintext-code use/expiry/revocation and hash-only new codes. If selecting only some future changes, create a fresh canonical migration number after V12 with reviewed DDL; do not leave a gap that blocks later migrations. |
| V14 password reset tokens | Account/security functionality, but delivery mechanism is not established in approved scope. | Review whether secure account recovery is a release-one dependency. Verify token hash, one-time use, expiry, enumeration resistance, email delivery and logging. Do not adopt until delivery/security flow is implemented and tested. |
| V15 DB login rate limits and audit hash fields | Cross-user/admin audit is required; DB-backed throttling may matter for multiple instances. | Review rate-limit service and hash-chain writer/verifier together with SQL; prove existing audit rows remain unchanged and null hashes are handled. Consider as a separate, independently tested migration after baseline foundation. |
| V16 hot-path indexes | Performance improvement, not a functional requirement by itself. | Defer until query shapes exist; use `EXPLAIN` against representative sanitized data and measure write/storage cost. Select only indexes justified by the release query plan. |
| V17 optimistic-lock version columns | Useful for concurrent updates from web and Android. | Review JPA `@Version`, API 409 handling and all update paths. If accepted, apply only after confirming no V16 variant was applied; add version fields/defaults safely in a canonical sequence. |

**Version assignment rule:** Because V13–V17 are absent from the verified Render history, future migrations may start after V12. However, do not blindly cherry-pick a later-numbered migration while skipping earlier versions and expect to add the skipped lower version later. First approve the selected migration set, then produce a contiguous, immutable canonical sequence after V12. Existing SQL from another branch can inform the reviewed DDL; do not rewrite or alter the historical files in their source branch. Any selected/re-numbered SQL is a new migration artifact and must be tested and assigned a new checksum before release.

### 3.3 Schema work likely required

The following are migration requirements to design, not finalized DDL:

1. Four action grants per owner/viewer/module. Recommended default: add `can_create`, `can_edit`, `can_delete` to the V12 `member_data_visibility` table while retaining `can_view` and its owner/viewer/module uniqueness. This is the smallest additive change and preserves explicit view rows in place. Default new actions false, and remove legacy visibility fallback from the new authorization policy. A normalized action-row table is unnecessary for the fixed four-action set unless implementation discovers a concrete need.
2. New private-by-default cross-user action semantics and an explicit module registry for approved first-release modules.
3. `created_by`/`updated_by` nullable actor FKs for all in-scope mutable records; verified historical backfill only.
4. Missing task/project fields: projects, start/due time, subtasks/checklists, recurrence/tags where not already represented, with owner constraints and indexes.
5. Uniform Trash fields for in-scope tables currently hard-deleted, plus deleted actor/reason where practical. Existing soft-delete columns remain. Do not delete legacy module tables.
6. Trash dependency/restore metadata for aggregate children, and durable cleanup job/outbox status for permanently deleted attachment bytes.
7. Device sessions/refresh-token hashes, revocation/rotation metadata and FCM device registrations with unique account/device/token constraints.
8. Notification snooze/dismiss/quiet-hours and delivery dedupe/outbox metadata if existing `notifications` schema cannot safely represent them.
9. Optional optimistic-lock `version` columns only after reviewing V17 individually.

## 4. Ordered implementation phases and small engineering tasks

### Phase 0 — Baseline and delivery controls

**Depends on:** approved specification (this document) and verified migration reconciliation.  
**Exit gate:** reproducible local/staging build at the approved baseline; no production access.

1. Pin the implementation worktree to a reviewed branch derived from deployed commit `2ee3ec7`; do not merge `origin/main` migration files wholesale.
2. Capture current source/JAR migration file names and SHA-256 listing as an artifact manifest.
3. Create a disposable PostgreSQL 18 test database; run existing V1–V12 migrations only there and assert Hibernate validation succeeds.
4. Seed synthetic accounts/records/visibility grants/soft-deleted rows/attachments; record expected counts and relationships.
5. Add a repeatable test harness for Flyway clean-install and later additive-upgrade tests; no production URL in test config.
6. Establish test data policy: no production copies/secrets; upload fixtures synthetic.

### Phase 1 — Authorization, ownership, attribution and audit foundation

**Depends on:** Phase 0.  
**Exit gate:** full permission truth table, owner isolation and attribution tests pass before exposing new API resources.

1. Inventory every first-release resource, child, linked ID, repository query and mutation method; map to owner/module/action.
2. Define `AccessDecision(actor, owner, module, action, record)` service and central module/action registry.
3. Specify and test owner/admin bypass; cross-user default deny; exact explicit grant required.
4. Design and review additive action-grant migration; map existing explicit `can_view=true`; default other actions false.
5. Update service/repository design so list/detail/query and nested ID paths enforce module and record owner, not UI visibility.
6. Implement the hidden-flag rule in the policy model: explicit admin View grant makes module records readable despite legacy hidden flags; without grant, hidden flags do not grant access.
7. Add actor context propagation and update attribution for cross-user operations; reject spoofed identity fields.
8. Extend audit contract for all cross-user/admin operations, including reads, permission changes and account changes; exclude secrets and private payloads.
9. Add regression checks for existing user-owned data and retain current web behavior behind compatibility adapters.

### Phase 2 — Trash and data lifecycle foundation

**Depends on:** Phase 1 policy and approved resource inventory.  
**Exit gate:** owner/admin restore/permanent-delete rules and dependency behavior validated on PostgreSQL/filesystem fixtures.

1. Inventory current soft-delete and hard-delete paths across first-release entities.
2. Define aggregate boundaries and dependent-row behavior; preserve unrelated links.
3. Design additive soft-delete state for currently hard-delete resources; preserve current soft-deleted rows.
4. Implement normal-query exclusion and explicit Trash repository queries for all first-release modules.
5. Implement owner/admin-only restore; do not grant restore to cross-user Delete permission.
6. Implement explicit permanent deletion with confirmation, ownership/admin check and audit; no expiry job.
7. Preserve attachment bytes until permanent-delete commit; add retryable file cleanup and consistency checks.
8. Test partial failure/retry, FK ordering, aggregate restore, orphan prevention and count preservation.

### Phase 3 — API foundation and Android authentication

**Depends on:** Phase 1; Phase 2 rules finalized for API delete routes.  
**Exit gate:** versioned API auth and contract tests pass while current web login/forms remain functional.

1. Add API-specific Spring Security chain/filter for `/api/v1/**`; preserve session/CSRF web chain.
2. Define and implement login DTO/validation with generic errors and shared rate limiting.
3. Issue short-lived signed access tokens (recommended 10 minutes) and random rotating refresh tokens stored as hashes.
4. Add device-session list/revoke, logout, logout-all, refresh replay detection and account-deactivation revocation.
5. Add secure token redaction and audit events; verify tokens never appear in logs/URLs.
6. Add standard DTO mapping, validation, problem errors, pagination primitives and trace IDs.
7. Add API contract tests for 400/401/403/404/409/429 and prove no HTML login redirects leak to Android.
8. Add account profile/settings API while retaining existing web settings controller.

**Default assumption:** access TTL 10 minutes; refresh idle TTL 30 days and absolute TTL 90 days per device. Review these values during security implementation. Revoke a device session immediately; account deactivation and password change revoke all refresh sessions.

### Phase 4 — Core vertical slice: Dashboard, Tasks & Projects, Planner

**Depends on:** Phases 1–3 and approved schemas.  
**Exit gate:** native client can authenticate, display today's data, perform online task/planner workflows and pass cross-account adversarial tests.

1. Add migration design for task timing, projects, subtasks/checklists, recurrence/tags only where no current representation exists.
2. Implement owner-scoped task/project repositories with bounded filters and pagination.
3. Implement task/project DTO mapping, create/edit/status/delete and parent/child checks.
4. Implement Planner activities and class-routine DTOs, bounded ranges, recurrence projections and conflict detection.
5. Validate linked task/project/resource IDs independently; ensure cross-owner link injection is denied absent its own grant.
6. Implement dashboard aggregation from authorized repositories, never broad in-memory private-data aggregation.
7. Add API integration tests for each permission action and bodyless mutation without View.
8. Android: Compose navigation, auth state, Dashboard, task/project list/detail/edit, Planner day/week/month; loading, empty, offline-read and error states.
9. Confirm existing web forms still run through current domain services without behavior regression.

### Phase 5 — Habits, Focus and Insights

**Depends on:** Phases 1–4.  
**Exit gate:** each module is owner-scoped, action-authorized and tested with dates/time zones.

1. Add/review only required migration fields for custom task-independent habit frequencies/history.
2. Expose habit CRUD, entry upsert and bounded history DTO endpoints.
3. Expose focus session lifecycle and interruption endpoints with valid state transitions and task-link checks.
4. Add Insights endpoints that aggregate only authorized source modules and document metric definitions.
5. Add Compose habit tracking, focus timer/history and insights views.
6. Test streak/recurrence/time-zone boundaries, duplicate daily entries, concurrent focus changes and cross-user privacy.

### Phase 6 — Unified notifications and delivery

**Depends on:** stable Planner/Task/Habit API, account timezone and device sessions.  
**Exit gate:** server history remains authoritative; no duplicate notifications under local+FCM delivery.

1. Extend backend notification model only after checking V3/V7 schema; add dedup/outbox/device metadata additively if needed.
2. Implement authenticated FCM device registration, replacement, revoke, invalid-token cleanup and secure configuration outside Git.
3. Reuse server due-event rules; dispatch generic push events via retryable outbox after database commit.
4. Implement notification list, snooze, dismiss, quiet-hour preference endpoints and audit-sensitive ownership checks.
5. Android local reminder scheduler stores stable keys and uses server refresh as authority; reconcile/remove work after edits, delete, logout or permission revocation.
6. Use account timezone; test DST and timezone edits, quiet hours, duplicate delivery, retries, snooze and app closed.
7. Verify Android permission denied/allowed, reboot, Doze/background execution and lock-screen content policy on physical/emulated devices.

**Default assumptions:** quiet hours 22:00–08:00 local; snooze options 5/10/30 minutes. Send privacy-minimal FCM data; fetch protected details after app opens.

**Local scheduler default:** use one-time inexact `AlarmManager` alarms for due notifications and `WorkManager` for synchronization/rebuilding scheduled alarms after boot, timezone change or app data refresh. Assume up to five minutes of delivery jitter. Request exact-alarm capability only if product testing demonstrates that this tolerance breaks a core workflow and a separate review accepts the Android permission/Play policy implications.

### Phase 7 — User Management, Settings and Trash UI/API completion

**Depends on:** Phases 1–6.  
**Exit gate:** administrator can manage users/grants and owners can manage their Trash without any role/IDOR bypass.

1. Implement admin account creation/status/deactivation endpoints; do not make invitations a dependency unless direct account creation is insufficient.
2. Implement permission matrix editor and audit history; test each module/action toggle independently.
3. Implement owner/admin Trash listing, owner/admin restore and explicit owner/admin permanent delete.
4. Implement profile, timezone/date-time, theme, privacy, notification and device-session settings.
5. Hide excluded modules from Android primary navigation only; preserve server/web routes and storage.
6. Test admin UI/API role checks, direct URL/API denial, revoked sessions and audit completeness.

### Phase 8 — Room read cache and permission freshness

**Depends on:** stable API DTOs/auth and all first-release screens.  
**Exit gate:** offline reads are account-partitioned; no offline writes; stale cross-user cache is locked and revoked data removed after confirmation.

1. Define Room tables with account ID, owner ID, server ID, update/version, grant ID/epoch and last authorization validation.
2. Encrypt/protect local storage and credentials; separate database/cache by account or hard partition every query.
3. Implement online refresh and cache replacement; mutations are disabled offline and never queued.
4. Apply 15-minute cross-user authorization validation lease by default; lock those cached rows after expiry until online validation.
5. On confirmed revocation/deactivation/logout, delete inaccessible cross-user cache rows, related thumbnails and scheduled local notifications.
6. On account switch, lock then clear/account-partition private rows; test process death and multiple accounts.
7. Test airplane mode, clock manipulation, expired token, refresh failure, stale grant, re-grant and network retry deduplication.

### Phase 9 — Release hardening and rollout

**Depends on:** all previous phases.  
**Exit gate:** staging backup/restore and migration drill pass, web and Android workflows pass, product owner approves release.

1. Run full backend tests, API contract tests, PostgreSQL migration upgrade tests and Android unit/UI/device suite.
2. Test additive migration from V12 synthetic dataset with row counts, FK checks, preserved soft-deletes, visibility grants and file hashes.
3. Run security review for IDOR, permission revocation, refresh rotation, rate limiting, CSRF, attachment access and admin controls.
4. Verify monitoring/redaction for API errors, audit, FCM failures and token/session behavior.
5. Rehearse backup restore including uploads and exact application artifact in staging.
6. Prepare versioned deployment notes and rollback/forward-repair procedure; do not attempt destructive schema rollback after writes.
7. Release behind capability flags; keep web app and hidden-feature data operational.

## 5. Testing strategy and acceptance matrix

| Area | Critical tests |
|---|---|
| Permissions | Owner full access; admin full access; missing grant denied; View/Create/Edit/Delete independent; View does not imply mutation; mutation does not imply View; hidden flag overridden by admin module View; exact owner/module/record checks; revoke then immediate next-request denial. |
| Ownership/actor | Client cannot spoof owner/creator/updater; delegated create records target owner and real actor; verified historical actor remains; unknown history stays NULL/UNKNOWN; every admin/cross-user mutation produces audit event. |
| Trash | Delete soft-deletes and active queries omit row; owner/admin restore only; delegated Delete cannot restore; indefinite retention/no purge; explicit permanent delete only; dependency restore preserves unrelated data; attachments remain until permanent deletion; cleanup retry safe. |
| Authentication | Existing web form login and CSRF unchanged; access token expiry; refresh rotates; old token replay revokes family; logout/device revoke/logout-all; inactive account blocked; account switch/cache isolation; brute-force throttling. |
| API | DTO validation; stable problem responses; paged query limits; no HTML redirect; bodyless response for mutation without View; no record details in errors; duplicate create idempotency; stale write returns 409. |
| Notifications | FCM token lifecycle; local and push dedupe; snooze/dismiss; quiet hours; timezone/DST; app closed/background/reboot; permissions denied; stale permission cancels cross-user local alerts; invalid token retry/deactivation. |
| Sync/cache | PostgreSQL authority; offline read works; writes disabled offline; 15-minute cross-user lease locks stale rows; revocation confirmation removes them; account partition, reconnect refresh, retry no duplicates. |
| Database | V1–V12 immutable; clean install; additive migration from V12; preserve row counts/relationships, explicit visibility grants, actor evidence, deleted rows and attachment checksums; migration checksum recording; Hibernate validate. |
| Regression | Existing web auth, dashboard, tasks, goals, planner, routine, settings, admin, notification and file flows continue; excluded modules/data remain available in existing backend/web. |

Use disposable PostgreSQL for migration/integration tests. CI must not receive production/Neon credentials. No test in this plan should run migrations against production.

## 6. Dependencies and critical risks

### Dependencies

- Render log and migration reconciliation determine the base commit/version; all work begins from V1–V12 at `2ee3ec7`.
- Permission model and owner/resource registry precede cross-user REST endpoints and Android cache.
- Task/project schema and Planner API precede dashboard's schedule summary.
- Device-session authentication precedes FCM token registration and Android API use.
- Stable DTO IDs/owner/permission metadata precede Room cache.
- Trash dependency policy precedes delete endpoints and attachment cleanup.
- FCM project/service-account secret delivery and Android package registration precede push testing.

### Critical risks and mitigations

1. **Cross-user data leak/IDOR:** central policy and repository constraints; security matrix tests for every action/resource/nested ID.
2. **Legacy visibility data loss:** explicit V12 view grants become View=true; other actions false; compare counts before/after migration.
3. **Legacy hidden flag conflict:** explicit module View must override flag; test repositories and detail APIs, not only UI.
4. **Migration branch drift:** V13–V17 not deployed; V16 historical collision. Review and create a contiguous canonical post-V12 sequence; never rewrite V1–V12 or reuse an applied version.
5. **Unknown actor attribution:** do not infer; leave unverifiable historical actors null/UNKNOWN.
6. **Trash/filesystem atomicity:** preserve files until explicit permanent delete; retryable cleanup and backup/restore tests.
7. **Refresh token compromise:** hashed rotating tokens, short access TTL, replay detection, device revocation, TLS, secret redaction.
8. **Offline revocation:** remote revocation cannot arrive while offline; lock cross-user cached data after 15 minutes without validation, then remove after server confirms revocation.
9. **Notification duplicates/privacy:** stable IDs/outbox/local schedule reconciliation; generic push payload and authorized fetch.
10. **Scope creep:** keep the nine approved modules; defer weekly plans, advanced time tracking, exports and invitations unless an essential dependency is demonstrated.
11. **Web regression:** additive API/security chain and MVC regression suite; preserve current session/CSRF behavior.

## 7. Phase approval checkpoints

Approval requested after each concrete review artifact, not before work is made reviewable:

1. Baseline test harness and resource manifest.
2. Permission/ownership/Trash domain and migration design.
3. Security token/API contract.
4. Core API vertical slice and Android demo.
5. Notification design/device demo.
6. Sync/cache revocation demo.
7. Release candidate, backup/restore and rollout plan.

No phase authorizes production/Neon inspection or changes implicitly. Any production read/write or migration remains a separate explicit action and approval.
