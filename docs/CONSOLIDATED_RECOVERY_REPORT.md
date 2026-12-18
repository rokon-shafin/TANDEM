# TANDEM Consolidated Recovery Report

**Prepared:** 2026-12-18  
**Scope:** Consolidates the five `docs/RECOVERY_AUDIT*.md` reports with narrow static checks of this workspace for Git state, Android test result artifacts, server API mappings, and Study Notebook references. No implementation or test run was performed.

## Executive summary

This workspace contains a Java/Spring web application and a substantial native Kotlin/Compose Android client. The source and planning history represent several rounds of partial development, but local Git metadata is absent, so the checkout's provenance, tracked/untracked status, branch, and exact mixture of committed and uncommitted work cannot be determined.

The most consequential confirmed source-level issue is API mismatch risk: Android's `TandemApi` declares a broad `/api/v1` REST contract, while a source search of `src/main/java` found no `@RestController` or `/api/v1` mappings. A client interface does not establish server implementation. Database lineage is also unresolved: migrations V1–V12 and V20 are present, V13–V19 are absent, and V20 cannot safely be applied based on the current evidence. Android has unit coverage and durable alarm machinery in source, but no device-level evidence for crashes, exact-alarm delivery, notifications, background execution, reboot restoration, or OS/vendor behavior.

## Evidence labels

- **Confirmed:** directly visible in the current workspace or explicit in a dated historical report.
- **Suspected:** a risk indicated by source shape or known compatibility constraints but not demonstrated as a failure.
- **Unverified:** requires a build, test, database, device, deployment, or other evidence not available here.

## Git state and implementation history

### Confirmed

- `git status --short --untracked-files=all` and `git rev-parse --show-toplevel` fail with “not a git repository” in this directory.
- Therefore, tracked changes, untracked files, staged changes, branch/commit identity, and source history **cannot be reported**. No claim that the workspace is clean or dirty is supported.
- The source tree contains the web backend, `android/` app, migrations, generated `target/`, `android/.gradle/`, and `android/app/build/test-results/` artifacts. Generated artifacts may be stale and are not provenance evidence.
- Existing reports document successive partial implementation passes and disagree in dates, test totals, and feature status. For example, [MOBILE_ROADMAP.md](../MOBILE_ROADMAP.md) says there is no Android app, while the present tree contains a native app. `FINAL_REBUILD_AUDIT.md`, `AUDIT_REPORT.md`, `IMPLEMENTATION_CHECKLIST.md`, and later Phase 1 planning reflect different snapshots.

### Cannot be determined

The workspace visibly accumulates implementation work from multiple phases, including incomplete and later-added features. Without Git history, it is **not possible to determine whether earlier partial implementations are mixed as tracked/untracked edits, merged commits, copied files, or generated artifacts**. A trusted repository checkout or source manifest is required.

## Confirmed problems

1. **Migration lineage gap.** Present SQL resources are V1–V12 and `V20__record_actor_attribution.sql`; V13–V19 are missing. V20 adds nullable actor foreign keys to numerous tables and explicitly says historic actors must not be inferred. Current source cannot establish which migrations a real database has applied.
2. **Android/server contract mismatch.** `android/app/src/main/java/com/tandem/mobile/data/TandemApi.kt` declares `/api/v1` methods. Static search found no `@RestController` or `/api/v1` mapping in `src/main/java`. The referenced server contract is therefore not present in the inspected server source. Whether an external service implements it, or the source tree is incomplete, is unknown.
3. **Release endpoint defaults to a live host.** `android/app/build.gradle.kts` defaults debug and release API URLs to `https://tandem-8o56.onrender.com/` when `TANDEM_API_BASE_URL` is unset. Release guards require HTTPS, Firebase values, and signing credentials, but do not make the default non-production.
4. **Testing is historical, not current.** No tests/builds were run for this report. Existing reports and generated result XML are dated and cannot establish current code health.
5. **Important verification gaps.** No database, migration, browser, Android emulator/device, release artifact, or live API verification was performed in the underlying recovery audits.

## Backend security, authentication, authorization, data integrity, API, and sync

### Confirmed source/document facts

