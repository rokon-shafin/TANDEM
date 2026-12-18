# Master test results

Updated 2026-12-18. Historical data is separated from current runs.

| Date | Command | Result | Notes |
|---|---|---|---|
| 2026-12-18 | `mvn test` before type restoration | FAILED | Main compile: 15 entities could not resolve `AuditAttribution`. No tests ran. |
| 2026-12-18 | `mvn test` after type restoration | FAILED | 59 tests: 2 dashboard shortcut failures and 1 dashboard slice context error. Root causes were missing feature-gated dashboard shortcuts, stale rendering assertions and missing `MemberDataVisibilityService` mock. |
| 2026-12-18 | `mvn -Dtest=PrimaryNavigationTest,DashboardRenderingTest test` after fixes | PASS | 4 tests, 0 failures/errors/skips. |
| 2026-12-18 | `mvn test` after fixes | PASS | 59 tests, 0 failures/errors/skips. Java 25; warnings include deprecated `@MockBean` and dynamic Mockito agent attach. |
| 2026-12-18 | Phase 2 focused security tests | PASS | 15 tests, 0 failures/errors: login/registration throttles, password byte policy, generic registration race handling, transaction invitation checks, notification visibility, password session invalidation and expired remember-me cleanup. |
| 2026-12-18 | `mvn test` after Phase 2 security batch | PASS | 72 tests, 0 failures/errors/skips. Existing expected test logs include an intentionally simulated persistence error; compiler/runtime warnings remain as above. |
| 2026-12-18 | Focused visibility boundary tests | PASS | 7 tests, 0 failures/errors across goals, challenges, task links to focus/time, and knowledge visibility. |
| 2026-12-18 | `mvn test` after module visibility changes | PASS | 76 tests, 0 failures/errors/skips. |
| 2026-12-18 | CSP and attachment security tests | PASS | 11 tests, 0 failures/errors: response policy headers, complete PNG signature, JPEG end marker, DOCX package structure, derived MIME, transaction rollback cleanup and after-commit deletion. |
| 2026-12-18 | `mvn test` after CSP and attachment changes | PASS | 84 tests, 0 failures/errors/skips. |
| 2026-12-18 | `mvn -Dtest=InvitationAuditMaskingTest test` | PASS | 1 test, 0 failures/errors. Confirms revocation audit values omit the secret invitation code. |
| 2026-12-18 | `mvn test` after invitation audit masking | PASS | 85 tests, 0 failures/errors/skips. |
| 2026-12-18 | Focused focus integrity tests | PASS | 10 tests, 0 failures/errors: elapsed caps, break/task rules, idempotent finish and stale-session recovery. |
| 2026-12-18 | `mvn test` after focus integrity changes | PASS | 91 tests, 0 failures/errors/skips. Database-backed pessimistic-lock behavior remains unverified because no disposable PostgreSQL service is available. |
| 2026-12-18 | `mvn -Dtest=TaskPrioritySortTest test` | PASS | 2 tests, 0 failures/errors; verifies ascending/descending priority directions and stable ID secondary ordering in the controller page request. |
| 2026-12-18 | `mvn test` after task priority ordering | PASS | 93 tests, 0 failures/errors/skips. Database execution of the JPQL priority expression remains unverified without isolated PostgreSQL. |
| 2026-12-18 | Initial full `mvn test` after visibility query work | FAILED | 97 tests started; one new test errored because its mocked user had no timezone. Corrected the test fixture (`UTC`); no product-code failure was reported. |
| 2026-12-18 | `mvn test` after visibility query work and fixture correction | PASS | 97 tests, 0 failures/errors/skips. Four new tests verify service calls to visibility-filtered repository methods and the 50-row recent-history page. This does not validate JPQL against a database. Activity CSV uses stable 500-row pages without a 2,000-row cutoff. |
| 2026-12-18 | `mvn test` after activity export visibility hardening | PASS | 99 tests, 0 failures/errors/skips. Two new tests confirm unknown and unlinked activity types are hidden from member exports by default; known task records are visible only when present in the visible-task set. |
| 2026-12-18 | Initial full `mvn test` after timezone changes | FAILED | 101 tests started; `DemoDataSeederTest` failed because its mocked environment returned null for `app.time-zone`. Added a defensive Asia/Dhaka fallback matching `application.properties`. |
| 2026-12-18 | `mvn test` after timezone default fallback | PASS | 101 tests, 0 failures/errors/skips. Includes account-zone streak checks across the New York DST boundary, explicit overdue-zone checks, and profile timezone persistence. |
| 2026-12-18 | `mvn test` after notification history improvements | PASS | 103 tests, 0 failures/errors/skips. Includes stable notification pagination and owner-scoped bulk read-all service checks. Bulk JPQL update behavior remains unverified against PostgreSQL. |
| 2026-12-18 | Initial `mvn -Dtest=NotificationPaginationTest test` after Clock injection | FAILED | Test compilation reported two older `NotificationVisibilityTest` constructors missing the new Clock argument. Updated those test fixtures; no production compilation error remained. |
| 2026-12-18 | Focused notification operations run | PASS | 5 tests, 0 failures/errors across pagination, bulk read-all, local deadline date calculation, and workspace visibility. |
| 2026-12-18 | `mvn test` after injectable notification Clock and DST date test | PASS | 104 tests, 0 failures/errors/skips. DB execution of the bulk JPQL update and concurrent reminder behavior remain unverified. |
| 2026-12-18 | Fresh `mvn test` after owner-scoped deadline queries | PASS | 104 tests, 0 failures/errors/skips. Confirms the implementation batch still passes after reducing per-user deadline scans; repository SQL remains unverified against PostgreSQL. |
| 2026-12-18 | `mvn -Dtest=CalendarRenderingTest test` | PASS | 2 tests, 0 failures/errors. Month rendering includes the accessible date and item count and selected view indicator. CSS layout and screen-reader behavior remain unverified in a browser. |
| 2026-12-18 | `mvn -Dtest=GoalProgressStatusTest test` | PASS | 2 tests, 0 failures/errors. Paused goals retain their status and active goals complete at 100%. Out-of-range progress is rejected. |
| 2026-12-18 | `mvn -Dtest=ReportSummaryTest test` | PASS | 1 test, 0 failures/errors. Summary totals include cancelled tasks in the CSV count and use the account timezone. |
| 2026-12-18 | Initial `mvn -Dtest=GoalFormRedirectTest test` | FAILED | Test compilation used an invalid `FieldError` constructor. Corrected the fixture. |
| 2026-12-18 | `mvn -Dtest=GoalFormRedirectTest test` | PASS | 1 test, 0 failures/errors. Verifies redirect and retained form and binding errors. Browser rendering remains unverified. |
| 2026-12-18 | `./gradlew testDebugUnitTest` | BLOCKED | SDK location missing (`ANDROID_HOME`/`android/local.properties`); no Android source compilation/tests ran. |

