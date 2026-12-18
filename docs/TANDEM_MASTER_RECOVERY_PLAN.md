# TANDEM master recovery plan

**Status:** Proposed execution order based on the 2026-12-18 static audit and fresh test baseline. This plan is not an implementation authorization. Do not touch production data or deploy as part of these phases.

## Phase 1 — Workspace and source provenance

- **Objectives:** establish authoritative source tree, branch/commit, expected files/artifacts, and whether prior partial implementations are mixed.
- **Dependencies:** workspace owner identifies approved repository metadata/source lineage. Current workspace has no `.git`; branch/tracked/untracked state cannot be determined.
- **Likely files:** source tree and docs only for inspection; later source updates only after separate authorization.
- **Tasks:** recover Git metadata via approved source provenance; compare code to project-owned build artifact/history; identify intended `AuditAttribution` contract and V20 lineage.
- **Security/data:** never infer history or copy from a different checkout without authorization.
- **Tests:** source inventory, clean compile once blocker is reconciled.
- **Manual:** owner verifies repository identity and release provenance.
- **Acceptance:** commit/source provenance recorded; mixed partial work classified.
- **Risks/rollback:** metadata ambiguity; no file mutation until baseline approved. Can run independently of product design.

## Phase 2 — Database lineage recovery

- **Objectives:** establish actual target migration state and safe upgrade path.
- **Dependencies:** Phase 1 and database-owner evidence.
- **Likely files:** migration resources, entity mappings, datasource/Flyway config; no production change before explicit approval.
- **Tasks:** obtain redacted Flyway history/checksums and backup restore evidence; reconcile V1–V12/V13–V20/V16 collision on a disposable DB; specify forward-only repair if needed; decide attribution semantics without historical backfill guesses.
- **Security/data:** no production connection/migration in planning; preserve unknown historical actors.
- **Tests:** clean install, verified upgrade lineages, constraints, Hibernate validation, row invariants on disposable PostgreSQL.
- **Manual:** DBA/source owner reviews diffs and restore.
- **Acceptance:** checksum/source lineage and tested recovery plan approved.
- **Risks/rollback:** schema/data loss; backup and tested restore required. Depends on Phase 1.

## Phase 3 — Backend API architecture

- **Objectives:** define versioned REST DTO/status/error/pagination/time contracts and route all Android capabilities.
- **Dependencies:** Phase 1; Phase 2 for migrations that API data model requires.
- **Likely files:** new REST controllers/DTOs, services, validation, OpenAPI config, tests; preserve existing MVC adapters.
- **Tasks:** contract-first endpoints for 74 client declarations; call service layer; define owner ID policy, timestamps/timezones, cursors/tombstones/versions, idempotency and status codes.
- **Security:** no entity exposure; enforce resource owner/action checks on every operation.
- **DB:** only migrations justified by approved domain/API needs.
- **Tests:** OpenAPI parity, JSON/error contract, service/controller tests, isolated integration suite.
- **Manual:** review representative requests against staging with synthetic data.
- **Acceptance:** no declared client endpoint lacks a documented server contract; all contract tests pass.
- **Risks/rollback:** broad contract changes; version endpoints and retain web routes. Depends on 1 and relevant 2; API design can proceed in parallel with final DB evidence, implementation cannot.

## Phase 4 — Authentication and authorization

- **Objectives:** implement Android bearer access/refresh lifecycle without weakening web session/CSRF security.
- **Dependencies:** Phase 3 contract and token/revocation data design; Phase 2 if persistent schema required.
- **Likely files:** ordered Spring `SecurityFilterChain`s, token services/entities/repositories, auth controllers, Android `ApiClient`/`AuthenticationFlow`/`TokenVault` only if contract changes.
- **Security:** token rotation/replay/revocation, device session revoke, rate limits, JSON 401/403, account status, CSRF scope, secret management.
- **Tests:** web session regression, API bearer auth, expiry/refresh/replay, inactive account, logout/revocation, cross-owner authorization.
- **Manual:** security review and staging session tests.
- **Acceptance:** web form login remains intact; Android flow works with least privilege.
- **Risks/rollback:** lockout/token compromise; staged rollout and revocation plan. Depends on 2/3.

## Phase 5 — Data integrity and synchronization

- **Objectives:** prevent lost updates, duplicate writes and unsafe offline replay.
- **Dependencies:** Phases 2–4 and agreed API versions.
- **Likely files:** selected entities/services/repositories/migrations, Android `CacheDatabase.kt`, `WorkspaceRepository.kt`, API DTOs.
- **Tasks:** row versioning, idempotency store, transactional owner validation, tombstone/version sync, conflict UI/policy, account-isolated cache and durable outbox if offline writes are supported; standardize deletion and attachment cleanup.
- **Tests:** concurrent timer starts/edits, retries, owner isolation, deletion/restore, crash/rollback, sync conflicts.
- **Manual:** offline/reconnect and multi-device synthetic account tests.
- **Acceptance:** no silently lost/duplicated writes under defined retry/concurrency scenarios.
- **Risks/rollback:** data migration/duplicate replay; feature flags and reversible rollout. Depends on 2–4.

## Phase 6 — Android API integration

- **Objectives:** connect Android screens to the supported API and stabilize loading/error/cache behavior.
- **Dependencies:** Phases 3–5; backend staging endpoint and valid SDK.
- **Likely files:** `TandemApi.kt`, `ApiModels.kt`, `ApiClient.kt`, `WorkspaceRepository.kt`, `AppViewModel.kt`, screens, Gradle environment config.
- **Tasks:** map every feature to endpoint; model errors; remove ambiguous same-Render debug/release default; provide explicit local/staging/prod variants; decide cache fallback.
- **Tests:** JVM contract/auth tests, emulator smoke flows, account switching and cache clearing.
- **Manual:** accessibility/connectivity and endpoint smoke on staging synthetic data.
- **Acceptance:** feature screens work against server with accurate empty/loading/error states and account isolation.
- **Risks/rollback:** incompatible contracts; staged endpoint rollout and client version gating. Depends on 3–5.

