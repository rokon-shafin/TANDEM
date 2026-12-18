# Test baseline report

## Implementation continuation update — 2026-12-18

The original baseline below captured the source before implementation. Since then:

- Added `AuditAttribution` as a nullable embeddable matching the existing accessors and V20 columns, plus `AuditAttributionTest`.
- First full Maven run then exposed 2 stale dashboard shortcut assertions and 1 test context error (missing mocked `MemberDataVisibilityService`). Dashboard links and test slice were corrected; assertions were updated to the current dashboard.
- Fresh `mvn -Dtest=PrimaryNavigationTest,DashboardRenderingTest test`: **4 tests passed**.
- Fresh `mvn test`: **59 tests passed, 0 failures, 0 errors, 0 skipped**.
- Android remains blocked at Gradle task setup due to unavailable SDK path. `adb devices -l` reports no attached device.

These newer results supersede the “freshly executed results” below for the current workspace state. They do not establish database schema compatibility, API connectivity, or Android device behavior.

**Run date:** 2026-12-18  
**Environment:** Java 25.0.5; Maven CLI `/usr/bin/mvn`; Gradle wrapper 9.6.0. Maven and Gradle tasks were inspected before execution. No application server, database, production endpoint, Android release task, or emulator was started.

## Freshly executed results

### Backend

**Command:** `mvn test` (from workspace root)

**Result:** FAILED during main-source compilation; Maven did not reach test compilation or execute tests. The compiler reported `cannot find symbol: class AuditAttribution` in 15 model classes: `Attachment`, `ClassRoutine`, `DailyReview`, `DistractionEntry`, `FocusSession`, `Goal`, `Habit`, `JournalEntry`, `KnowledgeItem`, `LearningPath`, `QuickCaptureItem`, `ScheduledActivity`, `TaskRecord`, `TimeEntry`, and `WeeklyPlan`. The common output was:

```text
[ERROR] .../src/main/java/com/tandem/model/<Entity>.java:[line,column] cannot find symbol
  symbol:   class AuditAttribution
  location: class com.tandem.model.<Entity>
[ERROR] Failed to execute goal ... maven-compiler-plugin ... on project tandem: Compilation failure
```

**Assessment:** This is a confirmed current source/build defect, not an environmental dependency or database failure. The entities reference a type unavailable to the compiler on this source tree/classpath. The output also noted a deprecated `sun.misc.Unsafe` use in a Guava class, which is a tooling/dependency warning, not the cause of failure. No application source was changed. Recommended next action: inspect the intended type and provenance through authorized source history/package inputs, then reconcile V20/entity mappings only after database-lineage review; do not invent a class or migration to make the build pass.

### Android

**Command:** `./gradlew testDebugUnitTest` (from `android/`)

**Result:** FAILED before task dependencies/tests ran because no Android SDK location was configured:

```text
Could not determine the dependencies of task ':app:testDebugUnitTest'.
> SDK location not found. Define a valid SDK location with an ANDROID_HOME environment variable or by setting the sdk.dir path in .../android/local.properties.
```

Gradle also reported deprecated features incompatible with Gradle 10, but no source compilation or test result was produced. This is an environment limitation. Safe follow-up: use an approved Android SDK installation and an isolated SDK path; do not add local.properties or change project configuration without user authorization.

## Historical results (not freshly verified)

`TEST_REPORT.md` and prior generated Gradle XML describe historical backend and Android passes at earlier dates, including changing backend totals and a stale Android artifact reporting 105 tests across 17 suites with zero failures/errors/skips. Those results predate this run and cannot override the fresh Maven compile failure or establish the current Android result. `AUDIT_REPORT.md` also records older test counts. No exact historical test failure was reproduced because compilation stopped before tests.

## Existing tests inspected

Backend source contains unit tests and `@WebMvcTest` slices such as `AuthenticationWebFlowTest`, `TaskServiceTest`, `NotificationPollingTest`, `RememberMeKeyGuardTest`, `DashboardRenderingTest`, `CalendarRenderingTest`, and `ProfileThemeToggleTest`. Search found no `@SpringBootTest`, `@DataJpaTest`, or Testcontainers test annotations. The Android JVM test tree includes `AuthenticationApiClientIntegrationTest`, `AuthenticationNetworkContractTest`, `FocusAlarmPolicyTest`, `NotificationDeliveryPolicyTest`, `AuthenticationFlowTest`, navigation/module visibility, planner, notification, settings, insights, habit/routine, and focus support tests. No `androidTest` directory was found. Some Android integration test code binds a loopback server at `127.0.0.1`; it is test-local, not a production service.

## Missing verification coverage

- Backend clean database migration and upgrade paths against disposable PostgreSQL with Flyway history/checksum assertions.
- Backend API contract/authentication integration tests (currently no matching REST implementation in source).
- Cross-account/owner/action authorization tests for every resource and linked IDs.
- Concurrent focus/time starts, duplicate operation IDs, stale updates, attachment transaction failures.
- Android emulator/device tests for API login/refresh, account switching, Room isolation, process death, reboot alarm restoration, exact-alarm permission, notification permission, foreground-service restrictions, OEM battery limits, sound/DND, and clock/timezone changes.
- End-to-end contract tests for status codes, error payloads, pagination, timestamps, and token refresh replay.

## Disposition

Backend testing is blocked by a confirmed compilation error. Android tests are blocked by missing SDK configuration. No test assertions passed or failed because no tests ran in this fresh baseline. Re-run only after the blockers are addressed in a separately authorized implementation session and against isolated dependencies.