- Web backend: Java 25 / Spring Boot 3.5.16, Spring MVC, Spring Security, Thymeleaf, JPA, PostgreSQL, Flyway (`pom.xml`). Web authentication is form/session based in `src/main/java/com/tandem/config/SecurityConfig.java`; it configures BCrypt cost 12, remember-me services, login limiter/filter, and account-status filtering. `application.properties` enables Flyway and Hibernate `validate`, uses environment-backed database settings with local defaults, and has a development fallback remember-me key.
- Mobile authentication code exists client-side in `android/app/src/main/java/com/tandem/mobile/data/ApiClient.kt`, `TokenVault.kt`, `AuthenticationFlow.kt`, and `WorkspaceRepository.kt`. It expects bearer access/refresh tokens and routes for login, refresh, logout, sessions, and account profile. That does not establish a matching backend token issuer or revocation store.
- `LoginRateLimiter` is an in-memory component per earlier source audits; the reports note that behavior is not durable across process restart/instances. Current production deployment configuration was not inspected.
- Permission/recovery concepts in `docs/PHASE_1_SPECIFICATION.md` and `docs/IMPLEMENTATION_ROADMAP.md` are approved/planned behavior, not proof of complete implementation. Required concepts include owner/viewer/module/action authorization, actor attribution, Trash/restore/permanent-delete rules, stable JSON errors, and versioned API behavior.
- `V20__record_actor_attribution.sql` proposes creator/updater columns. Whether service methods populate them consistently is unverified.
- Android `WorkspaceRepository` uses Room through `AccountCache` for some cached reads and clears the account cache on logout. The Phase 1 specification says Android writes require connectivity and Room is a read cache; no complete offline write/synchronization queue is established by the audit evidence.

### Suspected or unverified risks

- **Authentication:** token rotation/replay detection, expiry, multi-device revocation, account deactivation, and API JSON error behavior cannot be verified without server routes and tests. Existing web session/CSRF behavior must remain compatible when an API security chain is added.
- **Authorization/IDOR:** permission enforcement for every API list/detail/linked ID/write/delete/restore route is unverified. The client passes owner IDs on some calls; server validation must derive actor identity and independently authorize target owner and linked records.
- **Data integrity:** actor attribution, optimistic locking, transaction boundaries, duplicate-write idempotency, linked-owner validation, and concurrent timer exclusion are not established. Historical audit documentation notes service-level timer checks may still race across separate focus/time tables.
- **Sync/cache:** stale account/module permission data after grant revocation, cache invalidation on account switch, and behavior after failed refresh are unverified. No general offline write synchronization is confirmed. The planning specification defines connectivity-required writes, but current behavior needs a route-by-route check.
- **Notifications:** no closed-app delivery guarantee is verified. Existing web docs say browser notices use authenticated polling and Web Push while closed is absent; Android includes FCM components, but backend registration/delivery/outbox compatibility is unknown.
- **Backup/recovery:** attachment files are stored under `UPLOAD_DIR`; a database backup alone is incomplete. Durable storage, backup schedule, and restore exercise are not evidenced.

## Android crashes, alarms, notifications, background work, reboot, and compatibility

### Confirmed implementation present

- Native app: Kotlin/Compose; compile/target SDK 35, min SDK 26; Java/Kotlin target 17 (`android/app/build.gradle.kts`). Manifest has `allowBackup="false"`, `usesCleartextTraffic="false"`, notification/exact-alarm/boot/wakelock/foreground-media permissions, Firebase messaging service, and focus alarm receivers/service (`android/app/src/main/AndroidManifest.xml`).
- Focus timer scheduling is implemented in `FocusAlarmScheduler`: persists session/absolute trigger in shared preferences; uses exact alarm if allowed and otherwise `setAndAllowWhileIdle`; catches `SecurityException` with inexact fallback. On Android 12+ exact-alarm access depends on system permission.
- `FocusAlarmReceiver` starts the playback foreground service for verification, shows a fallback notification when service start fails, and schedules bounded verification retries. `FocusAlarmPlaybackService` rechecks the server session before playing a loop; a wake lock is bounded to two minutes for verification.
- `FocusAlarmBootReceiver` re-registers a pending alarm after `BOOT_COMPLETED` or exact-alarm permission state change. It restores the persisted alarm, but boot/device behavior has not been exercised.
- `TandemApplication.onCreate()` schedules periodic notification polling through WorkManager with network-connected and battery-not-low constraints, at a 15-minute interval. This is best-effort background work, not a precise delivery schedule.
- Pure policy tests exist: `FocusAlarmPolicyTest` (4 tests in stored XML) checks current/due/pending gating, absolute trigger calculation, exact-alarm permission choice, and retry backoff. `NotificationDeliveryPolicyTest` checks account scoping, app/runtime permission gates, and dedupe-key behavior.

### Crash and device findings

- **No confirmed Android crash or stack trace is recorded** in the five recovery audits. This is not evidence of crash-free operation.
- No device/emulator testing, crash analytics, Android vitals, OEM battery-management testing, process-death test, reboot test, notification-permission test, exact-alarm settings test, or API 26–35 matrix was run.
- **Suspected compatibility/delivery risks:** inexact fallback can be delayed; WorkManager is constrained by network and battery state; Android/OEM background restrictions can affect service starts and alarm timing; notification permission/channel state can suppress presentation; reboot restoration and force-stop/update behavior need device validation. The code contains fallback/retry paths, but those paths are not proven on devices.
- Other Android behavior, including token/cache handling, account switching, process recreation, and release minification/signing, is unverified. No statement that the app currently crashes or that alarm delivery is broken is supported.

