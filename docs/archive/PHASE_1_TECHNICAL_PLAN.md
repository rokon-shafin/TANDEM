# TANDEM — Phase 1 Technical Plan

**Purpose:** Compatibility and implementation planning against the Phase 1 product direction.  
**Scope:** Read-only source, Git-history, and documentation review. No application source, database schema, migration, production setting, or data was changed. No database (including Neon) was accessed.  
**Specification source:** The approved requirements are now recorded in `docs/PHASE_1_SPECIFICATION.md` and the implementation sequence is in `docs/IMPLEMENTATION_ROADMAP.md`. This report remains the technical compatibility snapshot; where earlier questions conflict with approved decisions, the specification and roadmap supersede them.

> **Status update:** The approved decisions are now consolidated in [PHASE_1_SPECIFICATION.md](PHASE_1_SPECIFICATION.md), and execution order is in [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md). These documents supersede the earlier open questions and conditional proposals below. The supplied complete Render startup log verifies deployment commit `2ee3ec7`, schema V1–V12; the earlier V18 report is not representative of that deployment.

## 1. Executive summary

TANDEM has a usable Spring Boot/Thymeleaf productivity application, PostgreSQL persistence, account login, a global `MASTER_ADMIN`, owner-linked records, a coarse pairwise module visibility feature, and domain services for much of the requested productivity behavior. Those pieces are reuse candidates. The current application is not yet compatible with the target product's security and client architecture: it has no general versioned REST API, no Android bearer-token authentication, no independent View/Create/Edit/Delete grants, and legacy sharing behavior that is not private-by-default across all modules. It also has inconsistent delete/restore semantics and does not persist creator/editor identities on every owned record.

The most important release risks are authorization-by-query consistency, branch migration drift, and preserving attachment bytes alongside database records. The supplied complete Render startup log verifies V1–V12 at commit `2ee3ec7`, schema version 12, and successful initialization. Git-tracked alternate history contains V13–V17, none of which is part of that deployed migration history. The earlier V18 report is not representative of the verified Render deployment; its origin remains outside this review. Do not make migration decisions from the highest version number alone.

Recommended approach: retain current MVC behavior; start from the verified Render V1–V12 baseline; introduce the approved centralized server-side policy and additive persistence changes with PostgreSQL integration tests; then build `/api/v1`, first-party token authentication and the native Android client. The detailed sequence and phase gates are in `docs/IMPLEMENTATION_ROADMAP.md`. This report remains a compatibility assessment and does not authorize production migration.

## 2. Requirement-to-code compatibility table

“Implemented” means the current source appears to satisfy the requirement within its current web-app scope. It does not claim end-to-end or production verification. The Phase 0 audit reviewed tests but did not run them.

