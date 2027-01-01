# TANDEM Application Audit Report

**Review basis:** source and test inspection of the local checkout at `2ae605d95179fb5f6d6ecfd087db22b7807217d` on branch `codex/phase-0-safety`. The checkout was clean before this report was created. This report file is the only change made for this audit.

**Scope:** Android client, Spring Boot web/API backend, admin controls, account/data sharing, reliability and current operational limitations. This is a code review plus limited prior staging/device observations, not a complete penetration test or production certification. No application code, configuration, migrations, tests, staging data, or Git history were changed.

## Executive summary

TANDEM has substantial functionality: user accounts and device sessions, a Master Admin area, feature restrictions, account-to-account sharing, planner/tasks/habits/focus workflows, notifications, reminders, and optional location and screen-time collection. Many sensitive API routes authenticate requests and perform role or owner checks. Android tokens are encrypted with an Android Keystore key, app components that receive alarms or push messages are non-exported, and the app disables cleartext network traffic.

The central release concern is **inconsistent data-sharing enforcement**. The newer sharing service models explicit viewer-to-subject grants, but legacy task and other module repository queries still contain fallback visibility rules that can return cross-account records without an explicit grant. In particular, task queries allow records with `hiddenFromMembers=false` when no legacy visibility row exists. Admin-owned permissions are not mirrored into that legacy table, so a task with the default visibility value may pass the query for a member without the new matrix being checked. This conflicts with the stated product rule that cross-user data is visible only when the Master Admin grants it. The staging test account had an admin-owned task in its local cache; its actual sharing grant was not checked, so that observation alone does not prove that task was ungranted.

There is also a token-lifetime inconsistency: API responses advertise a one-hour access-token lifetime, but bearer validation uses the mobile session expiry, which is set to the refresh-token lifetime (default 30 days). The access token is not independently expired at one hour.

The admin controls can manage accounts, invitations, module availability, and sharing visibility. The legacy permission endpoint accepts View/Create/Edit/Delete lists but unions them into one module-level visibility set, then reports each operation as having the same value. It therefore does not implement independent CRUD authorization. The newer sharing matrix is a visibility grant matrix, not a CRUD rights matrix.

Recent prior verification recorded passing selected/full backend and Android tests and a successful debug APK. Those results do not prove every endpoint boundary or device behavior. No physical-device integration suite was completed in the recent reliability reports. The staging phone session tested some ordinary user screens but was not a deep feature-by-feature test. Firebase push delivery was not verified; the tested debug build had no FCM configuration. A production-readiness recommendation is **hold** until the sharing enforcement and token expiry discrepancy are resolved and regression-tested, then complete device and production-configuration validation.

## Findings

### High — Legacy module reads can bypass explicit cross-user grants

- **Confidence:** High (source behavior confirmed; exact affected records depend on record flags and database state).
- **Component:** Backend task, goal, journal and other legacy module read paths.
- **Evidence:** `src/main/java/com/tandem/repository/TaskRepository.java` query methods `findVisibleTo`, `findVisiblePageTo`, `findCalendarVisibleTo` and visible-count methods allow a record if `hiddenFromMembers=false` and no `MemberDataVisibility` row exists. `TaskRecord` defaults this field to false. `MemberDataVisibilityService.save()` in `src/main/java/com/tandem/service/MemberDataVisibilityService.java` does not create legacy rows for pairs involving a Master Admin; only five newer sharing categories are mirrored into `SharingPermission`. The task API calls these repository methods (`src/main/java/com/tandem/api/TaskApiController.java`) rather than checking `SharingService.canView` for each returned record. Similar fallback rules occur in `GoalRepository` and `JournalEntryRepository`; their category support in the new matrix is incomplete or absent.
- **Impact:** Depending on the record’s flags and relationship, a signed-in member can receive another account’s record without the explicit Admin grant required by the product rule. The query can also treat an unconfigured legacy relationship as visible. UI restrictions do not prevent direct API data exposure.
- **Safe scenario:** A member requests the task list while an admin-owned task has its default visible flag. The query’s fallback can include that row when no matching legacy permission row exists, even though admin pairs are not written to that legacy table. The path does not consult the explicit sharing matrix.
- **Recommended fix:** Make a single server-side authorization policy authoritative for every cross-account read and write. Require a current explicit grant for cross-account data (plus any consent rules), including Admin-owned data. Remove default-visible fallbacks where they conflict with the product policy. Apply the policy consistently to list, detail, calendar, dashboard, search, aggregate, attachment, and write routes. Revoke should take effect on all paths immediately.
- **Required regression tests:** Real repository/API integration tests for ungranted and granted admin-to-member, member-to-member, and member-to-admin reads; test all list/detail/calendar/dashboard/aggregate paths and grant revocation. Verify no rows, counts, names, or derived statistics leak after revoke.

