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