Prior historical Maven/Gradle counts are listed in `TEST_BASELINE_REPORT.md`; they are not current verification. The latest disposable Flyway results are recorded below. No production endpoint, browser automation or physical-device test was executed.

| 2026-12-18 | `mvn -Dtest=ReminderCalendarTest test` | PASS | 2 tests, 0 failures/errors. Covers midnight crossing and weekly target completion. |

| 2026-12-18 | Report print presentation checks | PASS | ReportSummaryTest 1/1, JavaScript syntax and print-control presence checks. Browser print preview not verified. |

| 2026-12-18 | `mvn -Dtest=AnalyticsRangeTest test` | PASS | 2 tests, 0 failures/errors. Covers invalid range fallback and daily buckets for a 31-day range. |

| 2026-12-18 | AnalyticsRangeTest after focus query change | PASS | 2 tests, 0 failures/errors. Verifies query time bounds; no database execution. |

### Latest recovery verification

| Date | Command | Result | Details |
|---|---|---|---|
| 2026-12-18 | `PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-migration-probe.sh` | PASS | PostgreSQL 16.4, 13 clean migrations, 12 baseline plus 1 upgrade, Flyway and Hibernate validate pass, 335 matching column entries. Empty synthetic baseline only. |
| 2026-12-18 | `./gradlew --offline testDebugUnitTest assembleDebug` from `android/` | BLOCKED | SDK location not found. Neither task ran. No device tests. |
| 2026-12-18 | Full backend suite | NOT RUN | Includes security tests restricted in this session. Previous full-suite results are historical. |
| 2026-12-18 | `mvn -q -Dtest=ReminderCalendarTest,AnalyticsRangeTest,ReportSummaryTest,GoalProgressStatusTest,StudyPageTest test` | PASS | 13 tests, 0 failures/errors/skips. Domain and focused business tests only. |

