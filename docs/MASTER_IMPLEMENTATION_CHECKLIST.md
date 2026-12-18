# Master implementation checklist

Statuses: NOT STARTED, IN PROGRESS, COMPLETED, BLOCKED, DEFERRED. COMPLETED requires implementation plus acceptance evidence.

| Requirement ID | Description | Status | Files changed | Dependencies | Verification / risks |
|---|---|---|---|---|---|
| P0-01 | Verify workspace, required documents, generated files, secret candidates | COMPLETED | `.gitignore` | None | Correct path and project markers; generated/log/local secret paths excluded; no hardcoded credential was identified in inspected candidates. |
| P0-02 | Establish local baseline, no remote | COMPLETED | `.gitignore`, local `.git/` | P0-01 | Root commit `be135de`; 353 files, no remote. Workspace's prior history remains unknown. |
| P0-03 | Recover missing `AuditAttribution` type | COMPLETED (type/build scope) | `src/main/java/com/tandem/model/AuditAttribution.java`, model test | V20 columns and entity accessors | Nullable embedded associations match column names; `AuditAttributionTest`; full build passes. Service actor assignment remains to audit in Phase 2. |
| P0-04 | Backend source/test compilation baseline | COMPLETED | See P0-03 and dashboard tests | P0-03 | `mvn test`: 59/59 pass. |
| P0-05 | Android build environment | BLOCKED | None | Android SDK | `testDebugUnitTest` reports SDK path missing; no speculative path/config added. |
| P1-01 | Reconcile migration history and clean/upgrade behavior | BLOCKED | None | Owner-provided lineage/checksums; disposable PostgreSQL | No production DB access; no migrations changed/run. |
| P2-01 | Notification visibility, registration/login throttling, passwords, sessions, module write boundaries, secret masking, CSP and attachment validation | IN PROGRESS | `SecurityConfig`, authentication/account services, module services, `AttachmentService`, admin cleanup, template scripts and focused tests | No migration for this batch | Focused suites 15/15, 7/7, 11/11 and invitation audit masking 1/1; full `mvn test` 85/85 passes. Remaining: trusted proxy operation, browser CSP review, full authorization audit and shared throttling for multiple instances. |
| P3-01 | Focus/time integrity, ordering, query visibility, timezone, notifications/errors | IN PROGRESS | Focus/time/habit/learning repositories and services, report visibility and CSV paging, account timezone profile/config and date logic, notification page/read-all operations and injectable clock, focused tests | Isolated PostgreSQL still required for database query/sort/row-lock integration evidence | Focused focus suite 10/10, sort suite 2/2, visibility-query service suite 4/4, activity visibility suite 2/2, timezone/profile suite 6/6, notification operations suite 5/5; full `mvn test` 104/104 passes. User-selected zone is validated; streak/challenge boundaries and reminder day calculations use account zone; notifications page stably, read-all is set-based, and deadline queries are scoped per owner. Reminder catch-up/locking/watermarks, goal modes, friendly errors and PostgreSQL execution remain open. |
| P4-01 | Backend query/performance/template improvements | NOT STARTED | — | Baseline, representative isolated data | No measured performance claims. |
| P5-01 | Android API contract/auth server | BLOCKED | — | Product contract, migration gate, API security design | No production API or token behavior assumed. |
| P6-01 | Android integration and alarm/device verification | BLOCKED | — | P5 and SDK/device availability | Emulator/device proof required. |
| P7-01 | Remaining core product features | NOT STARTED | — | Phases 2–6 as applicable | No feature removal. |
| P8-01 | Study Notebook integrated feature | NOT STARTED | — | Approved spec, P1/P5/P6 | Design exists; implementation requires models/API/planner sync decisions. |
| P9-01 | UI system and gradual page migration | IN PROGRESS | Overview responsive styles, calendar template and styles, `CalendarRenderingTest` | Core behavior stability | Calendar rendering passes 2/2. Compact month cells include counts and accessible date labels. Visual and assistive technology checks remain outstanding. |
| P10-01 | Docker, Actuator, CI, repository quality | NOT STARTED | — | Stable test/build setup | No automatic deployment/push. |
| P11-01 | Final system/release verification | BLOCKED | — | All previous phases | No production/deployment/physical device authorization/evidence. |