| Requirement | Current evidence | Status | Compatibility work / caveat |
|---|---|---|---|
| Independent accounts and login | `UserAccount` unique email/password hash/role; `AuthController`; `RegistrationService.register`; invitation use is locked in `InvitationRepository.findByCodeForUpdate` | **Partially implemented** | Accounts exist, but legacy member sharing defaults vary by module. Enforce private-by-default cross-user access; migrate existing explicit visibility grants to View only and deny other actions by default. |
| Central admin manages accounts and all data | `UserAccount.Role.MASTER_ADMIN`; `AdminController`, `AdminCleanupController`; service-level admin guards (e.g. `TaskService.softDelete`, `GoalService.softDelete`) | **Partially implemented** | Global admin exists and has broad powers, but complete cross-module create/view/edit/delete, account lifecycle, audit coverage, and Trash management are not uniformly expressed by one policy. Preserve system-wide role unless a product decision changes it. |
| User owns own data; other-user access denied by default | Most major entities have `owner_id`; ownership checks in `TaskService.requireOwnerOrAdmin`, `GoalService.authorize`, `ScheduleService.requireOwnerOrAdmin`, `FocusSessionService.authorize` | **Partially implemented** | The current owner model is useful, but repository/service query patterns and legacy-visible flags permit cross-user reads. Scope all reads and writes by principal, owner, module/action permission, and item state. |
| Pairwise module access | `MemberDataVisibility` and `MemberDataVisibilityService`; V12 unique `(owner_id, viewer_id, module)` | **Partially implemented** | Stores one `can_view` bit only. It cannot represent independent Create/Edit/Delete and is limited to a static module list. Existing fallback uses legacy flags when no explicit row exists. |
| View/Create/Edit/Delete independently | No corresponding four-action grant model found; `MemberDataVisibilityService.save` writes visibility only | **Missing** | Introduce the approved server-side action policy. Mutations do not imply View; without View, successful mutation responses are bodyless. |
| Check module and individual record authorization on every operation | Scattered service checks, repository predicates, legacy `hidden_from_members`/`shared` flags, and `FeatureAccessInterceptor` | **Partially implemented** | No single policy context is passed through every controller/service/repository path. Audit nested IDs and linked entities. Re-check authorization on each request, not only at list time. |
| Admin and cross-user actions are audited | `AuditLog` used in selected cleanup operations; `AdminController` logs selected admin actions | **Partially implemented** | No evidence that every permission update, cross-user read/write, restoration and account action is audited consistently. Record actor/owner/resource/action/outcome without sensitive payloads. |
| `owner_id`, `created_by`, `updated_by` accountability | Owner is present on many entity types. Actor fields exist in `TaskHistory`, `GoalProgressHistory`, `Activity`; `Invitation.createdBy` | **Partially implemented** | Ownership does not identify who created/edited on behalf of another owner. `TaskRecord` has no creator/updater. Add actor identity consistently to in-scope records; preserve verified historical actors and leave unverifiable actors NULL/UNKNOWN. |
| Today dashboard and core productivity | `DashboardController`, dashboard services/templates, task/goal/planner/habit/focus services | **Partially implemented** | Browser-oriented dashboard exists. Need endpoint DTOs, bounded queries, native interaction and defined metric semantics. |
| Tasks/projects and requested task model | `TaskRecord`, `TaskService`, `TaskRepository`, `TaskController`; task title, description, category, priority, status, deadline, estimated/actual minutes, history | **Partially implemented** | Existing tasks have no start/due time, project grouping, subtasks/checklists, recurrence, tags or task-level reminder model visible in `TaskRecord`/V1. Scheduled activities can link to tasks but do not supply all task semantics. Add only the approved core fields while preserving existing task rows. |
| Planner/calendar/class routines, recurrence, conflict detection | `ScheduledActivity`, `ScheduleService`, `CalendarController`, `PlannerController`, `ClassRoutine`, `ClassRoutineService`; V6/V7 tables | **Partially implemented** | Strong reusable web/domain baseline. No Android API; validate owner and linked task/goal permissions; recurrence/time-zone/DST behavior needs integration tests. Existing class routines and scheduled activities are separate models and need a non-duplicating calendar projection. |
| Habits and history/streaks | `HabitService`, `Habit`, `HabitEntry`, V7 | **Partially implemented** | Core behavior exists; verify all list and mutation queries are bounded and authorized. Habits are grouped under Habits & Routines; class routines remain a separate Planner capability. |
| Focus/Pomodoro and interruption history | `FocusSessionService`, `FocusSession`, `DistractionEntry`; V3/V7/V9 | **Partially implemented** | Reuse domain logic; test timer state/concurrency and ownership. Do not expose entity serialization. |
| Insights and reporting | `AnalyticsController`, analytics services, `ReportController` | **Partially implemented** | Web summaries/CSV exist; define stable API DTOs and metric semantics. Analytics must not aggregate inaccessible owners' rows. |
| Native notification delivery and preferences | `NotificationService`, `NotificationController.poll`, `notifications.js`, `service-worker.js`; scheduled tasks enabled in `TandemApplication` | **Partially implemented** | Server persists/polls in-app notices while web is open. There is no native FCM delivery/device-token flow. Add both FCM and Android local reminders with server-authoritative history and deduplication. |
| User/admin settings | `ProfileController`, `AppearanceController`, `SystemManagementController`, `UserAccount` preference columns | **Partially implemented** | Web settings exist. Password/security, notification quiet hours and client date/time preferences need API contract and completeness review. |
| Trash, restore, permanent delete, retention | Task/goal/journal/challenge use soft-delete/restore in part; other services hard-delete; `AdminCleanupController` handles a subset | **Partially implemented** | No uniform Trash model or dependency handling. Restore must be owner/admin only; permanent deletion explicit owner/admin only; retention indefinite. Attachments currently remove bytes during deletion, defeating restore. |
| Native Kotlin/Compose app, Room, Navigation, WorkManager | No Android project/module found in the audited checkout | **Missing** | This is a planned separate client; do not start until API/auth contract and server permissions are stable. |
| `/api/v1`, DTOs, pagination and JSON errors | No general `@RestController` or `/api/v1` namespace. Limited JSON polling/theme routes, CSV export, file stream; global MVC errors render HTML | **Missing** | Keep MVC controllers as web adapters; add versioned REST adapters, explicit DTOs, validation, bounded paging/filtering, and stable error schema. |
| Android access/refresh token authentication | Current `SecurityConfig` uses form login and persistent remember-me web cookies | **Missing** | Implement first-party short-lived access tokens, rotating refresh tokens, device sessions and revocation; keep web login and do not reuse remember-me cookies. |
| Offline read cache and server-first synchronization | No Android Room project or sync API in this checkout | **Missing** | No offline writes. Partition Room by account/owner, lock cross-user cache at the 15-minute validation lease, and remove revoked rows after server confirmation. Add idempotency for retried requests. |

