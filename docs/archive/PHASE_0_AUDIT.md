# TANDEM Phase 0 Product and Codebase Audit

**Audit date:** 2026-11-29
**Audited checkout:** `codex/mobile-layout-todo` at `2ee3ec7`
**Scope:** Source-code and checked-in migration review only. No database, Neon account, uploaded-file directory, or production environment was accessed. No application code, dependency, migration, data, or Android project was changed. Tests were reviewed, not run.

> **Decision-status update:** This is a historical Phase 0 snapshot. The product decisions previously listed below as open were approved and consolidated in [PHASE_1_SPECIFICATION.md](PHASE_1_SPECIFICATION.md), with implementation sequencing in [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md). The subsequently supplied complete Render startup log verifies the live deployment at `main` / `2ee3ec7`, Flyway V1–V12 and PostgreSQL schema version 12. The older V18 report in this audit is not representative of that Render deployment; see [PHASE_1_MIGRATION_RECONCILIATION.md](PHASE_1_MIGRATION_RECONCILIATION.md). Preserve the findings below as the audit's original snapshot; use the approved Phase 1 documents when a recommendation or open question conflicts.

## 1. Executive summary

TANDEM is a Java 25 / Spring Boot 3.5.16 server-rendered web application. Thymeleaf controllers, JPA entities/repositories, and business services provide a useful domain foundation for an Android client, especially tasks, goals, planning, routines, focus, and notifications. The existing business services can be reused behind a new API after authorization boundaries and response DTOs are made explicit.

The checkout is **not currently Android API-ready**. It has no versioned general REST API, bearer-token authentication, mobile DTO contract, or offline synchronization layer. There are a few JSON-shaped endpoints (notification polling and the theme switch), plus CSV and attachment responses, but most controllers return HTML views and the global exception handler renders an HTML error page.

The current multi-user model represents accounts inside one implicit shared workspace. User-owned records coexist in shared tables; a global Master Admin can view them, and other members' visibility is controlled through per-owner/per-viewer module grants plus legacy `shared`/`hidden` flags. There is no `Workspace` or `Membership` entity, and invitations do not identify a workspace. That model must not be mistaken for independent, private-by-default organizations.

Reminder events are scheduled and saved to PostgreSQL. Browser alerts are produced by 45-second polling while an authenticated page is open. The service worker only handles notification clicks; it does not receive push events. Closing the web app therefore prevents browser alert delivery. Android local notifications and remote push each need a separate delivery design.

There are 12 checked-in Flyway migrations. A startup log supplied earlier in this conversation reported a database schema at version 18 and 18 validated migrations, while also saying the current source had no migrations after V12. This is a **source/environment discrepancy to investigate**; this audit did not inspect or alter that database. Do not run migration changes or assume this checkout describes the production/Neon schema until the migration lineage is reconciled.

The test tree contains 54 test methods in 25 files: model/security/service-focused tests and MVC/controller/template tests. There are six `@WebMvcTest` classes, but no `@SpringBootTest` or `@DataJpaTest` classes. Database migration compatibility, real repository authorization, end-to-end flows, mobile clients, and closed-app reminders are not verified by this suite.

**Phase 0 recommendation:** keep the current system intact. Before Phase 1, decide the first-release module list, whether the product is private accounts or workspace-based, who can invite/administer members, the default sharing policy, Android authentication, and local-vs-push reminders. Then define an additive data migration and API contract against the actual database lineage.

## 2. Existing architecture

### Technology and package structure

The build in `pom.xml` uses Spring Boot Web, Thymeleaf, Security, Data JPA, Validation, Flyway, and PostgreSQL. `src/main/java/com/tandem` contains:

