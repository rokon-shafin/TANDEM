# TANDEM — Phase 1 Product Specification

**Version:** 1.0  
**Status:** Approved product requirements; implementation remains gated on the roadmap and phase approvals.  
**Starting deployment:** Render branch `main`, commit `2ee3ec7`; Flyway V1–V12; PostgreSQL schema version 12 (per supplied startup log).  
**Architecture:** Preserve the existing Java 25 / Spring Boot / Thymeleaf / Spring Security / PostgreSQL / Flyway web application while adding a versioned API and a native Android client.

This document consolidates the approved requirements supplied by the product owner. It supersedes unresolved product questions in the Phase 0 audit and earlier technical plan where those documents conflict. Historical source findings remain valid as of their audit; approval here is not authorization to implement, migrate, contact production, or remove existing behavior.

## 1. Product vision and principles

Build a dependable, simple, multi-user productivity system with independent personal accounts, administrator-managed cross-user access, a retained web application, and a native Android application. PostgreSQL is authoritative. All access control is enforced by the backend. Preserve existing records, migration history, uploaded files, and web behavior while introducing reviewed additive changes.

Principles:

- Private by default across accounts; explicit grants are required for cross-user access.
- The central administrator can access and manage every account and record.
- Ownership and the authenticated actor are distinct identities.
- Deletion is recoverable soft deletion; permanent deletion is an explicit, audited operation.
- Android is native Kotlin/Jetpack Compose, not a WebView wrapper.
- Android writes require connectivity in release one. Room is a local read cache, not a second authority.
- Existing excluded modules remain implemented and their data remains intact.
- V1–V12 are immutable. No migration is applied to production/Neon without separate approval.

## 2. Starting architecture and compatibility baseline

- Existing web application: Java 25, Spring Boot, Thymeleaf, Spring Security, Spring Data JPA, PostgreSQL, Flyway.
- Verified Render deployment from supplied complete startup log: branch `main`, commit `2ee3ec7`, 12 validated migrations, schema version 12, no pending migration, PostgreSQL 18.7, application initialized successfully.
- Current checked-out source and local package use V1–V12. Other refs contain V13–V17, but these are not part of the verified Render migration history. Review each separately before any adoption; see [migration reconciliation](PHASE_1_MIGRATION_RECONCILIATION.md).
- Retain web login and existing web routes. Add Android API/authentication alongside them rather than replacing them.
- Preserve existing backend logic where it is correct and can be made safe through consistent ownership and permission checks.

## 3. Accounts and administrator

### 3.1 Independent user accounts

- Each person has an independent account and owns their personal records.
- Users can read and manage their own records subject to account status and system rules.
- Cross-user access is denied unless the central administrator explicitly grants the relevant action for that owner/viewer/module pair.
- No mandatory workspace is introduced.
- Retain existing web login and credential hashes.

### 3.2 Central administrator

There is one central system-administrator authority, represented by `MASTER_ADMIN`, with full system-wide access. It can:

- Create/manage accounts, change account status, suspend/deactivate users, and view every user's records.
- Create, view, edit, soft-delete, restore, and explicitly permanently delete records across owners.
- Grant/revoke cross-user permissions.
- Review administrative and cross-user audit events.
- Manage system-level settings and all Trash.

All administrative and cross-user operations, including reads and mutations, must record the authenticated actor and target owner. Administrative endpoints and actions must remain protected server-side, including direct API requests.

## 4. Cross-user permission model

Permissions are configured independently for each `(owner, viewer, module)` pair:

| Action | Meaning |
|---|---|
| View | Read records in the owner's module. |
| Create | Create a record under the owner's account. |
| Edit | Change an existing record under the owner's account. |
| Delete | Soft-delete an existing record under the owner's account. |

Rules:

