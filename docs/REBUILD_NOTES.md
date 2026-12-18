# TANDEM rebuild baseline

Baseline inspected: 2026-11-23 in `/home/rokon-yeamony-shafin/To-Do`.

## Repository and test baseline

- Spring Boot 3.5.16, Java 25 target (updated to match Dockerfile), Thymeleaf, Spring Security, JPA, PostgreSQL, Flyway.
- `mvn -Dmaven.repo.local=/tmp/tandem-m2 test`: **31 tests, 0 failures/errors/skips** (baseline before demo profile).
- `mvn -Dmaven.repo.local=/tmp/tandem-m2 package`: **BUILD SUCCESS**; executable JAR packaged.
- `pg_isready -h localhost -p 5432`: no response. There is no Docker command and no Testcontainers dependency. No test database was available; application startup was not attempted to avoid connecting to or migrating the configured user database.
- No usable Git metadata exists in this workspace, so a Git status/diff or per-phase commit cannot be produced. No `.aws` or local `.codex` configuration files were inspected.
- At initial audit, the screenshot references were not yet present. The user later supplied an archive; the dark and light references were extracted to `docs/design-reference/dark.png` and `docs/design-reference/light.png`.

## Current routes

Public/authentication: `GET /login`, `GET|POST /register`, Spring Security `POST /login`, `POST /logout`, `/error`.

Full-page authenticated routes: `/` dashboard; `/tasks`, `/tasks/{id}`; `/goals`; `/calendar`; `/planner`; `/weekly`; `/routine`; `/habits`; `/focus`; `/time`; `/learn`; `/knowledge`; `/journal`; `/challenges`; `/capture`; `/shutdown`; `/analytics`; `/achievements`; `/reports`; `/notifications`; `/profile`; `/appearance`; `/admin`; `/admin/cleanup`.

Other routes include task/goal/habit/journal/routine/planner/focus/time/challenge/learning/knowledge/weekly mutations; `/attachments/{id}` download; `/notifications/poll`; `/reports/{tasks,goals,activity}.csv`; `/admin/invitations`; `/admin/users/{id}/active`; and `/admin/tasks/{id}/restore`. Exact mappings are in the 25 controller classes under `src/main/java/com/tandem/controller`.

## Current templates

Full pages: `achievements.html`, `admin-cleanup.html`, `admin.html`, `analytics.html`, `appearance.html`, `calendar.html`, `capture.html`, `challenges.html`, `dashboard.html`, `error.html`, `focus.html`, `goals.html`, `habits.html`, `journal.html`, `knowledge.html`, `learn.html`, `login.html`, `notifications.html`, `planner.html`, `profile.html`, `register.html`, `reports.html`, `routine.html`, `shutdown.html`, `task-detail.html`, `tasks.html`, `time-tracking.html`, and `weekly.html`. `fragments.html` supplies navigation/theme fragments.

## Baseline findings

- Existing tests cover model/service/security helper behavior and three authentication MockMvc cases; they do not render all page templates for both roles.
- The most recent app log supplied by the user confirms PostgreSQL 18.6 and Flyway 11.7.2 validate all 10 existing migrations, with no pending migration. It also shows the informational compatibility warning that this Flyway version was tested only through PostgreSQL 17. The subsequent startup failure was the intentional remember-me key guard when no explicit `dev` profile or custom key was supplied.
- There is no isolated DB available in this environment for validating repository queries, Flyway migrations, page rendering, or seed persistence.
- The previous audit reports list broad incomplete areas: all-page/role rendering, browser verification, complete theme/CSS consolidation, CSP after removing inline scripts/styles, account lookup reuse, due-only reminder queries, full N+1 audit, database-level timer mutual exclusion, and PostgreSQL 18 Flyway compatibility.
- `docs/design-reference` was not present. Screenshots, reference-specific color sampling, and image comparison cannot be performed from the current workspace.

## Phase 0 status

The baseline is recorded. Existing unit/web tests pass, but the requested DB-backed two-role rendering sweep cannot run without an isolated PostgreSQL service. The demo-only, idempotent seed profile and seed safety/content tests are now present. The profile requires `TANDEM_DEMO_PASSWORD` and must use a separately created disposable PostgreSQL database. The all-page/two-role rendering sweep remains blocked by the unavailable isolated PostgreSQL runtime; existing MVC tests cover auth/error flows only. Do not use the default application database as a demo target.


## Phase 0 implementation update

Added `DemoDataSeeder` under the `demo` profile and `application-demo.properties`. It requires an explicit password, refuses to run with `prod`, and skips rather than overwriting when a reserved demo account already exists. Unit tests verify both roles, all requested sample modules, idempotent skip, and password requirement. The final Phase 0 test/package gate is recorded in `docs/archive/TEST_REPORT.md`.

## UI continuation (2026-11-23)

- Combined the previous two CSS files into `/css/app.css`, removed the second stylesheet reference from the page templates, removed the Google Fonts network import, and aligned core light/dark palette tokens to the requested lavender/charcoal direction. Typography now uses a local system stack; no font file was available to self-host.
- Moved dashboard date text, report-range handling, print action, and existing page scripts for Analytics, Habits, Focus, Planner, Journal, and Time Tracking into local deferred JavaScript files. Replaced inline progress input handlers with an external listener and the planner's inline confirmation with the shared `data-confirm` hook.
- Confirmed no executable inline `<script>` bodies or listed inline event handler attributes remain in page templates. Thymeleaf `th:style` attributes still exist for progress/chart dimensions and timeline hour rows, so strict style-src CSP readiness is not achieved.
- Re-ran test and package gates after the continuation: both pass with 34 tests, 0 failures/errors/skips. JavaScript syntax verification was attempted but the system has no `node` executable. No browser or PostgreSQL verification was possible.
- No design screenshots were present, and no Git metadata exists. No phase commit could be created.


## Navigation and Overview restructuring (2026-11-24)

- Audited the existing controller/repository/service/entity/template structure and confirmed the 11 requested primary areas already have controllers and templates, except for a central System Management landing page, which is now added at `/system`.
- Primary navigation now has exactly 11 links. The nine removed modules are retained as secondary links in System Management; no tables, entities, routes, or data were removed. Admin link visibility remains guarded with `hasRole('MASTER_ADMIN')`.
- Overview now has task search, notification access, profile shortcut, a quick-create menu, task/goal/focus/due-task cards, weekly task-completion and focus charts from database records, and deterministic insight text. The task-completion denominator is due-today tasks, with the user's configured timezone used to bucket completion and focus data.
- Dashboard recent activity now uses a visibility-aware repository query, so member views only include their own records or records tied to visible, non-hidden tasks/goals/challenges. Master Admin can inspect all activity. This JPQL query compiles but was not started against PostgreSQL because `localhost:5432` is not available.
- Updated drawer behavior to expose expanded state, close on overlay/escape/link navigation, and constrain the mobile layout to a drawer rather than the old grid. Browser interaction remains unverified.
- Verification: 38 tests passed after navigation and System Management tests were added; a focused Overview template-render test also passes. `mvn -o test` and `mvn -o package` both passed after these changes: 40 tests, 0 failures/errors/skips; executable JAR packaged using Java 25 bytecode.
