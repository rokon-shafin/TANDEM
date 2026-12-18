# Database forensic report

**Review date:** 2026-12-18  
**Scope:** `src/main/resources/db/migration/**`, JPA entities/repositories/services, application configuration, and historical migration documents. Read-only; no database URL was used, no SQL was executed, and no migration was run.

## Findings and confidence

### Confirmed in the current workspace

- Migration resources present: V1–V12 and V20. V13–V19 are absent from `src/main/resources/db/migration/`.
- `application.properties` enables Flyway and sets Hibernate schema handling to `validate`. Startup therefore depends on Flyway history and schema matching the packaged migration resources; that outcome was not tested.
- `V20__record_actor_attribution.sql` adds nullable `created_by` / `updated_by` references across multiple record tables (and `updated_by` on challenges). Its comment explicitly says historical actors cannot be inferred. Static search did not find corresponding entity mappings/service assignment for those columns.
- No `@Version` field was found in the inspected JPA entities. No general DB-backed idempotency record for Android `X-Service-Operation-ID` was found.

### Historical evidence, not independently verified now

`docs/PHASE_1_MIGRATION_RECONCILIATION.md` records a user-supplied Render startup log reporting commit `2ee3ec7`, successful Flyway validation of V1–V12, schema version 12, and PostgreSQL 18.7. It also documents other historical branch lineages with V13–V17, including a V16 identity collision/reassignment. This report is evidence preserved in project documentation, not a live database query or current deployment check. `docs/RECOVERY_AUDIT_DATABASE.md` likewise distinguishes this historical baseline from the present source set.

## Why migration changes are blocked on evidence

The current resources form a non-contiguous sequence ending at V20. Flyway history is database-specific; the filename number alone cannot establish which scripts were applied or what schema exists. If an installation has applied a migration version absent from this checkout, packaging this source may lead to validation failure or a schema/code mismatch. Conversely, restoring missing files from a different branch could introduce duplicate version numbers or checksum mismatches. V20 cannot be treated as proof that versions 13–19 were applied, skipped, or intentionally reserved.

Do not edit applied migration scripts, renumber/reuse a version, run `repair`/`baseline`, or infer actor attribution from current ownership. Those steps require verified lineage and a reviewed recovery plan.

## Verification required before any migration change

1. Obtain approval and a redacted export of `flyway_schema_history` from the intended target, including installed versions, descriptions, checksums, success flags, and installed artifact/commit identity.
2. Establish which exact backend artifact/branch is authoritative for that database and obtain its complete migration resources. Compare each applied checksum with the source script.
3. Confirm PostgreSQL major version, schema/table/constraint/index inventory, migration status, latest backup and restore test with the database owner. No production DB credentials should be exposed in audit artifacts.
4. Reconcile V13–V20 against the confirmed deployment history, including the historical V16 collision documented in `PHASE_1_MIGRATION_RECONCILIATION.md`. Do not merge migration files solely by taking the highest version number.
5. Reproduce the verified source baseline on a disposable database cloned from a sanitized backup. Test clean install and each confirmed upgrade path, including Flyway validation and Hibernate `validate`.
6. Review nullable attribution semantics, FK behavior, all write-path actor assignment, backfill prohibition, and rollback/forward-repair strategy. Preserve null for historically unknown actors.
7. Produce a reviewed migration plan with before/after schema diffs and data invariants before authorizing any real migration.

## Risks

- **Critical:** Unknown target migration history can make a migration unsafe or the application unstartable.
- **High:** The V13–V19 gap plus V20 and documented divergent V16 lineage creates checksum/version collision risk.
- **High:** V20 attribution columns appear disconnected from entity/service logic; historical attribution must remain unknown unless reliable evidence exists.
- **Medium:** No optimistic locking or general write idempotency mechanism was found, increasing lost-update/duplicate-write risk under concurrent requests.
- **Unverified:** Actual schema, checksums, current deployed source, backup health, row counts, constraint validity, and whether V20 was ever applied.

**Disposition:** Stage D is complete as a static forensic review. Migration execution is explicitly out of scope and remains blocked on the evidence above.
