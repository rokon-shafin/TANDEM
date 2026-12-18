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