### High — Access token is accepted beyond the advertised one-hour expiry

- **Confidence:** High.
- **Component:** Mobile session authentication.
- **Evidence:** `src/main/java/com/tandem/api/MobileTokenService.java` advertises `ACCESS_TOKEN_TTL_MINUTES = 60` in `accessTokenTtlSeconds()`. However, `resolve()` only checks `MobileSession.isExpired()`, and `MobileSession.expiresAt` is assigned by `issue()`/`rotate()` using the refresh-token TTL (default 30 days). The bearer token is the stable `sessionId.tokenSecret`; there is no separate access-token `issuedAt`/expiry check. `AuthApiController.tokenResponse()` returns the one-hour `expiresIn` value.
- **Impact:** A copied bearer access token can remain usable for roughly the session/refresh-token lifetime, not the one-hour lifetime reported to clients, unless the session is revoked, account deactivated, or refreshed (which rotates the token secret). This expands the exposure window for an access-token leak.
- **Safe scenario:** A bearer token copied from a device remains accepted after the client’s stated one-hour access expiry while the session itself remains valid.
- **Recommended fix:** Store and validate access-token expiry independently from refresh-token/session expiry, rotate access credentials on refresh, and align response metadata/client behavior. Consider short access-token lifetime and explicit session idle/absolute limits.
- **Required regression tests:** Advance a controllable clock past access expiry while before refresh expiry and assert bearer authentication fails; assert refresh still succeeds; verify revocation, disabled-account handling, and refresh grace behavior.

### Medium — Admin CRUD permission controls collapse into one view-level module grant

- **Confidence:** High.
- **Component:** Admin access-control API and UI.
- **Evidence:** `src/main/java/com/tandem/api/AdminApiController.java` `updatePermissions()` unions `view`, `create`, `edit`, and `delete` into one selected-module list and calls `MemberDataVisibilityService.save()`. `permissions()` returns the same `on` value as `canView`, `canCreate`, `canEdit`, and `canDelete`. The Android client sends four lists (`AppViewModel.savePermissions`, `TandemApi.kt`) but the server discards their independent meaning. Individual module controllers may have owner/admin checks, but this endpoint cannot express separate grants.
- **Impact:** The UI/API implies independent CRUD control that is not actually persisted. Depending on controller behavior, an account granted visibility may also be allowed to change or delete records through shared write routes, or the UI may show inaccurate rights. This is inconsistent with the requested independent View/Create/Edit/Delete controls.
- **Recommended fix:** Persist separate operation permissions and enforce each on every route, or change the product/UI contract to accurately state that the setting is read-only visibility. Cross-account create/update/delete must use explicit server-side capability checks, never client-supplied owner IDs alone.
- **Required regression tests:** For each resource family, verify view-only, create-only, edit-only, delete-only, and revoked access at API level, including direct-ID requests and forged owner IDs.

### Medium — Explicit sharing categories do not cover every data family consistently

