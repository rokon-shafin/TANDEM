# TANDEM Test Report

Date: 2026-11-23

## Latest automated checks

Final UI continuation gates completed at 2026-11-23 06:13 Asia/Dhaka.

- `mvn -Dmaven.repo.local=/tmp/tandem-m2 test` — **34 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.
- `mvn -Dmaven.repo.local=/tmp/tandem-m2 package` — **BUILD SUCCESS**; produced `target/tandem-0.1.0-SNAPSHOT.jar`.
- Java compilation and unit/web-slice tests passed. Tests include saved-request login redirect behavior, disabled-account feedback, anonymous 404 rendering, bounded notification cursor behavior, confirmation coverage, remember-me key guard, and login limiter behavior.

## Not verified

- Browser inventory: local browser access is unavailable in this chat. No actual Admin/member browser sessions, screenshot captures, responsive viewport checks, time-picker interaction, theme switching, navigation interaction, browser console review, or form submission testing were possible.
- PostgreSQL was not started. Repository JPQL validation, migrations against the existing database (including V10), database startup compatibility, and persisted CRUD were not exercised.
- Maven does not parse every Thymeleaf expression or execute browser JavaScript. Runtime template rendering and client-side behavior outside the covered MockMvc pages remain unverified.
- No end-to-end role/IDOR/CSRF or attachment permission probes were run.
- Project `.git` metadata is unavailable here, so Git status/diff verification was not possible.

The successful Maven checks do not establish complete visual or database integration.

- A JavaScript syntax check was attempted after the final source changes. System Node.js is unavailable, and the available Node REPL blocks code generation used by dynamic parse checks, so no JS syntax result is claimed.

The repository's Maven-managed Flyway version is 11.7.2. The attempted dependency-tree command could not resolve its Maven plugin because Maven Central transfer failed. For reference, the [current Flyway support matrix](https://documentation.red-gate.com/flyway/getting-started-with-flyway/system-requirements/supported-databases-and-versions) lists PostgreSQL 18, and [Flyway 12.5.0 is published](https://central.sonatype.com/artifact/org.flywaydb/flyway-core/12.5.0); TANDEM was not upgraded because the dependency could not be fetched and build-verified here. The local database was not contacted.


- Latest front-end static inspection found no executable inline script bodies or inline event-handler attributes in the templates. Dynamic `th:style` attributes remain. `node --check` was attempted but Node.js is not installed.


## 2026-11-24 restructuring stage verification

- `mvn -o test` — **40 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** on Java 25.
- `mvn -o package` — **BUILD SUCCESS**, executable JAR produced.
- Added MockMvc template rendering checks for the Overview, Calendar day view, System Management regular member view, and System Management master-admin view.
- Browser inventory showed no browser tabs or desktop browsers are available. `localhost:5432` has no PostgreSQL listener. Therefore full real-data rendering, JPQL repository startup validation, existing Neon connectivity, migrations, mobile viewport screenshots, and browser console checks were not run.

## 2026-11-25 routine/focus/Overview follow-up

- `mvn -o test` — **48 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** on Java 25.
- `mvn -o package` — **BUILD SUCCESS**, executable JAR produced.
- Added six MVC cases for native routine time submission, covering all five requested time ranges and invalid start/end order. The request binder delivered the selected values to service calls as the expected `LocalTime` values.
- Dashboard, calendar, primary navigation, and system hub slice tests pass. Dashboard test checks Quick Access and confirms the Today's habits panel is absent.
- No actual routine repository/Neon persistence round-trip or CRUD test ran: PostgreSQL is not listening on `localhost:5432`. No browser is available, so native picker interaction, fullscreen behavior, screenshots/viewports, dark/light comparison, and browser console remain unverified.
- No Flyway migration was added or run. No production database was contacted or modified.
- Final `mvn -o package` rerun after adding the shortcut coverage test: **48 tests, 0 failures, 0 errors, 0 skipped**, followed by successful executable JAR repackage.

## Routine picker and Overview layout follow-up (2026-11-25)

