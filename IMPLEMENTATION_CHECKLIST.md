# Implementation checklist

Status means repository evidence as inspected on 2026-12-18; it does not imply production verification.

| Requirement area | Status | Evidence / gap |
|---|---|---|
| Phase 0 cleanup | Partial / uncommitted | Historical reports are staged under `docs/archive/`; link edits and cleanup records exist. Circuit files are deleted. Cleanup log is incomplete/possibly inaccurate because generated files and individual deletions were not recorded by exact path. `.vscode/` remains uncertain. No Phase 0 commit. |
| 1.1 notification visibility | Partial | `workspaceEvent` now calls visibility service and selected callers pass module/legacy flag. Audit all call sites and notification tests; collaborator wiring caused dashboard test context changes. |
| 1.2 cross-member write access | Partial | Goal writes owner/admin only; Knowledge, learning goal link, weekly allocation and focus/time task checks use visibility in current edits. Other target services and tests remain unchecked. |
| 1.3 registration | Partial | Generic email/code error and duplicate race catch exist; registration limiter exists and is invoked. Needs clock-injected tests, validation/race verification and review for transaction semantics. |
| 1.4 login throttling | Partial | Pair-based throttle, higher IP threshold and bounded LRU-like map in uncommitted edit. Existing test was replaced; proxy configuration and forwarded-header profile policy remain absent. |
| 1.5 password/session | Partial | UTF-8 72-byte checks added in registration/change/bootstrap. Session invalidation not implemented; remember-me cleanup scheduler added but unverified and has no named test. |
| 1.6 headers/audit/files | Partial / risky | CSP header added but templates contain inline scripts and dynamic inline styles; strict CSP will break them. Invitation code masking and file type detection/ZIP checks added. File rollback cleanup and full upload/download tests are missing. |
| 2.1 focus/time | Partial | Current edits cap timer elapsed, reject task-linked breaks and guard task time addition on first finish. No durable test evidence or scheduled stale-session cleanup. |
| 2.2 priority/page stability | Missing | No numeric priority sort or stable secondary sort verified. |
| 2.3 list filtering before caps | Missing / partial baseline | Several services still fetch top 500 then filter in Java. Habit/LearningPath lists load broad datasets. CSV query/pagination and unknown-type default need audit/fix. |
| 2.4 timezone | Missing | Hard-coded `Asia/Dhaka` remains in services/model defaults; profile timezone UI not established. |
| 2.5 goals | Missing | Progress can overwrite PAUSED; no progressMode migration/model. |
| 2.6 notifications/reminders | Missing | read-all/pagination, watermark scheduling, multi-instance lock, weekly habit target and set-based reminder work remain. |
| 2.7 understandable errors | Partial baseline | `UserFacingException` exists; handlers and service throw coverage, PRG behavior and JSON error contracts need work. |
| 2.8 validation | Missing / partial | Some constraints exist without demonstrated `@Validated` coverage; byte/column service validation not comprehensive. |
| 2.9 redirects/report counts | Missing | returnTo and CSV/page count parity not established. |
| Phase 3 performance | Missing | No complete query/index/template audit or render coverage. |
| Phase 4 Docker/actuator/CI/docs hygiene | Partial baseline | Docker/docs exist; exact health/CI/security deployment requirements need verification. |
| Phase 5 mobile API | Missing | API docs contain no demonstrated v1 coverage for all listed modules/study. |
| Phase 6 enhancements | Partial baseline | Existing productivity modules are present; prompt-specific feature additions and evidence are not complete. |
| Phase 7 Study Notebook | Missing | No STUDY entities/migration/routes/templates/planner sync/dashboard/reminders/search/mobile endpoints found in inventory. |
| Phase 8 design system/animation | Partial baseline / largely missing | `DESIGN_SYSTEM.md`, CSS and JS exist, but shared tokens/component migration, transitions, reduced motion, browser tests and Lighthouse evidence are absent. |
| Android focus alarms | Substantial implementation; runtime verification missing | AlarmManager exact/inexact handling, bounded verification retries, foreground audio service, fallback notification, reboot/exact-permission restoration and channel creation are present. Battery optimization guidance/flow was not found in inspected manifest/notification files. |
