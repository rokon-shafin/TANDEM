# TANDEM master implementation status

**Updated:** 2026-12-18  
**Workspace:** `/home/rokon-yeamony-shafin/TANDEM_NEW`  
**Local source baseline:** commit `be135de` (`chore: establish TANDEM recovery baseline`), branch `master`; no remote configured. The baseline includes 353 workspace files. `.gitignore` excludes build outputs, logs, uploads, local secrets, and signing material.

## Current checkpoint

- **Phase 0 — source recovery/compilation:** backend compilation and test compilation now succeed after restoring `AuditAttribution` as a nullable `@Embeddable` mapped to V20's `created_by`/`updated_by` columns. A focused test preserves null historical actors. Full Maven suite passes 59/59. Android Gradle environment is still blocked because no SDK path is configured.
- **Dashboard reliability:** repaired missing feature-gated shortcuts, added an admin-only system shortcut, supplied the missing visibility-service mock in the rendering slice, and aligned stale dashboard assertions. Targeted suite passes 4/4.
- **Phase 1 — migration recovery:** blocked from applying/schema compatibility claims because no authoritative database Flyway history/checksums were supplied. No migration has been changed or run.
- **Phase 3 — data integrity/business logic:** IN PROGRESS. Focus sessions cap elapsed time to planned duration (12 hours for STOPWATCH), reject new break/task links, account task time only on first finish, serialize per-user focus starts and recover stale sessions in locked batches. Task priority sorting now uses LOW→CRITICAL numeric ranking in either direction and stable ID tie-breaks. Remaining Phase 3 items include database-filtered visibility limits, timezone consistency, goal progress-mode behavior, notification job reliability and friendly errors. The database-side sort expression and lock queries still need PostgreSQL integration verification.
- **Phase 3 visibility/export follow-up:** Focus and time-tracking recent lists now use owner/admin/explicit-grant predicates in the repository before a deterministic 50-row page. Habit and learning-path listing similarly filters in the repository. Activity CSV exports now walk stable 500-row pages instead of stopping at 2,000 records. Four service-level tests verify repository query selection and paging; JPQL execution and SQL pagination still need isolated PostgreSQL integration verification.
- Activity CSV visibility now denies null or unrecognized record types for non-admins by default; regression tests cover unknown, unlinked and known visible records.
- Timezone follow-up: achievement streaks and challenge open/progress date checks use each account's `ZoneId`; profile settings now allow validated IANA zone selection. The existing `app.time-zone` config supplies the default for newly registered, bootstrap-admin, and demo accounts. The `TaskRecord` no longer has a hardcoded-zone overdue helper; production callers pass the viewer's zone. One deterministic DST boundary test covers streak grouping.
- Notification follow-up: notifications page by 50 in stable created-time/ID order, and “mark all read” uses one user-scoped update instead of acting on only the first 100 rows. Deadline reminder queries are owner-scoped. Reminder jobs now use the injectable application `Clock`; a deterministic DST test verifies the user's local tomorrow date. Reminder catch-up, multi-instance locking, and durable watermark behavior remain open.
- **Phase 2 — security/data-leak fixes:** IN PROGRESS. Added module-aware notification visibility; generic invitation/duplicate-registration failures and secret-masked invitation audit; bounded login/registration throttles; 12–72 UTF-8-byte passwords; password session/remember-me invalidation; explicit module visibility and owner/admin goal write boundaries; CSP/browser headers; content and structure validation for PDF/PNG/JPEG/DOCX uploads with transaction-aware filesystem cleanup. Remaining: trusted-proxy deployment verification, multi-instance throttle storage, browser CSP review, and full authorization audit of all modules.
- **API/auth, business integrity, Android integration, Study Notebook, UI system, CI/deployment:** not started. API semantics/auth design need contract decisions and source implementation; production/physical-device checks remain unavailable.

## Verification snapshot