### Approved first-release scope

Keep the nine approved modules: Dashboard, Tasks & Projects, Planner (including class routines), Habits & Routines, Focus, Insights, Notifications, User Management and Settings. Hide achievements, challenges, separate journal, knowledge, learning paths and AI from Android primary navigation only. Weekly planning, advanced time tracking, exports and invitations are deferred unless an essential dependency is demonstrated. Preserve their data and existing behavior.

## 3. Existing components that can be reused

| Component | Reuse plan | Important limitation |
|---|---|---|
| `UserAccount`, `AuthController`, `RegistrationService`, `Invitation` | Retain existing account identities, credential hashes, account lifecycle foundation and invitation concepts | Current session/remember-me authentication is browser-only; invitations are not workspace memberships or granular data permissions. |
| Domain services: `TaskService`, `GoalService`, `ScheduleService`, `ClassRoutineService`, `HabitService`, `FocusSessionService`, `WeeklyPlanService`, `NotificationService`, `AttachmentService` | Keep business rules and expose them via REST adapters after authorization review | Many services accept a `UserAccount` but make per-service assumptions; add an explicit actor/target owner policy and avoid duplicating rules in controllers. |
| Spring Data repositories | Reuse appropriate entity persistence and query fragments | Add owner-scoped, bounded, permission-aware query methods; avoid broad `findAll` plus Java filtering for API paths. Existing visibility JPQL must not be assumed equivalent to the four-action policy. |
| `MemberDataVisibility` and `MemberDataVisibilityService` | Reuse pairwise owner/viewer concept, module registry concept, and admin settings UI ideas | Existing one-bit view + legacy fallback cannot simply be extended as if it were a complete policy. Migrate behavior carefully and define default-private semantics. |
| `TaskHistory`, `GoalProgressHistory`, `Activity`, `AuditLog` | Reuse for domain history and admin activity where their semantics match | They are not a universal immutable audit trail; define what to retain and ensure actor and owner are both captured. |
| `Notification`, `NotificationService` scheduled event creation/dedup | Reuse notification content generation, database history, timezone-aware scheduling and dedup model | Delivery remains web polling. Push delivery needs device registrations, FCM sender/retry lifecycle, and user/device preferences. |
| `ScheduledActivity.occursOn`, schedule conflict/suggestion logic | Reuse recurrence and conflict behavior after tests | Define recurring occurrence identity, reminder dedupe, local time semantics, DST and reschedule handling for Android. |
| Flyway V1–V12 in this checkout | Preserve as immutable history for this branch; use an isolated DB to test new additive migrations after lineage resolution | Other Git refs contain V13–V17. Never copy or renumber migrations blindly or run anything against production/Neon as part of planning. |

## 4. Components requiring modification

1. **Authorization boundary:** current checks are distributed among `SecurityConfig`, `FeatureAccessInterceptor`, service methods, repositories and templates. Add one policy API that receives actor, target owner, module, action, and record (if applicable), and make services enforce it. Route hiding is UX only.
2. **`MemberDataVisibility`:** expand from `can_view` to an explicit permission representation for View/Create/Edit/Delete, maintaining owner/viewer/module uniqueness. Preserve a compatibility adapter until all existing routes use the new policy. Do not silently interpret old `can_view=false` as a mutation grant or vice versa.
3. **All cross-user repositories/services:** change list/detail/mutation authorization to exact owner scope and action policy. Review `TaskRepository`, `GoalRepository`, `ScheduledActivityRepository`, and any service that loads broad lists. Linked task/goal/class/attachment IDs need their own authorization and same-owner/allowed-owner checks.
4. **Entity accountability:** distinguish target owner from authenticated actor on create/update/delete. `@PrePersist`/`@PreUpdate` can maintain timestamps, but they do not identify the actor; use explicit service actor assignment or audited domain events. Must be consistent for all first-release owned entities.
5. **REST error/security adapters:** current `GlobalExceptionHandler` renders HTML. Add JSON validation/auth/not-found/conflict responses for API only without changing current MVC response behavior. Ensure API authentication failures are JSON and never redirect to login.
6. **Pagination and filters:** make collection APIs bounded, stable sorted, and owner/action scoped. Retain existing web pagination/limits where possible.
7. **Delete/restore flows:** use a consistent soft-delete lifecycle, owner/admin-only restore, explicit owner/admin permanent deletion and indefinite Trash retention. File bytes must be retained until permanent deletion.
8. **Notification delivery:** retain server-side event generation and implement both Android local scheduling and FCM, with stable occurrence/idempotency keys so the same reminder is not presented twice.
9. **Account management:** define suspend/deactivate behavior across browser sessions, refresh tokens, device tokens, cached data and owned content. Existing `AccountStatusFilter` protects browser session requests but cannot revoke future mobile tokens on its own.