## Database migration gaps

- Current files: V1–V12 plus V20; V13–V19 absent. `V20__record_actor_attribution.sql` adds `created_by` and `updated_by` foreign keys to multiple record tables and only `updated_by` for challenges. It preserves unknown historical authors as null.
- Historical planning docs report a Render baseline at commit `2ee3ec7`, V1–V12, schema version 12, based on a supplied startup log; this report did not independently query Render/Neon. They describe other lineages containing V13–V17 and a V16 collision: an earlier V16 optimistic-locking migration was later replaced by V16 hot-path indexes, with optimistic locking moved to V17. The current workspace's V20 adds another gap but does not resolve those histories.
- The historical docs also mention an earlier V18/18-migration report whose origin remains unresolved; the supplied Render log was said to report V12. No V18 file is present in this workspace.
- **Before changing migrations:** establish trusted source/artifact identity; obtain owner-provided redacted `flyway_schema_history`, checksums, success states, schema and PostgreSQL version; reconcile actual column/index state; test clean install and every confirmed starting lineage on sanitized disposable PostgreSQL; compare row counts and schema diffs; verify Hibernate validation and restore. Do not run Flyway on production/Neon, rewrite applied migrations, infer applied state from version number, fabricate actors, or use `repair`/`baseline`/ignore patterns as a shortcut.

## Missing or incomplete features

The following are missing, partial, or not verified in the project materials; status is not interchangeable with a confirmed defect:

- Complete backend `/api/v1` routes and typed DTO/error contract matching Android client expectations.
- Complete token/session lifecycle, device revocation, owner/module/action enforcement, audit attribution, Trash lifecycle, and tests for API access boundaries.
- Complete cross-module sync/cache invalidation and account/grant revocation behavior; offline writes are not part of the approved first-release model.
- Reliable notification/push delivery when the app is closed, server outbox/retry behavior, and end-to-end Android FCM registration/delivery.
- Android device verification for crashes, alarms, notification channels/permissions, background restrictions, reboot restoration, and release artifacts.
- Database lineage reconciliation and V20 compatibility validation.
- The **proposed Study Notebook integration with Daily Planner** is not present in the five audits, and a workspace text search for “Study Notebook”/“notebook” found no implementation or specification reference. Its exact data model, workflows, API, planner linkage, and acceptance criteria are unknown; treat as a product requirement to define, not as a diagnosed implementation defect.
- Other historical product gaps remain in repository reports: password-reset delivery, Excel export, complete per-user scoring/milestone coverage, broader admin recovery, offline PWA asset caching, full visual/accessibility QA, and comprehensive browser/integration coverage. These are historical documented gaps; current status needs confirmation.

## Tests, failures, and errors

### Fresh verification

None. This report did not run any test, build, lint, emulator, or database command.

### Historical results and observed failures

- `TEST_REPORT.md` records historical Maven passes: 34 tests (2026-11-23), then 40, 48, 52, 56, and 58 tests in later dated follow-ups through 2026-11-25; all recorded final runs show zero failures/errors/skips and `BUILD SUCCESS`. `AUDIT_REPORT.md` also records an earlier 31-test pass. `IMPLEMENTATION_REPORT.md` records a 56-test pass. These are differing snapshots, not a current result.
- The same historical report says an initial test run found and fixed two integration defects: MVC test slices could not instantiate a route interceptor, and an empty permission list incorrectly granted every module. It reports a final 56-test pass after the fixes; exact failing test names/counts are not supplied there.
- `IMPLEMENTATION_REPORT.md` records a browser time-selector state bug where an incomplete selection reset the controls; it was fixed and a lightweight DOM harness plus the 56-test suite reportedly passed. This was a UI defect, not a current known test failure.
- Historical tool/environment failures: Maven Central transfer prevented a dependency-tree inspection/Flyway upgrade verification (`TEST_REPORT.md`, `AUDIT_REPORT.md`); Node.js was unavailable for JS syntax checking; PostgreSQL/browser access was unavailable for integration/visual verification. The routine save exception that motivated error handling was not reproduced against PostgreSQL; reports say the actual database cause remained unknown.
- Existing Android Gradle XML artifacts under `android/app/build/test-results/testDebugUnitTest/` have timestamps of 2026-12-02 and aggregate to 105 tests, 0 failures, 0 errors, 0 skipped across 17 suites, including `FocusAlarmPolicyTest`, `NotificationDeliveryPolicyTest`, `AuthenticationApiClientIntegrationTest`, and UI support tests. These are stored historical artifacts, not freshly run or proof that current source matches the tested binary/source revision.
- No known unresolved automated test failure or Android crash is established by the available evidence. The transient fixed failures and environment errors above are the known reported items.

