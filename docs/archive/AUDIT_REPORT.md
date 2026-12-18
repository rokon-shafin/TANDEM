# TANDEM System Audit

Audit date: 2026-11-23  
Inputs: active workspace and `/home/rokon-yeamony-shafin/To-Do.zip`. The archive contains generated `target/` artifacts. Sampled source files (`pom.xml`, application properties, V7 migration, planner template, and CSS) match the active workspace; the workspace was treated as authoritative and was not overwritten from the archive.

## Architecture inspected

- Java 21 target (run under Java 25), Maven, Spring Boot 3.5.16, Spring MVC, Spring Security, Spring Data JPA, Thymeleaf, PostgreSQL, Flyway.
- 111 Java source files, 29 Thymeleaf templates, Flyway migrations V1–V7 before this audit, and 7 unit-test classes before new regression coverage.
- Request flow: MVC controllers bind forms and authenticated principals; services enforce most record ownership/role rules and transactions; repositories use Spring Data JPA; Flyway owns schema; Thymeleaf templates render server data; JavaScript enhances the planner, navigation, notifications, and appearance.
- Security filter requires authentication except login/registration/static assets. CSRF remains enabled by Spring Security defaults. Passwords use BCrypt. Admin controller areas use `@PreAuthorize`, with service-level checks for destructive operations.

## Feature inventory

“Partially working” means meaningful implementation exists, but this audit did not verify the entire user flow against a running PostgreSQL instance and browser. It is not a claim that a page alone is functional.

| Module | Status | Evidence / limitation |
|---|---|---|
| Authentication and registration | Partially working | Invitation-based registration and BCrypt are implemented. Live login, session expiry, and both role flows were not browser-tested. Password reset delivery is documented as incomplete. |
| User administration | Partially working | Admin account activation, invitation, audit log and role restriction exist. Full administrative settings and account lifecycle were not integration-tested. |
| Dashboard | Partially working | Controller assembles live repository data and templates have empty states. Accuracy was not checked against seeded database records. |
| Tasks | Partially working | CRUD/status, history, visibility and Master Admin soft-delete/restore paths exist. Search/filter/sort and permissions were inspected selectively, not end-to-end tested. |
| Goals | Partially working | Progress, milestones, history, visibility and admin recovery exist. Full linked-task and edge-case flows remain unverified. |
| Daily planner | Partially working | Date navigation, recurrence, status, suggestions, server conflict checks, overview/timeline modes, and overlap lanes are implemented in source. This module was excluded from the latest follow-up; browser layout and interactions remain unverified. |
| Calendar and weekly planning | Partially working | Calendar and weekly plan routes/repositories/templates exist. Date edge cases and cross-navigation were not run against PostgreSQL. |
| Class routine | Partially working | Owner/admin permissions and validated schedule times exist. Display was corrected to 24-hour time; interactive browser controls remain unverified. |
| Habits | Partially working | Frequency, entries, streak calculations and reminder scheduling exist. Calendar/streak edge cases were not integration-tested. |
| Focus / Pomodoro | Partially working | Persistent sessions, task association, interruptions, pause/resume/reset, and focus/break types exist. Automatic Pomodoro cycle transitions and browser timer behavior remain unverified. |
| Time tracking | Partially working | Persistent timer and planned/actual time exist. Fixed silent 24-hour truncation and focus/time tracker overlap were corrected. Concurrent cross-table start races remain possible without a shared database lock. |
| Journal | Partially working | CRUD and hidden-member visibility paths exist. Privacy behavior and date boundaries were not browser-tested. |
| Challenges | Partially working | Join/progress and visibility paths exist. Challenge lifecycle edge cases were not integration-tested. |
| Notifications and reminders | Partially working | Database reminders are scheduled and browser polling is implemented. Desktop notifications require browser permission and an open app; Web Push while fully closed is absent. |
| Attachments | Partially working | Upload extension/MIME/signature checks, size limit, path normalization and access checks exist. Filesystem/database failure recovery and real upload/download flows were not exercised. |
| Reports and exports | Partially working | CSV and print views exist. Excel export and complete backup export are absent. |
| Achievements and streaks | Partially working | Achievement rules and award records exist. Rule coverage and concurrent award idempotency were not integration-tested. |
| Learning paths and knowledge base | Partially working | Topics, practice, notes, search and owner scoping exist. Full linkage and search behavior were not browser-tested. |
| Quick capture and daily shutdown | Partially working | Capture conversion and daily review persistence exist. All conversion targets and date-specific flows remain unverified. |
| Administration / cleanup | Partially working | Admin-only cleanup, audit and restore controllers/services exist. Direct URL role enforcement is visible in code; role-based HTTP tests are missing. |
| Appearance and responsive UI | Partially working | Per-user theme settings, palette/background, density and motion preferences exist. Theme CSS coverage is incomplete and visual testing at target viewport sizes was not performed. |