| Package | Contents | Android/API reuse assessment |
|---|---|---|
| `config` | `SecurityConfig`, `FeatureAccessWebConfig`, `RememberMeKeyGuard` | Existing browser security and module-gating configuration is web/session-oriented. Reuse concepts and policy checks, but define mobile token authentication separately. |
| `controller` | 28 MVC controllers for account, workspace, and productivity pages | Routes bind form/query parameters and mostly return Thymeleaf view names. Treat as web adapters, not Android API controllers. |
| `model` | 33 JPA entities/enums, including users, tasks, goals, schedules, habits, notifications, and history | Reuse as persistence/domain layer where practical. Do not serialize entities directly to Android. |
| `repository` | 32 Spring Data repositories | Reuse selected queries, but add bounded and consistently owner/workspace-scoped queries for API use. |
| `service` | 22 domain services | Best reuse candidates: `TaskService`, `GoalService`, `ScheduleService`, `ClassRoutineService`, `FocusSessionService`, `HabitService`, `NotificationService`, `WeeklyPlanService`, `MemberDataVisibilityService`. Review authorization inputs before exposing them through API adapters. |
| `security` | account-status filter, login throttling, encrypted remember-me token repository | Useful browser protections. Persistent remember-me cookies are not a mobile access/refresh-token API. |
| `web` | feature interceptor, feature denial, HTML exception handling | Reuse or adapt policy concepts; mobile errors need stable JSON problem responses. |

`TandemApplication` enables scheduling and optionally initializes the first Master Admin from environment configuration. `CurrentUserModelAdvice` adds the authenticated account to MVC models. These are web lifecycle conveniences, not API response contracts.

### Controllers and domain behavior

The main controller groups map to existing modules: `AuthController`; `DashboardController`; `TaskController`; `GoalController`; `CalendarController`; `PlannerController`; `ClassRoutineController`; `WeeklyPlanController`; `HabitController`; `FocusController`; `TimeTrackingController`; `JournalController`; `DailyReviewController`; `LearningController`; `KnowledgeController`; `QuickCaptureController`; `ChallengeController`; `NotificationController`; `AchievementController`; `AnalyticsController`; `ReportController`; `AttachmentController`; `AdminController`; `AdminCleanupController`; `ProfileController`; `AppearanceController`; and `SystemManagementController`.

Business rules already present and reusable include task status/history handling (`TaskService`), goal progress and milestones (`GoalService`), schedule recurrence/conflict checks/suggestions (`ScheduleService`), routine ownership (`ClassRoutineService`), focus session state (`FocusSessionService`), habit streak calculations (`HabitService`), module visibility (`MemberDataVisibilityService`), and reminder generation (`NotificationService`). Android endpoints should call these services through explicit DTO mapping rather than duplicate rules in a new client or expose JPA objects.

### Existing routes that return non-HTML

There is no `@RestController` package or `/api/v1` route namespace. `NotificationController.poll` returns a small JSON record for browser polling; `ProfileController.toggleTheme` returns a JSON map; `ReportController` returns CSV; and `AttachmentController.download` streams a file. Most other mapped routes return Thymeleaf templates or redirects. `GlobalExceptionHandler` returns the `error` template for validation, access, and not-found errors.

## 3. Complete feature classification

These classifications describe a **simplified Android first release**. “Hide” means omit from first-release navigation while preserving source, tables, migrations, and data. It does not mean delete.

