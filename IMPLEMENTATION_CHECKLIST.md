# TANDEM implementation checklist

Reviewed against the current source tree on 2026-11-23. `DONE` means implemented in code; it does not imply every database/browser flow was exercised. `PARTIAL` indicates missing requested depth or verification.

## Modules

- [PARTIAL] Authentication: invitation registration, BCrypt, saved-request login, disabled-account messaging, persistent remember-me and in-memory login throttling. Password reset delivery and full HTTP lockout testing remain absent.
- [PARTIAL] Administration: invitations, account activation, audit history, task cleanup/restore, and admin-only service checks. Some record lifecycle screens and direct URL role tests remain incomplete.
- [PARTIAL] Dashboard: database-backed priorities, goals, habits, counters and recent activity. The feed is limited to eight rows; hidden-record visibility integration tests are absent.
- [PARTIAL] Tasks: create/detail/status/visibility/history/attachments/admin correction, server-side pagination, search and filters. Database query execution and priority sort semantics need integration verification.
- [PARTIAL] Goals: progress, milestones, history, shared/private visibility, and cleanup/recovery paths. Broader linked-task flows and integration tests remain.
- [PARTIAL] Calendar and weekly planning: task/goal date views and navigation. Full date-boundary integration checks remain.
- [PARTIAL] 24-Hour Planner: overview/timeline, recurrence, conflicts, suggestions, 30-minute grid, event lanes and quick add exist in source. This pass intentionally did not change its behavior; browser interaction remains unverified.
- [PARTIAL] Class routine: weekly subject/room/instructor schedule, owner/admin review, validation, overlap checking and reusable time controls. Browser interaction remains unverified.
- [PARTIAL] Habits: schedules, entries, streaks and reminders. Full database/browser coverage remains.
- [PARTIAL] Focus and Pomodoro: persisted sessions with pause/resume/reset and elapsed-time behavior. Cross-tab/browser timing remains unverified.
- [PARTIAL] Time tracking: persisted entries and long-duration handling. This pass intentionally did not change its behavior; browser and concurrency checks remain.
- [PARTIAL] Learning paths and knowledge base: topic tracking, practice and notes exist. Search and permission flows need integration coverage.
- [PARTIAL] Journal: date-based private/shared entries and admin cleanup exist. Browser privacy verification remains.
- [PARTIAL] Challenges: join/progress, visibility and leaderboards exist. Edge-case database tests remain.
- [PARTIAL] Analytics and achievements: repository-backed metrics and award logic exist. Scoring coverage and concurrent award idempotency remain partial.
- [PARTIAL] Notifications: in-app inbox and scheduled reminders; bounded ID-cursor browser polling with cross-tab coordination. Web Push while closed is not implemented.
- [PARTIAL] Attachments: validated filesystem uploads and access checks; downloads now stream from disk. External storage and live HTTP download tests remain.
- [PARTIAL] Reports: CSV exports and print view. Excel and full backup export are absent.
- [PARTIAL] Themes and responsive UI: Light, Dark, Gradient and System tokens, preferences, early theme setup, navigation refinements and responsive rules exist. Legacy fixed colors and browser verification remain.

## UI continuation changes

- [PARTIAL] Stylesheet architecture: one stylesheet is linked and the external Google Fonts import was removed; legacy hard-coded color rules and aliases remain in that stylesheet.
- [PARTIAL] Inline JavaScript: page scripts and listed event attributes were moved to local JS, but dynamic `th:style` output remains and Node syntax checking is unavailable.
- [PARTIAL] Light/Dark palette core tokens now follow the lavender/charcoal brief. Gradient/System and existing palette variations remain. No browser theme comparison was possible.

## Latest checks

- [DONE] `mvn -Dmaven.repo.local=/tmp/tandem-m2 test`: 34 tests, 0 failures/errors/skips, Java 21 bytecode target.
- [DONE] `mvn -Dmaven.repo.local=/tmp/tandem-m2 package`: successful executable JAR packaging.
- [PARTIAL] Browser access was unavailable; requested screenshots and Admin/member interaction checks could not be performed.
- [PARTIAL] PostgreSQL was not started; Flyway migrations and repository queries were not run against a database.
- [PARTIAL] Browser JavaScript syntax could not be checked because Node.js is not installed.

## Known remaining gaps

Full-page rendering tests for both roles, validation/confirmation comprehensive coverage, activity-feed privacy tests, CSP after externalizing inline scripts, complete theme token migration, standardized breakpoints, account lookup reuse, due-only reminder queries, broad N+1 review, live PostgreSQL migration verification, Flyway update to PostgreSQL 18-certified support, offline asset caching, and exhaustive accessibility/contrast checks remain incomplete. V1–V10 remain unchanged.