## Defects found and changes made

1. Class routine display formatted times in 12-hour notation although TANDEM uses 24-hour scheduling. Updated both routine time displays to `HH:mm`.
2. Incomplete-task reminder quiet hours used `Asia/Dhaka` for every account despite a per-user timezone setting. Quiet-hour evaluation now uses each active user's configured timezone.
3. Planner conflict detection marked overlap but timeline events occupied the same horizontal lane. Added runtime interval grouping and greedy side-by-side lane placement for overlapping events. Browser layout remains unverified.
4. Manual time entries silently capped durations at 24 hours. Changed the model to retain full elapsed seconds and added Flyway V8 to widen the column and safely relax its check constraint without deleting existing values.
5. Focus sessions and the separate time tracker could run concurrently and both count time against one task. Added service-level checks to refuse starting either timer while the other is active. Simultaneous concurrent requests could still race because the two timer tables do not share a database-level exclusion constraint.

## Backend and data-integrity findings

- Most newly added modules have service-level transactions and owner/admin checks. Direct database startup, query validation, and record-level HTTP authorization could not be proven without PostgreSQL and credentials.
- V1–V7 are preserved. V8 only widens `time_entries.duration_seconds` from integer to bigint and changes the nonnegative check; it preserves current records.
- Entity/schema validation and migration compatibility with an existing database are unverified because this audit did not connect to or mutate the user's database.
- No live server logs were interpreted as authoritative success. Build output verifies compilation/package only.

## Frontend and design findings

- The app has a shared sidebar fragment and responsive CSS, but most templates remain compressed one-line HTML and the stylesheet is a large consolidated file.
- Theme preference is set on `documentElement` by deferred JavaScript. Theme values are not yet consistently semantic across every component; the System theme has partial dark overrides, and several components retain fixed light colors. A centralized full token migration remains incomplete.
- Planner has overview and timeline modes in source. Recurrence editing and custom time interactions were not browser-tested.
- Native `input[type=time]` is present in routine and planner forms. Visual hour/minute selection and keyboard/mobile behavior depend on the actual browser/OS and remain unverified.
- Browser console, 1440/1280/768/390/360px layouts, theme contrast, navigation, and form interactions were not tested because no running test instance and test accounts were supplied in this audit.

## Security review

- Positive controls observed: authenticated-by-default routes, BCrypt, default CSRF protection, admin class-level method authorization, role checks in destructive services, owner checks on sensitive services, hidden-record filtering, upload type/size/signature checks, and normalized storage path checks.
- Remaining verification: admin and regular-user direct HTTP requests, CSRF rejection, attachment traversal/download permission, session-cookie deployment settings, and IDOR probes require integration/browser tests.
- Production properties enable secure and strict same-site cookies. The default local profile does not mark cookies `Secure`, which is appropriate for local HTTP but must not be used as a production deployment profile.

## Recommended remaining work