| Existing feature | Classification | Reasoning |
|---|---|---|
| Login, registration, user profile, password change | **KEEP** | Required account foundation. Replace the browser login flow for Android only after selecting a mobile auth/token design; preserve existing password hashes and accounts. |
| Invitations and account activation | **SIMPLIFY** | Existing invitations are reusable registration codes with expiry, usage counts, creator, and feature grants. Keep the capability, but decide whether Phase 1 invitations create workspace membership or only an account. |
| Master Admin, account administration, audit history | **KEEP** (admin-only; **SIMPLIFY**) | Needed for account recovery and member control, but the current global Master Admin role is not workspace administration. Keep out of member navigation. |
| Member data visibility and hidden/private flags | **SIMPLIFY** | Existing pairwise module grants and item flags are useful inputs, but are not a workspace/role model and have fallback behavior. Replace only after an approved access-policy mapping. |
| Overview/dashboard | **KEEP** (simplify) | Useful daily entry point. Keep schedule, open priorities, and a few live metrics; avoid duplicating the full analytics page. |
| Tasks, status, priority, deadlines, history | **KEEP** | Core productivity workflow. Preserve owner IDs, statuses, history, and soft-deleted records. |
| Goals and progress | **KEEP** (simplify) | Useful planning model. A small goal/progress flow fits mobile; avoid introducing a second project hierarchy without approval. |
| Goal milestones and progress history | **SIMPLIFY** | Useful but secondary to task/goal basics. Keep the data; decide whether milestones appear in Phase 1 or a later release. |
| Calendar | **KEEP** (simplify) | A combined date view for tasks, goals, scheduled activities, and classes is core to the current scheduling model. |
| 24-hour planner, recurrences, conflicts, task suggestions | **KEEP** (simplify) | Preserve scheduling semantics and recurrence. A mobile day/agenda view can be simpler than the current web timeline. Do not discard recurrence or occurrence status. |
| Class routine | **OPTIONAL** pending product decision | Valuable for the current student use case, but specialized. Keep its rows and migration even if hidden in the first general release. If selected, model it in planner/calendar views rather than duplicate schedules. |
| Weekly plan and weekly review | **SIMPLIFY** | It overlaps with daily planning and analytics. Keep persisted notes/allocations and decide whether to combine it with planner or make it a later view. |
| Habits and completion history | **KEEP** (simplify) | Reusable lightweight productivity feature. Keep recurrence rules and historical entries if reducing the UI. |
| Focus/Pomodoro and distraction history | **KEEP** (simplify) | Useful core behavior; timer state and persisted sessions can be retained with a minimal mobile timer. |
| Time tracking | **OPTIONAL** | Useful for time accounting, but overlaps with focus sessions and scheduled activity duration. Hide from the first navigation unless time billing/accounting is a first-release requirement. |
| Journal | **OPTIONAL** | Personal reflection is useful but private and not required for a basic task planner. Keep content and its existing private-by-default semantics. |
| Daily review | **OPTIONAL** | Can be folded into a lightweight end-of-day prompt later. It includes ratings and text that need careful private-data policy. |
| Learning paths and topics | **OPTIONAL** | Specialized learning workflow; retain implementation/data but defer unless the audience is explicitly students. |
| Knowledge library | **OPTIONAL** | Reference notes with links to tasks/goals/learning paths add complexity beyond a minimal planner. Preserve links and records. |
| Quick capture | **SIMPLIFY** | Keep the fast-entry idea but route captured notes into a compact create flow. Conversion links must remain intact if records are moved. |
| Challenges and participation/leaderboards | **OPTIONAL** | Social and workspace-dependent. Defer until membership and sharing rules are explicit. Preserve challenge and participant history. |
| Notifications and reminders | **KEEP** | Important for Android. Preserve current in-app events, while replacing browser polling as the primary native delivery mechanism. |
| Achievements and streaks | **OPTIONAL** | Gamification is not required for core productivity. Keep earned rows and definitions so it can be restored later. |
| Analytics and scoring | **SIMPLIFY** | Keep a few schedule/task/focus summaries in Overview. Defer broad charts and scoring until metrics are agreed. |
| CSV reports/exports | **HIDE** | Useful for data portability but not essential first-release mobile navigation. Preserve endpoints and consider a later export screen. |
| Task attachments | **HIDE** (reconsider later) | Mobile upload/download introduces storage, permissions, and retention work. Preserve files, metadata, and access checks; don’t remove the table or local files. |
| Appearance/themes and system management | **SIMPLIFY** | Keep theme/accessibility settings, but use native settings conventions and avoid carrying every web customization to the first release. |
| PWA/service worker/browser extension guidance | **HIDE** for native Android | Specific to the web app. Preserve the web experience and service worker; do not mix browser install instructions into native onboarding. |