1. A missing cross-user grant denies access.
2. Existing explicit `MemberDataVisibility` grants are migrated as **View=true** for the same owner/viewer/module pair. Do not infer Create/Edit/Delete from them.
3. Create, Edit and Delete default to false. Each requires its own explicit grant.
4. A module View grant from the administrator overrides existing item-level `hidden_from_members`/legacy hidden flags for records in that module. Those flags do not block a granted View. Legacy flags do not create a new grant.
5. Owner access and central administrator access are independent of cross-user grants; administrator access overrides item-level hidden flags.
6. Every protected operation rechecks permission on the backend, at both module and record level. A stale list result or Android cache is not authorization.
7. Create/Edit/Delete do not imply View. When the actor lacks View, successful mutations return a minimal bodyless response (normally HTTP 204) and reveal no record fields. Error responses must avoid leaking inaccessible record contents or enabling ID enumeration.
8. The server derives the actor from the authenticated principal and validates the target owner/resource. Never trust client-supplied `created_by`, `updated_by`, role, or permission values.
9. Permission changes are audited and take effect on the next protected server operation.

### 4.1 Permission modules

Required first-release permission modules:

- `TASKS_PROJECTS`: tasks, projects, subtasks/checklists, task history and task attachments unless a reviewed subresource rule is needed for storage safety.
- `PLANNER`: scheduled activities, class routines and planner/calendar projections. A linked task/goal's details are still subject to that record's own module permission.
- `HABITS_ROUTINES`: habits, completion entries and routine history.
- `FOCUS`: focus sessions and interruption records.
- `INSIGHTS`: owner-scoped derived views; an insight may aggregate only records the actor is authorized to view. This permission does not grant access to the underlying records.
- `NOTIFICATIONS`: notification history and preferences for the owner; delivery registration is bound to the authenticated account/device.
- `USER_MANAGEMENT`: account administration and permission management; available only to `MASTER_ADMIN`.
- `SETTINGS`: own profile/settings; administrator may manage system-level settings.

Other retained backend modules may keep legacy web behavior during transition but are not added to Android primary navigation. New API access for them is deny-by-default unless separately approved.

## 5. Ownership and audit attribution

Every user-owned record has an owner, and creation/update attribution is recorded wherever those lifecycle actions apply:

- `owner_id`: account that owns the record.
- `created_by`: authenticated account that created the record.
- `updated_by`: authenticated account that most recently updated the record.

Rules:

- If User A creates or edits under User B's account, `owner_id=User B`, while `created_by`/`updated_by=User A` as appropriate.
- Admin actions retain the affected owner and record the admin as actor.
- Preserve historical actor attribution when an existing history/audit event proves it.
- Historical actor identity that cannot be verified remains `NULL` or an explicit `UNKNOWN`; do not fabricate attribution by assuming the owner acted.
- Keep existing task/goal/domain histories. Add an audit event for administrative and cross-user reads and writes (create/edit/delete/restore/permanent-delete), account changes and permission changes.
- Record enough metadata for accountability (actor, owner, module/resource, action, time, outcome, correlation ID where available) without logging passwords, tokens or sensitive payloads.

## 6. First-release modules

### 6.1 Today Dashboard

Show today's scheduled tasks/activities, overdue and upcoming tasks, important priorities, habit completion, focus time and daily progress. Provide quick task creation. Dashboard figures must be owner-scoped and permission-filtered.

### 6.2 Tasks & Projects

Support task/project create, read, edit, completion and soft-delete; title/description, priority, deadlines, start/due times, subtasks/checklists, recurrence, categories/tags, project grouping, search, filtering and sorting. Validate all parent/child IDs, owner relationships, recurrence, dates and permission actions server-side.

### 6.3 Planner

Provide daily, weekly and monthly views; time-based scheduling, class routines, recurring events, rescheduling, overlap detection, links to tasks, and activity reminders. Preserve local wall time and the user's time zone; recurring blocks must be represented without duplicating persisted event rows. Do not disclose linked record details without permission for that record's module.

### 6.4 Habits & Routines

Support daily/weekly/custom-frequency habits, completion tracking, streaks/consistency, reminders and historical progress. Class routines remain a Planner capability; do not merge their data model destructively.

### 6.5 Focus

Support Pomodoro and custom focus/break durations, optional task link, completed session history, interruptions and focus statistics. Focus history is private to its owner unless explicitly granted.

### 6.6 Insights

Provide task completion, planned-versus-completed, habit consistency, focus time, daily/weekly summaries and trends. Apply authorization before aggregation and prevent private-data inference through counts.

### 6.7 Notifications

