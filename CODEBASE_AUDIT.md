# TANDEM codebase audit

Audit date: 2026-12-18. Source inspection only; no application source changed during this audit. This report distinguishes source presence from tested/runtime behavior.

## 1. Repository and history

- One commit exists: `a9e9573 baseline`. It is the complete initial snapshot, not a clean Phase 0 result.
- No phase commits exist. `git status` shows 10 staged report renames, documentation edits and deleted circuit files, numerous Java/test edits, and untracked `.vscode/`, cleanup records, `AuditAttribution`, registration limiter and token-cleanup scheduler.
- These changes mix cleanup, security, authorization and focus-accounting work. They cannot be mapped cleanly to a single commit/phase. Some report files exist under `docs/archive/` but their original links/content still mention old paths; README/architecture links were edited, while archived history has intentionally stale internal references.
- `.gitignore` covers Java/Android build artifacts, logs, uploads, dotenv files, node modules and IDE metadata. `.vscode/` is not ignored and currently untracked.
- Circuit files are deleted in the working tree; the simulator HTML referenced the SVG, but no product source/build config referenced the simulator.

## 2. Backend structure

The Java app has controller/service/repository/model layers, Spring Security, Thymeleaf templates/static assets, PostgreSQL and Flyway migrations V1–V12 plus V20. Hibernate is configured `validate`. Current model entities reference `AuditAttribution`; V20 adds nullable `created_by`/`updated_by` columns, but the embeddable Java class was absent from baseline and is now an untracked working-tree file. This is a baseline compile defect masked only by uncommitted recovery work.

### Security and authorization

`MemberDataVisibilityService.mayView` centralizes owner/admin and explicit/fallback rules. Existing task, schedule and several controllers already use it. The current working edits added it to notification fan-out and selected task/goal association writes. Goal mutation policy is owner/admin in current source; this agrees with the master prompt. Coverage remains inconsistent: ScheduleService uses the service, but older task/goal checks remain in Focus, TimeTracking and other parts unless specifically changed. `GoalService` has a new constructor dependency that was not reflected in the original tests until that test was edited.

Login throttling now uses IP+account pair and a higher per-IP threshold in the working tree, with a bounded access-order map. It is process-local, so multiple application instances do not share counters. The original clock-injected test was replaced by two tests; expiry-window and LRU behavior are not covered. No trusted-proxy/forwarded-header policy was found. Registration has an in-memory IP/email throttle and a generic service failure response; controller attempts are counted before form validity is checked. The limiter clock is not injectable.

The current SecurityConfig emits a restrictive CSP (`script-src 'self'; style-src 'self'`) but templates contain inline scripts (e.g. dashboard greeting) and many dynamic `th:style` attributes. These will be blocked. No nonce/hash mechanism or full inline-to-static migration is present. HSTS was explicitly disabled in the edited chain; HTTPS/proxy deployment behavior must be set correctly by environment. Session registry invalidation on password change is absent. A scheduler deletes `persistent_logins` older than 30 days but has no test and assumes schema/column names at runtime.

Password checks now include 12-character minimum and 72-byte UTF-8 maximum in registration, password change and admin bootstrap. Byte limits are correctly material to BCrypt; UI constraint length is characters, not byte length, so service validation is authoritative.

Attachment handling detects media type from extension and checks signatures; PNG checks all signature bytes, JPEG checks SOI/EOI, DOCX scans ZIP entries. It loads the whole upload into memory (bounded by upload size) and saves/flushed the DB row before file copy. There is no transaction rollback synchronization; a later DB commit failure can orphan the file. PDF validation checks only a small prefix, not full document structure. Download headers still need end-to-end inspection. Attachment upload uses owner/admin checks, but module visibility consistency needs audit.

Invitation revocation audit now masks the code suffix. Generic cleanup invitation deletion logs no code. Registration duplicate race is caught, but catching a constraint exception inside a transaction can leave transaction rollback-only; verify behavior with a real database.

### Correctness/data integrity

Focus session changes cap FOCUS/break elapsed at planned seconds and STOPWATCH at 12 hours. Task-linked break sessions are rejected; finishing adds task duration only on the first running→completed transition and only for FOCUS. No scheduled stale-session completion exists. Session elapsed model now contains cap logic, but task counting remains vulnerable to concurrent finish requests without row locking/versioning.

Priority sorting and stable secondary keys are not implemented. Recent focus/time queries still fetch top 500 globally, then filter and limit in Java. Habit and learning path listing also stream broad repository results. CSV visibility/range limiting is not proven. Hard-coded Asia/Dhaka remains in `AchievementService`, `ChallengeService`, controller defaults, demo seeder and `UserAccount` default; no complete profile timezone selector exists.

Goal progress still has the original status overwrite behavior; there is no progressMode column/migration. Notification read-all/pagination/watermark/locking improvements are absent. Scheduled reminders compare exact minutes and can miss ticks; no shared lock was found. `GlobalExceptionHandler` contains UserFacingException support but still handles illegal argument/state generically; controller-specific PRG/JSON error behavior is incomplete. `@Validated` coverage was not established. Task returnTo and CSV count parity are missing.

### Study Notebook and web design