- `mvn test`: **PASS**, 104 tests, 0 failures, 0 errors, 0 skipped (2026-12-18). Latest complete run includes visibility-aware recent queries, complete activity CSV paging, deny-by-default handling for unknown activity types, account timezone selection, DST streak handling, notification pagination, and bulk read-all.
- Focused Phase 2 security suite: **PASS**, 15 tests, 0 failures/errors (2026-12-18).
- Focused visibility boundary suite: **PASS**, 7 tests, 0 failures/errors (2026-12-18).
- Focused CSP and attachment suite: **PASS**, 11 tests, 0 failures/errors (2026-12-18).
- Focused focus integrity suite: **PASS**, 10 tests, 0 failures/errors (2026-12-18).
- Focused task sort suite: **PASS**, 2 tests, 0 failures/errors (2026-12-18).
- Focused query visibility service suite: **PASS**, 4 tests, 0 failures/errors. These test service delegation/page bounds, not generated SQL behavior.
- Focused activity export visibility suite: **PASS**, 2 tests, 0 failures/errors.
- Focused timezone/profile suite: **PASS**, 6 tests, 0 failures/errors (AchievementTimezoneTest, TaskRecordTest, ProfileThemeToggleTest).
- Focused notification operations suite: **PASS**, 5 tests, 0 failures/errors (pagination, bulk read-all, local deadline day, workspace visibility).
- `mvn -Dtest=PrimaryNavigationTest,DashboardRenderingTest test`: **PASS**, 4 tests, 0 failures/errors.
- `./gradlew testDebugUnitTest`: **BLOCKED**, Android SDK location missing. No Kotlin compilation/tests executed.
- Database migrations, API requests, deployment, browser automation, and physical-device alarm tests: not run.

## Next task

Continue Phase 3 with timezone correctness, goal progress modes, reminder/job reliability, and user-facing error handling. Verify repository visibility queries, priority sorting, and row locks on isolated PostgreSQL when test infrastructure becomes available.

## Resume checkpoint

The workspace is on `master` at `9f930bb`. Task editing changes and `MemberTaskEditTest` were already uncommitted when this session resumed. They remain in the working tree. The saved full-suite result above predates those edits.

Independent interface work improved phone overview text and progress layout. Calendar month cells now show item counts on phones, expose date and count labels to assistive technology, and identify the selected view. `CalendarRenderingTest` passed with two tests. Device, browser layout, and screen-reader checks remain outstanding.

The next interface task is to review responsive layouts for remaining workspace pages. The task editing checkpoint remains pending. Database and Android environment limitations still apply.

Goal progress now preserves the paused status when progress changes and validates the range in the service. Two focused tests pass. The separate manual and milestone progress modes remain pending schema reconciliation.

Report summaries now distinguish cancelled tasks and the total included in an unfiltered CSV. The report page displays the account timezone used for date filters. The focused report summary test passes.

Goal creation now redirects invalid submissions to the form with entered values and validation errors preserved in flash attributes. The focused redirect test passes. Browser rendering of validation errors remains unverified.

Scheduled activity reminders now account for occurrences across midnight. Weekly habit reminders stop once the weekly target is met. ReminderCalendarTest passes 2/2. Durable catch-up, watermarks and multi-instance locking remain open.

Reports and analytics now offer browser printing and saving as PDF. Print styles remove controls and include numeric trend values. Browser print preview remains unverified.

Analytics now preserves invalid custom dates with an explanatory fallback to the last seven days. Trend labels use the actual bucket size. AnalyticsRangeTest passes 2/2. Malformed date binding and browser behavior remain unverified.

Analytics now requests completed focus sessions within the selected date range. AnalyticsRangeTest passes 2/2; database query execution remains unverified.

## Latest checkpoint

Reminder calendar boundaries, report printing, and analytics date handling have focused verification. Analytics also requests focus sessions only for the selected dates. Browser print preview and database execution remain unverified. The last full-suite result is historical.

The task-editing files listed in the resume checkpoint remain uncommitted and were preserved. Migration lineage, Android SDK/device verification, Study Notebook persistence and remaining implementation phases are outstanding. No deployment or remote push was performed.

## 2026-12-18 — Verification and migration checkpoint

- Focused reminder, analytics, report, goal and Study Notebook domain tests pass. The complete suite was not run because it includes security tests restricted in this session.
- A disposable PostgreSQL 16.4 cluster passed a clean install of 13 migrations and a synthetic V12→V20 upgrade. Both Flyway validations and Hibernate schema validations passed. The 335-column inventories matched. This is not evidence of an existing deployment's lineage or data compatibility.
- The probe is reproducible with `PG_BIN=/path/to/postgresql/bin bash tools/recovery/run-migration-probe.sh`. It creates a fresh cluster under `target/`, stops it on exit, and retains logs and data.
- Android offline unit/build tasks remain blocked by missing SDK configuration. Alarm scheduling and boot restoration were inspected in source only. No device behavior was verified.