Support task deadline, scheduled activity, habit and custom reminders; history; snooze/dismiss; quiet hours; timezone handling; and duplicate prevention. Backend notification records are authoritative. Android uses both FCM server-triggered notifications and local scheduled reminders (details in §10).

### 6.8 User Management

Provide administrator account creation/management, suspend/deactivate, cross-user permissions, full admin data access, administrative logs and Trash management. Account invitations are deferred unless an existing dependency makes them essential; if needed, preserve existing invitation records and review their security migration separately.

### 6.9 Settings

Support profile/account and password/security settings, light/dark theme, notification preferences, timezone, date/time format, privacy/cache controls and device-session management.

## 7. Modules hidden from primary Android navigation

Hide the following from first-release primary navigation:

- Achievements
- Challenges
- Separate Journal
- Knowledge Base
- Learning Paths
- AI Assistant

This is a navigation/product-scope decision only. Do not delete these modules' backend code, database structures, migration history, user data, routes, or web functionality. Preserve compatibility and avoid destructive cleanup.

## 8. Deferred scope

Defer weekly planning, Goals as a separate Android module, advanced time tracking, exports and invitations unless a demonstrated existing dependency makes an item essential to an approved release-one workflow. Preserve their current data, migrations, web routes and backend functionality. Keep attachments needed by core tasks, subject to approved permission and safe storage rules; do not remove file bytes. Any deferred feature remains outside Android primary navigation/API scope unless needed for a core module.

## 9. Trash and deletion

- Deleting an eligible record sets a soft-delete state and moves it to Trash; active lists, search, planner, insights and notification generation exclude trashed records.
- Restore is permitted only to the record owner or central administrator. Cross-user Delete permission alone does not grant Restore.
- Trash retention is indefinite. No automatic purge/retention job is allowed under this requirement.
- Permanent deletion is a separate, explicit action by the record owner or central administrator. Log the actor, owner, target and outcome.
- Preserve attachment bytes until permanent deletion is explicitly requested and its database operation succeeds. File cleanup must be retryable and safe if database and file storage operations fail separately.
- Define dependency behavior before implementation: default to soft-deleting the selected aggregate and its owned dependent records as a recoverable unit; restore only records removed by that same operation; do not hard-cascade unrelated records. Permanent deletion must explicitly handle dependent rows, FKs, histories, notifications, and files.
- Admin may manage all users' Trash; owners may manage their own eligible Trash.

## 10. Authentication, Android and synchronization

### 10.1 Authentication

- Keep existing Spring Security web login/session and CSRF behavior.
- Add first-party Spring Boot authentication for Android; do not reuse remember-me cookies as mobile bearer tokens.
- Issue short-lived access tokens and rotating refresh tokens. Support device sessions, per-device revocation, logout, logout-all, account deactivation and refresh-token reuse/replay detection.
- Store only a verifier/hash for refresh tokens server-side. Android stores credentials in platform-protected storage. Tokens never appear in logs, URLs or analytics.
- Apply authorization to every API operation independent of client UI visibility.

### 10.2 Android client

- Native Kotlin, Jetpack Compose, Navigation Compose.
- Room holds an account-partitioned, owner-aware read cache. PostgreSQL remains authoritative.
- Mutations require a live server connection in release one. Do not queue offline writes.
- On every successful sync, refresh owner and permission metadata. Lock cached cross-user records when their permission-validation lease expires; after server confirms revocation, remove the inaccessible cross-user cache entries and local scheduled reminders. Switching accounts must not expose another account's cache.
- Recommended initial cache policy (assumption to make concrete in implementation): a 15-minute validation lease for cross-user cached data, encrypted local database/storage, lock on app resume after expiry, purge after confirmed revocation. Own-account cached reads can remain available offline subject to local device protection.
- Use stable IDs and idempotency keys for network retry safety, even though offline edits are not supported.

### 10.3 Notifications

