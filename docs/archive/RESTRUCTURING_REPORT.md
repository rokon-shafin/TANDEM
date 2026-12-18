# TANDEM restructuring report

Updated 2026-11-24. This is an enhancement of the existing Spring MVC/Thymeleaf application. No frontend framework or schema rewrite was introduced.

## Existing architecture and audit findings

- Spring Boot 3.5.16, Java 25, Maven, Spring MVC, Spring Security, Spring Data JPA, Thymeleaf, PostgreSQL, Flyway, vanilla CSS/JavaScript, and existing PWA assets remain in place.
- Existing controllers/services/repositories cover accounts, tasks, goals, calendar, planner, class routine, focus, analytics, achievements, reports, administration, and the additional secondary tools.
- The primary navigation previously exposed many secondary modules. There was no shared System Management landing route.
- The Overview had task metrics, schedule, goals, and activity, but its completion percentage described all visible tasks rather than tasks due today; its recent activity used an unfiltered global query.
- Calendar already supported month, week, day, and agenda views for task deadlines and goal target dates, but omitted scheduled activities and recurring class routine entries.
- The Maven compiler target was Java 21 while the Docker build/runtime used Java 25.
- The supplied dark/light SaaS dashboard screenshots are retained as `docs/design-reference/dark.png` and `docs/design-reference/light.png`.

## Final primary navigation

1. Overview
2. 24-Hour Planner
3. Calendar
4. Class Routine
5. Tasks
6. Goals
7. Focus Mode
8. Analytics
9. Achievements
10. Reports
11. System Management

Quick Capture, Habits, Time Tracking, Challenges, Learning Paths, Knowledge Base, Journal, Weekly Planning, and Daily Shutdown Review are no longer primary links. These secondary tools now have Overview shortcuts; account settings remain in System Management. Their routes, tables, entities, shared logic, and historical records were retained. Account profile, appearance, notifications, and master administration are also reachable from System Management. Administration remains role-gated.

## Changes made

- Added `/system` as a settings and secondary-tools hub, with a Master Admin-only Administration link and preserved PWA install action.
- Rebuilt the shared sidebar around the exact 11 primary sections. Added responsive drawer state, close-on-link/overlay/Escape, focus return/trapping, and `aria-expanded`/`aria-hidden` handling.
- Upgraded the Overview header with task search, notification access, profile shortcut, and a quick-create menu.
- Replaced the dashboard completion ratio with a due-today denominator; added completed-today, active-goal, focus-time, and overdue summaries.
- Added real-record weekly task and focus SVG charts. Added rule-based insights derived from overdue tasks, priorities, and weekly completions.
- Added a visibility-aware activity repository query for member dashboards. Master Admin retains full activity visibility; members see their own activity and events linked to visible non-hidden tasks/goals/challenges.
- Calendar now combines task deadlines, goal target dates, recurring scheduled activities, and class routines in Month, Week, Day, and Agenda views. Added a Today shortcut.
- Changed Maven's Java target from 21 to 25 to match the existing Java 25 Docker build/runtime and updated docs.
- No Flyway migration or data deletion was needed. Existing route implementations and underlying feature data remain intact.

## Feature status

| Area | Status | Notes |
|---|---|---|
| Primary navigation/System Management | DONE | Exactly 11 primary links; secondary routes retained. MVC tests check member/admin visibility. |
| Dark and Light themes | PARTIAL | Existing token system uses charcoal/purple and neutral/lavender colors aligned to the supplied references. Exact browser visual comparison is not available. |
| Overview | PARTIAL | Real task, goal, focus, schedule, and activity summaries/charts render. Full requested analytics rail, daily productivity trend, planned-vs-completed time, and all insights remain incomplete. |
| 24-Hour Planner | PARTIAL | Existing timeline, recurrence, time controls, overlap handling and quick add retained. No new planner workflow was browser-tested in this continuation. |
| Calendar | PARTIAL | Month/week/day/agenda now includes activities and classes, plus tasks/goals. A MockMvc test renders a day with both an activity and a class. |
| Class Routine | PARTIAL | Existing CRUD, weekly view, time fields and conflict checks retained; no database/browser run. |
| Tasks and Goals | PARTIAL | Existing CRUD, visibility, history, and progress behavior retained; no broad workflow changes in this pass. |
| Focus Mode | PARTIAL | Existing persisted timestamp-based sessions and pause/resume retained; inactive-tab/refresh behavior not browser-tested here. |
| Analytics/Achievements/Reports | PARTIAL | Existing modules/routes retained. Full requested charts/report periods and export matrix were not implemented in this pass. |
| System Management | PARTIAL | Profile, appearance, notifications, extra tools and Admin links are grouped; full tabbed settings/statistics redesign remains. |
| Mobile responsiveness | PARTIAL | Shared drawer behavior and responsive navigation shell updated. All target widths and retained pages were not available for visual testing. |
| Database preservation | PARTIAL | No schema migration or destructive operation was performed. No connection to production/Neon was attempted, so deployed data/migrations were not runtime-verified. |

