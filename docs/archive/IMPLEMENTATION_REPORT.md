# TANDEM Implementation Report

Audit/implementation date: 2026-11-23

## Implemented and tested

- Full Maven source compilation, unit tests, and packaged Spring Boot artifact (see `TEST_REPORT.md`).
- Regression test proving a manual time entry retains a duration longer than 24 hours.
- The changes below compile; browser and PostgreSQL integration behavior is not claimed as tested.

## Implemented, not runtime-tested

- Routine time displays now use 24-hour format.
- Incomplete-task reminder quiet-hour checks now use each account's timezone.
- Planner events that overlap receive side-by-side horizontal lanes in the timeline.
- Time entry duration now uses a `Long` and is no longer silently capped at one day.
- Service checks prevent starting a focus session while a time tracker is running, or vice versa.
- Additive Flyway V8 widens `time_entries.duration_seconds` and permits any nonnegative stored duration. Existing rows are preserved.

## Existing implemented areas preserved

Authentication, invitation registration, role-based admin pages, tasks, goals, calendar, analytics, achievement rules, focus, journal, challenges, notifications, attachments, CSV reports, admin cleanup, class routines, planner, habits, weekly plans, learning paths, knowledge items, quick capture, time tracking, daily review, and account appearance preferences remain in place.

## Routine calendar and feature access continuation (2026-11-25)

- Added a seven-day routine calendar with each member’s classes together by weekday and start time, including class time, room, color, and owner. The existing My Routine and partner-by-display-name listings remain below as detailed editable lists; no routine records or existing scheduling behavior are replaced.
- Added per-feature invitation permissions and an Administration control to change an existing regular member’s module access later, including task attachments. Feature permissions are enforced in server-side route handling, not just by hiding navigation links. Master Admin remains unrestricted. Existing accounts default to `ALL` through an additive Flyway migration, and empty selections correctly mean no optional modules.
- Updated `.gitignore` so database migration SQL is included in repository pushes; otherwise the new V11 migration would have been silently omitted.
- Verification: `mvn -o package` — **56 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. The packaged JAR includes V11. A live PostgreSQL migration/registration round-trip and browser screenshots remain unverified because PostgreSQL/browser access is unavailable.

## Member routine charts and 12-hour time display (2026-11-25)

- Replaced the combined calendar plus repeated listings with two member-specific weekly schedule charts. Each has daily load bars, class cards, room/instructor details, and edit actions; existing routine records and authorization are retained.
- Standardized displayed times and the shared time selector to 12-hour `AM/PM` across the app. The form still submits ISO `HH:mm` values, preserving LocalTime binding and database compatibility.
- Placed the class form above both charts, set the charts side by side on desktop and stacked on narrower screens, and added shared min-width, form-grid, and text-wrapping rules to reduce clipping and misalignment across modules. Changed the picker URL version so installed browsers fetch the updated selector script.
- Fixed the reported selector failure: an incomplete selection had dispatched `change`, which reset all three controls. It now preserves partial selections and updates the submitted time only after all three values are chosen.
- `mvn -o package` passed **56 tests, 0 failures, 0 errors, 0 skipped**. Browser interaction and phone screenshots remain unverified in this environment.

## Personalized routine order and quick theme switch (2026-11-25)

- Stacked the routine charts vertically. The controller already builds the first chart from the authenticated account's owned classes, so each member sees their own chart first and the other member's chart below.
- Added a top-bar Light/Dark control that saves the selected mode to the account and updates the current page immediately. Other appearance choices are preserved.
- Standardized shared navigation/action icon sizing and alignment with accompanying labels.
- Added request tests for both directions of the theme toggle and a rendered routine-order assertion. `mvn -o package`: **58 tests passed**.

## Partially implemented / not completed

- The four theme choices do not yet have consistent full-component styling; System theme overrides are partial.
- Compact day overview and configurable smart-planner work windows are absent.
- Focus pause/resume and automatic Pomodoro cycles are absent.
- Closed-app Web Push delivery is absent; browser polling needs the app open.
- Excel export and full backup export are absent.
- Responsive widgets are not user-arrangeable.
- Database-coordinated mutual exclusion between the two timer tables is not implemented; service checks can race under simultaneous requests.
- Broad template formatting and CSS modularization were not done because they do not directly fix functional defects and would create wide regression risk.

## Database change