## 5. Missing components

- Native Android application: Kotlin, Compose, Navigation Compose, Room, WorkManager, secure credential storage, notification permission handling, FCM integration.
- Versioned `/api/v1` REST layer with request/response DTOs, validation groups where useful, stable problem/error format, page/filter/sort contracts, and API docs/contract tests.
- Android-specific access/refresh token issuing, rotation, revocation, device/session listing, logout-all and password-change invalidation policy.
- Granular owner-viewer-module action grants for View/Create/Edit/Delete and a policy evaluator enforcing them uniformly.
- Default-private cross-user behavior for all resource families, with an explicit legacy visibility compatibility/backfill plan.
- Universal creator/updater attribution and audit coverage for cross-user reads/writes and administrative operations.
- A consistent Trash model for all in-scope owned record types, including restore/permanent-delete/retention and dependency policy.
- Device registration and FCM delivery infrastructure if closed-app push is required: token registration, invalid-token cleanup, retries/backoff, deduplication, delivery result, and no secrets in Git.
- Room cache invalidation/authorization-version strategy so stale cross-user data is not readable after grant revocation.
- Disposable PostgreSQL integration environment proving migration upgrade, query scope, FK behavior and preservation from a sanitized pre-existing dataset.

## 6. Permission architecture proposal

### 6.1 Policy dimensions

Use a single backend policy decision with these inputs:

`actor (authenticated account) + target owner + module/resource type + action + resource ID/state`

Rules, in order:

1. Reject unauthenticated, inactive, or invalid-token actors before resource lookup where possible.
2. If actor is the global `MASTER_ADMIN`, allow all supported actions, subject to system invariants and auditable admin operations.
3. If actor owns the resource, allow their own normal actions; deletion should enter Trash, not physically delete.
4. Otherwise require an explicit grant for the exact `(owner, viewer, module)` and exact action. Missing rows deny. There is no fallback to `hidden_from_members`, `shared`, routine-visible defaults, or feature access for the new API.
5. For an existing item, validate that the requested item belongs to the target owner and its effective module. Do not authorize from a caller-supplied owner ID alone. Validate linked IDs independently and prevent cross-owner link injection unless expressly allowed.
6. Record administrative and cross-user operations, including protected reads, mutations, account changes and permission changes, with actor ID, target owner ID, module/resource where applicable, action, timestamp and outcome. Do not log sensitive record bodies or credentials.

`feature_access` remains a feature/module availability gate; it is not data authorization and must not grant data actions. An administrator-granted module View overrides existing item-level hidden flags for that module. Legacy hidden flags do not create permissions or block the explicit grant. This is approved, not an open question.

### 6.2 Recommended persistence shape

Practical default: add `can_create`, `can_edit`, and `can_delete` to the existing `member_data_visibility` rows, preserving `can_view` and the owner/viewer/module key. This avoids copying V12 view grants to a second table and keeps the additive migration small. The Java entity/service can adopt a permission-oriented name/API while the database table remains for compatibility. Default the new actions to false. Retain old explicit grants as-is; remove legacy fallback from authorization for the new API.

Alternative: a normalized action-row table may be reconsidered only if a need for dynamic actions appears. It adds rows and a data-copy/cutover plan without a current requirement; do not choose it by default for this release.

Do not use enum/string action lists stored in one text column; database constraints and querying become weaker. Enforce valid modules/actions in both API validation and database constraints where migration lineage permits. Avoid introducing workspaces: Phase 1 explicitly says no mandatory shared workspace.

### 6.3 Approved permission semantics

- Create under another user's owner: set `owner_id` to target and `created_by` to actor. Create/Edit/Delete are independent of View; when View is denied, successful mutations return a bodyless response and no record fields.
- Delete by a delegated actor is soft-delete. Restore is permitted only to the record owner or central administrator. Permanent delete is a separate explicit owner/admin action; Trash retention is indefinite.
- Approved module boundaries: subtasks, checklists, task history and task attachments use `TASKS_PROJECTS`; planner activities and class routines use `PLANNER`; linked task details require `TASKS_PROJECTS`; Insights access is separate and does not grant source-record access. See the fixed first-release module registry in `docs/PHASE_1_SPECIFICATION.md`.

## 7. Ownership and accountability

