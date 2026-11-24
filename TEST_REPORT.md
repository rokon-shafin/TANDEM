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