`V8__allow_long_time_entries.sql` alters only the `time_entries.duration_seconds` type and check constraint. It widens integer to bigint, retains all current values, and allows nonnegative durations beyond 24 hours. The migration was not run against the user's configured database during this audit.

## Run instructions

Requirements: Java 21 or newer, Maven, and PostgreSQL. Configure `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`; configure `TANDEM_ADMIN_EMAIL` and `TANDEM_ADMIN_PASSWORD` for first-time admin initialization; configure `UPLOAD_DIR` for persistent attachment storage.

From the project directory:

```bash
PORT=8081 UPLOAD_DIR="$HOME/tandem-uploads" mvn spring-boot:run
```

Open `http://localhost:8081`. Flyway applies pending migrations on application startup. Back up the database before deploying a new migration to an established installation.

## UI continuation work (source implemented, browser unverified)

- Added `static/js/time-picker.js`, loaded from the common authenticated navigation fragment. It replaces time-field interaction with accessible hour and minute selects at one-minute resolution, while retaining the original named `input[type=time]` as the submitted backend field. All discovered time fields are in shared planner, routine, and habit forms, so Admin sees the same controls where those views are available.
- Added centralized semantic theme variables for Light, Dark, Gradient, and System Default, with palette and background mapping and shared overrides for the sidebar, surfaces, controls, table rows, statuses, notifications, analytics, and planner timeline.
- Refined the shared app shell and component system across existing module templates with a compact sidebar, consistent spacing/type, page/card/form/list treatment, and responsive breakpoints.
- Added server-selected `overview` and `timeline` planner views. The overview includes real counts and scheduled minutes; the timeline includes a 30-minute grid and existing interval-based overlap layout. The create form now keeps core fields visible and places secondary options in an expandable section.

These changes are implemented in source but were not visually verified. No design reference screenshot was found in the supplied workspace. Browser access is unavailable in this chat, so there are no viewport screenshots and actual picker/theme interactions remain unverified. Existing legacy component declarations remain in `app.css`; the final token layer overrides the shared component system, but a full selector-by-selector hard-coded-color cleanup has not been done.
- Replaced the dashboard's large duplicate module-launch grid with real daily priorities, active goal progress, and scheduled habit status; sidebar navigation remains the module index.
- Moved the theme architecture to `static/css/design-system.css`, linked after the existing stylesheet on every full page template, and loaded saved browser preferences on login and registration pages.

## Follow-up implementation pass (2026-11-23)

- Focus sessions support persisted pause/resume/reset semantics. New additive migration `V9__focus_session_pause_resume.sql` adds pause timestamp and accumulated pause seconds without deleting existing rows.
- Class routine overlap validation rejects conflicting intervals for the same owner and weekday.
- Calendar/journal date defaults and reminder scheduling use each account's timezone.
- Habit edit forms now let owners select weekdays when using the Selected days frequency.
- Tasks support status filtering and sorting by current order, deadline, priority, or title.
- Added a shared UI icon sprite for the ordinary navigation modules.
- Scope boundary: no controller, template, calculation, schema, or module styling changes were made to the 24-Hour Planner or Time Tracking during this pass. The shared time picker expressly skips planner controls and enhances routines/habits only.

Browser access is unavailable in this chat. The source changes are therefore not browser-verified. Migration V9 has not been run against the configured database. See `TEST_REPORT.md` for the latest Maven results and remaining verification limits.

## Persistent login and alignment follow-up (2026-11-23)

- Added opt-in Spring Security persistent remember-me with a 30-day token lifetime and a visible login checkbox. Unchecked logins continue using normal session cookies.
- Added additive Flyway V10 table for persistent token series. The custom repository encrypts token values at rest with AES-GCM; tokens are rotated by Spring after successful persistent authentication. Logout revokes the persistent token series and clears its cookie. Password changes and admin deactivation revoke all persistent tokens for that account.
- Remember-me cookies are HTTP-only and SameSite=Lax; the Secure flag follows the incoming HTTPS request. Local HTTP development therefore uses non-Secure cookies. The app's existing production profile requires HTTPS and now requires a stable `TANDEM_REMEMBER_ME_KEY`; set the same strong secret on every app instance. Local development has a stable development-only default.
- Added shared layout alignment tokens and scoped refinements for in-scope panels, grids, form controls, rows, and tables. CSS explicitly excludes pages containing the Planner toolbar or Time Tracking timer panel.
- No browser was available, and PostgreSQL was not started. Therefore close/reopen browser persistence, logout/revocation behavior, cookie flags on real HTTP/HTTPS responses, migration execution, and visual alignment at requested viewport sizes remain unverified. V10 has not been applied to the existing database.