## Study Notebook domain checkpoint

Schema-independent records now represent notebooks, dated pages, ordered topics, completion/reopen history, archive state, planner-date summaries and revision checks. Focused tests pass. These records are not connected to persistence, web pages, Android, or a sync service. Database-backed revision checks, actor attribution, access control and integration remain outstanding.

## Study Notebook persistence and presentation checkpoint

- V21 adds notebook, dated page, topic and completion-event storage. Repositories and an internal transactional service support creation, rename, archival, ordering, progress, history, retries and revision checks.
- Disposable PostgreSQL 16.4 passed clean installation, synthetic V12→V21 and V20→V21 upgrades, Hibernate validation and the notebook lifecycle probe. Deployed history and checksums remain unverified.
- Web notebook and planner presentation templates render in a standalone test. The planner template has a conditional fragment slot. The host controller and routes are not connected.
- Android has notebook presentation models, a state mapper and Compose screens with callbacks. A standalone Kotlin 2.2.21 probe passes the state test. The Compose screen and Android build remain unverified because Gradle cannot locate the SDK.
- No new external API or access-control integration was implemented. The internal service must remain unexposed until authorized integration is available.

Explicit Study Notebook transport records and command validation are now available. They are not HTTP handlers. Android state recognizes archived pages. Payload and standalone state tests pass.

Notebook and page restoration now preserve history in the disposable PostgreSQL probe. Web and Android presentations show remaining topics. Android state handling covers loading, empty, failure and retained content. No authenticated routes or Android transport were added.

## Planner and notebook index integration

- The existing Planner host now loads dated notebook cards and renders topic titles, completion counts, remaining counts and progress.
- `GET /study` lists notebook titles and `POST /study` creates notebooks through the existing user-resolution convention. The index does not yet open individual notebooks.
- Android Planner presentation accepts dated cards and renders them when supplied. DTOs and standalone serialization tests are in place. No backend transport or ViewModel data loader supplies these cards yet.
- Notebook detail, page and topic mutation routes, including Planner completion updates, remain deferred. Connecting identifier-based private data operations requires access-control work outside this session’s permitted scope. No authorization behavior was tested.

## Read-only notebook detail checkpoint

The notebook index expands dated pages, topics and completion history. Planner cards link to the corresponding page anchor. Notebook and Planner use the same domain summary for progress. Bulk page, topic and event loading reduces repeated reads during presentation.

The disposable PostgreSQL probe verifies completion and reopening timestamps, revision conflicts, history, restoration, date selection and progress. Identifier-based mutation handlers and Android network loading remain unconnected.

## Independent reliability and presentation checkpoint

- Reminder jobs accept delayed ticks within a five-minute, minute-resolution window. Scheduled activities and habits account for midnight boundaries. Notifications use the existing PostgreSQL unique index for atomic deduplication.
- A disposable PostgreSQL concurrent-insert probe passed. Durable watermarks and catch-up after longer outages remain open.
- Android study presentation rejects inconsistent completion histories and duplicate topics. Progress indicators have labels and loading/error states offer back navigation. Standalone Kotlin tests pass; Compose compilation remains unverified.
- Notebook mutation and live transport work is frozen and documented in `NOTEBOOK_SECURITY_INTEGRATION_HANDOFF.md`.

## Durable reminder recovery

V22 stores one cursor per reminder job. Each daily-sized batch commits its notifications and cursor together under a row lock. Scheduler ticks process at most seven batches per job and retry failed work on the next tick. First startup looks back six minutes. Deadline, activity and habit reminders recover by due time; recurring incomplete-task reminders coalesce to the current interval. Recovery uses current records, so changes made during an outage cannot be reconstructed from historical snapshots.

Disposable PostgreSQL clean and synthetic upgrades, Hibernate validation, rollback and concurrent recovery probes passed. Deployed migration history remains unverified.

Analytics custom date parsing now handles malformed dates with the existing seven-day fallback and preserves valid input. Four focused tests pass. Browser rendering remains unverified.

Goal page presentation now batches milestone and history retrieval. PostgreSQL verified per-goal history limits and grouping. Representative latency measurements remain outstanding.