- **Confidence:** High for category mismatch; medium for exposure without a per-controller trace of every family.
- **Component:** Sharing matrix and legacy data modules.
- **Evidence:** `SharingType.java` contains LOCATION, SCREEN_TIME, TASKS, PLANNER, CALENDAR, FOCUS, and HABITS. `MemberDataVisibilityService.MODULES` also includes GOALS, ROUTINE, JOURNAL, TIME_TRACKING, LEARNING, KNOWLEDGE, CHALLENGES, WEEKLY_PLAN, DAILY_REVIEW, and ACHIEVEMENTS. `sharingTypeFor()` only maps the five non-sensitive shared modules TASKS, PLANNER, CALENDAR, FOCUS, HABITS. Admin pairs skip legacy visibility persistence. Legacy repository queries such as `GoalRepository` and `JournalEntryRepository` retain their own conditions/defaults rather than using the new matrix uniformly.
- **Impact:** Admins cannot express the same explicit grant policy for all data families in one consistent control. Some families retain older `shared`/`hiddenFromMembers` behavior; others may not be grantable through the new matrix. Users can see confusing/inconsistent results across app screens.
- **Recommended fix:** Define a complete resource-to-permission map, document which records can be shared, migrate each endpoint to it, and make the admin UI show the effective server-side rule. Where a category is private by design, make that limitation explicit and enforce it consistently.
- **Required regression tests:** A matrix test over every listed module, resource type, and role pairing; verify the admin UI/API’s displayed grant matches actual endpoint results.

### Medium — Feature restrictions are separate from data-sharing grants and can be confusing

- **Confidence:** High.
- **Component:** Admin feature access and sharing.
- **Evidence:** `FeatureAccessService.java` controls whether a member can call modules. `SharingService` controls who may see shared data. The API filter maps routes separately. Blank/legacy feature access means all modules; explicit empty selection encodes `NONE`. Master Admin cannot be restricted through the feature endpoint. Settings are always available, and user management is role-gated.
- **Impact:** A user may be granted data visibility but still be blocked from a feature route, or may have a feature enabled without a data grant. Invitation defaults can enable all features. This is a product configuration limitation, not by itself an authorization bypass.
- **Recommended fix:** Display “feature enabled” and “data shared with this account” as distinct controls with clear effective-state explanation. Provide a per-user effective-access summary and test invitations plus subsequent restrictions.
- **Required regression tests:** API tests showing feature enabled/no data grant and data grant/feature disabled produce the intended, documented outcomes; include legacy blank values and explicit `NONE`.

### Medium — Android logout clears credentials and local reminder state, but server revocation depends on network completion

- **Confidence:** Medium; source cleanup exists, but full end-to-end behavior wasn’t exercised here.
- **Component:** Android logout/account switching.
- **Evidence:** `WorkspaceRepository.logout()` attempts server logout and FCM cleanup, then removes local credentials and cancels local reminders/notifications. The code comment says cleanup remains bounded and credentials are removed even if FCM/network is unavailable. Backend has per-session and logout-all revocation in `AuthApiController` and `MobileTokenService`.
- **Impact:** On offline logout, local access is cleared but the server-side session may remain valid until expiry or later revocation. Anyone holding a copied token can continue using it during that period. Current UX may not clearly distinguish local sign-out from confirmed server revocation.
- **Recommended fix:** Track a durable revocation request and retry it after reconnect, or show whether server revocation was confirmed. Keep local logout immediate. Ensure account-switch cleanup clears all account-scoped caches, workers, alarm state, and push-token association.
- **Required regression tests:** Offline logout then reconnect; revoke one device and logout-all; switch accounts with pending workers, caches, alarm records and push token; verify no old-account operation runs with the new token.

### Low — Refresh-token grace intentionally permits a rotated token briefly

- **Confidence:** High (intentional design).
- **Component:** Mobile refresh flow.
- **Evidence:** `MobileTokenService.refresh()` accepts an old refresh-token hash for a fixed 60-second grace interval to recover when the previous refresh response is lost. The retry rotates again without extending the grace deadline. Only the hash is stored; revoke removes grace rows.
- **Impact:** A stolen outgoing refresh token can be retried within the grace window. The bounded grace is a deliberate availability tradeoff; the implementation does not describe token-family compromise detection or revoke the entire session on old-token reuse after grace.
- **Recommended fix:** Keep the fixed short grace only if required by client retry semantics. Consider binding the retry response to the same device/session, alerting on reuse, and documenting how ambiguous concurrent refreshes are resolved.
- **Required regression tests:** Existing refresh tests should cover lost response, concurrent refresh, after-grace rejection, revoked session, and disabled account. Confirm test names/coverage before treating these as complete.

## Admin controls

The backend admin API is in `src/main/java/com/tandem/api/AdminApiController.java`; the app exposes corresponding controls through `MainActivity.kt`, `AppViewModel.kt`, and `SharingSettingsSection.kt`.

