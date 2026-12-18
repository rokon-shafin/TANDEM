# Master implementation changelog

## 2026-12-18 — recovery baseline and Phase 0

- Added root `.gitignore` for Maven/Gradle/Android generated output, logs, uploads, local SDK configuration, and secrets/signing files.
- Initialized local-only Git; baseline commit `be135de`; no remote.
- Restored `AuditAttribution` as a nullable JPA embeddable with `created_by`/`updated_by` associations, preserving unknown historical attribution as null; added `AuditAttributionTest`.
- Added missing DashboardRenderingTest visibility-service mock and updated its stale text assertions to the actual dashboard.
- Added feature-gated dashboard links to secondary modules and admin-gated system management; added planner/class/focus actions.
- Updated the test baseline and master progress reports with fresh evidence.
- Verification: `mvn test` passes 59 tests; targeted dashboard/navigation run passes 4 tests. Android verification remains blocked on SDK location.
# 2026-12-18 — Security/data-leak milestone (in progress)

- Added eligibility-filtered workspace event notifications for TASKS, GOALS and CHALLENGES using `MemberDataVisibilityService.mayView`, including hidden task status changes.
- Hardened registration against invitation/email enumeration and concurrent duplicate-email races; added bounded pair/email/IP registration throttling.
- Replaced account-wide login lockout with bounded 15-minute account/IP pair and higher IP-level limits.
- Enforced BCrypt-compatible 12–72 UTF-8-byte password bounds for registration, password changes and administrator/demo bootstrap flows.
- Password changes revoke persistent remember-me tokens and expire all other registered sessions after the password transaction commits; added daily cleanup for persistent login rows older than 30 days.
- Added deterministic tests for the above. Focused suite: 15/15; full Maven suite: 72/72.
- Remaining risks: throttle memory is per-process; production forwarding relies on a trusted proxy stripping client-supplied forwarding headers; broader authorization, headers/CSP, and upload validation are still in progress.

## 2026-12-18 — Module write-boundary hardening

- Changed goal progress and milestone writes to require the goal owner or Master Admin; a shared/readable goal no longer grants write access.
- Applied `MemberDataVisibilityService.mayView` to challenge participation/progress and TASKS links created through focus sessions, time tracking, weekly plans and knowledge items.
- Validated linked goals and learning paths in knowledge/learning-path creation against the viewer's actual owner and module visibility.
- Moved weekly-plan task authorization before creating a plan row, so denied task links do not create a plan as a side effect.
- Added regression tests for shared-goal writes, explicit CHALLENGES denial, and TASKS denials through focus, time and knowledge paths.
- Verification: focused visibility suite 7/7 and full `mvn test` 76/76 pass.

## 2026-12-18 — CSP and attachment integrity

- Added a same-origin CSP, strict referrer policy and restrictive Permissions Policy; removed the templates' inline script and three inline event handlers. `style-src-attr 'unsafe-inline'` remains for server-rendered dynamic progress/chart values.
- Attachment validation now checks PDF header/EOF markers, the full PNG signature, JPEG start/end markers and bounded DOCX ZIP content with safe XML parsing, package content type and root relationship checks.
- Attachment MIME types are selected by server-side validation rather than trusted from `MultipartFile.getContentType()`.
- Uploaded files are deleted on database rollback; files from committed soft deletes are removed after commit. Cleanup failures are logged for operational follow-up.
- Verification: focused CSP/attachment suite 11/11; full `mvn test` 84/84 pass. No browser CSP run or real upload-service/database integration was available.
- Follow-up: removed the invitation code from revocation audit values; `InvitationAuditMaskingTest` passes 1/1. Full `mvn test` passes 85/85.

## 2026-12-18 — Focus session integrity

- Made focus finish time accounting idempotent and serialized completion with a pessimistic row lock; linked task time is added only for FOCUS/STOPWATCH sessions.
- Rejected new task links on SHORT_BREAK/LONG_BREAK and prevented legacy break links from adding task time.
- Capped FOCUS/break elapsed seconds to planned time and STOPWATCH elapsed time to 12 hours.
- Serialized per-user focus starts through a user-row lock to prevent overlapping start requests.
- Added `FocusSessionRecoveryService`, which checks at most 100 stale sessions per minute, locks them, completes at the clock time and applies capped task accounting once.
- Verification: focused suite 10/10 and full `mvn test` 91/91 pass. PostgreSQL lock/query behavior has not been integration-tested; database service is unavailable.

## 2026-12-18 — Task priority ordering