## Completion pass (2026-11-23)

- Restored a clear disabled-account message and the saved-request login return path; added regression coverage for login redirects and anonymous unknown-route handling.
- Made shared error pages render for authenticated and anonymous requests, handled missing static resources as 404s, and limited user-visible exception text to deliberate safe messages. Added field-level errors to registration, task, goal, journal, routine, and habit create flows.
- Added a shared accessible confirmation dialog for destructive form submissions while leaving Planner and Time Tracking pages out of the JavaScript transformation.
- Added a reusable 24-hour hour/minute selector for in-scope routine and habit time fields. It supports 5-minute increments and custom minute values, keeps the submitted value in the existing `HH:mm` input, and retains native controls on coarse-pointer devices. Planner and Time Tracking inputs are deliberately skipped.
- Added early theme initialization from server preferences and CSS variables for Light, Dark, Gradient, and System Default. Navigation now includes a skip link, icon sprite use, current page semantics, and a single Quick Capture link. Refined Dashboard icon styling and responsive shared layout rules.
- Added paginated task listing with search/status/category filters and deadline/title/priority sorting controls. Existing task storage labels and routes are preserved.
- Changed browser notification polling to use bounded ID-cursor batches (100 at a time), avoiding timestamp collisions and unbounded polling queries. Added per-user cursor persistence and cross-tab coordination. Removed the unused WebSocket starter.
- No Flyway migration was needed; V1–V10 were not edited. Planner and Time Tracking module source was not changed in this pass.

These source changes are not a claim that the entire 33-item request is complete. Hard-coded legacy colors remain in older styles, so complete token coverage across all components is partial. Repository query execution and page rendering require a running PostgreSQL-backed application and are not proven by Maven tests alone.


## Security, accessibility and documentation continuation (2026-11-23)

- Added a startup guard that permits the checked-in remember-me development key only with exactly the `dev` profile; blank keys fail. Added guard tests. `.env.example` and README now explain explicit local profile and deployment key requirements.
- Added in-memory login throttling keyed by normalized account and remote IP (five failures per 15-minute window), a non-enumerating login message, and unit tests for lockout and reset.
- Added `lang="en"`, favicon, manifest and theme-color metadata to page heads; added 192px/512px and maskable PNG icons. Removed runtime manifest injection. Added global `:focus-visible` styling and removed the redundant mobile sidebar hamburger.
- Changed attachment responses to stream from a validated path while retaining owner/admin authorization, MIME, Content-Disposition and `nosniff` headers.
- Aligned compiler target and docs to Java 21. Updated architecture, implementation checklist, test report and README. `.gitignore` now excludes logs and local `.aws`, `.codex`, `.agents` folders.
- The repository still uses Flyway 11.7.2 managed by Spring Boot. An attempted Maven dependency inspection could not reach Maven Central in this environment, so a Flyway upgrade could not be safely downloaded and build-verified. Current official docs list PostgreSQL 18 as supported, but the local managed version and target database warning remain unverified.
- Final suite count after this continuation is 31, and the final separate test and package runs passed. Browser and PostgreSQL checks remain unavailable.

## UI system continuation (2026-11-23)

Implemented in source: consolidated `app.css` as the only linked stylesheet, removed the external Google Fonts import, adjusted core Light/Dark token values toward lavender and charcoal, moved in-template scripts to same-origin deferred JS files, and removed inline print/progress/confirmation handlers. Added `DESIGN_SYSTEM.md` and expanded rebuild notes. The standard system font stack is used because no local font asset was available.

Verified by running after these changes: `mvn -Dmaven.repo.local=/tmp/tandem-m2 test` (34 tests, 0 failures/errors/skips) and `mvn -Dmaven.repo.local=/tmp/tandem-m2 package` (BUILD SUCCESS), rerun at 06:13 Asia/Dhaka. A JS syntax check could not run because Node.js is absent. PostgreSQL and browser are unavailable; no page render, viewport, color-contrast, theme-switching, or end-to-end verification is claimed. Remaining strict-CSP work includes Thymeleaf style attributes and dynamic planner inline positioning; command palette/top-bar redesign and the full requested page-by-page visual redesign remain incomplete.