`owner_id` is already common, but ownership is not the same as actor identity. `TaskRecord` maps owner and created/updated timestamps but no creator/updater. `ScheduledActivity` similarly maps owner and timestamps. `TaskHistory.actor`, `GoalProgressHistory.actor`, and `Activity.actor` capture some actions; `Invitation.createdBy` captures the inviter. `UserAccount` has only account creation time. This is insufficient for delegated writes.

Plan:

- Define a canonical audit contract (`owner`, `actor`, `resource`, action, timestamp, correlation/request ID, outcome); preserve existing domain histories as domain histories.
- For frequently updated records, consider explicit `created_by` and `updated_by` foreign keys, with created_by immutable and updated_by changed on every successful mutation. Store nullable `created_by` for legacy rows if historical actor is unknown; never fabricate an actor.
- For immutable event/audit records, keep `owner_id` and `actor_id` distinct. Record admin view access only if the privacy/audit policy requires it; cross-user create/edit/delete and permission changes must be auditable per spec.
- Every write must set `owner_id` server-side from validated authorization context. Do not trust `owner_id`, `created_by`, `updated_by`, role or permissions from Android input.
- Add tests for owner==actor, admin actor on another owner's data, member actor on delegated data, and attempted spoofing of all identity fields.

## 8. Deletion and restoration review

Current behavior is inconsistent. `TaskService.softDelete` and `GoalService.softDelete` require Master Admin, set `deleted_at`, and write history/audit. `JournalService.delete` and `ChallengeService.softDelete` also soft-delete; `AdminCleanupController` exposes only tasks, goals, challenges, journals, attachments in its generic cleanup routes and restores only eligible types. Other paths hard-delete through repositories: `HabitService.delete`, `LearningPathService.delete`, `KnowledgeService.delete`, `ScheduleService.delete`, and `ClassRoutineService.delete`. Some modules have no soft-delete field. `AttachmentService.delete` soft-deletes metadata but also immediately removes file bytes, so its record cannot be fully restored. These findings are direct source observations, not production behavior verification.

Consistent Trash plan:

1. Use the approved first-release modules and indefinite-retention policy; document the resource/dependency inventory before implementation.
2. Build an inventory mapping resource → owner → dependencies/children → current delete path → current history/audit → file payload.
3. Use a uniform deletion state (timestamp and deleting actor/reason or equivalent event) and restore state, with normal queries excluding trashed rows. For relationship-owned children, define cascade-to-trash vs detach semantics; do not rely on FK cascade to implement user-visible restore.
4. Make API delete authorize `Delete` and soft-delete. Restore is owner/admin only, independent of delegated Delete. Both are auditable.
5. Keep permanent delete separate, explicit, owner/admin-only and audited. Trash retention is indefinite; no automatic purge. It must handle child rows, FKs, attachment bytes, notifications, histories and external references safely.
6. File deletion cannot be made atomic with a PostgreSQL transaction. Quarantine/retention and retryable cleanup are safer than deleting bytes before metadata commit. Back up both DB and upload directory.
7. Ensure lists, counts, search, planner occurrences, exports, notifications and analytics do not surface deleted rows unless explicitly querying Trash.

Do not add migration fields until exact source/database lineage is resolved and a sanitized existing dataset is available for compatibility tests.

## 9. Notification and Android integration plan

### Reusable behavior

`TandemApplication` enables scheduling. `NotificationService` generates persisted notifications for upcoming tasks/goals, incomplete tasks, scheduled activities, and habits, using account/activity time-zone preferences and deduplication keys. `NotificationController.poll` and `notifications.js` provide browser polling; `service-worker.js` handles install/activation/click, not a push subscription. This means server events can be persisted while the server is running, but a closed browser does not receive a native notification from the current client. No current evidence shows FCM or device registration.

### Android design

- Local notifications: Android WorkManager or AlarmManager policy must be chosen for timing precision, battery restrictions, reboot restoration and exact-alarm permission. WorkManager is appropriate for deferrable work, not exact minute scheduling. The client should schedule only items it has permission to cache and clear/update scheduled work on sync/revocation.
- Server push: FCM is required. Add authenticated device-token registration and per-account/device preferences; send minimal payload and fetch protected detail through `/api/v1`. Do not put sensitive task text in a push payload by default.
- Android local notifications are also required for scheduled reminders; coordinate both channels with stable occurrence IDs to prevent duplicates.
- Prevent duplicates between local and FCM reminders using stable notification IDs derived from account/resource/occurrence/reminder type. Honor quiet hours and timezone/DST changes server-side and client-side consistently.
- Reuse `NotificationService` content and due-time rules, but introduce a delivery interface/outbox so DB persistence and external FCM side effects are not coupled in one transaction. Retry transient failures, deactivate invalid device tokens, and keep in-app notification history.
- Test app foreground, background, force-stop, reboot, denied notification permission, offline, DST/time-zone changes, duplicate delivery, account switch, and access revocation. Actual Android device verification remains required.

