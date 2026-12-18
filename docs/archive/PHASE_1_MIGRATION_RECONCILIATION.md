# TANDEM — Phase 1 Migration Reconciliation

**Review date:** 2026-11-29  
**Reconciliation scope:** Read-only Git/source/configuration/documentation review supplemented by the complete Render startup log supplied by the user. No branch was checked out, no migration was run, no database was contacted, and no source/configuration/deployment setting was changed during that reconciliation. The current follow-up updates planning documentation only.

**Approved planning status:** `docs/PHASE_1_SPECIFICATION.md` and `docs/IMPLEMENTATION_ROADMAP.md` now set V1–V12 at Render commit `2ee3ec7` as the redesign baseline. V13–V17 are not part of that deployment history and require individual review before adoption. The historical V16 collision warning remains applicable to future branch reconciliation.

## 1. Executive findings

The complete Render startup log supplied for this update verifies the live deployment baseline: Render branch `main`, commit `2ee3ec7`, 12 Flyway migrations successfully validated, PostgreSQL schema version 12, no pending migration, PostgreSQL 18.7, and successful application initialization. For this deployed instance, V1–V12 are the verified migration baseline; V13–V17 are not part of its reported migration history.

The repository also contains multiple source lineages that are not identical to that deployment baseline:

- The active checkout, `codex/mobile-layout-todo` at `2ee3ec7d7edaf25f1137e35d0b6cc68f1802925d`, contains V1–V12.
- The local packaged JAR under `target/` contains V1–V12, matching the active checkout's resource set at the time it was built.
- `origin/main` (and local `codex/mobile-responsive-layouts`) contains V1–V17. It adds V13–V17 relative to the active checkout.
- `new-origin/main` contains V1–V12.
- A historical migration conflict exists: an earlier commit named optimistic locking V16, then a rebase removed that file and reassigned V16 to hot-path indexes, moving optimistic locking to V17.
- There is no V18 migration file in the working tree or in any migration path found in reachable Git refs. The earlier “schema version 18 / 18 validated migrations” report is not representative of the verified Render deployment described above; the Render log reports schema version 12 and 12 validated migrations.

The supplied Render log identifies the deployed branch and commit. The repository configuration by itself does not pin a deployment branch or artifact: `DEPLOYMENT.md` describes a generic build-and-run process; `Dockerfile` builds whichever source tree is supplied as its build context. Both configured Git remotes point to `https://github.com/rokon-shafin2974/Muse-Edit-ToDo.git`. The log is therefore the evidence for the Render deployment, while the checked-out repository configuration alone would not establish it.

Use V1–V12 as the redesign's starting migration baseline, matching the verified Render deployment at commit `2ee3ec7`. Treat V13–V17 as candidate changes from another branch lineage; review each individually for business need, compatibility and migration history before adopting it. Do not merge migrations based only on the largest version number.

## 2. Requested documents and source basis

- `docs/PHASE_0_AUDIT.md` exists and records that the prior audit did not connect to PostgreSQL/Neon; it describes the V1–V12 versus reported V18 discrepancy and says its source/database lineage was unresolved.
- `docs/PHASE_1_TECHNICAL_PLAN.md` exists and records the branch comparison, the earlier V16-to-V17 rename, and the same lack of database verification.
- `docs/PHASE_1_SPECIFICATION.md` is now present as the canonical approved requirements document, based on the complete supplied specification. Its rules require preserving Flyway history, protecting production/Neon, backing up, and using non-destructive compatibility planning. `docs/IMPLEMENTATION_ROADMAP.md` gives the approved implementation sequence.

Relevant deployment configuration/documentation reviewed:

- `DEPLOYMENT.md`: says to build with Java 25, run the generated JAR, set environment secrets, and that Flyway migrates on startup. It does not name a hosting provider, source branch, commit, JAR checksum, or database migration version.
- `Dockerfile`: copies `pom.xml` and `src/`, runs `mvn clean package -DskipTests`, then copies the resulting JAR. It therefore packages the source supplied at build time; it does not pin a branch or migration lineage.
- `src/main/resources/application.properties`: enables Flyway and takes the JDBC URL/credentials from environment variables. No production database URL was read or contacted.
- `pom.xml`: includes Flyway core and PostgreSQL Flyway support.
- `docs/REBUILD_NOTES.md`: records a separate user-provided run reporting PostgreSQL 18.6 and 10 validated migrations. It is a historical report, not a checked-in deployment artifact or database query.
- `docs/PHASE_0_AUDIT.md`: records the earlier user-provided report of schema version 18 and 18 validated migrations. The newly supplied complete Render startup log supersedes that report for the live Render deployment: it reports schema version 12 and 12 validated migrations.
- The newly supplied complete Render startup log identifies branch `main` at commit `2ee3ec7`, successful validation of 12 migrations, current PostgreSQL schema version 12, no pending migration, PostgreSQL 18.7, and successful application initialization. This log is the evidence used here for deployed state; this review did not query the database independently.