1. Run Flyway V8 and Hibernate schema validation against a disposable PostgreSQL clone matching the existing schema, then exercise migration against a backup/controlled deployment.
2. Add Spring MVC/security integration tests for member/admin authorization and CRUD.
3. Browser-test all templates, native time controls, themes, planner overlaps, and responsive breakpoints.
4. Complete semantic theme tokens and verify every form, table, chart, and planner component under all four modes.
5. Implement compact day overview, configurable planner work windows, focus pause/resume/cycle behavior, Web Push if closed-app delivery is required, and complete reports/admin settings only if still required by product scope.
6. Consider a database-coordinated timer lock so simultaneous timer-start requests cannot race across `focus_sessions` and `time_entries`.

## Follow-up implementation (2026-11-23)

The continuation pass implemented the previously missing UI work in source:

- Added a shared visual hour/minute picker for every `input[type=time]` in authenticated templates. It uses keyboard-operable native selects for hours 00–23 and minutes 00–59 while submitting the original `HH:mm` field expected by Spring. The same shared fragment serves Master Admin and member views.
- Added a semantic design-token layer and theme overrides for light, dark, gradient, and OS-following system modes, including palette/background variants, surfaces, text, borders, controls, tables, status colors, notifications, analytics, and planner blocks.
- Applied a shared Design D layout treatment across the existing application shell and page components: refined sidebar/icon rail, typography, spacing, field and button sizing, card rhythm, lists/tables, and mobile breakpoints. No Design D reference screenshot was present in the supplied project files.
- Added planner Day Overview and Detailed Timeline modes, summary metrics, quick-add affordance, and expandable advanced fields. Timeline now has half-hour grid divisions, overlap lanes, current-time marker, and readable minimum event sizing.

These are source-implemented but remain **visually unverified**. The browser inventory again reported that local browser access is unavailable. Therefore the requested 1440/1280/768/390px screenshots, cross-theme review, actual native time picker interaction, console checks, and visual overflow checks could not be performed. No browser success is claimed.

Git inspection was attempted as requested, but `/home/rokon-yeamony-shafin/To-Do` has no `.git` repository metadata, so `git status` and `git diff` cannot describe the workspace changes. The prior reports and actual source were inspected directly.
- The dashboard now uses live priority tasks, active goal progress, and today's scheduled habit state instead of repeating the full sidebar module list. These model/template bindings compile as Java resources but still need a live rendered-page check.
- The new theme layer is maintained separately in `static/css/design-system.css`; all full-page templates link it after the legacy stylesheet. The existing stylesheet remains for module-specific legacy rules.
- The reusable picker covers all current time inputs found in routine, habit, and planner templates. Admin and member use the same templates/services for those records; there are no distinct Admin-only time form controls in the source inspected.

## Follow-up implementation pass (2026-11-23)

This follow-up supersedes relevant earlier implementation and test counts above. This pass explicitly did not change the 24-Hour Planner or Time Tracking modules. The shared time picker now skips planner forms and timeline editors; routine and habit time inputs remain enhanced for both roles through their shared templates.

Additional source fixes in this pass:

- Focus sessions now persist pause state, exclude paused seconds from elapsed time, and expose pause/resume/reset actions. Additive Flyway V9 adds the required pause columns; existing session records are preserved.
- Class routine create/update validates same-owner, same-weekday interval overlaps.
- Calendar and journal defaults follow the account timezone. Daily reminders now evaluate each account's local 08:00 and only process that user's due items.
- Habit editing now exposes selected weekday checkboxes when the frequency is Selected days; frequency changes show or hide that selector.
- Tasks now expose status filtering and selectable sorting, with an explicit no-match state.
- Shared navigation glyphs use the consistent icon sprite where applicable, leaving the excluded planner and time tracking glyphs unchanged.

Latest Maven test/package verification is recorded in `TEST_REPORT.md`. Browser access was queried again and remains unavailable; no visual or interactive browser results are claimed. V9 was not applied to the configured database. PostgreSQL migration compatibility, rendered Thymeleaf behavior, and runtime flows remain unverified.

## Persistent login and alignment follow-up (2026-11-23)