## 10. REST API and Android integration plan

### Backend API contract

- Add `/api/v1` controllers as transport adapters, not replacements for existing MVC routes. DTOs must be explicit; do not return JPA entities or lazy relationships.
- Use request DTO bean validation and response DTO mapping. Define a stable JSON error structure for validation, unauthenticated, forbidden, not-found, conflict/stale write, rate-limit, and server errors. Avoid leaking whether an inaccessible cross-user record exists where that enables IDOR enumeration.
- Define cursor or page-based pagination, deterministic sorting, filtering, date/time formats, timezone interpretation, recurrence behavior and limits. Cap page sizes and use DB-side predicates.
- Every endpoint should call vetted domain services with a server-derived actor and target owner, and every service mutation should run transactionally with its authorization check inside the same transaction or using a safe revalidation strategy.
- Keep web CSRF protection for session-authenticated forms. Define a separate API security chain or carefully scoped bearer filter; do not globally disable CSRF. Restrict CORS to actual clients if applicable; a native Android client does not need browser CORS.
- Version breaking API changes independently from web routes. Add OpenAPI/contract documentation only after schemas are defined.

### Authentication

Current `SecurityConfig` uses form login and persistent remember-me services, with CSRF defaults intact. Existing BCrypt password hashes are reusable. Android uses the approved first-party short-lived access-token and rotating refresh-token design with device sessions and revocation. Do not reuse remember-me cookies, expose tokens in logs, or store refresh tokens in plaintext on the server.

### Android/local cache

- Kotlin + Jetpack Compose + Navigation Compose; Room as read cache; WorkManager for refresh and deferrable background work; platform secure credential storage.
- PostgreSQL remains authoritative; initial mutations require internet. Store a server record ID, owner ID, update/version token and permission/cache epoch in local rows. On login/account switch, clear or partition user cache.
- Lock cross-user cached data when its permission-validation lease expires; after revocation is confirmed by the server, remove inaccessible records and local reminders. Recommended initial lease is 15 minutes, as documented in the approved specification. Android cannot learn remote revocation while disconnected.
- Use idempotency keys for create retries and stable server IDs; refresh after network reconnect. Since offline editing is excluded, no client-wins merge is needed in release one, but server conflict handling remains necessary for concurrent online edits.

## 11. Database and migration risks

### Verified repository facts

- Current checked-out `HEAD` is commit `2ee3ec7` on `codex/mobile-layout-todo`; current source migration directory contains V1–V12.
- `git ls-tree` of tracked commit `87e0238` (`origin/polish/p2-rebased`) contains V1–V17. Git history shows commits introducing V13 invitation-code hashing/revocation, V14 password reset tokens, V15 security hardening, V16 hot-path indexes and V17 optimistic locking. V17 adds version columns for tasks, goals, habits and scheduled activities.
- The subsequently supplied complete Render startup log reports deployment branch `main`, commit `2ee3ec7`, 12 validated migrations, PostgreSQL schema version 12, no pending migration, PostgreSQL 18.7 and successful initialization. This establishes V1–V12 as the verified Render baseline; the previous V18 report is not representative of that deployment.
- `docs/REBUILD_NOTES.md` separately references a user-provided startup log validating 10 migrations. These conflicting historical reports reinforce that logs may come from different checkouts/builds/environments.
- `pom.xml` configures Flyway and PostgreSQL; `application.properties` enables Flyway. No database connection or history query was performed by this review.

### Unresolved questions

The supplied Render startup log verifies V1–V12 for that deployment. Other Git refs contain V13–V17, which are not part of the verified deployed migration history and must be individually reviewed before any adoption. No database was queried by this review. The older V18 report remains unexplained outside the Render deployment; no V18 migration file was found in the inspected repository refs.

### Compatibility risks and safeguards

- Never edit or renumber already-applied migration files. Do not copy V13–V17 into this branch without establishing intended lineage and checksums. A lower-version source against a higher-version DB can fail validation or startup; a divergent same-version migration can fail checksum validation.
- Before future schema work, retain the verified Render commit/baseline as the starting point and inspect candidate source migrations/checksums. Any direct production/Neon inspection or change requires separate authorization; it is not authorized by these planning documents.
- Create verified backups and sanitized non-production dataset; exercise clean install and upgrade-from-each-supported-baseline. Validate row counts, owner mapping, visibility mapping, foreign keys, indexes, attachment metadata and actual files.
- Current FKs mix restrictive, cascade, and `SET NULL` semantics. Do not introduce broad cascading deletion as a shortcut for Trash.
- Additive defaults for new permission columns must deny by default for new cross-user access, but legacy behavior mapping must be explicit to preserve already granted visibility. A naive all-false backfill can remove current sharing; a naive all-true backfill violates private-by-default.
- Add creator/updater attribution carefully: preserve historical actors only where existing history verifies identity; otherwise keep legacy actor values NULL/UNKNOWN. Preserve original owner IDs.
- SQLite/local Room is not a second authority. PostgreSQL remains source of truth; schema evolution needs API compatibility and cache invalidation plans.
- Upload bytes live outside PostgreSQL under `app.upload.dir` / `UPLOAD_DIR`; preservation/backup requires both data stores.

