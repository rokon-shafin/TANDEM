# TANDEM recovery audit — database and migration lineage

**Review date:** 2026-12-18  
**Method:** Static inspection of migration files and checked-in planning documents; no database access.

## Observed migration set

The current workspace contains `V1__initial_schema.sql` through `V12__member_data_visibility.sql`, followed by `V20__record_actor_attribution.sql`. Files V13–V19 are not present in `src/main/resources/db/migration`.

V20 adds nullable `created_by` and `updated_by` foreign-key columns to multiple record tables, and `updated_by` to challenges. Its opening comment explicitly says actor history for existing rows is unknown and must not be inferred. This preserves uncertainty for legacy records, but does not resolve the migration history gap or prove schema compatibility.

## Historical baseline in project documents

`docs/PHASE_1_SPECIFICATION.md` and `docs/PHASE_1_MIGRATION_RECONCILIATION.md` identify a Render deployment at commit `2ee3ec7`, Flyway V1–V12, and PostgreSQL schema version 12, based on a previously supplied startup log. These details are not independently checked against a live service in this audit. The reconciliation document also describes other V13–V17 source lineages and a historical V16 identity collision; those migration files are not in this workspace's current migration directory.

Thus the current source migration set and the historical deployment baseline are not demonstrably a single coherent sequence. The presence of V20 alone cannot establish whether V13–V19 were applied, omitted intentionally, or existed in a different artifact.

## Risk assessment

- **Critical:** Running Flyway against any real database could fail, partially apply, or leave code/schema mismatched if migration history does not match this exact source.
- **High:** V20 has foreign keys across many tables; an unknown user/schema state may affect DDL execution and constraints.
- **High:** Existing rows correctly remain unattributed by design. Backfilling owner as creator would fabricate history and conflict with the migration's stated rule.
- **High:** No database schema, `flyway_schema_history`, checksums, PostgreSQL version, backup, or restore was inspected during this audit.
- **Moderate:** `application.properties` enables Flyway and Hibernate `validate`; source configuration indicates migration-on-startup behavior but does not prove startup succeeds.

## Required safe reconciliation

1. Confirm the authorized deployed artifact and obtain a redacted/exported Flyway history table, schema version, and migration checksums from the database owner.
2. Obtain exact migration resources for the deployed release and trusted source lineage. Compare checksums and script contents, especially historical V16 renumbering described by prior docs.
3. Create a sanitized disposable PostgreSQL clone from a verified backup. Preserve upload fixtures separately if end-to-end restore testing is needed.
4. Reproduce current database state and validate candidate forward-only migration paths there. Record table/column/index/constraint diffs and row counts before and after.
5. Test clean install and upgrade paths, including a database at the verified V1–V12 baseline, plus any other confirmed lineage. Confirm Hibernate validation after migration.
6. Review recovery/rollback constraints. Prefer a tested forward repair migration over rewriting applied migration files; do not use Flyway `repair`, `baseline`, ignore patterns, or manual history edits as a shortcut.

Production/Neon must remain untouched until the owner separately approves a concrete, reviewed migration plan. This audit did not contact a database or execute migration commands.