## Phase 7 — Android alarm and notification reliability

- **Objectives:** verify focus alarm lifecycle and separate server reminder delivery.
- **Dependencies:** Phase 6 API auth/session verification; SDK/device lab.
- **Likely files:** focus alarm scheduler/receiver/service, WorkManager/Firebase handlers, settings permission UI, backend notification API only if contract gap remains.
- **Tasks:** verify session create/schedule/cancel/reboot/account switch/logout/dedupe; decide unused worker ownership; test exact/inexact, notification permission, FGS constraints, network retries, sound and dismissal.
- **Security:** protect explicit intents/receiver scope and avoid notifying wrong account.
- **Tests:** emulator across min/target OS plus physical devices and OEM battery modes.
- **Manual:** reboot, force-stop distinction, doze, permission revoke, DND/silent, timezone/clock changes.
- **Acceptance:** documented supported-device behavior and graceful fallback; no false assurance of exact delivery when permission is denied.
- **Risks/rollback:** alarm regressions; keep old scheduling behind staged rollout. Depends on 6; test design can start independently.

## Phase 8 — Remaining core feature completion

- **Objectives:** verify Today, Tasks, Planner, Calendar, Focus, More, account management, notifications, and settings against approved specs.
- **Dependencies:** Phases 3–7 for end-to-end behavior.
- **Likely files:** relevant controllers/services/repos/ViewModels/screens.
- **Tasks:** produce per-feature acceptance matrix; close documented gaps without duplicating existing concepts; review permission revocation and historical retention.
- **Tests:** feature service/API/UI tests and end-to-end synthetic-user flows.
- **Manual:** role and owner scenarios on web/mobile.
- **Acceptance:** each feature has behavior, auth, error, and navigation acceptance evidence.
- **Risks/rollback:** broad scope; ship feature-sized increments. Depends on API and sync foundation.

## Phase 9 — Study Notebook integration

- **Objectives:** implement separate dated study lists/items integrated with Planner progress while preserving history.
- **Dependencies:** Phases 2–6 (API, auth, data integrity, date/owner contracts).
- **Likely files:** new study domain/migration/repositories/services/controllers/DTOs, Android API/cache/ViewModel/screens, Planner surface.
- **Tasks:** follow `STUDY_NOTEBOOK_DESIGN.md`; decide template seeding, historical edit/archive and reopening policy before schema.
- **Security/data:** every list/day/item/event owner-scoped; historical events immutable; timezone is owner-local.
- **Tests:** history retention, date boundaries, cross-owner access, completion retries, pagination, sync conflicts, planner aggregate.
- **Manual:** create today list, navigate history, edit today's list, verify prior dates untouched, test owner delegation.
- **Acceptance:** all Study Notebook criteria in design doc pass.
- **Risks/rollback:** unwanted duplicated tasks or destructive edits; isolate feature and retain old planner behavior. Depends on 2–6.

## Phase 10 — UI/UX redesign

- **Objectives:** address verified navigation, responsive, typography, spacing, empty/error/loading and accessibility findings.
- **Dependencies:** stable API contracts and Phase 8 feature inventory; visual review evidence.
- **Likely files:** `MainActivity.kt`, split Compose screen files, theme, web templates/CSS if in scope.
- **Tasks:** record current-state screenshots/specs first; split code by screen; standardize components; improve semantics and adaptive layouts.
- **Tests:** Compose tests, accessibility checks, phone/tablet/font scale manual review.
- **Acceptance:** approved design criteria with no flow regressions.
- **Risks/rollback:** broad UI churn; incremental screen rollout. Can overlap Study Notebook design but not its final screen integration.

## Phase 11 — Performance and stability

- **Objectives:** measure then address query, Compose, background-job, memory, startup and ANR issues.
- **Dependencies:** working build/test baseline and representative staging/device data.
- **Likely files:** query services/repositories, list composables, scheduling jobs, audio/background lifecycle.
- **Tests:** query-count/performance checks, Android Macrobenchmark/profile, memory/leak, load and concurrency tests.
- **Manual:** representative low-end devices and network conditions.
- **Acceptance:** measured budgets met; no speculative optimization without baseline.
- **Risks/rollback:** complexity/regression; benchmark each change. May run in parallel with phase 10 after feature stability.

## Phase 12 — Release validation

- **Objectives:** confirm release config, signing, Firebase, host, migrations, security, accessibility, and rollback readiness.
- **Dependencies:** all prior required phases, especially 1–7 and 11.
- **Likely files:** build variants, deployment docs, release notes; no secrets in repo.
- **Tasks:** isolated staging deploy/test, migration rehearsal from verified snapshot, security review, Android release build only with explicit authorization and known endpoint/signing.
- **Tests:** full backend suite, Android unit/instrumented suites, contract/E2E, backup restore, vulnerability scans if configured.
- **Manual:** owner/QA signoff, device matrix, operational rollback rehearsal.
- **Acceptance:** all release gates pass; approved artifact hash/source commit recorded; rollback rehearsed.
- **Risks/rollback:** production outage/data incompatibility; staged deployment, backup/restore, feature flags and tested rollback.

## Parallelism and current gate

- Notebook product refinement, Android static review, and API contract design can be parallelized as planning only.
- No implementation phase should proceed past source-level scaffolding until Phase 1 provenance and the current `AuditAttribution` compile failure are resolved.
- Production migration, API deployment, release packaging, and live smoke tests remain outside this audit authorization.