## 12. Security and backward-compatibility risks

1. **IDOR and query scope:** a route-level hidden button does not protect direct IDs. Any endpoint that loads a resource before checking actor/owner can leak existence or data. Review every nested resource and linked ID.
2. **Legacy visibility fallback:** `MemberDataVisibilityService.mayView` returns admin/self, then explicit `can_view`, then the caller-supplied legacy visibility boolean. This is incompatible with deny-by-default unless scoped to legacy web behavior during transition.
3. **Independent mutation permissions:** existing ownership checks usually distinguish owner/admin, not delegated create/edit/delete actions. Do not assume `can_view` or feature grants authorize writes.
4. **Global admin:** `MASTER_ADMIN` is system-wide, as required. Protect its credentials and account creation; ensure all use is auditable. Do not accidentally demote existing admin during migration.
5. **CSRF/session vs bearer:** preserve CSRF on web forms. API bearer authentication must be separately scoped. Rate-limit login and token endpoints across replicas (current login limiter is in-memory per Phase 0 audit).
6. **Token revocation:** deactivation must revoke refresh tokens/device sessions, while short-lived access tokens have bounded exposure. Account changes and logout-all need tests.
7. **Audit integrity:** `AuditLog` is used selectively and is not proof of universal write auditing. V15 in alternate branch adds hash-chain fields, but that code is not in current HEAD; do not claim this checkout has it. Decide whether audit must be tamper-evident and how append-only behavior is enforced.
8. **Attachments:** `AttachmentService.download` requires a live task and applies task visibility; goal-linked metadata cannot be downloaded through that implementation. A grant must be checked on the owning resource. Path normalization helps traversal defense, but restore must preserve bytes and API upload must bound size/type and scan appropriately.
9. **Privacy of analytics:** aggregated insights must only include data actor may view; otherwise counts can leak existence of private records.
10. **Backward compatibility:** keep current Thymeleaf URLs/forms working while adding API, preserve current data and feature behavior until compatibility adapters and migration tests pass. Do not use Android hiding as access control.

## 13. Approved implementation sequence

The earlier sequence in this report is superseded by the approved product direction. Use `docs/IMPLEMENTATION_ROADMAP.md` for the detailed phases and testable tasks. Its fastest safe order is:

1. Prove the Render V1–V12 baseline in isolated PostgreSQL; preserve V1–V12.
2. Build shared authorization, ownership/actor attribution, audit and Trash foundations.
3. Add first-party Android token/device-session authentication and the `/api/v1` contract.
4. Deliver Dashboard, Tasks & Projects, and Planner as the first end-to-end vertical slice.
5. Add Habits, Focus and Insights; then FCM/local notification delivery.
6. Complete admin/settings/Trash, Room read cache and permission-expiry behavior.
7. Harden and stage release while preserving web behavior and excluded data.

V13–V17 are absent from the verified Render history and are not adopted as a set. Review each candidate migration individually; preserve V1–V12 unchanged. No production/Neon migration is authorized by this plan.

## 14. Testing and acceptance criteria

### Required automated suites

- **Unit:** permission evaluator truth table; module registry; owner-vs-actor attribution; recurrence/time-zone/reminder rules; Trash state/dependency rules; DTO validation.
- **Repository/PostgreSQL integration:** migrations on an empty DB and sanitized upgrade baseline; query isolation by owner; page/filter/sort; explicit grants; deleted-row exclusion; FK/delete/restore behavior; attachment metadata/file reconciliation; concurrent permission revocation vs mutation.
- **API integration/security:** unauthenticated, inactive, expired/revoked token; owner allowed; other user denied by default; each of View/Create/Edit/Delete toggled independently; missing grant denied; direct detail/nested IDs denied; linked resource owner checks; admin access and audit; no response data leakage when Create/Edit/Delete is allowed without View; CSRF web routes unchanged.
- **Regression MVC:** login, invitation, admin, dashboard, task, planner, class routine, settings and notification web flows continue to work against existing templates.
- **Migration/data preservation:** compare counts and sampled relationships for users, tasks, goals, schedules, histories, visibility, attachments, and soft-deleted data before/after in a disposable copy; verify upload bytes/hash; clean rollback strategy for unshipped migration only.
- **Android:** Compose navigation/forms; secure credential storage; access refresh/revoke; Room account partition; no offline writes; cache refresh after connectivity and permission revocation; duplicate submission handling.
- **Device notification:** Android API versions, runtime permission denied/granted, background/closed app, reboot, timezone/DST, quiet hours, duplicate prevention, FCM invalid token/retry, lock-screen privacy.
- **Observability:** audit failures, token failure, denied access, notification retry and migration startup have actionable logs without leaking secrets or private record payloads.