- **Accounts:** list users; activate/deactivate accounts; reset passwords; prevent an Admin from deactivating their own account and prevent disabling the last active Master Admin. Account state changes are audited. Deactivation causes mobile token resolution to reject the account; relevant account service paths revoke sessions.
- **Invitations:** issue single-use or limited-use codes (1–20 uses), optionally expire them (1–90 days or never), revoke codes, and constrain initial feature access. The plaintext invitation code is returned only at creation; stored code is hashed.
- **Feature availability:** enable/disable modules per ordinary user. Master Admin cannot be restricted through this endpoint; Settings is always available and user management remains role-restricted.
- **Data sharing:** newer Admin matrix has per-viewer/per-subject categories, but it is a visibility matrix for seven categories, and legacy module controls include more categories. See findings above for enforcement mismatch.
- **Admin data operations:** moderation counts and record/category deletion exist. Source guards prevent deleting Master Admin records in relevant moderation paths; the report does not claim all administrative actions across all controllers were formally proven safe.
- **Sessions:** a user can list/revoke their own device sessions and log out all; admin account deactivation revokes mobile sessions through account services.
- **Audit trail:** permission and account actions create `AuditLog` entries in the inspected paths. A complete audit-log retention, tamper-resistance, and access review was not performed.

## User controls and capabilities

Users can register with an invitation, sign in, manage their own password/session, and use enabled modules. The Android app includes task, goals, planner/calendar, routines, habits, focus/time tracking, learning/knowledge, journal, notifications, location/screen-time sharing, and settings screens (module availability varies by feature grant).

Users may control their own location and screen-time consent in the sharing settings. Location sharing requires Android runtime/background location permission and is represented by a foreground service notification. A member cannot access User Management; API-side role checks exist for admin routes. The newer share API filters the unified member-data response through `SharingService.canView`, but this does not repair repository endpoints that do not consult the service.

Android token persistence is implemented in `android/app/src/main/java/com/tandem/mobile/data/TokenVault.kt`: AES-GCM ciphertext is stored in private SharedPreferences, and the encryption key is created in Android Keystore. Android manifest uses `allowBackup=false`, `usesCleartextTraffic=false`, and marks the app’s service/receiver/provider components non-exported except the launcher activity. These are positive controls; they do not replace backend authorization.

## Product and operational limitations

- **Cross-user data:** Sharing is intended to be controlled by Master Admin grants. Current repository-level fallback rules make effective access inconsistent. Resolve this before inviting real users to share private data.
- **Location freshness:** Live location depends on user consent, location permissions, device location settings, connectivity, Android background execution, battery policy, and another account having the correct grant. Background limits can delay uploads. A map cannot display new points if the sharing phone is logged out, has stopped the service, or cannot upload.
- **Screen-time data:** Collection depends on Android Usage Access and background work scheduling. The feature is Android-specific and should be treated as best-effort under OEM battery restrictions.
- **Notifications:** Local reminders depend on notification permission, alarm capability, and OEM battery policy. Remote push requires valid Firebase configuration and device-token registration. The tested staging debug build had blank FCM build configuration, so push delivery was not exercised; an empty inbox does not establish a defect by itself.
- **Offline behavior:** Local cache and reminder completion retry support exists, but general offline write reconciliation and conflict handling remain incomplete per `RELIABILITY_PROGRESS.md`. Do not assume every offline edit will reconcile safely.
- **Recurrence/reboot:** Weekly class/routine alarms have implementation and selected tests, but physical reboot/force-stop/battery-condition checks were not completed. General planner recurrence alarms remain incomplete.
- **Accountability:** Source links and recurring accountability work have partial coverage. Historical records with unknown provenance cannot be reliably linked, and progress reports list lifecycle edge cases and device/server verification as outstanding.
- **Platform:** Android permissions and background behavior vary by Android version and device vendor. No iOS client is in this repository scope. App updates use a user-confirmed APK installation flow, not silent installation.
- **Deployment:** The staging endpoint and phone session are not production certification. Production database, secrets, HTTPS/proxy behavior, real Firebase credentials, monitoring, backups, and restore procedures require deployment-owner validation.