## 4. Multi-user architecture gaps

### What the current model supports

- **Multiple accounts:** Yes. `UserAccount` has a unique email, password hash, role, active flag, and per-account preferences. `RegistrationService.register` creates `USER` accounts from invitations and serializes invitation use with `InvitationRepository.findByCodeForUpdate`.
- **Owner-scoped records:** Mostly yes. Tasks, goals, routines, scheduled activities, focus sessions, journal entries, habits, learning paths, knowledge, weekly plans, and time entries have owner/user foreign keys. Other records attach to a task, goal, challenge, participant, or notification recipient.
- **Optional visibility between the current accounts:** Partially. `MemberDataVisibility` stores `(owner_id, viewer_id, module, can_view)`. `MemberDataVisibilityService.mayView` gives Master Admin access, owner self-access, then an explicit pair grant, then a legacy flag fallback. Task/goal repositories encode similar logic in JPQL.
- **Invitations and feature access:** Yes as account registration and per-account module feature grants. `Invitation` has `created_by`, expiry, usage count/limit, and `allowed_features`.
- **Global administrator:** Yes. `MASTER_ADMIN` can access administrative operations and is explicitly treated as able to view member data.

### What is missing for the target product

- No `Workspace`, `WorkspaceMember`, or membership/invitation-to-workspace association. All users are effectively in one global shared space.
- No workspace-scoped administrator/owner role, workspace lifecycle, transfer, leave, or multi-workspace account support. `MASTER_ADMIN` is a system-wide role, not workspace-scoped.
- No explicit policy separating private-by-default data from shared workspace data. Visibility varies by module and item: tasks default visible unless hidden; goals use `shared` plus hidden; journal entries default hidden; routines use legacy-visible; module grants can override item flags.
- Invitations create accounts but do not prove membership in a specific workspace. Their creator’s identity is recorded, but that creator is not used as a tenant boundary.
- There is no common authorization context like `(authenticated user, workspace, membership role)` passed into all data operations. Repositories and services implement a mix of owner checks, global visibility queries, service-level checks, and in-memory filtering.
- Some listing services load globally ordered rows then filter in Java, such as `HabitService.list`, `LearningPathService.list`, and recent focus/time views. Those paths are currently permission-filtered, but should become tenant-scoped queries before API expansion to avoid cross-workspace mistakes and unbounded work.
- Shared goals are intentionally mutable by any member who can view them in `GoalService.authorize`; confirm whether “shared” means view-only or collaborative edits in the new product.

**Assessment:** Independent private accounts are only partially represented. Owner IDs exist, but normal members can see certain other members’ records by legacy default. Optional shared workspaces are not modeled. Do not change owner or visibility rules until an explicit default-private/default-shared policy and data backfill are approved.

## 5. Reminder system assessment

### Current reminder behavior

`TandemApplication` enables Spring scheduling. `NotificationService` persists reminder/event records to the `notifications` table, whose rows belong to one `user_id` and have a deduplication key and read timestamp.

- `remindForTomorrow` runs each minute and creates due-task and goal-target reminders at 08:00 in each account’s time zone.
- `remindAboutIncompleteTasks` runs every minute, honors `UserAccount.taskReminderMinutes` (off, 30, 60, 120, 240, or 480), and limits its active window to 08:00–22:00 local time.
- `remindForScheduledActivities` runs every minute for configured activity reminders and pending occurrences.
- `remindForHabits` runs every minute at the habit’s configured local time if the habit is due and not completed.
- `NotificationController.poll` returns newly created browser notices for a cursor. `notifications.js` polls it every 45 seconds while the page is open, uses browser Notification permission, and may display via the service worker.
- The profile provides a global task reminder interval; scheduled activities and habits have their own reminder settings. There is no comprehensive per-channel preference matrix.