- Use FCM for server-triggered events and Android local notifications for scheduled reminders. Keep backend notification rows as the authoritative history and deduplication record.
- Device registration is authenticated, per account/device, revocable, and cleaned up when FCM reports an invalid token.
- Support quiet hours, timezone/DST changes, snooze, dismiss, notification history and duplicate prevention across local and push channels.
- Use stable notification identity based on account/resource/occurrence/reminder type. The client and server must coordinate to avoid duplicate presentation.
- Avoid putting private task or health-like content into lock-screen push payloads by default; send a minimal event and fetch authorized details after opening.
- Recommended defaults if no existing preference exists (assumption): quiet hours 22:00–08:00 in the account timezone; snooze choices 5, 10 and 30 minutes. Runtime notification permission restrictions and Android background limits must be respected.
- Recommended Android scheduling default (assumption): inexact one-time `AlarmManager` alarms for due notifications, with `WorkManager` rebuilding schedules after boot/timezone changes or data refresh. Target up to five minutes of delivery jitter; request exact-alarm capability only after a tested core requirement justifies it and Android policy implications are reviewed.

## 11. API contract requirements

- Version all Android endpoints under `/api/v1`.
- Use explicit validated request DTOs and response DTOs. Never serialize JPA entities directly.
- Return stable JSON error envelopes with appropriate 400/401/403/404/409/429 statuses. Do not reveal inaccessible record contents or existence unnecessarily.
- Use bounded pagination, deterministic ordering, typed filters and ISO-8601 dates/times with explicit timezone rules.
- Preserve browser session security and CSRF. Scope bearer-token security to API routes. Do not globally disable CSRF.
- Resolve actor from the authenticated principal; authorize requested owner/module/action and record on every read/write.
- A successful Create/Edit/Delete without View returns a bodyless response and no record representation.
- API contracts and endpoint plan are enumerated in [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md).

## 12. Database and migration requirements

- V1–V12 are the verified starting baseline for Render commit `2ee3ec7`. Do not edit or renumber them.
- Any schema change must be additive and represented by new immutable Flyway migrations after V12, after individual review of any proposed V13–V17 changes.
- Preserve all current rows, foreign-key relationships, history/audit entries, soft-deleted records, user settings and uploaded files.
- Migration must map existing explicit `member_data_visibility.can_view=true` rows to View=true; Create/Edit/Delete=false for every existing cross-user pair. Legacy item hidden flags must not override a newly granted module View.
- New permission defaults deny all cross-user actions unless granted. Existing visibility grant preservation must be tested against sampled and full-row-count fixtures in an isolated database.
- Add owner/actor attribution without inventing legacy actors; use nullable `created_by`/`updated_by` where history does not verify the actor.
- Trash changes must preserve restorable rows and attachment bytes. No automatic purge.
- Before production migration, back up PostgreSQL and upload storage and verify restoration; production/Neon changes need separate explicit approval.
- See [PHASE_1_MIGRATION_RECONCILIATION.md](PHASE_1_MIGRATION_RECONCILIATION.md) for the branch V16 collision and individual V13–V17 review requirement.

## 13. Acceptance criteria

Phase 1 release meets this specification when:

1. Independent accounts cannot read each other's records without explicit View permission; default cross-user access is denied.
2. View/Create/Edit/Delete are separately enforced by the backend per owner/viewer/module and record.
3. Existing explicit visibility grants survive as View grants; other actions remain denied; legacy hidden flags do not block an admin-granted module View.
4. Mutations without View succeed only with the matching action grant and return no record data.
5. Ownership and actor attribution are distinct; verified historic actors remain, unknown historical actors remain NULL/UNKNOWN.
6. Admin and cross-user actions are audited; admin has global access.
7. Trash/restore/permanent delete follow owner/admin rules, indefinite retention, dependency safety and attachment preservation.
8. Web login continues to work; Android uses revocable, rotating first-party tokens and device sessions.
9. Android is native Compose; Room is account/owner partitioned, has no offline writes, and locks stale cross-user cache.
10. FCM and local notifications support deduplication, quiet hours, timezone, snooze and dismiss under Android limits.
11. Nine first-release modules work; excluded modules remain preserved in backend/data and are absent only from primary Android navigation.
12. PostgreSQL remains authoritative, V1–V12 remain unchanged, all migration/data preservation tests pass in an isolated test environment, and existing web behavior remains operational.

## 14. Implementation gate

This is the approved product direction, not an instruction to begin coding immediately. Implement in the separately reviewed order in [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md). No task in this document authorizes production/Neon access or migration, or bypasses a phase review.