## Follow-up fixes (routine, focus, and Overview)

- Class routine uses native `type=time` controls bound to `LocalTime`, with explicit ISO time formatting and correct `HH:mm` edit values. Start/end are required; end must follow start. Field/global validation and scheduling conflicts render back into the form instead of losing submitted values.
- Existing `class_routines.owner_id` association is the authenticated account. Routine listings now show each routine in a separate My Routine / Partner’s Routine section, while service-level edits remain owner/admin-checked and deletes remain Master Admin-only under the existing data-deletion policy. Calendar and Overview label whose class is shown. The shared listing treats authenticated accounts in this TANDEM installation as workspace members; the schema has no separate workspace/team boundary.
- Focus has an explicit distraction-free toggle, fullscreen API with CSS fallback, exit button, timestamp-calculated timer, progress, pause/resume/reset/end controls, and completion notice. Browser permission/user activation is required to enter native fullscreen.
- Overview no longer loads or displays Today’s Habit. Productivity-tool links were moved to its compact tool section, with Quick Access links for all ten requested modules and five actions.
- Extended theme-token styling now covers routine cards, calendar class ownership, controls, quick links, focus mode, and control states in both themes. Browser screenshot verification remains unavailable.
- No Flyway migration was required: the existing entity already has non-null `owner_id`, `LocalTime` fields, and the matching routine table. No migration or user data was changed.

## Verification

- `mvn -o test`: **48 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** using Java 25. Includes five MVC time-binding examples (08:00–09:30, 10:00–11:30, 13:00–14:30, 15:30–17:00, 18:00–20:00) and an invalid-order validation case.
- `mvn -o package`: **BUILD SUCCESS**; executable JAR built.
- MockMvc rendered Overview with empty datasets, Calendar day view with a scheduled activity and class routine, and System Management for regular and master-admin roles.
- Static navigation test confirms exactly 11 primary links and verifies secondary tools are linked from the Overview. Dashboard rendering also checks Quick Access and absence of the removed habit heading.
- Browser inventory contains no browser or desktop-app session. No viewport screenshots or console checks were possible.
- `localhost:5432` has no PostgreSQL listener. Flyway execution, routine repository query initialization, Neon connection, persistence/reload/edit/delete CRUD, and deployment were not verified.
- Node.js is not installed, so separate JavaScript parser checks could not be run. Maven does not validate JavaScript.

## Safe existing Render deployment

This change makes no schema migration and performs no database command. Before deploying to the existing Render service, confirm its configured Neon URL still points to the intended production database and take/confirm a current Neon backup/branch. Push the code through the existing repository and let the existing Render service build/deploy; do not create a replacement database or edit `DATABASE_URL`. Keep `SPRING_PROFILES_ACTIVE=prod`, existing credential/remember-me secrets, and persistent upload storage unchanged. Check Render startup logs for Flyway/Hibernate validation and exercise routine create/edit/read with a test account. If startup validation fails, roll back the application deployment; do not reset the database. No deployment or production write was made here.

## Bugs found and corrected

