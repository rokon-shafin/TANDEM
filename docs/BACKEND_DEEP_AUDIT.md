# TANDEM backend deep audit

**Date:** 2026-12-18  
**Method:** Static inspection of the backend source and configuration under `src/main/java/**`, `src/main/resources/**`, `pom.xml`, migration scripts, existing tests, and project documentation. No service/database was started or contacted. No source changes were made.

## Executive findings

The backend is a Spring Boot MVC/JPA monolith for the web client. It has no `/api/v1` controller or bearer-token validation in the inspected source, despite the Android app declaring 74 API methods. Existing web functionality is primarily session-authenticated HTML forms, not a mobile REST API.

Confirmed design gaps include inconsistent record deletion/restore behavior; no optimistic locking or generic idempotency implementation; focus and time-tracking mutual exclusion implemented only as service checks across separate tables; and migration V20 actor columns with no corresponding domain mapping/service attribution. These are source-level findings; no production data, migration, or concurrent request was exercised.

## Component inventory

| Layer | Inventory / responsibilities |
|---|---|
| Bootstrap/config | `TandemApplication` enables scheduling and initializes the configured first Master Admin idempotently. `SecurityConfig`, `RememberMeKeyGuard`, `FeatureAccessWebConfig` configure security, key guard, and feature routing. |
| Controllers | `src/main/java/com/tandem/controller/**` contains MVC controllers for auth, dashboard, tasks, goals, planner, calendar, weekly plan, routines, habits, focus, time, journal, challenges, notifications, profile, analytics/reports, attachments, admin/cleanup, learning/knowledge/capture, achievements, and daily review. They generally return Thymeleaf views or redirects. |
| Services | 23 service classes under `src/main/java/com/tandem/service/**` contain business rules. Most writes are `@Transactional`; reads commonly use `readOnly=true`. Services include `TaskService`, `GoalService`, `ScheduleService`, `FocusSessionService`, `TimeTrackingService`, `MemberDataVisibilityService`, `NotificationService`, `AttachmentService`, and account/admin services. |
| Repositories | Spring Data JPA repositories under `src/main/java/com/tandem/repository/**`; several use owner-scoped queries, `@EntityGraph`, JPQL, and soft-delete filters. `InvitationRepository.findByCodeForUpdate` uses a pessimistic write lock. |
| Model | 32 `@Entity` classes under `src/main/java/com/tandem/model/**`; common ownership is represented by `ManyToOne` user FKs, with child tables for histories, milestones, entries, occurrences, participants, and weekly allocations. |
| Validation / errors | MVC form records and Jakarta Validation on selected controllers/forms. `GlobalExceptionHandler` returns the HTML `error` template with safe generic messages/status; no JSON problem handler was found. |
| Background jobs | `TandemApplication` has `@EnableScheduling`. `NotificationService` schedules deadline, incomplete-task, planner-activity, and habit reminders. No WebSocket/STOMP or `@Async` implementation was found. |
| Files | `AttachmentService` stores uploads under `app.upload.dir` / `UPLOAD_DIR`, validates extension, MIME, signature and 10 MB limit; `AttachmentController.download` streams the file. |
| Database config | `application.properties` enables Flyway and Hibernate `validate`, disables open-session-in-view, and uses environment-backed PostgreSQL settings with local defaults. |

## Authentication and security

### Confirmed controls

- `SecurityConfig.securityFilterChain` configures form login, session authentication, remember-me, authenticated-by-default MVC routes, Spring default CSRF, and filters `LoginRateLimitFilter` and `AccountStatusFilter`.
- `SecurityConfig.userDetailsService` loads by normalized email and rejects inactive users. Passwords use `BCryptPasswordEncoder(12)`.
- `EncryptedPersistentTokenRepository` encrypts persistent-login tokens; `RememberMeKeyGuard` rejects an unsafe fallback outside the permitted dev-only profile per existing code/tests. Remember-me cookie validity is 30 days and `SameSite=Lax` in the service configuration; production properties set session cookie `Secure` and `SameSite=Strict`.
- `LoginRateLimiter` throttles after five failures per normalized account/IP over a 15-minute window. It is an in-memory synchronized map capped at 10,000 keys, so state is process-local and not shared among instances or restarts.
- `AccountStatusFilter` invalidates an authenticated session if the user is inactive or no longer exists. `AccountService.setActive` restricts to Master Admin, prevents self-deactivation and deactivation of the sole active Master Admin, revokes persistent remember-me tokens, and records an audit event.
- `AdminController` and `AdminCleanupController` have class-level `@PreAuthorize("hasRole('MASTER_ADMIN')")`; destructive services also check roles. Other ownership checks are generally in services, not only UI.
- `RegistrationService.register` normalizes email, requires a usable invitation, encodes the password, and locks the invitation row during use-count update.