### Closed-app and Android implications

When the web page/app is closed, the Java backend may still create database notification rows while the server is running, but the current client has no connection to receive them. The service worker has install/activate/click handlers only; no `push` event handler, push subscription storage, or web push sender exists. Browser notifications depend on page polling/permission and are not reliable background delivery.

For Android, decide between:

1. **Local notifications:** Android schedules alarms/work from synchronized reminder data on-device. This can work without a remote push provider but depends on app permissions, device scheduling behavior, data freshness, and time-zone changes.
2. **Push notifications:** the server stores device tokens, creates/updates/removes them, dispatches messages through FCM, handles retries/invalid tokens, and maps each notification to the right user/workspace/device. This needs a delivery/outbox design and secret configuration.
3. **Hybrid:** local notifications for predictable user-owned schedules plus push for server-originated events such as invitations or shared workspace changes.

The current scheduled jobs scan all users and some broad due-date queries on each run; if the server is deployed with multiple replicas, each replica may run the same schedules. A unique dedupe index exists, but the check-then-insert sequence and scheduler coordination should be reviewed for multi-instance operation. This is an operational design issue, not evidence that production currently runs multiple instances.

## 6. Android API readiness

| Requirement | Current state | Work required before Android integration |
|---|---|---|
| REST endpoints | No general API; only notification polling, a theme JSON action, CSV downloads, and file streaming. | Define `/api/v1` resources and contract separately from MVC routes. |
| Token authentication | Form login, session cookie, CSRF, plus encrypted remember-me cookie backed by `persistent_logins`. | Select access/refresh token or OAuth/OIDC approach, token revocation/rotation, secure device storage, expiry, and account deactivation behavior. Don’t reuse remember-me tokens as API bearer credentials. |
| DTOs | Form backing records/classes exist in some MVC controllers; entities are used directly in templates. | Define request/response DTOs, IDs, timestamps/time-zone semantics, and stable enum values. Never expose JPA entities directly. |
| Validation | Jakarta validation appears in registration, task, routine, planner and selected form/request parameters; service methods also validate selected invariants. | Put validation on every API DTO and keep service invariants. Return field-level machine-readable validation errors. |
| Pagination/filtering | Tasks use `PageRequest` size 50 and support search/category/status/sort; notifications cap to 100; other screens often list all results then filter in Java. | Standardize cursor/page semantics, maximum page size, stable ordering, date filters, and indexes. Scope queries by authorized workspace/user. |
| Error responses | `GlobalExceptionHandler` renders HTML with status codes. | Add stable JSON problem/error envelopes; map validation, auth, forbidden, conflict, and not-found conditions predictably. |
| Account/workspace authorization | Custom `owner/admin` checks, `MemberDataVisibilityService`, query filters and interceptors exist. | Establish one authorization policy and enforce on every read/write endpoint, nested ID, attachment, relationship, and background request. Resolve tenant boundaries first. |
| Offline sync | No local database sync, change feed, version numbers, idempotency keys, conflict resolution, or mutation queue. | Define Android local storage, sync cursor, conflict policy, retry/idempotency behavior, deleted-record/tombstone rules, and attachment sync. |
| CORS / transport | No explicit CORS API policy; browser CSRF protections apply to session forms. | Native Android networking is not governed by browser CORS, but define a narrow policy if web clients will use the API; preserve HTTPS and CSRF/token separation. |
| File transfer | Authenticated streaming download and task upload exist, with local disk storage and file checks. | Define Android multipart/resume limits, upload authorization, stable download metadata, and storage persistence. |

Existing reusable services include `TaskService`, `GoalService`, `ScheduleService`, `WeeklyPlanService`, `ClassRoutineService`, `FocusSessionService`, `HabitService`, `JournalService`, `NotificationService`, `AttachmentService`, and `MemberDataVisibilityService`. Their methods should be exposed only after verifying each resource’s owner/workspace authorization and mapping exceptions to API responses.

