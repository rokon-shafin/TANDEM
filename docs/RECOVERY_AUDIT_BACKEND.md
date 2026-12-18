# TANDEM recovery audit — backend and API

**Review date:** 2026-12-18  
**Method:** Static inspection of backend configuration, source inventory, Android API declarations, and project planning documents.

## Observed backend

The workspace contains a Spring Boot web application with session-based form login, server-rendered Thymeleaf pages, JPA persistence, and Flyway migrations. `application.properties` enables Hibernate schema validation and Flyway and takes database credentials from environment variables with local development defaults. The deployment guide calls for PostgreSQL, HTTPS, durable attachment storage, and a production profile.

The Android client declares a versioned `/api/v1` contract in `android/app/src/main/java/com/tandem/mobile/data/TandemApi.kt`. The service API spans more than the legacy web forms. Client declarations prove only what the app expects; they do not prove matching server controllers, DTO semantics, endpoint security, or response compatibility.

Project Phase 1 planning documents describe a proposed API security chain, access/refresh tokens, owner/module/action permission checks, audit attribution, Trash lifecycle, and compatibility with existing web routes. These requirements are planning evidence, not proof that every behavior is implemented in this workspace.

## Key recovery checks

| Area | Static observation | Evidence still needed |
|---|---|---|
| API route coverage | Android Retrofit interface declares auth, sessions, dashboard, task, goal, planner and additional operations. | Match every method/path/verb to server mappings; identify missing, stale, or incompatible routes. |
| Authentication | Web config and mobile token client exist in source tree. | Confirm API-specific filter chain ordering, token expiry/rotation/replay behavior, logout/revocation, account deactivation, and no HTML redirects. |
| Authorization | Existing web services include owner/admin checks; Phase 1 requirements require per-owner/module/action checks. | Test a permission matrix over list, detail, linked IDs, write, delete, restore and admin flows, including IDOR attempts. |
| Audit attribution | V20 migration adds creator/updater columns, and historical plans call for actor/owner separation. | Confirm all create/update services populate actor IDs and cross-user/admin operations are audited without sensitive payloads. |
| Error/validation contract | Android client uses typed DTOs. | Verify validation/error codes, pagination, bodyless mutation semantics, idempotency handling, and no data leakage. |
| Web compatibility | Web controllers/templates remain in the application. | Verify session/CSRF flows continue to work alongside API authentication and authorization. |

## Security and operations observations

`application.properties` has a development fallback remember-me key and local PostgreSQL defaults; `DEPLOYMENT.md` instructs deployments to override secrets and use the production profile. Configuration should be checked in the actual deployment environment, not inferred from these defaults. Upload data is filesystem-backed under `UPLOAD_DIR`, so database backups alone are incomplete for full recovery.

Existing `SECURITY.md` is an older document that lists several controls as future work, while newer reports describe subsequent changes. Treat it as a historical overview and validate controls in the current trusted source before using it as an operations runbook.

## Recommended backend recovery validation

On isolated, synthetic data and a verified source revision, build an endpoint matrix from `TandemApi` and server mappings; then run API contract/security tests for anonymous, owner, delegated viewer, delegated writer, and Master Admin actors. Include cross-account linked-resource injection, revoked grants, inactive accounts, CSRF/session compatibility, rate limiting, and error response checks. Verify migration and Hibernate schema validation against a disposable database first.

No backend configuration or code was modified. No test or application process was run.