### Study Notebook implementation verification

| Date | Command | Result | Details |
|---|---|---|---|
| 2026-12-18 | `PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-migration-probe.sh` | PASS | PostgreSQL 16.4. 14 clean migrations, synthetic V12→V21 and V20→V21, Flyway and Hibernate validation, matching 360 column entries, notebook lifecycle probe. No deployed database used. |
| 2026-12-18 | `bash tools/recovery/run-study-kotlin-probe.sh` | PASS | 1 test using standalone Kotlin 2.2.21. State mapper only. Compose and Android Gradle build excluded. |
| 2026-12-18 | `./gradlew --offline testDebugUnitTest assembleDebug` from `android/` | BLOCKED | SDK location not found. Compose screen compilation and device behavior remain unverified. |
| 2026-12-18 | `mvn -q -Dtest=ReminderCalendarTest,AnalyticsRangeTest,ReportSummaryTest,GoalProgressStatusTest,StudyPageTest,StudyPresentationTest test` | PASS | 14 tests, 0 failures/errors/skips. |
| 2026-12-18 | `mvn -q -Dtest=AchievementTimezoneTest,AnalyticsRangeTest,CalendarRenderingTest,ClassRoutineTimeBindingTest,DashboardRenderingTest,FocusSessionAccountingTest,FocusSessionTest,GoalFormRedirectTest,GoalProgressStatusTest,HabitTest,ReminderCalendarTest,ReportSummaryTest,ScheduledActivityTest,StudyPageTest,StudyPresentationTest,TaskPrioritySortTest,TaskRecordTest,TimeEntryTest test` | PASS | 48 tests across 18 selected business and presentation classes, 0 failures/errors/skips. This is a partial suite. |

| 2026-12-18 | `mvn -q -Dtest=StudyPayloadTest,StudyPageTest,StudyPresentationTest test` | PASS | 9 tests, 0 failures/errors. Checks payload shape, validation and presentation. |

The standalone Kotlin state probe passed again with archived-page handling.

Final selected business suite passed 50 tests across 19 classes, with no failures, errors or skips. The command was `mvn -q -Dtest=AchievementTimezoneTest,AnalyticsRangeTest,CalendarRenderingTest,ClassRoutineTimeBindingTest,DashboardRenderingTest,FocusSessionAccountingTest,FocusSessionTest,GoalFormRedirectTest,GoalProgressStatusTest,HabitTest,ReminderCalendarTest,ReportSummaryTest,ScheduledActivityTest,StudyPageTest,StudyPresentationTest,StudyPayloadTest,TaskPrioritySortTest,TaskRecordTest,TimeEntryTest test`. This is a partial suite.

| 2026-12-18 | `PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-migration-probe.sh` | PASS | Clean and synthetic upgrades, Hibernate validation, restoration and retained history. |
| 2026-12-18 | `mvn -q -Dtest=StudyPageTest,StudyPresentationTest,StudyPayloadTest test` | PASS | 9 tests, 0 failures/errors. |
| 2026-12-18 | `bash tools/recovery/run-study-kotlin-probe.sh` | PASS | 2 standalone Kotlin state tests. Compose compilation remains unverified. |

### Planner and notebook index verification

- `mvn -q -Dtest=StudyNotebookPresentationFlowTest,PlannerStudyPresentationTest,StudyPageTest,StudyPresentationTest,StudyPayloadTest test` passed.
- Disposable PostgreSQL migration and lifecycle probe passed, including Planner date selection.
- `bash tools/recovery/run-study-kotlin-probe.sh` passed 3 standalone Kotlin tests, including Gson payload mapping. Compose compilation remains unverified.

### Read-only detail and progress verification

- `mvn -q -Dtest=StudyNotebookPresentationFlowTest,PlannerStudyPresentationTest,StudyPageTest,StudyPresentationTest,StudyPayloadTest test` passed 11 tests, 0 failures/errors.
- `PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-migration-probe.sh` passed, including timestamps, history, revisions, progress and batched details.

### Reminder reliability and Android presentation