- Replaced lexicographic enum sorting with a fixed JPQL CASE rank: LOW, MEDIUM, HIGH, CRITICAL.
- Added explicit “Critical first” and “Low first” choices and a stable ascending task ID tie-breaker for page boundaries; title/deadline sorts also use ID as a secondary key.
- Sort keys remain allow-listed in the controller. The rank expression uses a fixed `JpaSort.unsafe` expression and no request-provided SQL/JPQL fragment.
- Verification: `TaskPrioritySortTest` 2/2 and full Maven suite 93/93. The generated database ORDER BY has not been exercised against PostgreSQL because isolated DB infrastructure is unavailable.

## 2026-12-18 — Visibility-aware listing and complete activity export

- Moved Focus and Time Tracking recent-history visibility predicates into repository queries before the 50-row page limit, with stable ID tie-break ordering.
- Moved Habit and Learning Path list visibility predicates into repository queries, preserving owner/Master Admin access and explicit per-module grants.
- Changed activity CSV generation from an arbitrary first-2,000-row cap to stable 500-row pages through the full result set.
- Added four service tests verifying the visibility-aware repository calls, page size, and removal of capped pre-filter query paths.
- Verification: full `mvn test` passes 97/97 (2026-12-18); `git diff --check` clean. JPQL execution and pagination remain unverified against PostgreSQL due the unavailable isolated database.
- Follow-up review changed activity export visibility to deny null and unrecognized record types for non-admins. Two tests cover unknown/unlinked types and known records. Latest full `mvn test` passes 99/99 (2026-12-18).

## 2026-12-18 — Account timezone behavior

- Achievement streak days and challenge participation/progress date checks now use each account's timezone; added a deterministic `America/New_York` daylight-saving boundary test.
- Removed the hardcoded `Asia/Dhaka` overload for task overdue checks; dashboard and analytics callers already supply the account/viewer zone.
- Added profile timezone selection using `ZoneId`-validated IANA IDs. Registration, master-admin bootstrap, and demo accounts use the configured `app.time-zone` default, with Asia/Dhaka fallback.
- Verification: focused timezone/profile tests pass; latest full `mvn test` passes 101/101 (2026-12-18). No database schema changed.

## 2026-12-18 — Notification history operations

- Added stable 50-row notification history pages and page navigation.
- Replaced the “mark all read” loop over the first 100 records with one user-scoped bulk update.
- Injected a system `Clock` into scheduled notification processing and replaced direct wall-clock calls so reminder logic can be tested deterministically.
- Scoped deadline-reminder task and goal queries to each user to avoid repeatedly loading all users' due records.
- Added tests for page size/order delegation, bulk-update delegation, and deadline reminder date calculation for a New York account across the 2026 daylight-saving transition.
- Verification: latest full `mvn test` passes 104/104 (2026-12-18); no schema or migration changes. The JPQL bulk update still requires PostgreSQL integration verification.

## 2026-12-18 — Responsive overview and calendar

- Increased phone overview text sizes and placed the progress summary in the page layout.
- Added compact calendar item counts, accessible date labels, and a selected view indicator.
- Updated `app.css`, `calendar.html`, and `CalendarRenderingTest`. The focused calendar rendering suite passes 2/2. Browser and assistive technology checks remain open.

## 2026-12-18 — Paused goal progress

- Preserve the paused status when recording progress, including at 100%. Validate the progress range in the service and award completion only when the goal becomes completed.
- `GoalProgressStatusTest` passes 2/2. Manual and milestone progress modes remain pending schema reconciliation.

## 2026-12-18 — Report task totals

- Show cancelled tasks and the total task count included in an unfiltered CSV alongside the non-cancelled count.
- Display the account timezone used for report date filters. `ReportSummaryTest` passes 1/1.

## 2026-12-18 — Goal form validation

- Redirect invalid goal submissions with the form and binding errors in flash attributes. Preserve those attributes when rendering the goal page.
- Show target date and global validation errors in the form. `GoalFormRedirectTest` passes 1/1 after correcting a test fixture constructor.

## 2026-12-18 — Reminder calendar boundaries

- Include next-day activity occurrences when computing reminders before midnight. Skip weekly habit reminders after the weekly target is met.
- `ReminderCalendarTest` passes 2/2. Durable catch-up and multi-instance coordination remain open.

## 2026-12-18 — Report printing

- Add print and save-as-PDF controls to analytics and reports. Format printed pages and include created/completed counts for trend buckets.
- Report summary tests pass 1/1 and JavaScript syntax checks pass. Print preview requires browser verification.

## 2026-12-18 — Analytics date ranges

