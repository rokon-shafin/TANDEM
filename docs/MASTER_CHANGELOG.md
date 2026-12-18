# Master implementation changelog

## 2026-12-18 — recovery baseline and Phase 0

- Added root `.gitignore` for Maven/Gradle/Android generated output, logs, uploads, local SDK configuration, and secrets/signing files.
- Initialized local-only Git; baseline commit `be135de`; no remote.
- Restored `AuditAttribution` as a nullable JPA embeddable with `created_by`/`updated_by` associations, preserving unknown historical attribution as null; added `AuditAttributionTest`.
- Added missing DashboardRenderingTest visibility-service mock and updated its stale text assertions to the actual dashboard.
- Added feature-gated dashboard links to secondary modules and admin-gated system management; added planner/class/focus actions.
- Updated the test baseline and master progress reports with fresh evidence.
- Verification: `mvn test` passes 59 tests; targeted dashboard/navigation run passes 4 tests. Android verification remains blocked on SDK location.