### Acceptance checklist mapped to the specification

- Accounts are private by default; all user-visible reads and mutations are server-authorized.
- Master Admin can manage accounts and records across owners and all such access is logged.
- View/Create/Edit/Delete work independently per owner/viewer/module; revocation blocks the next server operation.
- `owner_id` is always target owner; `created_by`/`updated_by` are authenticated actors and cannot be spoofed.
- Soft-delete removes data from active lists, only owner/admin can restore, Trash retention is indefinite, and permanent delete is a distinct explicit owner/admin action.
- Existing users, records, histories, migration checksums and attachment bytes are preserved through upgrade tests.
- Native app is Kotlin/Compose, API is versioned, tokens are revocable, JSON errors are stable, and Room is a cache rather than authority.
- Closed-app reminders work only through approved Android local/push mechanism under platform permission/background limits, with deduplication and quiet hours.
- Existing web experience still works until separately retired by decision.

## 15. Historical questions (superseded by approved decisions)

The list below records questions that were open when this technical plan was first written. They are no longer approval blockers: their product answers are in `docs/PHASE_1_SPECIFICATION.md`, and implementation assumptions/order are in `docs/IMPLEMENTATION_ROADMAP.md`. Do not treat the historical questions as open or ask them again unless the product owner changes the approved direction. The specification also records practical defaults for token/cache/quiet-hour values.

1. **Canonical spec:** The requested `docs/PHASE_1_SPECIFICATION.md` is missing in this checkout. Is the supplied attachment the canonical version to add there?
2. **Migration lineage:** Which branch/commit and deployment artifact are authoritative? Who can provide a sanitized database or approved read-only migration history review? This plan has not accessed production/Neon.
3. **Existing visibility transition:** Should current visible records remain visible to the same users after the new private-by-default system ships, or should cross-user access be denied until admin re-grants it? This controls the backfill and user impact.
4. **Hidden-item semantics:** Does an admin module `View` grant override each item's existing hidden/private flag, consistent with the earlier decision in this conversation, or should hidden items require a separate item-level grant?
5. **Edit/Delete without View:** Confirm whether those permissions should still permit mutation while returning no resource representation, or whether Edit/Delete should require View despite being separately stored. The spec currently says independent and says no permission implies another.
6. **Create without View:** May a user create records under another user's account while being unable to view the resulting record? What should the create response disclose?
7. **Permission modules:** Confirm the first-release permission modules and whether Projects/subtasks/checklists/attachments/task history share TASKS permissions; whether planner links inherit permissions; whether Insights require separate grants or only aggregate accessible modules.
8. **Restore authority:** Can a user restore their own trashed record, and can a cross-user actor restore with Edit or Delete, or is Restore admin-only/separate? The permission table has no Restore action.
9. **Trash scope and retention:** Which modules enter Trash, retention duration, permanent deletion actor, legal/backup retention, child dependency behavior and attachment-byte policy?
10. **Creator/updater legacy data:** May old rows use null/“unknown” actor, or should owner be recorded as an explicitly labeled inferred historical actor? Actual historical delegated actors cannot be reconstructed where no audit exists.
11. **Authentication:** Is an existing OIDC provider available, or should a first-party access/refresh token flow be designed? Decide session lifetime, device revocation, multi-device behavior, account recovery and email verification.
12. **Notifications:** Require local-only reminders, FCM push, or hybrid? What quiet-hour defaults and lock-screen content privacy should apply? Is precise delivery required, or is deferrable WorkManager timing sufficient?
13. **Offline cache revocation:** While a device is disconnected, how long may previously granted cross-user cached data remain accessible? Immediate remote revocation cannot be observed offline; choose cache expiry/lock policy.
14. **First-release inclusion:** Confirm whether weekly plan, time tracking, reports/exports, attachments and account invitations are hidden, included in an existing module, or included in Android release one.

## 16. Explicit non-actions for this phase

- No application code or behavior was changed.
- No database schema or Flyway migration was created, edited, applied, or queried.
- No production or Neon configuration/data was accessed or changed.
- No Android application was started.
- No existing feature, file, account, record, migration, or uploaded content was deleted.
- No build or tests were run; this was a planning review, not an implementation verification.