### Missing or limited controls

- No password-reset token model/service/controller or delivery path was found. `AccountService.changePassword` verifies the current password and revokes remember-me tokens, but a broader active-session/device-session lifecycle is absent from the backend source.
- No mobile access/refresh token issuing, rotation, storage, refresh replay detection, device session listing/revoke, bearer validation, or API-specific JSON 401/403 handling was found. Those are Android expectations, not current backend behavior.
- `MemberDataVisibilityService.mayView` grants Master Admin/owner access, then applies explicit `can_view` when configured, else falls back to legacy `legacyVisible`. This preserves legacy web sharing behavior; it does not implement the Phase 1 API rule “missing grant denies” across all modules. `MODULES` and legacy feature IDs use names like `TASKS`, while Phase 1 API planning defines different module identifiers such as `TASKS_PROJECTS`; mapping must be designed and tested.
- `FeatureAccessInterceptor` gates feature availability for MVC paths. Feature access is a UI/module gate and must not be mistaken for record-level action authorization.
- `SecurityConfig` has a custom matcher that permits requests when `RequestMappingHandlerMapping.getHandler(request)` returns null. Without runtime matcher tests, behavior for unknown API paths is uncertain (null handler vs static-resource handler). No `/api/v1` route exists to test. Existing mapped MVC endpoints require session auth; there is no bearer filter. CSRF is not disabled.
- Login throttling is not durable/distributed. Whether this is acceptable depends on deployment topology and threat requirements.

## Data integrity, ownership, and transactions

### Ownership practices

Task, goal, planner, habit, focus, journal, attachment, weekly plan, and learning records generally carry owner FKs. Services such as `TaskService.updateStatus`, `GoalService.updateProgress`, `ScheduleService.update`, `FocusSessionService`, and `TimeTrackingService` check actor identity/role. Linked task/goal references are checked by `ScheduleService.accessibleTask/accessibleGoal` and `KnowledgeService` helpers. These controls are not a substitute for an API-specific owner/module/action policy, and full cross-controller IDOR coverage is absent.

### Confirmed gaps / risks

1. **No optimistic locking.** Search found no JPA `@Version` field or equivalent row-version check in entities/services. Concurrent edits can be last-write-wins; no stale-update 409 contract exists.
2. **No generic write idempotency.** Android sends `X-Service-Operation-ID`, but no backend filter/service/repository reads or persists it. Duplicate API writes cannot be assumed deduplicated.
3. **Timer mutual exclusion can race.** `FocusSessionService` and `TimeTrackingService` check active sessions in different repositories/tables. The static source shows no shared lock, exclusion constraint, or transaction-level cross-table guard; simultaneous starts may both pass. No concurrency test was found.
4. **V20 attribution is not wired through the domain.** `V20__record_actor_attribution.sql` adds `created_by`/`updated_by` columns on many tables, but corresponding JPA fields and service assignments for these record types were not found. Existing history/audit classes cover selected actions but do not populate those new columns. Hibernate `validate` does not establish that columns are actually used by application code.
5. **Deletion policy is inconsistent.** Tasks, goals, challenges, and journals have soft-delete/restore paths; `HabitService.delete`, `LearningPathService.delete`, `KnowledgeService.delete`, `ScheduleService.delete`, and `ClassRoutineService.delete` call repository hard delete. `AttachmentService.delete` soft-deletes metadata and immediately removes bytes, making restore impossible for file content. Dependent references may make hard deletes fail or require DB-specific behavior. No uniform Trash lifecycle or permanent-delete workflow is present.
6. **File/database atomicity.** `AttachmentService.upload` copies a file before saving metadata and deletes the copy if save throws, which handles one failure path. `AttachmentService.delete` deletes bytes inside a database transaction before commit; a later transaction rollback could leave metadata pointing to missing bytes. File input stream closure is not explicit at the `Files.copy(file.getInputStream(), ...)` call. Failure/recovery was not tested.
7. **Audit coverage is selective.** `AuditLog` records several admin cleanup, visibility, and account operations; histories record task/goal events. Ordinary changes across all record types and all delegated/admin reads are not uniformly covered. Audit rows are not shown as append-only at the DB permission level.
8. **Potential query scaling/N+1.** `LearningPathService.list` loads paths then topics per path. `WeeklyPlanService.review` calls schedule/habit aggregates and schedule day per day. `NotificationService` loops accounts and records on minute schedules. Existing reports also flag broader account lookup, due-only reminder and N+1 review as incomplete. Query plans were not run.
9. **Timezone inconsistency.** Reminder code uses per-account zones, while `ChallengeService.updateProgress` uses `Asia/Dhaka` directly. Behavior around account-local challenge boundaries may differ. No timezone boundary integration test was found.