Implemented source changes: opt-in 30-day Spring Security persistent remember-me, a new additive V10 persistent token table, AES-GCM encryption of token values at rest, rotating persistent tokens, HTTP-only/SameSite=Lax cookies with Secure following HTTPS, token revocation at logout, password change, and admin deactivation, plus a shared alignment pass scoped away from Planner and Time Tracking pages. The production profile requires a stable `TANDEM_REMEMBER_ME_KEY` shared across instances; local mode uses a development-only fallback. Existing role loading remains through `UserDetailsService`, so remembered authentication resolves the account's current role and active status.

Not verified: actual browser restart/remember-me/logout flows for either role, cookie flags over HTTP and HTTPS, PostgreSQL migration V10 and token CRUD, and rendered alignment across the requested viewport/theme matrix. Browser access is unavailable in this chat. The strict visual acceptance criteria therefore remain incomplete pending browser verification. Planner and Time Tracking source/layouts were not modified in this follow-up.

## Completion pass audit (2026-11-23)

This pass inspected the earlier reports and current source before making changes. The workspace has no usable `.git` repository metadata, so `git status` and `git diff` cannot be reported. No V1–V10 migration was changed, no PostgreSQL database was started, and no `.aws` or `.codex` configuration contents were accessed.

### Newly corrected defects

- Anonymous error rendering could fail when a shared theme fragment attempted a context lookup unsupported by Thymeleaf's web engine context. Replaced it with a null-safe model condition; regression tests now render both login and anonymous 404 templates.
- Browser reminder polling used a timestamp cursor, fetched an unbounded set, and could repeat records sharing a timestamp. It now uses a user-scoped numeric ID cursor and bounded batches of 100; non-browser inbox events still advance the cursor.
- In-scope form time fields had no reliable desktop visual chooser. Routine and habit forms now get a reusable 24-hour selector and retain `HH:mm` submission compatibility. Actual browser interaction could not be verified. Planner and Time Tracking behavior remained excluded.
- Quick Capture appeared twice in the sidebar; the duplicate link was removed.
- An unused WebSocket dependency was removed after source search found no application use.

### Current verification and limits

The final separate test run reports **31 tests, 0 failures, 0 errors, 0 skipped**; the final separate `mvn package` run also completed **BUILD SUCCESS** and built `target/tandem-0.1.0-SNAPSHOT.jar`. Browser inventory reports local browser access unavailable. PostgreSQL was not started, so repository JPQL startup validation, Flyway V10 on the target database, and integration flows remain unverified. No viewport screenshots, interactive theme/picker checks, console inspection, or Admin/member session testing were possible. The build targets Java 21 bytecode and ran under Java 25. Existing legacy fixed colors and other older components mean complete Design D/theme coverage remains partial.


## Final numbered disposition (2026-11-23)

This is a candid disposition of the 34 numbered requirements in the supplied prompt. “Done” means implemented in source with available automated evidence; browser/database-specific requirements remain partial when those environments were unavailable.