## 3. Current branch, commit and remotes

At review time:

| Ref | Commit | Migration inventory | Notes |
|---|---|---|---|
| Active `HEAD` / `codex/mobile-layout-todo` | `2ee3ec7d7edaf25f1137e35d0b6cc68f1802925d` | V1–V12 | Current worktree branch; no branch switch performed. |
| `codex/mobile-responsive-layouts` | `05f12c5` | V1–V17 | Local branch tracks `origin/main`. |
| `origin/main` | `05f12c5` | V1–V17 | Remote-tracking ref visible locally; not proof of deployment. |
| `main` | `fd6689b` | V1–V12 | Local branch tracks `new-origin/main`, shown one commit ahead. |
| `new-origin/main` | `d87594e` | V1–V12 | Another remote-tracking baseline. |
| Render live deployment (per supplied startup log) | `main` at `2ee3ec7` | V1–V12; schema version 12 | Verified deployment evidence supplied by the user. Local Git has this commit checked out under `codex/mobile-layout-todo`; branch naming in a checkout does not change the commit identity. |
| `origin/polish/p2-rebased` | `87e0238` | V1–V17 | Contains the rebased V16/V17 lineage. |
| `origin/polish/p2` | `dc294e9` | V1–V15 and V17 | Historical pre-final-rebase state: V16 optimistic-locking was removed; no V16 file appears in this tree. |
| `origin/perf/hot-paths` | `6ededf4` | V1–V16 | Contains V16 hot-path indexes, before V17 optimistic locking. |
| `origin/security/hardening` | `8e7449c` | V1–V15 | Contains V13–V15 only among later migrations. |
| Other listed `origin/feature/*`, `origin/fix/*`, `origin/privacy/*`, `origin/redesign/*` refs | various | To be treated as feature branches, not deployment authority | No V18 migration was found in reachable Git objects/trees. Their migration contents should be checked again if any is nominated as the actual deploy ref. |

The two configured remotes, `origin` and `new-origin`, both resolve to `https://github.com/rokon-shafin2974/Muse-Edit-ToDo.git`. Their names do not indicate which one, if either, is used to deploy. No provider-specific deployment manifest, CI deploy workflow, or release tag connecting source to production was found in the reviewed repository.

## 4. Complete migration inventory

The following is the ordered union of migrations found in Git refs. The verified Render deployment and current `HEAD`/local JAR stop at V12; `origin/main` continues through V17. V13–V17 are not applied/reported as part of the deployed Render history according to the supplied startup log.

| Version | Filename in coherent `origin/main` line | Main schema change | In active `HEAD`? |
|---:|---|---|---|
| 1 | `V1__initial_schema.sql` | Users, invitations, tasks, goals, activities, audit log and base indexes | Yes |
| 2 | `V2__task_and_goal_histories.sql` | Task history, goal milestones and goal progress history | Yes |
| 3 | `V3__focus_journal_challenges_notifications.sql` | Focus sessions, journal, challenges/participants, notifications and dedupe index | Yes |
| 4 | `V4__achievements_and_attachments.sql` | Achievements, user achievements, task/goal attachment metadata | Yes |
| 5 | `V5__admin_cleanup_and_member_visibility.sql` | Hidden flags and soft-delete columns for some modules; visibility indexes | Yes |
| 6 | `V6__routines_and_reminder_preferences.sql` | User task reminder preference and class routines | Yes |
| 7 | `V7__planner_habits_learning_and_preferences.sql` | Appearance/time-zone prefs, planner activities/occurrences, quick capture, habits, weekly plans, learning/knowledge, time tracking, daily review and distractions | Yes |
| 8 | `V8__allow_long_time_entries.sql` | Widens `time_entries.duration_seconds` and relaxes the nonnegative duration check | Yes |
| 9 | `V9__focus_session_pause_resume.sql` | Pause timestamp and accumulated pause duration on focus sessions | Yes |
| 10 | `V10__persistent_login_tokens.sql` | `persistent_logins` table and username index | Yes |
| 11 | `V11__feature_access_permissions.sql` | Feature grants on users and invitations | Yes |
| 12 | `V12__member_data_visibility.sql` | Pair/module `can_view` grants and viewer index | Yes |
| 13 | `V13__invitation_code_hash_and_revoked.sql` | Hashed invitation code support and invitation revocation flag | No |
| 14 | `V14__password_reset_tokens.sql` | Single-use, expiring password reset token table and indexes | No |
| 15 | `V15__security_hardening.sql` | Persistent login rate-limit table; audit-log hash-chain columns/index | No |
| 16 | `V16__hot_path_indexes.sql` | Additional dashboard/analytics/focus/notification/routine indexes | No |
| 17 | `V17__optimistic_locking.sql` | `version` columns on tasks, goals, habits and scheduled activities | No |
| 18 | **No migration file found** | Unknown | No |