## Notifications and asynchronous behavior

`NotificationService` stores in-app notifications; `@Scheduled` methods run from the app scheduler and use dedupe keys. Browser notifications use authenticated polling through `NotificationController.poll`, with cursor IDs. No WebSocket dependency, WebSocket endpoint, FCM device-token registration endpoint, server push dispatcher, retry outbox, or delivery receipts were found. The Android client declares FCM/token routes, so mobile push is not contract-complete in this backend source.

Reminder methods run transactionally while iterating accounts and items. Per-user timezone is used in task/schedule/habit reminders; duplicate suppression relies on dedupe-key checks and DB uniqueness from earlier migration schema. Multi-instance scheduling behavior was not evaluated.

## Exceptions and validation

Selected web forms use `@Valid`, constraints, and BindingResult. `GlobalExceptionHandler` maps access/not-found/invalid request classes to status codes and safe HTML error pages, logging invalid requests. This is coherent for web but incompatible with Android's expected JSON DTO/error envelope. Broad exception behavior in the mobile client/server contract cannot be validated because the server API layer is absent.

## Confirmed web routes and API gap

Controllers include `AuthController`, `TaskController`, `GoalController`, `PlannerController`, `HabitController`, `ClassRoutineController`, `FocusController`, `NotificationController`, `ProfileController`, `AdminController`, and others. The exact method/path crosswalk and 74-client-endpoint inventory is in `docs/API_ARCHITECTURE_INVESTIGATION.md`. The closest routes (for example `GET/POST /tasks`, `GET/POST /goals`, `GET /focus`, `GET /notifications`) render views or redirect after form submissions; they do not implement the Android `/api/v1` JSON request/response contract.

## Tests and limits

Backend tests under `src/test/java/**` are unit tests and `@WebMvcTest` slices (e.g. `AuthenticationWebFlowTest`, `TaskServiceTest`, `NotificationPollingTest`, `RememberMeKeyGuardTest`). No `@SpringBootTest`, `@DataJpaTest`, Testcontainers, or database integration test annotation was found. No test/build was run while preparing this report. Historical totals in `TEST_REPORT.md` are not current validation.

## Prioritized recommendations

1. Resolve source provenance and V1–V12/V20 lineage before database work; do not run migrations on production.
2. Implement an explicit versioned API and separate stateless bearer security chain while preserving the web session/CSRF chain.
3. Define and test API owner/module/action policy, DTO validation/errors, linked-resource ownership, token revocation, and audit attribution.
4. Wire V20 attribution columns to entities/services only after migration lineage review; never infer historic actors.
5. Standardize deletion/Trash semantics and coordinate file cleanup with durable retry/outbox behavior.
6. Add concurrency controls for focus/time mutual exclusion and optimistic stale-write detection.
7. Add database-backed integration tests for Flyway upgrade, repository queries, authorization, notification dedupe, attachment lifecycle, and concurrent writes in disposable environments.
8. Review reminder query scaling, timezone boundaries, registration races, and session invalidation policy against explicit requirements.

No fixes were implemented. Runtime and database behavior remain unverified.
