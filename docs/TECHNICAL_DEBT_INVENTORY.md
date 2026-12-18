# Technical debt inventory

**Review date:** 2026-12-18  
**Method:** Targeted static search for TODO/FIXME/XXX/unsupported operations, production URLs, exception handling/resource use, route and architecture findings, plus current test baseline. Static indicators are not automatically defects; no source changes made.

## Critical

1. **Backend compile blocker was resolved in this continuation.** `AuditAttribution` was restored as nullable JPA embeddable based on existing entity accessors and V20 column names. Full `mvn test` now passes. Service actor population and DB-backed mapping validation remain open.
2. **Android API has no compatible server contract in this workspace.** All 74 `/api/v1` routes are absent from backend source; bearer auth has no server issuer/validator. Client functionality depending on them cannot be verified against this backend.
3. **Migration lineage is unresolved.** V1–V12 and V20 exist while V13–V19 are absent; historical documents describe divergent lineages and a V16 collision. No live history/checksum evidence is available.

## High

1. **Security flow mismatch:** Android bearer/refresh versus server form/session/CSRF; no JSON API errors. `SecurityConfig.securityFilterChain`, `ApiClient`.
2. **V20 attribution disconnected:** SQL adds actor columns, but current build's missing type and static entity/service usage leave mapping/assignment unresolved. Preserve unknown historical actors.
3. **No optimistic locking or general operation idempotency:** concurrent edits can overwrite; Android's `X-Service-Operation-ID` is not persisted/handled server-side.
4. **Focus and time tracker active-session exclusivity can race:** checks are split across tables/services without a shared DB invariant or concurrency test.
5. **Android alarm delivery is unverified on devices:** exact permission fallback, runtime notification permission, foreground service restrictions and OEM power management can affect delivery; no device test coverage.
6. **Incomplete offline behavior:** task-only IOException cache fallback, no mutation outbox/conflict resolution; Android's 15-minute poll is best effort.
7. **Deletion semantics inconsistent:** some entities soft-delete/restore, others hard-delete; attachment content deletion cannot be restored and DB/file effects are not atomic.
8. **Migration and database integration tests absent:** current Maven tests pass but no `@DataJpaTest`/Testcontainers or local disposable PostgreSQL service is available to verify mapping/schema and migration behavior.

## Medium

1. **Hardcoded Android service default:** `android/app/build.gradle.kts` uses the Render URL for both debug and release absent override. Environment separation and intended service are not evidenced.
2. **Background notification polling latency:** periodic WorkManager has minimum 15-minute interval plus network/battery constraints and OS deferral.
3. **Focus worker naming/dead path:** `FocusTimerNotificationWorker` defines `doWork`, while the named `schedule` helper uses AlarmManager and no enqueue reference was found.
4. **Attachment input stream closure:** `AttachmentService.upload` calls `Files.copy(file.getInputStream(), ...)` without explicit close; signature validation also opens a stream without explicit close.
5. **Attachment transaction boundary:** metadata deletion and filesystem deletion can diverge if DB rollback occurs. Upload has one compensation path but lacks durable reconciliation.
6. **Notification scheduler scale:** scheduled jobs iterate users/items transactionally; N+1/query growth has not been profiled.
7. **Login throttling is process-local:** in-memory limiter is not shared across instances/restarts.
8. **Timezone consistency:** reminder paths use account zones in places, while challenge progress uses Asia/Dhaka; boundary behavior needs tests.

## Low / maintainability

1. `MainActivity.kt` concentrates navigation, many Compose screens, dialogs, and settings, increasing change coupling. No measured performance defect is asserted.
2. Manual object graph construction in `TandemApplication` and `AppViewModelFactory` limits test substitution, though it is functional source structure.
3. Search found no `TODO`, `FIXME`, `XXX`, or `UnsupportedOperationException` marker in backend/Android main source. This does not prove completeness.
4. Many `runCatching`/broad catches in Android notifications, preview and parsing paths are intentional resilience patterns; review logging and user-visible diagnostics case by case rather than blanket removal.
5. Existing HTML templates contain remote namespace URLs and app content; targeted scan found no hardcoded credential literal. Configuration reads secrets from environment. No secrets were printed or inspected by value.

## Unverified / requiring targeted review

- Accessibility semantics and screen-reader traversal, large-font behavior, responsive layout, UI consistency, recomposition/jank, ANR/crash rates.
- Empty/error/loading coverage across every Android module and ViewModel cancellation behavior.
- Duplicate UI/business logic and dependencies unused after full build tooling becomes available.
- Cross-account IDOR surface and permission revocation beyond tested/static routes.
- Backend query plans, attachment rollback cases, and multi-instance schedule duplication.

## Recommended handling

Resolve source/build provenance and API/security foundations first, then migration/database invariants, then synchronization and device reliability. Keep static review observations as hypotheses until tests or production-safe evidence support a stronger claim. No implementation is included in this inventory.