The filenames and order above were inspected in the current source and the listed Git trees. `git diff HEAD..origin/main -- src/main/resources/db/migration` reports only the five added V13–V17 files; V1–V12 are unchanged between those two refs. In the inspected refs, V13–V15 and V17 have identical Git blob IDs where present. No divergent V1–V12 contents were found in the compared `HEAD`, `origin/main`, and `new-origin/main` trees.

## 5. Explanation of V12 / V17 / V18 discrepancy

### V12: current worktree and built artifact

`src/main/resources/db/migration` at active `HEAD` contains exactly V1–V12. `target/classes/db/migration` and `target/tandem-0.1.0-SNAPSHOT.jar` also contain V1–V12; their recorded modification times are 2026-11-29 around 01:14 local time. Separately, the complete Render startup log confirms the live Render deployment at commit `2ee3ec7` validated 12 migrations and has schema version 12, with no pending migration. V1–V12 are therefore the verified deployed baseline for the supplied Render instance.

### V17: another tracked source lineage

`origin/main` at `05f12c5` and `codex/mobile-responsive-layouts` at the same commit contain V1–V17. They are a different, later repository lineage; the supplied Render log shows V13–V17 are not part of the deployed migration history. Git history shows V13, V14, V15 and V16 hot-path indexes were added on subsequent branches/commits. Optimistic locking first appeared as V16 in commit `1fe2582`; after the V16 hot-path migration was introduced, commit `03c97ed` deleted `V16__optimistic_locking.sql` and added `V17__optimistic_locking.sql`. The final rebased tree includes V16 hot indexes and V17 locking.

This is not merely a difference in the highest number: it is a **historical migration identity collision at V16**. The old V16 file and final V17 file have the same four `ALTER TABLE ... ADD COLUMN version` statements, but Flyway records version, description/script identity, and checksum for applied migrations. A database that applied the old V16 optimistic-locking migration may not validate against a source tree where V16 means hot-path indexes. Applying V17 after the old V16 can also attempt to add already-existing `version` columns, absent an explicit compatibility strategy.

### V18: earlier report does not describe this Render deployment

`docs/PHASE_0_AUDIT.md` transcribes a previously supplied startup log as reporting schema version 18 / 18 validated migrations while also saying the source had no migration after V12. The newly supplied complete Render log reports a different, internally consistent state for the live Render deployment: 12 migrations validated, current version 12, no migration necessary, PostgreSQL 18.7, and successful initialization. Thus the earlier V18 report is not representative of this verified Render deployment. `docs/REBUILD_NOTES.md` separately mentions an older run with 10 validated migrations; that also is not the supplied Render run.

Consequently, V18 is **not part of the verified Render migration history** and is not verified as a migration in the current repository. The context of the earlier V18 report remains unresolved, but it does not describe the Render deployment established by the supplied log. For that deployment, V1–V12 are verified and V13–V17 are not part of its migration history.

## 6. Rename, removal, duplicate and divergence findings

### Verified history changes

- `V16__optimistic_locking.sql` existed in commit `1fe2582`.
- `V16__optimistic_locking.sql` was deleted in commit `03c97ed` as part of renumbering after the hot-path V16 migration occupied that version.
- `V17__optimistic_locking.sql` was added in that same rebase and is present on `origin/main` / `origin/polish/p2-rebased`.
- `origin/polish/p2` represents an intermediate state with V17 but without V16 hot-path indexes; Flyway version gaps are possible, but that intermediate tree is not the final coherent inventory shown by `origin/main`.
- No V18 migration, duplicate same-version file, or V1–V12 content divergence was found in reachable refs searched. The supplied Render log independently confirms that the deployed Render instance is at V12, not V18.

### Consequences if historical V16 reached a database