- Show a helpful fallback for invalid custom ranges and retain entered dates. Match chart labels to the bucket size.
- `AnalyticsRangeTest` passes 2/2.

## 2026-12-18 — Analytics focus query bounds

- Fetch completed focus sessions within the selected range using the existing repository method. The focused range test verifies the date boundaries. Database execution remains unverified.

## 2026-12-18 — Disposable migration verification

- Add a local PostgreSQL migration and Hibernate validation probe. Clean and synthetic V12→V20 paths pass on PostgreSQL 16.4. Existing deployment compatibility remains unverified.

## 2026-12-18 — Study Notebook domain

- Add immutable notebook, dated page and topic records with completion history, ordering, archive, planner summaries and local revision checks.
- Persistence and user-facing integration remain unimplemented. Revision checks must also be enforced atomically in storage.

## 2026-12-18 — Study Notebook persistence and presentation

- Add V21 tables and repositories, with internal operations for dated pages, topics, history, ordering, archival and revision checks.
- Add web templates and a conditional planner fragment slot. Add Android presentation models and Compose screens with host callbacks.
- Verify PostgreSQL lifecycle and migration paths, web template rendering and the standalone Kotlin state mapper. Web/API routing and Android host integration remain pending.

## 2026-12-18 — Study payload contract

- Add validated command shapes and explicit response mapping for notebook, page, history and planner data. Android presentation now recognizes archived pages. No HTTP routes were registered.

## 2026-12-18 — Study lifecycle and presentation states

- Add notebook and page restoration, preserving completion history and revision checks. Show remaining topics in web and Android presentations.
- Add Android loading, empty, failure and retained-content states. Routes and transport remain unconnected.

## 2026-12-18 — Planner and notebook index

- Connect the existing Planner host to dated notebook cards and add notebook index/create presentation.
- Prepare Android planner rendering and payload mapping. Android data loading and identifier-based web operations remain pending.

## 2026-12-18 — Read-only notebook details

- Show dated pages, topics and completion history in the notebook index. Link Planner cards to page anchors.
- Share progress calculations and batch presentation reads. Verify lifecycle timestamps and date selection on disposable PostgreSQL.

## 2026-12-18 — Reminder reliability

- Add bounded reminder catch-up and atomic PostgreSQL deduplication.
- Improve Android study history validation, progress labels and error navigation. Record the remaining Notebook integration handoff.

## Durable reminder recovery

Added V22 reminder watermarks, transactional bounded catch-up and a scheduler that isolates failed jobs. Added focused and disposable PostgreSQL rollback/concurrency coverage.

## Analytics date input

Malformed custom dates now show a fallback message and retain valid input instead of failing request binding. Preset ranges ignore unused date fields.

## Goal presentation batching

Goal milestones and recent progress history now load in batches. History retains a maximum of 50 entries per goal with an ID tie-breaker.

## Android Planner projection

Timeline lanes now use a sweep with reusable lanes. Month and agenda views index activities by date and routines by weekday before projecting blocks.

## Task time accounting

V23 preserves sub-minute task time across focus and timer sessions. Credits use an atomic database update, and timer starts and stops use database locks.

## Goal progress modes

V24 preserves existing goals as manual and adds milestone-based progress. Milestone changes recalculate progress under a goal lock and record changes in history. The goal form offers both modes.

## Calendar navigation

Month selection now anchors subsequent day and week navigation to the selected month. Invalid date parameters fall back with a visible notice.

## Planner timing

Past unfinished activities now show overdue status, including all-day activities. Timed activities become overdue at their end time. Planner occurrence loading is limited to the displayed activities.

## Planner suggestions

Suggestion slots now use bounded time windows without midnight wraparound and preserve the five-minute gap after overlapping activities.

## Build context and verification

Added a narrow Docker build context and a PostgreSQL Planner projection probe.

## Web Planner timeline

Timeline layout now runs for every selected date. Overview initialization tolerates the absent timeline, and last-hour quick add uses a valid end time.

## Business CI workflow

Added a GitHub Actions workflow for selected business tests, disposable PostgreSQL probes and backend packaging.

## Focus session recovery

Elapsed focus and break sessions now finish even when the browser is closed. Recovery locks due sessions in batches, while pause, resume and reset serialize with completion. V25 indexes unfinished sessions.

## Task priority paging

Priority sorting now uses a function-wrapped rank expression that Spring Data can append to the query. A PostgreSQL probe covers both directions and stable paging.

## Planner form errors

Activity creation now returns the submitted form with a visible business validation message when scheduling rejects a conflict.

## Planner edit errors

Inline rescheduling now retains submitted values and displays validation conflicts on the original day.