## 7. Database and migration risks

### Checked-in migration history

The source contains 12 Flyway scripts in `src/main/resources/db/migration`:

| Version | Main changes |
|---|---|
| V1 | users, invitations, tasks, goals, activities, audit logs, core indexes |
| V2 | task history, milestones, goal progress history |
| V3 | focus sessions, journal, challenges/participants, notifications |
| V4 | achievements and user achievements, task/goal attachment metadata |
| V5 | soft-delete/hidden flags and visibility indexes |
| V6 | reminder preferences and class routines |
| V7 | preferences, planner activities/occurrences, quick capture, habits, weekly plans, learning, knowledge, time tracking, daily reviews, distractions |
| V8 | widens time-entry duration and relaxes duration check |
| V9 | focus-session pause/resume fields |
| V10 | persistent login tokens |
| V11 | per-account feature access and invitation feature grants |
| V12 | owner/viewer/module visibility grants |

### Preservation and relationship risks

- Nearly all productivity rows are tied directly to `users` through `owner_id`, `user_id`, `created_by`, `actor_id`, or a child record. Adding workspaces requires deciding how every existing row is assigned while preserving its current owner and its current visibility.
- Invitations refer to the creating user but have no workspace ID. `MemberDataVisibility` has pair-level unique constraints and a no-self constraint but no workspace dimension.
- Some foreign keys explicitly cascade (for example, class routines on user delete, member-visibility rows, scheduled occurrences, habit entries, learning topics, and weekly-plan task allocations). Others default to restrictive/no-action behavior; selected task/goal links use `ON DELETE SET NULL`. Deletion behavior is therefore not uniform.
- Task, goal, journal, and challenge records use soft-delete timestamps in parts of the schema. Admin recovery history and audit rows may refer to these records. Hard deletes can be blocked by history/participant/audit references or orphan associated data if not carefully handled.
- Attachments store metadata in PostgreSQL and file bytes in a configured local directory (`app.upload.dir`). A database backup alone does not preserve uploaded bytes. Keep both metadata and the original configured files.
- Times combine `DATE`, `TIME`, `TIMESTAMPTZ`, per-user IANA time zones, and recurrence columns. Android conversion must preserve local wall time and time zone rather than silently treating class/activity times as UTC.
- Some tables contain unique business constraints (invitation code, daily review per owner/date, weekly plan per owner/week, routine occurrence per activity/date, habit entry per habit/date, and one active time entry per owner). API retries and offline sync need to respect them.
- Migration defaults already backfilled legacy users with feature access `ALL`, and existing migration semantics must be retained. A default-private conversion needs explicit backfill rules or old users may lose access or accidentally gain it.

### Migration lineage discrepancy

This checkout has only V1–V12. The supplied startup log from a different run said Flyway validated 18 migrations, reported schema version 18, and said the latest available migration was 12. Those statements cannot all describe this exact source/resource set. The audit did not connect to PostgreSQL or Neon and cannot determine whether the log came from another checkout, stale `target/classes`, a different branch, or another database history. Before Phase 1, compare the exact deploy commit, packaged JAR migration resources, and Flyway history in a safe non-production environment. Do not repair, baseline, reset, or edit production migration history as part of product cleanup.

## 8. Security and authorization gaps

### Existing protections