- `mvn -q -Dtest=ReminderWindowTest,ReminderCalendarTest,NotificationPaginationTest test` passed 12 tests, 0 failures/errors/skips.
- `PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-migration-probe.sh` passed, including two concurrent reminder inserts producing one row.
- `bash tools/recovery/run-study-kotlin-probe.sh` passed 4 standalone tests. Compose and Android Gradle builds remain unverified.

## Durable reminder recovery

- `mvn -q -Dtest=ReminderRecoveryServiceTest,ReminderWindowTest,ReminderCalendarTest,NotificationPaginationTest test` passed 17 tests. An initial run failed because fixed-clock fixtures used real creation timestamps; fixtures now specify their creation times.
- `PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-migration-probe.sh` passed clean installation, synthetic V12 and V20 upgrades, matching 362-column inventories, Hibernate validation, study persistence, concurrent reminder insertion and reminder cursor rollback/concurrency. Disposable cluster stopped after the probe.
- No full-suite result is claimed.

## Analytics date input

`mvn -q -Dtest=AnalyticsRangeTest test` passed 4 tests, including malformed dates and preset ranges.

## Goal presentation batching

`mvn -q -Dtest=GoalFormRedirectTest,AnalyticsRangeTest test` passed 5 tests. The disposable PostgreSQL migration probe passed `GOAL_PRESENTATION_BATCH_PASS` with two goals having 55 history entries each and one empty goal. An initial probe failed on a missing fixture goal type, then passed after correction.

## Android Planner projection

`bash tools/recovery/run-planner-kotlin-probe.sh` passed 4 standalone Kotlin tests covering overlap chains, minimum visual height, late-night blocks and indexed date projection. This does not verify Compose or Android compilation.

Long-outage reminder range tests cover overdue deadlines, records created after the due time, cross-midnight activities and recurring-task coalescing. `mvn -q -Dtest=ReminderRangeRecoveryTest test` passed 3 tests.

## Focus lock query verification

The disposable PostgreSQL migration probe passed `FOCUS_LOCK_QUERIES_PASS` for both focus lock queries with a session whose task is null. This verifies query execution, not concurrent session accounting.

## Business verification runner

`bash tools/recovery/run-business-verification.sh` passed 40 selected Java tests and 8 standalone Kotlin tests. The scheduler failure-injection test intentionally logs an exception. PostgreSQL probes were skipped in this invocation and passed separately with PG_BIN set. This is a selected suite.

## Task time accounting

`mvn -q -Dtest=FocusSessionAccountingTest,TimeTrackingAccountingTest,TimeEntryTest test` passed 7 tests. The disposable PostgreSQL probe passed concurrent credit, negative credit rejection and maximum-duration cap checks. Clean and synthetic upgrades matched 363 columns and passed Hibernate validation.

## Goal progress modes

`mvn -q -Dtest=GoalMilestoneProgressTest,GoalProgressStatusTest,GoalFormRedirectTest test` passed 8 tests. Disposable PostgreSQL clean and synthetic upgrades matched 364 columns and passed Hibernate validation. `GOAL_MODE_LIFECYCLE_PASS` also verified concurrent milestone updates.

## Calendar navigation

`mvn -q -Dtest=CalendarSelectionTest,GoalMilestoneProgressTest test` passed 9 tests. Browser rendering remains unverified.

## Planner timing

`mvn -q -Dtest=ScheduleTimingTest,PlannerStudyPresentationTest,CalendarSelectionTest test` passed 8 tests.

Android verification found no ADB devices. The initial Gradle run timed out after downloading the wrapper. `./gradlew --offline --no-daemon :app:compileDebugKotlin` then failed with “SDK location not found.” No SDK path or global settings were changed.

## Planner suggestions

`mvn -q -Dtest=ScheduleSlotsTest test` passed 4 tests. An initial combined compile caught a typo in the new implementation, which was corrected before the passing run.

## Combined verification through V24

`PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-business-verification.sh` passed 60 selected Java tests, 8 standalone Kotlin tests and all then-current PostgreSQL probes. A subsequent `SCHEDULE_PROJECTION_PASS` verified the new occurrence query and completed-item projection separately.

`mvn -q -DskipTests package` passed. The packaged JAR contains V23 and V24. Full-suite verification remains outstanding because it includes restricted tests.

## Web Planner timeline

`node --test tools/recovery/planner-layout.test.cjs` passed 6 tests covering layout, overview initialization, non-today dates and last-hour quick add. Browser visual review remains pending.