## Prioritized risk assessment

| Severity | Risk | Basis |
|---|---|---|
| **Critical** | Migration/source/database lineage mismatch could make startup or schema changes unsafe. | V1–V12 plus V20 present; V13–V19 missing; actual DB history/checksums unknown; historical V16 collision. |
| **Critical** | Android declares an API contract not found in inspected backend sources. | `TandemApi.kt` has `/api/v1`; no `@RestController` or `/api/v1` mapping found in `src/main/java`. API compatibility and deployment identity unknown. |
| **High** | Authorization, token lifecycle, audit attribution, and sync/cache isolation are not demonstrated end to end. | Client/server contract absent in workspace; per-owner/action controls and lifecycle require route-level validation. |
| **High** | Release build can default to a live backend. | `android/app/build.gradle.kts` default API URL. |
| **High** | Android alarms/notifications/background delivery can vary by permission, OS, and device; no device verification exists. | Exact-to-inexact fallback, WorkManager constraints, service fallback/retry; only policy unit tests recorded. |
| **High** | Git provenance and change state are unknown. | No `.git`; no diff/history or tracked/untracked inventory possible. |
| **Medium** | Local cache privacy and invalidation after permissions/account changes are not fully proven. | Room account scoping/logout clearing are present; encryption, revocation and all module invalidation unverified. |
| **Medium** | Backup/restore can omit attachment files. | Filesystem `UPLOAD_DIR`; coordinated restore not verified. |
| **Medium** | Study Notebook / Daily Planner integration has no available spec or implementation evidence. | No notebook reference found; requirements and acceptance criteria absent. |
| **Low** | Historical reports and generated outputs can mislead current readiness decisions. | Stale roadmap, varying counts, dated test XML, and no source provenance. |

## Proposed implementation and recovery order

1. **Provenance and inventory:** establish a trusted revision/source manifest and current file hashes; identify exact backend and Android source/artifact relationship. Do not infer Git changes from this directory.
2. **Database reconciliation:** obtain authorized redacted Flyway/schema evidence; map confirmed lineages; test V20 only in sanitized disposable database(s); approve a forward-only strategy before any production migration.
3. **API contract and security:** map every `TandemApi` route to server code; resolve missing routes; define DTO/error behavior; implement and test auth/session lifecycle, authorization, attribution, idempotency, and web CSRF compatibility according to approved Phase 1 requirements.
4. **Data/sync/cache correctness:** verify account/owner scoping, stale-grant invalidation, logout/account-switch cleanup, online-write semantics, and server-authoritative conflict handling using synthetic accounts and contract tests.
5. **Android reliability:** test supported API levels and representative devices for process death, exact-alarm permission changes, inexact fallback, notification denial, reboot, force-stop/update, foreground-service restrictions, offline/server errors, and duplicate delivery. Keep release target on an explicitly reviewed staging endpoint until promotion.
6. **Product scope:** specify Study Notebook and Daily Planner integration (entities, planner links, reminders, API, permissions, offline/cache behavior, acceptance tests) before implementation. Review other documented feature gaps against current requirements.
7. **Release validation:** clean backend and Android builds from trusted source; run backend and Android suites, disposable PostgreSQL migration/integration tests, API contract/security tests, and device smoke tests; verify signed artifact, secrets, backups including uploads, and restore procedure.

This order is a proposal only. No implementation, migration, deployment, production access, or Git-history change is authorized by this report.

## Questions Requiring Human Review

1. What trusted source revision or artifact is this workspace intended to represent, and can a Git checkout or signed source manifest be provided?
2. Which server artifact currently serves the Android app's `/api/v1` endpoints, and is that service separate from the backend source in this workspace?
3. What are the exact Flyway histories/checksums and schema versions for each database environment, including the origin of the earlier V18 report and whether any environment applied V13–V19 or an older V16?
4. Is `tandem-8o56.onrender.com` the approved production endpoint for Android releases, or should a staging endpoint be required by default?
5. Which Android API levels/devices are supported, and what alarm punctuality and closed-app notification guarantees are product requirements?
6. What are the expected Study Notebook workflows and its relationship to Daily Planner events, tasks, reminders, permissions, and offline read cache?
7. Which historical test run corresponds to the intended source revision, and are there current CI, crash analytics, or device test results not present in this workspace?