- `SecurityConfig` requires authentication for mapped application routes, uses BCrypt with cost 12, keeps Spring Security CSRF enabled for state-changing web forms, uses SameSite=Lax remember-me cookies, and installs account-status/login-throttling filters.
- `RememberMeKeyGuard` rejects the development key outside the explicit `dev` profile.
- `LoginRateLimiter` allows five failed attempts per account/IP per 15-minute window, but stores this state in an in-memory map.
- `AdminController` and `AdminCleanupController` use method-level `@PreAuthorize("hasRole('MASTER_ADMIN')")`; service methods also perform Master Admin checks for destructive operations.
- Several services enforce ownership directly, including `TaskService.requireOwnerOrAdmin`, `GoalService.authorize`, `ScheduleService.requireOwnerOrAdmin`, `FocusSessionService.authorize`, and `JournalService` edit checks. Notification reads/marks are scoped with `user_id`.
- Attachment reads validate the related task’s visibility and normalize/resolve the stored path before streaming.

### Risks to address before API or workspace rollout

- There is no mobile bearer-token layer. Browser session and remember-me cookies must not become Android API tokens by accident.
- Authorization is distributed across MVC controllers, repository JPQL, service methods, `FeatureAccessInterceptor`, and in-memory filters. New API endpoints could omit one of these checks. Centralize the authenticated principal/workspace context before adding endpoints.
- A `MASTER_ADMIN` bypass is global and deliberate today. A tenant model needs a clear choice between system admin and workspace admin.
- Visibility rules use different legacy defaults by module and sometimes permit shared records to be edited. Record-level hidden flags and module grants must be tested together for every read, nested resource, relationship link, and mutation.
- Some services load broad sets then filter in Java. Keep these checks, but replace the queries with bounded owner/workspace-scoped reads as part of API readiness; do not assume a query is tenant-safe because the current template hides rows.
- Login throttling is process-local and therefore not shared across replicas or restarts. A production multi-instance deployment needs a shared rate-limit strategy.
- There is no account recovery email flow or verified-email mechanism visible in current controllers. Admin reset/support procedures need a product/security decision for a consumer Android app.
- Global MVC exceptions produce HTML. Returning these to an Android client would create unstable parsing and may obscure validation/auth status distinctions.

These are design gaps for the planned architecture; they do not imply that every current web route is vulnerable. Preserve the existing checks and add adversarial authorization tests before introducing API access.

## 9. Existing test coverage and missing tests

### Existing source-level coverage

There are 54 test methods across 25 test files:

- Model/value behavior: `TaskRecordTest`, `FocusSessionTest`, `HabitTest`, `InvitationTest`, `ScheduledActivityTest`, and `TimeEntryTest`.
- Security/config/service tests: login rate limiting, encrypted persistent remember-me token storage, remember-me revocation, feature access, registration/demo seeding, tasks, goals, challenges, and class routine rules.
- Web/controller/template tests: authentication flow, dashboard, calendar, class routine time binding, profile theme toggle, system management, navigation, confirmation coverage, and notification polling. Six classes use `@WebMvcTest`.

### Coverage gaps

- No `@SpringBootTest`, `@DataJpaTest`, PostgreSQL Testcontainers suite, or migration-from-old-data verification exists in the current test tree.
- No tests prove that the complete Flyway chain works against the exact schema/database lineage or preserves existing rows/files.
- No exhaustive cross-user authorization matrix covers every module, hidden flag, explicit grant, workspace boundary, and Master Admin action.
- No API contract, bearer authentication, token refresh/revocation, JSON validation/error, pagination, or Android client tests exist because the general REST API does not exist.
- No offline synchronization, duplicate submission/idempotency, concurrent update, or conflict-resolution tests exist.
- No test verifies reminder delivery while the browser is closed, native Android scheduling, FCM push, multiple app instances, time-zone changes, or device token lifecycle.
- No automated browser/device UI tests or screenshot checks for Android layouts exist.
- Existing focused mocks and MVC slices do not verify SQL query scope or real transaction/foreign-key behavior.

This audit reviewed test source counts and annotations only; the suite was not run.

## 10. Recommended implementation order