If the old V16 optimistic-locking file was applied in any environment, its history row may have version 16 and a checksum for the old script. The final V16 hot-path script then conflicts with that recorded identity. If one simply adds final V17, its `ADD COLUMN version` statements can conflict with columns introduced by the old V16. Conversely, a database that has only V1–V15 can safely be considered for the final V16/V17 line only after its actual history and schema are verified in a disposable copy. These are conditional risks; no environment was queried.

### Duplicate / repeated operations

The final V17 contains the same version-column DDL as historical V16 and does not show `IF NOT EXISTS`; it is intended as the renamed follow-on only when the old V16 was not applied. Final V16 indexes do use `IF NOT EXISTS`, but this does not resolve a Flyway checksum/description mismatch for a previously applied version 16. Do not treat idempotent SQL syntax as repair of migration history.

## 7. Evidence about the deployed lineage

### Evidence available

- The complete Render startup log supplied by the user identifies the live deployment branch as `main` and commit `2ee3ec7`; Flyway successfully validated 12 migrations; PostgreSQL schema version is 12; no migration was necessary; database engine is PostgreSQL 18.7; the deployed application initialized successfully. This verifies the migration baseline for that Render deployment as V1–V12.
- `DEPLOYMENT.md` says “Flyway migrates on startup,” but the document itself is generic guidance and does not identify the hosting system or commit. The supplied Render log provides the deployment-specific evidence.
- `Dockerfile` builds from whichever repository checkout is provided as its build context; no fixed source ref or digest is specified.
- Application config enables Flyway and reads database connection details from environment variables. The actual values were not inspected.
- The current local artifact contains V1–V12 and matches the supplied Render commit's reported migration count/version.
- The Git remote refs `origin/main` and `new-origin/main` differ in migration inventory (V17 versus V12). The supplied log resolves the live Render baseline as V12; it does not make V13–V17 part of that deployment.
- Historical notes cite V10 and V18 runs. They are not representative of the supplied live Render startup log.

### Conclusion

The supplied complete Render startup log identifies the deployed lineage sufficiently for this task: Render branch `main`, commit `2ee3ec7`, migration/schema baseline V1–V12, successful initialization. This is user-supplied deployment evidence; this review did not query Render or the database independently. V13–V17 are not part of this deployment's reported migration history. The repository configuration alone still does not pin the deployed ref or artifact.

## 8. Migration checksum and schema compatibility risks

1. **V16 identity collision (high):** historical V16 optimistic locking versus final V16 hot-path indexes. If both versions have been deployed to different databases, a single code line may not validate on both without a deliberate compatibility plan.
2. **Missing applied migrations (high):** a V1–V12 runtime against a DB whose history includes later migrations may fail validation due to applied migrations not resolved locally (unless explicitly configured otherwise). The actual setting/log was not verified; no ignore pattern was found in inspected `application.properties`.
3. **Earlier V18 report is nonrepresentative of verified Render state:** the Render log says version 12 and 12 validated migrations. No V18 file exists in the inspected repository. The context of the older V18 report remains unknown, but it is not evidence of this Render deployment's schema version.
4. **Checksum drift:** editing an already applied migration changes checksum and can prevent Flyway validation. No checksum values from an actual database were available. Git blob hashes in this report only establish source-file identity across Git refs; they are not Flyway checksums.
5. **Schema-vs-history mismatch:** manually changing columns or tables without corresponding Flyway scripts can make JPA validation/startup fail or conceal drift. `spring.jpa.hibernate.ddl-auto=validate` validates mappings but is not proof that migration history is authoritative or complete.
6. **V17 duplicate columns:** if a database applied historical optimistic V16, final V17 may try to add existing `version` columns. That needs inspection in a disposable copy before a recovery plan is approved.
7. **Source ref confusion:** `new-origin/main` and `origin/main` do not share the same current migration extent. The verified Render commit currently uses V1–V12; adopting a different ref can introduce additional migrations that are not in that deployment history.
8. **Potential V18 context elsewhere:** no V18 script/history is part of the verified Render state. If another environment is later shown to have V18, its migration name/checksum/DDL must be identified before attempting to reconcile it.
9. **Deployment builds use `-DskipTests`:** the Dockerfile packages without tests. This does not cause migration divergence itself, but means deployed migration compatibility is not guarded by Docker build tests.

## 9. Recommended canonical migration history

**Recommended starting point for the redesign: the verified deployed V1–V12 history at commit `2ee3ec7`.** Keep these migrations immutable. Treat each V13–V17 migration as a separate proposal from another branch lineage; review its purpose, source changes, schema effects, checksum/history compatibility, and tests individually before adopting it. Do not import the entire V13–V17 set just because it has a larger version number.