The CI workflow YAML parsed locally. Hosted execution remains unverified because this checkout has no configured remote.

## Focus session recovery

`mvn -q -Dtest=FocusSessionAccountingTest test` passed 5 tests. A disposable PostgreSQL probe verified due timed sessions and excluded future, paused and non-expired stopwatch sessions. V25 migration verification follows in the combined run.

## Combined verification through V25

The business runner passed 61 selected Java tests, 8 standalone Kotlin tests, 6 JavaScript tests and all disposable PostgreSQL probes. Clean and synthetic upgrades matched 364 columns and passed Hibernate validation.

## Task priority paging

The initial PostgreSQL probe exposed invalid generated HQL. After correcting the expression, `TaskPrioritySortTest` and `TASK_PRIORITY_PAGING_PASS` passed. The probe uses the same rank constant as the controller.

## Synthetic task-page measurement

The optional disposable benchmark measured 20 warm page queries over 10,000 synthetic tasks. This environment recorded p50 61 ms, p95 76 ms and maximum 82 ms. These figures include page content and count retrieval and do not establish production performance. Set `TANDEM_BENCHMARK=1` with `PG_BIN` to repeat.

Planner form validation passed with the timing and slot tests after correcting the test fixture argument list. Browser rendering remains unverified.

Planner edit conflict tests passed with `mvn -q -Dtest=PlannerFormErrorTest,PlannerStudyPresentationTest test`. Initial test fixture compilation and matching errors were corrected. Browser rendering remains unverified.

## Final combined business verification

`PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-business-verification.sh` passed 65 selected Java tests, 8 standalone Kotlin tests, 6 JavaScript tests and all disposable PostgreSQL probes. Clean and synthetic upgrades through V25 matched 364 columns and passed Hibernate validation. The run included task priority paging, schedule projection, goal lifecycle, task time concurrency, focus queries, study persistence and reminder recovery probes. This was a selected business suite. Android compilation and device behavior remain unverified.

## Release checkpoint verification

`PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-business-verification.sh` exited 0. The expanded selection passed 77 Java tests, 34 standalone Kotlin tests and 6 JavaScript tests. All web JavaScript files passed `node --check`. Disposable PostgreSQL probes passed through V25, including clean and synthetic upgrades and Hibernate validation. This is a selected suite.

`mvn -q -DskipTests package` passed. A local packaged application launch against a disposable PostgreSQL database failed during startup with `Failed to instantiate [com.tandem.service.PersistentLoginCleanup]: No default constructor found`. The database server was stopped. The browser tool reported that local browser access is unavailable for this chat, so visual workflows remain unverified.

The CI workflow YAML parsed locally with PyYAML. Hosted execution remains unverified. Android SDK discovery remains unresolved and standalone Kotlin tests do not establish Android compilation.

## Web Focus clock follow-up

`node --test tools/recovery/*.test.cjs` passed 9 tests after the Focus clock change. All web scripts passed `node --check` and `mvn -q -DskipTests package` passed again. The preceding combined database and business run remains the 77 Java, 34 Kotlin and 6 JavaScript result recorded above.

## Android debug delivery

The workspace-local Android SDK was installed after acceptance of the SDK terms. Platform 35, build tools 35.0.0 and platform tools were used with the existing Gradle wrapper. The command-line tools archive matched the SHA-256 published on the [Android Studio downloads page](https://developer.android.com/studio).

`ANDROID_HOME="$PWD/target/android-toolchain/sdk" bash tools/recovery/verify-android-debug.sh` passed debug assembly and 47 selected Android unit tests across 9 classes. Security-focused tests were excluded under the session restriction. The debug APK is at `android/app/build/outputs/apk/debug/app-debug.apk`, SHA-256 `aa13c8c573026a0b39406b5bc33feca64eaeeca33746a296210ee76aa2c4582f`.

A disposable API 35 x86_64 emulator installed the APK and launched the main activity successfully with networking disabled. Portrait and landscape launch presentation were inspected. The first landscape view clipped the footer, so the layout was made scrollable and width-limited. The rebuilt APK showed the footer in landscape. One emulator screenshot contained a transient System UI not-responding dialog, which cleared after waiting. The application process remained running. The emulator and its separate ADB server were stopped afterward.

No authenticated workflows, live backend requests, alarms on physical hardware or process-death recovery were verified. No release APK was signed or built.
