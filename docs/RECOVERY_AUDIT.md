# TANDEM recovery audit

**Review date:** 2026-12-18  
**Scope:** Read-only audit of the opened workspace `/home/rokon-yeamony-shafin/TANDEM_NEW`.  
**Status:** Evidence and recovery priorities recorded; no application implementation performed.

## Executive summary

The workspace path is correct and contains `pom.xml`, `android/`, and `src/`. It is a complete-looking web/backend plus native Android source tree, but this directory has no Git metadata, so branch, commit, changed-file, and history claims cannot be established here. Existing project documents describe a historical deployed baseline of V1–V12; the current migration directory instead contains V1–V12 and V20, with V13–V19 absent. The V20 attribution migration therefore cannot be presumed safe to apply until actual database history and schema are confirmed in an approved, disposable environment.

The current checked-in Android client already contains substantial native Compose, API, local cache, and notification code. Its release configuration has guards for HTTPS, Firebase configuration, and signing credentials, but its default backend is a live Render hostname. Release readiness, current production state, API/backend compatibility, and migration success are not established by source inspection.

## Five audit deliverables

1. [Workspace and source baseline](RECOVERY_AUDIT_SOURCE.md)
2. [Database and migration lineage](RECOVERY_AUDIT_DATABASE.md)
3. [Backend and API recovery review](RECOVERY_AUDIT_BACKEND.md)
4. [Android client and release readiness](RECOVERY_AUDIT_ANDROID.md)
5. This recovery audit summary and action register.

## Recovery priorities

| Priority | Finding | Required evidence before action |
|---|---|---|
| P0 | Workspace has no `.git` metadata; provenance and modifications cannot be proven locally. | A trusted repository checkout/commit or supplied source manifest, reviewed without accessing the original project from this audit. |
| P0 | Migration sequence gap: V13–V19 are absent while V20 exists. Historical docs say the deployed Render baseline was V1–V12. | Authorized database owner supplies migration history/schema metadata; reconcile V20's intended predecessor chain using a disposable database only. |
| P0 | V20 adds actor columns to many tables and cannot be assumed applied or unapplied. | Validate exact Flyway history/checksum and column state on a sanitized clone. Never infer from version numbers or source alone. |
| P1 | Android defaults to a live backend URL when no endpoint is configured. | Confirm release flavor/endpoint policy and demonstrate a release build against the approved staging endpoint. |
| P1 | Android API contracts and backend endpoint coverage need a route-by-route compatibility map. | Inventory server controllers/security configuration against `TandemApi`; then contract-test on isolated data. |
| P1 | Historical audit docs contain different dates, counts, and scope snapshots. | Treat them as historical evidence; establish a fresh automated verification run for current release claims. |

## Safety boundaries and evidence limits

- No original project was accessed.
- No source files, migrations, configuration, or application behavior were modified.
- No tests/builds were run, no service was started, and no database or network endpoint was contacted.
- Findings come from static files in this workspace and existing documentation. The historical Render deployment details are transcribed from checked-in planning documents, not independently verified here.
- This workspace is not a Git checkout according to the attempted local status check. Do not treat the directory's name or dated reports as provenance evidence.

## Recommended recovery sequence

1. Establish trusted source provenance for this workspace and capture a file manifest/checksums.
2. Obtain the exact deployed artifact and authorized database migration metadata without connecting this audit to production.
3. Reconcile schema and Flyway state using a sanitized disposable database; resolve V13–V19/V20 lineage before any migration action.
4. Map Android API calls to server routes, authorization policy, and response DTOs; verify compatibility in isolated integration tests.
5. Build and exercise web and Android release candidates against staging, confirm secrets/signing and durable storage/backup recovery, then review a concrete deployment plan separately.

No migration, deployment, implementation, or production action is approved by this audit.