Android Planner timeline layout and date projection now avoid repeatedly scanning all blocks. Four standalone Kotlin tests pass. Android SDK and device verification remain unavailable.

The focus session lock queries executed successfully on disposable PostgreSQL with a null task link. Concurrent session accounting remains unverified.

The business verification runner selects focused Java and standalone Kotlin tests. Set PG_BIN to include disposable PostgreSQL probes.

Task time accounting now retains seconds across sessions and uses atomic credits. Timer starts share the focus-start owner lock. Disposable PostgreSQL verified concurrent credits, bounds and migration compatibility. End-to-end concurrent timer lifecycle remains unverified.

Goal progress now supports manual and milestone modes. Milestones have equal weight and progress rounds down to whole percentages. Adding an incomplete milestone can reopen a completed goal. PostgreSQL verified lifecycle and concurrent completion. Web visual review remains pending.

Calendar date selection now handles malformed parameters and retains the selected month across views. Four selection tests pass.

Planner timing now marks past unfinished activities overdue and limits occurrence loading to displayed activities. Android Gradle configuration reached SDK discovery and failed because the SDK location is absent. ADB listed no devices.

Planner suggestions now use bounded slot selection, with tests for late-night activities, overlapping intervals and all-day blocks.

Combined business verification passed through V24. The executable JAR builds locally. Docker execution remains unverified because no Docker or Podman command is available.

Web Planner timeline positioning and overview initialization are fixed with standalone JavaScript regression tests.

A GitHub Actions business-verification workflow is available for future hosted runs. It has not run remotely.

Focus recovery now completes elapsed timed sessions and expired stopwatches without waiting for the 12-hour abandonment limit. Long-paused sessions retain the prior expiration behavior.

V25 and focus recovery passed the combined business verification. Hosted CI, Android compilation and deployed migration compatibility remain unverified.

Task priority sorting now passes real PostgreSQL paging in both directions. The initial query failed due to an incorrectly prefixed CASE expression.

A synthetic task-page benchmark is available through the disposable PostgreSQL probe. Representative production performance remains unverified.

Planner creation now preserves the form and displays scheduling validation errors. Inline edit error handling remains pending.

Planner creation and inline edit now surface business validation errors. Failed edits retain the submitted form and reopen on the original day.

The final combined business verification passed 65 selected Java tests, 8 standalone Kotlin tests, 6 JavaScript tests and all disposable PostgreSQL probes through V25. Full-suite and Android build verification remain outstanding.

The release checkpoint expanded standalone Android business verification to Planner, Focus, Habit and Insights and added web JavaScript syntax checks. The combined runner passed 77 selected Java tests, 34 standalone Kotlin tests, 6 JavaScript tests and all disposable PostgreSQL probes. Packaging passed. A disposable local application launch failed during bean initialization with a missing default constructor for `PersistentLoginCleanup`. Browser access was unavailable, so visual verification remains open.

Web Focus clocks now display hours for long sessions, matching the Android presentation. The 9 standalone JavaScript tests and backend packaging passed after this change. Visual review remains outstanding.

## Android debug delivery

The workspace-local API 35 SDK enabled a successful debug build and 47 selected Android unit tests. The APK installed and launched on a disposable API 35 emulator. Landscape review led to a scrollable, width-limited sign-in layout. Android Goal presentation now supports selecting manual or milestone progress and displays the mode when supplied. Notebook reorder controls skip archived topics while retaining full-list positions.

The debug APK is at `android/app/build/outputs/apk/debug/app-debug.apk`. Live backend integration, authenticated workflows, physical-device alarms and release signing remain unverified or deferred. The Android Goal payload changes have serialization tests and do not establish a working backend contract.

### Installation and configuration

With Android platform tools available, run `adb install -r android/app/build/outputs/apk/debug/app-debug.apk`. A previously installed copy must have the same signing certificate for an update to succeed. The workspace-local debug key is generated under `target/android-toolchain/android-user`.

To build against a different backend, set `TANDEM_API_BASE_URL` to the intended HTTPS base URL with a trailing slash before running `./gradlew :app:assembleDebug` from the `android` directory. Without an override, the existing configured default is used. Backend endpoint availability remains a separate requirement.

Release assembly requires the configured signing and Firebase values. No release credentials were supplied.