- Dashboard due-task completion had an all-task denominator; it now reports completion against tasks due today.
- Dashboard recent activity previously queried a global list; member display now filters out events for hidden/private/deleted records.
- Calendar omitted planner activities and recurring classes; these now appear in the corresponding date cells.
- Class routine listings hid partner-owned classes for regular users; each member now sees both labeled schedules while edits remain owner-authorized. Spring time binding and invalid end-time feedback are covered by MVC tests.
- Overview had an unwanted habit panel and no central module shortcut/tool group; the panel was removed and the dashboard links were added.
- Focus previously occupied the ordinary application shell; active sessions now support a full-screen distraction-free layout and a user-initiated native fullscreen mode.
- Java compiler target disagreed with the existing Docker Java 25 runtime; Maven/docs now target Java 25.

## Run and deploy

For a local run, create a disposable PostgreSQL database, set `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, admin email/password, `SPRING_PROFILES_ACTIVE=dev`, and the dev-only remember-me key as shown in [README.md](README.md), then run `mvn spring-boot:run` and open `http://localhost:8080`.

For the existing Render deployment, follow [DEPLOYMENT.md](DEPLOYMENT.md): configure the listed environment secrets, production profile, PostgreSQL JDBC URL, HTTPS, and durable `UPLOAD_DIR`; deploy the existing Dockerfile. No deployment was performed or claimed in this work.

## Remaining work

This is not the final acceptance-complete redesign. It still needs PostgreSQL-backed full-page tests for both roles, real production-like migration/query validation, end-to-end workflows, full responsive browser screenshots at the requested widths, JavaScript/browser console checks, comprehensive chart/report modules, and a page-by-page visual redesign and theme audit.
- Final package rerun included the added static coverage for all ten Quick Access modules and five Overview quick actions: **48 tests passed**, then executable JAR packaging succeeded.

## Screenshot follow-up (2026-11-25)

- The supplied routine screenshot showed the custom hour/minute selector from `time-picker.js`, which hid the actual `input[type=time]`. Routine create and edit controls now carry `data-native-time`, leaving the browser's native picker visible and selectable; saved values remain `HH:mm` and continue binding to `LocalTime`.
- Productivity Tools now occupies a full-width Overview row with consistent five/three/two-column card grids at desktop/tablet/mobile breakpoints.
- The test suite checks the native controls remain in the rendered routine page. Final `mvn -o package`: **48 tests pass**, executable JAR packaging succeeds.
- The earlier added `/js/routine.js` reference was removed because no such script exists; the routine page no longer requests it.

## Routine save error follow-up

- Added an explicit persistence flush and a controller path for database exceptions, preserving form fields and logging the actual server-side exception instead of rendering only the generic request error. Conflict ID comparison is null-safe.
- Tests now cover service create with exact times and the routine page response when persistence is rejected. Final test/package check: **52 tests pass; package succeeds**.
- No PostgreSQL instance was available to reproduce the user’s exact storage failure, so the underlying database cause remains unverified. Check the application log if the new actionable error appears.

## Routine and phone experience follow-up

- The routine board now groups classes by weekday within My Routine and Partner’s Routine; multiple classes on a day appear together under one heading.
- Tightened phone viewport and safe-area behavior, added narrow-screen routine styling, and updated PWA install metadata/instructions for Android and iPhone home-screen installation.
- `mvn -o package` passed all 52 tests. No browser/device screenshots were available, so handset behavior remains to be visually confirmed.

## Shared routine visibility follow-up

- Restored separate My Routine and partner sections; the partner section uses the other active account’s display name. Classes remain grouped under weekday headings in both sections.
- Conflict messages identify the matching saved class and its time. Full `mvn -o package` passed all 52 tests; live database contents remain unverified because PostgreSQL is not available in this environment.


## Routine calendar and referral feature controls (2026-11-25)

- Added a Monday–Sunday calendar that collects both members’ classes by day in start-time order. It shows each class’s time, subject, room, color, and owner. Detailed My Routine and partner-by-name weekday lists remain below it.
- Invitation codes now carry the feature IDs selected by Master Admin. Registration copies those permissions to the account. Administration can later enable or remove modules for each regular account, and authenticated direct requests to restricted module routes are rejected server-side. Task attachments have a separate grant. Master Admin is exempt.
- Added an additive V11 migration with default `ALL` for existing users and invitations, preserving existing access/data. Updated `.gitignore` to include migration SQL files in Git.