## Test evidence and coverage gaps

### Results available from existing project reports

The following results are copied from `RELIABILITY_PROGRESS.md` and `RELIABILITY_VERIFICATION_REPORT.md`; they were not re-run as part of this audit:

- Prior Android selected functional tests: 31 passed.
- Prior backend selected functional tests: 40 passed.
- Prior Android debug APK build: succeeded.
- Prior isolated PostgreSQL/Flyway validation: 30 migrations validated; Flyway warned the tested PostgreSQL support ended at PostgreSQL 17 while the validation DB was PostgreSQL 18.7.
- Earlier progress report records 343 Spring Boot tests and 303 Android unit tests passing at a prior point; later reports state full suites were not run at the reliability checkpoint. These reports are historical, not proof of current complete suite status.
- Android lint had prior errors in API/Compose lint findings, reported in conversation context; confirm current status before release.
- No physical-device reboot, force-stop, offline, alarm, battery-restriction, or complete permission test is claimed here.

### Security and correctness tests needed

- Repository-backed cross-account visibility tests for each endpoint and aggregate, including no-grant and revoked-grant cases.
- Independent CRUD authorization tests for each resource family, including IDOR/direct-ID paths and forged owner IDs.
- A test proving the advertised access-token expiry is enforced separately from refresh-token expiry.
- End-to-end account switch tests across cache, Room, push registration, alarms, WorkManager, and pending offline writes.
- Registration/invitation limits, login throttling under proxy/IP behavior, disabled-account revocation, refresh grace/concurrency, and session cleanup tests against the real persistence layer.
- Request-body validation and mass-assignment tests for every API write DTO; unknown fields and invalid nested IDs should be rejected or safely ignored by a documented policy.
- Device tests for notifications, exact alarms, location background upload, screen-time collection, OEM battery behavior, reboot, and force-stop.
- FCM integration test against a staging Firebase project with two accounts/devices and permission changes.

## Areas inspected without a confirmed issue in this review

- Passwords use `BCryptPasswordEncoder(12)` in `SecurityConfig`; password policy is invoked on registration/change flows inspected.
- Refresh tokens are random values and only SHA-256 hashes are stored. Session revocation removes associated grace-token rows. Login/register have rate limiter implementations.
- API security is stateless Bearer authentication. Non-auth `/api/**` routes require authentication; CSRF is disabled for the stateless API and web routes retain session-based security. No CORS configuration or `@CrossOrigin` declaration was found in inspected application source; this is not equivalent to a full browser-origin test.
- Android cleartext traffic is disabled, token secrets are encrypted at rest through Android Keystore, and alarm/push/location components are non-exported in the manifest.
- API feature filtering is enforced server-side by `ApiFeatureAccessFilter` and `FeatureAccessService`; Master Admin role checks are explicit in inspected admin API controller paths.
- SQL query parameters in the inspected repository methods are bound parameters/JPQL. No confirmed SQL injection path was identified in the inspected code.

These observations are limited to inspected source paths and do not certify every controller, dependency, deployment setting, or data migration.

## Recommended remediation order

1. Fix cross-account authorization so every record read/write/aggregate requires the intended explicit Admin grant; add database-backed tests before rollout.
2. Implement and test actual one-hour access-token expiry independently of refresh-token expiry.
3. Replace or relabel the collapsed CRUD permission model, then enforce operation-specific rights on every API route.
4. Publish the full resource-sharing matrix and align all module endpoints with it; audit member-to-member and Admin-to-member access after migration.
5. Verify offline logout/account switching and pending-work isolation, then test push and background location with valid staging configuration and real devices.
6. Close reliability gaps and run complete Android/backend suites, lint, migration validation against the production PostgreSQL major version, and release build checks.
7. Validate production secrets, HTTPS, database access/backup/restore, Firebase, monitoring, and incident response before release.

## Release recommendation

**Hold production release for shared accounts and sensitive data until the High findings are fixed and regression-tested.** Do not rely on Admin UI visibility settings or Android UI filtering as the security boundary. Other release readiness work remains: CRUD rights are not independent, module sharing is inconsistent, full device behavior is unverified, and push delivery was not validated in the tested debug configuration.