1. **Resolve product decisions first** (see approvals below): private account vs workspace, roles, sharing defaults, first-release features, and reminder channels.
2. **Reconcile source/database lineage safely.** Identify which commit and packaged migrations match the environment; create a sanitized test database/backup strategy. Do not touch production or Neon during Phase 0.
3. **Document the target domain and data mapping.** Map each current owner record to a user/workspace without dropping owner IDs, visibility settings, history, recurrence, attachments, or soft-deleted records.
4. **Define the API contract.** Versioning, token authentication, DTOs, pagination, errors, time zones, attachment transfer, idempotency, and authorization rules should be agreed before implementation.
5. **Add backend API adapters around approved services.** Start with account/session, tasks, planner/calendar, goals, and notifications; keep existing MVC routes operational. Add additive migrations only after data mapping and test plans are approved.
6. **Build integration and authorization tests.** Use a disposable PostgreSQL environment to test migrations, ownership isolation, workspace grants, nested IDs, data preservation, and rollback behavior before enabling Android traffic.
7. **Define reminder behavior.** Decide local, push, or hybrid. Implement user/device preferences, token lifecycle, retries, de-duplication, timezone/DST handling, and closed-app tests on Android after the decision.
8. **Implement the Kotlin/Jetpack Compose client only after API and synchronization contracts are stable.** Start with sign-in, task list/detail, create/update, and daily planner; add optional modules in later increments.
9. **Release progressively.** Keep feature flags, backups, and existing web behavior until data migration, API and Android clients pass production-like verification.

## 11. Explicit things that must not be removed or modified yet

- Do not delete or rewrite Java controllers, services, entities, repositories, security classes, Thymeleaf templates, or static web behavior as part of scope reduction.
- Do not delete/hide-in-database any feature tables, migration files, history/audit rows, user accounts, invitations, feature grants, visibility grants, or soft-deleted records.
- Do not change ownership, `shared`, hidden/private defaults, or global Master Admin behavior before an approved data and permission mapping.
- Do not delete or move uploaded attachment files or change `UPLOAD_DIR` without a verified file migration plan.
- Do not edit, repair, baseline, reset, or run unreviewed migrations against production or Neon. The reported schema-version mismatch must be reconciled first.
- Do not add Android modules/dependencies, token authentication, FCM, schema migrations, API controllers, or new product behavior in Phase 0.
- “Hide” classifications in this audit are navigation/product-scope recommendations only. They do not authorize deleting implementation or data.

## Decisions that required approval at the time of this audit

The items below are retained as an audit trail of questions open on 2026-11-29. They have since been resolved by `docs/PHASE_1_SPECIFICATION.md` and sequenced in `docs/IMPLEMENTATION_ROADMAP.md`; do not treat them as current questions or reopen them without a product change request.

1. **Account model:** separate private accounts with opt-in sharing, or explicit workspaces with member roles (recommended if collaboration stays central)? Can an account join multiple workspaces?
2. **Privacy defaults:** should every new module be private until explicitly shared? Which existing visible data should stay visible after a migration?
3. **Workspace authority:** should the current global Master Admin remain a system operator, and who can administer a workspace, invite/remove members, and export/delete workspace data?
4. **Phase 1 scope:** confirm which of Planner/Calendar, Class Routine, Goals, Habits, Focus, Weekly Plan, Journal, Learning, Knowledge, Time Tracking, Challenges, Achievements, Reports, and Attachments are in the first Android release.
5. **Mobile authentication:** choose session/OIDC or access+refresh tokens, session lifetime, multi-device sign-out, recovery, and account-verification expectations.
6. **Reminder delivery:** local-only, FCM push, or hybrid; choose quiet hours, per-device preferences, and whether browser/web reminders continue independently.
7. **Offline policy:** decide whether offline edits are required and, if so, which wins on conflicts and whether deletes must sync as tombstones.
8. **Migration source of truth:** identify the authoritative commit/environment for the reported V18 schema versus this checkout’s V1–V12 files. Confirm the policy that Phase 1 must remain additive and preserve all current user/file data.