## Master restructuring continuation (2026-11-24)

- Inspected the supplied dark/light dashboard references and copied them to `docs/design-reference/dark.png` and `docs/design-reference/light.png` for ongoing design work.
- Replaced the oversized primary sidebar with exactly the requested 11 sections. Added `/system` as an authenticated System Management hub; role-gated Admin access remains visible only to `MASTER_ADMIN`. Removed modules remain accessible as secondary links; no entities, migrations, or data were removed.
- Overview now includes task search, notifications, profile, quick-create options, accurate due-today and completed-today cards, active goals, focus time, daily completion share, weekly SVG task/focus charts, and deterministic record-derived insights.
- Filtered the dashboard activity feed by visible records for normal members. Master Admin retains broader visibility.
- Calendar month/week/day/agenda views now also include recurring planner activities and weekly class routine entries, with a Today shortcut. Added a MockMvc render test for scheduled activity and class content.
- Updated mobile drawer state, keyboard close/focus handling, and responsive sidebar presentation. Full visual/device verification remains unverified because the computer session exposes no browser.
- Aligned Maven's compiler target and README/deployment docs to Java 25, matching the existing Dockerfile runtime.
- Verification: `mvn -o test` and `mvn -o package` pass with 40 tests, 0 failures/errors/skips. The page-slice tests render Overview, Calendar day view, and System Management for both roles. PostgreSQL is unavailable, so Flyway, JPQL startup validation, and Neon database behavior remain unverified. No schema migration was needed or added.

## Routine, Focus, and Overview follow-up (2026-11-25)

- Explicit ISO time binding and native `type=time` controls now preserve HH:mm values through Spring MVC; validation returns clear errors when end is not after start. Added a five-example request-binding test plus invalid-order test.
- Routine rows are split into My Routine and Partner’s Routine using the existing authenticated owner relation. Both schedules display in the workspace/calendar/Overview; service edit authorization remains owner/admin checked, and the existing Master Admin-only deletion rule remains in effect.
- Active focus sessions have a distraction-free full-screen layout, fullscreen API entry/exit with CSS fallback, timestamp-based progress, and a completion return message. Existing persisted pause/resume/session history remain.
- Moved the secondary productivity tools from System Management to a compact Overview section, added ten module shortcuts and five quick actions, and removed Today’s Habit from Overview without touching habit data.
- Expanded shared theme-token rules for buttons/controls, routine/calendar items, dashboard shortcuts/charts, and Focus Mode.
- Verification: `mvn -o test` (48 passed) and `mvn -o package` succeeded. No migration or production DB action was performed. PostgreSQL/browser were unavailable, so persistence round-trips, browser fullscreen/time-picker interaction, viewport checks, and full page-by-page theme verification remain unverified. See `TEST_REPORT.md` and `RESTRUCTURING_REPORT.md`.
- Final follow-up package rerun after Overview shortcut coverage was added: **48 tests passed** and the executable JAR packaged successfully.

## Routine request-error follow-up

- Routine creation now flushes its insert before returning, so SQL constraints fail within the create request. The controller logs persistence exceptions and returns the user to the populated form with a clear message instead of the generic Request error screen.
- The conflict check now compares IDs null-safely. Added successful service-save and database-rejection MVC tests. Final verification: 52 tests pass and `mvn -o package` succeeds.
- The actual local/Neon database exception could not be reproduced because PostgreSQL is unavailable in this environment. The detailed server log is needed if the app continues to reject a valid routine.

## Routine grouping and phone app follow-up

- Class schedules are grouped separately by owner and weekday, with every class for that day shown beneath one day heading.
- Added mobile safe-area viewport metadata across pages, compact phone layout rules, PWA standalone display preferences, and Android/iPhone add-to-home-screen instructions in System Management. Browser extensions are documented as desktop-only; users should install the PWA from the normal HTTPS site.
- MVC test covers multiple Monday classes under one weekday heading. `mvn -o package`: **52 tests pass; BUILD SUCCESS**. Real-device screenshots/browser testing remain unverified.

## Shared weekday visibility follow-up

- Restored separate My Routine and partner sections, with the partner heading taken from the other active account’s saved display name. Each section groups its classes by weekday.
- Overlap errors now name the saved subject, weekday, and time range so an existing row that blocks a submission is identifiable.
- Full package verification: 52 tests pass; PostgreSQL is unavailable here, so the user's live rows could not be inspected directly.