No Study Notebook model, repository, service, routes, migration, templates, planner linkage, markdown sanitizer, dashboard widget, achievements or API endpoints are present. Existing `DESIGN_SYSTEM.md`, `app.css`, and many vanilla scripts establish a UI baseline but Phase 8 token/component migration and animation requirements are not met. There is no Playwright/Lighthouse setup, screenshots, or Lighthouse evidence. Templates have inline/dynamic style/script patterns that conflict with strict CSP.

## 3. Android Kotlin client

Android app is Kotlin + Jetpack Compose, Retrofit/OkHttp, Room cache, DataStore, WorkManager and Firebase Messaging. It includes separate support modules for workspace visibility, settings, planner, habits, insights, focus and notifications. Unit test sources exist under `android/app/src/test`; no instrumentation/browser test evidence was inspected. Build configuration targets SDK 35, min SDK 26, and Java/Kotlin bytecode 17. Release build requires HTTPS API, Firebase values and signing material. Default API URL points at the configured production service when local configuration is absent.

### AlarmManager and focus playback audit

- `FocusAlarmScheduler` persists one session ID/trigger/handled state in SharedPreferences. It uses `setExactAndAllowWhileIdle` when Android permits exact alarms and falls back to `setAndAllowWhileIdle`; SecurityException also falls back. It cancels by immutable explicit broadcast PendingIntent and has bounded retry delay (60s to 15m).
- Exact-alarm access is queryable via `hasExactAlarmAccess`; manifest requests `SCHEDULE_EXACT_ALARM`. No user-facing exact-alarm settings intent flow was verified in inspected files.
- `FocusAlarmBootReceiver` restores pending alarms on BOOT_COMPLETED and exact-alarm permission state changed. Manifest declares RECEIVE_BOOT_COMPLETED. Restoration is one pending alarm because scheduler stores one session.
- `FocusAlarmReceiver` verifies due alarms via a foreground service and provides an ongoing fallback notification if service start fails. Dismiss marks handled, cancels alarm and stops service.
- `FocusAlarmPlaybackService` starts foreground before async network verification, uses a bounded partial wakelock during verification and MediaPlayer wakemode during playback. It verifies that the current remote session matches and timer is due before looping sound. It retries transient network problems; it stops on invalid session/unauthorized conditions. Notification channel is low importance/no sound because audio is played directly. Fallback receiver creates a default-importance channel.
- `FocusTimerNotificationWorker` is a best-effort WorkManager fallback for due timer verification, not the authoritative precise timer. WorkManager periodic notification polling requires network and battery-not-low.
- Android notification channels are created for notification polling and FCM with per-sound variants. Runtime notification permission denial paths exist in notification code. Notification channel user configuration and OS-version/device matrix are not validated here.
- Battery optimization: `MainActivity` contains guidance for Xiaomi/Redmi background restrictions and correctly notes force-stop behavior. It does not appear to request blanket battery-optimization exemption; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission or exemption intent was found in inspected source/manifest. This is safer for policy, but OEM-specific reliability remains user-configured and unverified.

## 4. Build/test evidence

At the time of this audit the latest extant Surefire XML said 58 tests, 2 failures and 4 errors. The failures were `PrimaryNavigationTest` expecting dashboard links `/capture` and `/achievements` that the redesigned Overview no longer renders, and `DashboardRenderingTest` expecting the pre-redesign greeting text “Good to see you,”. The errors were `AuthenticationWebFlowTest` context boot failures: `AuthController` depends on `RegistrationRateLimiter`, and a `@WebMvcTest` slice does not component-scan `@Component` beans.

A subsequent remediation pass resolved all of these. `mvn -o test` now reports **68 tests, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS**. The Overview assertions were updated to the current markup, the auth slice mocks `RegistrationRateLimiter`, and `RegistrationRateLimiterTest` plus `AttachmentServiceTest` were added. The same pass fixed a confirmed CSP regression (inline `<script>` under `script-src 'self'`), restored the workspace modules the Overview redesign had orphaned, removed orphaned attachment files on rollback, and replaced hardcoded timezones with a per-account `TimeZoneResolver`.

Still not verified: Android Gradle tests, emulator/device tests, migration execution against PostgreSQL, and any Lighthouse or browser acceptance run.

## 5. Recommended recovery sequence

1. Preserve this snapshot; inspect every uncommitted diff and decide whether to keep/revert each hunk. Fix the baseline `AuditAttribution` compile gap and establish one buildable state.
2. Finish Phase 0 metadata/links and commit cleanup independently. Resolve `.vscode/` handling and make `CLEANUP_LOG.md` exact.
3. Complete Phase 1 security in small commits: visibility/cross-member authorization and notification tests; registration rate/race; login limiter/proxy; password/session invalidation; CSP-compatible templates; audit masking; attachment rollback safety. Do not claim strict CSP until all pages work under it.
4. Implement Phase 2 correctness and timezone changes with migrations where needed, then Phase 3/4 infrastructure/docs.
5. Implement Study Notebook as its own schema/service/UI integration increment with access tests and migration validation.
6. Complete the UI system and browser checks; add npm/Playwright/Lighthouse tooling when available, capture screenshots and record measured scores.
7. Reconcile Android alarm behavior using API-level automated tests and physical devices across exact-alarm permission, notification permission, reboot, battery saver, OEM background restrictions and force-stop.