| # | Status | Summary / changed files or reason |
|---:|---|---|
| 1 | DONE | Disabled-account feedback in `login.html`. |
| 2 | DONE | Saved-request redirect in `SecurityConfig`; `AuthenticationWebFlowTest`. |
| 3 | DONE | Anonymous-safe `error.html` and unknown-route MockMvc test. |
| 4 | DONE | Safe global exception messages and `UserFacingException`; server-side logging. |
| 5 | PARTIAL | Binding validation/re-render errors added to registration, task, goal, habit, journal and routine flows. Full entered-value/error coverage and all-controller migration remain. |
| 6 | PARTIAL | Shared accessible dialog in `confirm-actions.js`, removed in-scope inline confirmations, and static coverage test. Planner/Time Tracking inline handlers remain under the explicit exclusion. |
| 7 | PARTIAL | Login and anonymous error templates are rendered in tests. Full-page render tests for every template and both roles were not feasible without PostgreSQL. |
| 8 | PARTIAL | Sidebar duplicate customizer removed; quick capture, nav label, skip link and SVG nav icons added. Admin/member-specific visual review is unavailable. |
| 9 | PARTIAL | Inner-page topbar is hidden and welcome header compacted by shared CSS; markup is not consolidated into one shared page-header component. |
| 10 | DONE | Dashboard ready indicator removed, hero uses theme variables, stats use SVG icons. |
| 11 | PARTIAL | Explicit filter submit, accessible completion POST, result count and 50-row pagination/search/filter/category configuration added. Priority ordering/database query need integration verification. |
| 12 | PARTIAL | Shared desktop 24-hour selector uses 5-minute steps plus custom minutes; coarse-pointer input stays native. Browser interaction is unverified. |
| 13 | PARTIAL | Server preferences are read before CSS and are authoritative on authenticated pages; local storage is fallback on login/register. External early script is used rather than inline script. |
| 14 | DONE | `/notifications/poll` uses bounded user-scoped ID batches; local cursor/BroadcastChannel coordination; unused WebSocket dependency removed; unit tests added. |
| 15 | PARTIAL | Semantic tokens and theme overrides exist, but `app.css` and `design-system.css` are not consolidated and legacy aliases/colors remain. |
| 16 | PARTIAL | Responsive refinements exist; breakpoints were not standardized across both stylesheets. |
| 17 | DONE | Mobile sidebar toggle is hidden, leaving the external mobile navigation trigger as the single hamburger. |
| 18 | PARTIAL | Shared scripts remain external, but many page-level inline scripts and style attributes were not migrated. |
| 19 | SKIPPED | Local browser access is unavailable; no viewport screenshots or overflow/console inspection were possible. |
| 20 | PARTIAL | English language, favicon, theme color, manifest link, 192/512 PNG and maskable icon are present. There is no single shared head fragment, as page heads remain separate. |
| 21 | PARTIAL | Global focus-visible styling was added; all label associations and WCAG AA contrast were not exhaustively checked. |
| 22 | DONE | Service worker remains notification-click-only; README and architecture document that it does not provide offline caching. |
| 23 | PARTIAL | Existing duplicate account lookups were not replaced with a request-scoped user holder. |
| 24 | PARTIAL | Reminder timezone logic remains, but scheduled jobs still iterate over users and were not converted to due-only queries. |
| 25 | PARTIAL | Existing entity graphs and selected fetches remain; broad eager-association/N+1 review and SQL-count tests are outstanding. |
| 26 | PARTIAL | Dashboard feed is already limited to 8 events and hides titles/details; record-level hidden-visibility tests were not added. |
| 27 | DONE | Attachment downloads now stream from a canonical path and preserve authorization and response security headers. |
| 28 | DONE | Remember-me key guard rejects blank/default key outside the explicit `dev` profile; guard tests and docs/example updated. |
| 29 | DONE | In-memory lockout after five failures per 15-minute account/IP window, generic message, and unit tests added. |
| 30 | PARTIAL | Spring Security defaults and download `nosniff` remain; explicit CSP was not added because numerous inline scripts/styles remain. |
| 31 | PARTIAL | Managed Flyway is 11.7.2. Maven Central plugin/artifact resolution failed in this environment while inspecting dependencies, preventing a safe version upgrade/build verification; PostgreSQL 18 migration test was not run. |
| 32 | DONE | `pom.xml`, README and architecture now target Java 21. Build uses the installed Java 25 runtime with Java 21 release output. |
| 33 | PARTIAL | README, architecture, checklist, implementation, audit and test reports were refreshed; other guide documents may still contain stale details. |
| 34 | DONE | `.gitignore` includes `target/`, logs, uploads, `.env`, `.aws`, `.codex`, and `.agents`. No `.aws` files or local `.codex` configuration/credential files were inspected; the explicitly supplied prompt attachment was read to obtain the requested work. |

Security and database status: no authorization rules were intentionally weakened and V1–V10 were not modified. Direct role/IDOR/CSRF checks, database startup, repository query validation and migration execution remain unverified. See `TEST_REPORT.md` for the final actual Maven commands and results.