- The routine page render test verifies its four create/edit controls remain visible native `type=time` inputs and are excluded from the custom picker enhancement.
- The five native time-value binding examples, invalid-order validation, dashboard tool rendering, all requested shortcut paths, and full suite passed in `mvn -o package`: **48 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.
- Browser-native picker interaction and visual alignment are not screenshot-verified in this environment; the supplied screenshot shows the prior custom picker that this change now bypasses.

## Routine POST error follow-up

- Added an explicit flush for routine creation and handled Spring `DataAccessException` in the controller so database save failures return to the routine form instead of the generic request-error page. Full exception details are logged server-side while the form displays a safe actionable message.
- Added service coverage for saving the selected owner/times, MVC coverage for a database rejection response, and coverage for a failed schedule reload after a save failure, and rendering saved routine rows with room/instructor values. `mvn -o test` and `mvn -o package` — **52 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.
- PostgreSQL/Neon was not available to reproduce the user’s specific DB exception. If the save is still rejected, the server log now records the underlying database exception for diagnosis.

## Weekday grouping and phone install follow-up (2026-11-25)

- Routine page now groups each member's classes under a single weekday heading; regression coverage verifies two Monday classes share one heading and both member sections render.
- Added phone safe-area viewport metadata, narrow-screen routine layout rules, standalone PWA display metadata, and mobile install guidance in System Management. Browser device screenshots were not captured in this environment; handset-specific visual behavior remains unverified.
- `mvn -o package` — **52 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.

## Shared weekday routine visibility follow-up

- Routine rows are again split into My Routine and a partner section titled with the other active account’s display name. Both sections group entries by weekday, and existing role-appropriate edit/delete controls remain.
- The overlap rejection now identifies the saved subject, weekday, and time range. Regression tests cover same-day classes from both owners and the diagnostic conflict text.
- Full `mvn -o package`: **52 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. Live database records could not be queried because PostgreSQL is unavailable in this environment.


## Routine calendar and per-member feature access (2026-11-25)

- Added routine calendar rendering coverage and service tests for existing-account compatibility, scoped grants, Master Admin bypass, empty selections, and invalid feature IDs.
- An initial test run found and fixed two integration defects: MVC test slices could not instantiate the new route interceptor, and an empty permission list incorrectly granted every module. Final `mvn -o package`: **56 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. The test suite covers selected/empty grants, Master Admin bypass, invalid module IDs, attachment route gating, and routine calendar rendering.
- PostgreSQL is not listening locally; the V11 migration and invitation registration against the configured database remain unverified here. No browser session is available, so calendar visual behavior has not been screenshot-verified.

## Routine chart and 12-hour time controls (2026-11-25)

- Updated routine MVC assertions for separate seven-day charts for both members, class card details, and removal of the old routine listing headings.
- The shared time selector now uses hour, minute, and AM/PM controls and translates selected values back to the unchanged `HH:mm` form value. Visible Thymeleaf time formats now use 12-hour AM/PM.
- Verified the rendered routine page references the cache-refreshed picker URL; aligned the routine form/charts and added responsive shared form/panel sizing rules.
- `mvn -o package`: **56 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. Actual in-browser selector interaction and responsive screenshots are not available in this run.

## Time selector selection reset fix (2026-11-25)

- Fixed the browser control state bug where selecting the hour dispatched a change event with an incomplete time; the event handler then cleared the hour and minute selections. The form value is now written only when hour, minute, and AM/PM are complete.
- Executed the updated picker module with a lightweight DOM harness: partial selections persisted, `9:05 PM` mapped to `21:05`, `12:00 AM` to `00:00`, and `12:00 PM` to `12:00`. The routine rendering test also checks the refreshed picker asset URL.
- Final `mvn -o package`: **56 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.

## Personalized charts, theme switch, and shared icon alignment (2026-11-25)

- Routine rendering coverage now checks that the authenticated member's chart appears before the partner's chart.
- Added authenticated, CSRF-protected MVC tests for Light→Dark and Dark→Light theme changes; the latter verifies palette, background, density, and motion preferences remain intact.
- `mvn -o package`: **58 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. Browser screenshots remain unavailable.
