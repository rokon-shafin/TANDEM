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
| 2026-12-18 | `./gradlew testDebugUnitTest` | BLOCKED | SDK location missing (`ANDROID_HOME`/`android/local.properties`); no Android source compilation/tests ran. |

Prior historical Maven/Gradle counts are listed in `TEST_BASELINE_REPORT.md`; they are not current verification. No DB integration suite, Flyway, production endpoint, browser automation or physical-device test was executed.