The historical V16 collision remains relevant to future branch reconciliation: an earlier optimistic-locking migration used V16; the later lineage uses V16 for hot-path indexes and V17 for optimistic locking. Before adopting V16 or V17, verify that the target environment starts at the confirmed V12 baseline and that no alternate V16 was previously applied. The V1–V17 `origin/main` line may be a useful comparison source, but it is not the deployed baseline and is not an automatic canonical upgrade.

Treat the old V16 optimistic-locking script as historical Git evidence, not as a migration to restore under its old version in the final line. Preserve Git history. Do not delete/rename applied SQL files or edit their contents. If verified deployed environments have applied incompatible versions, choose a forward-only bridge/reconciliation strategy with explicit per-lineage handling and reviewed checksums; do not try to force all histories to look the same by rewriting V1–V17.

## 10. Safe recovery strategy if histories diverged

This is a proposed read-only-first workflow, not an action taken:

1. **Identify the running artifact without touching the database:** obtain host/provider, deployment ID, source repository/ref/commit, build logs, JAR/container digest and the Flyway resource listing inside that exact artifact. Preserve logs as evidence.
2. **Capture full Flyway startup log:** include datasource identifier with secrets redacted, Flyway version, migration discovery locations, applied/pending/ignored counts, schema version and validation output. Compare it to the artifact's migration list.
3. **Obtain explicit authorization before any environment inspection.** Then have the database owner or authorized operator perform a read-only query of the exact database's `flyway_schema_history` including version, description, script, checksum, installed-on, success and type. Do not query Neon/production under this task's current authorization.
4. **Make verified backups before any repair planning:** database plus attachment file storage. Verify restoration to an isolated environment; do not use a production snapshot for experiments.
5. **Clone the identified schema/history into a disposable PostgreSQL instance** and run validation only with the exact deployed artifact, recording outcomes. Never test recovery by running alternate migrations against production.
6. **Compare schema objects against each candidate lineage:** especially V13–V18 objects, V16 indexes, and four `version` columns. Compare Flyway checksums, not just table presence. Document any manual DDL and its source.
7. **Select a per-lineage forward-only recovery:** if source files are missing but migrations were legitimately applied, restore the exact historical scripts/checksums from the artifact/release repository where possible; if an intentional branch collision occurred, design a new later-version bridge based on verified state. Avoid `repair`, `baseline`, `ignoreMigrationPatterns`, or manual history edits as shortcuts; each can mask a different schema. Such remediation requires a reviewed change and explicit approval.
8. **Test all supported starting states** (for example V12, V15, final V16, and any verified historical V16/V18 state) in isolated copies. Prove no user rows/files are lost, no duplicate columns/indexes conflict, Hibernate validates, and restore/rollback procedures are documented.
9. **Only after approval** prepare a deployment-specific migration plan and backup/rollback window. No production/Neon changes are authorized by this report.

## 11. Remaining unknowns requiring explicit verification

- The supplied complete log identifies the instance as the live Render deployment; this is accepted as the planning baseline. The hosting account/service identifier was not independently queried.
- What exact JAR/container digest and migration resource list were deployed at commit `2ee3ec7`? The log's successful 12-migration validation and schema version 12 establish the reported state, but the artifact digest was not supplied.
- What exact full log/environment produced the older V18 statement? It is not representative of the verified Render deployment; its origin remains unresolved.
- Does any other environment (separate from this Render deployment) have V13–V18 in `flyway_schema_history`? If relevant, what are exact descriptions, scripts, checksums, timestamps and success states?
- Was historical `V16__optimistic_locking.sql` ever applied to any persistent environment other than the verified Render database before it was removed/renumbered?
- What does the verified Render schema contain beyond the reported Flyway version? No direct schema inspection was performed; startup success and version 12 are the supplied evidence.
- V13–V17 adoption is not preapproved as a set. Review each only if its behavior is needed by the approved scope, as required by the Phase 1 specification and roadmap.
- Does Flyway use custom locations, placeholders, callbacks, baselining, ignore patterns, or external migrations in the deployed runtime? No such configuration was identified in the reviewed `application.properties`, but deployment environment overrides are unknown.
- Which of the two remote-tracking branch lines is intended to be maintained? Current `origin/main` and `new-origin/main` differ materially.
- Is `DEPLOYMENT.md` current for the actual hosting provider? It is generic and cannot establish a deployed ref.

## 12. Scope confirmation

This report records the supplied Render evidence and recommends V1–V12 as the redesign starting point. It does not repair migration metadata, modify a database, run Flyway, access Neon, change Git branches/history, or edit application/configuration files. No implementation has begun. Any migration beyond V12 requires individual review and approval before schema work.
