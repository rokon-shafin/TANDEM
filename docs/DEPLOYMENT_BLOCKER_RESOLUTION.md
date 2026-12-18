# TANDEM_NEW deployment readiness

## Current result

Deployment is paused. A disposable database passed Flyway and Hibernate validation, but the complete application did not start. The startup log reports a `PersistentLoginCleanup` bean initialization failure. Resolving this authentication-related component and verifying authentication require an appropriately authorized developer. No authentication code or settings were changed.

The existing Neon database was not contacted. Its applied migration history and schema remain unverified. No existing Render service was changed.

## Migration evidence

The repository contains V1–V12 and V20–V25. The missing numbers V13–V19 are absent from this source tree. A clean installation succeeded without them. That establishes the current clean-install path, not the historical meaning of those versions or compatibility with an existing database.

The published cloud branch contains V1–V27. V1–V12 match the local files byte-for-byte. V20–V25 have different normalized CRC32 values between the two branches. The same version numbers represent different changes. V13–V19 and V26–V27 are present only on the cloud branch. Actual Neon history must be checked before drawing conclusions about the deployed database. No migrations were copied or rewritten.

The disposable PostgreSQL verification passed 18 clean migrations, a synthetic V12 upgrade of 6 migrations, and a synthetic V20 upgrade of 5 migrations. Clean and V12-upgraded column inventories matched at 364 columns. Hibernate validation passed on all three databases. Application startup validated the 18 migrations and initialized the JPA entity manager before failing later.

To reproduce the catalog inventory, set `PG_BIN` to a local PostgreSQL binary directory and run `bash tools/recovery/run-migration-inventory.sh`. The script creates and stops its own disposable cluster under `target/`. The generated `inventory.md` lists table, column, index and constraint changes for each version, including foreign-key definitions. The inventory describes catalog changes and does not reconstruct historical data changes. The latest run is at `target/migration-inventory.fZUPS6/inventory.md`.

## Isolated database options

A new Neon project with an empty database is the clearest separation. A separate database in the existing project can also work if its emptiness and independent Flyway history are verified. A branch copied from production inherits schema and data, so it is unsuitable as an assumed empty baseline. Neon describes its copy-on-write branching in its [storage documentation](https://neon.com/storage).

No Neon resources were created. The owner must approve any new resource and its cost. Keep the existing project and its migration history untouched.

## Proposed separate Render service

Prepare these settings for a new service only after the startup failure is resolved and the isolated database is confirmed empty.

| Setting | Value |
|---|---|
| Repository | `rokon-shafin2974/To-Do` |
| Branch | `tandem-new-release` |
| Service | New web service, proposed name `tandem-new` |
| Runtime | Docker |
| Dockerfile | `./Dockerfile` |
| Build | Dockerfile runs `mvn clean package -DskipTests` with Java 25 |
| Start | Dockerfile runs `java -jar app.jar` |
| Port | Render-provided `PORT` |
| Health check | Default TCP check until an application-level readiness route is available |
| Database | Only the newly approved, independently empty PostgreSQL database |

The application reads `DATABASE_URL`, `DATABASE_USERNAME` and `DATABASE_PASSWORD`. Supply the JDBC URL and the values for the isolated database through the service's environment settings. Never point this service at the existing production database. An authorized operator must review the production profile and required secret configuration before deployment. Flyway currently runs at application startup.

Render documents [Docker deployment](https://render.com/docs/docker), [port binding](https://render.com/docs/web-services) and [health checks](https://render.com/docs/health-checks). A TCP check confirms a listening port and does not prove all workflows work.

## Release gate

Resolve the startup failure, rerun the disposable migration and application-startup checks, and verify the intended application workflows in an authorized environment. Confirm the new service's database identity before its first start. Review the repository for secrets through an authorized process. Only then create the separate service and verify its logs and health. Retain the existing service unchanged.

A confirmed new HTTPS URL is required before building the Android APK for this service. Live API compatibility and synchronization remain unverified.

## Catalog changes by migration

Each cell is added/changed/removed. Index counts include indexes created by constraints.

| Migration | Tables | Columns | Indexes | Constraints |
|---|---:|---:|---:|---:|
| V1__initial_schema.sql | 6/0/0 | 54/0/0 | 12/0/0 | 20/0/0 |
| V2__task_and_goal_histories.sql | 3/0/0 | 22/0/0 | 6/0/0 | 11/0/0 |
| V3__focus_journal_challenges_notifications.sql | 5/0/0 | 41/0/0 | 12/0/0 | 17/0/0 |
| V4__achievements_and_attachments.sql | 3/0/0 | 19/0/0 | 9/0/0 | 13/0/0 |
| V5__admin_cleanup_and_member_visibility.sql | 0/0/0 | 6/0/0 | 3/0/0 | 0/0/0 |
| V6__routines_and_reminder_preferences.sql | 1/0/0 | 12/0/0 | 2/0/0 | 5/0/0 |
| V7__planner_habits_learning_and_preferences.sql | 13/0/0 | 136/0/0 | 30/0/0 | 68/0/0 |
| V8__allow_long_time_entries.sql | 0/0/0 | 0/1/0 | 0/0/0 | 0/1/0 |
| V9__focus_session_pause_resume.sql | 0/0/0 | 2/0/0 | 0/0/0 | 1/0/0 |
| V10__persistent_login_tokens.sql | 1/0/0 | 4/0/0 | 2/0/0 | 1/0/0 |
| V11__feature_access_permissions.sql | 0/0/0 | 2/0/0 | 0/0/0 | 0/0/0 |
| V12__member_data_visibility.sql | 1/0/0 | 6/0/0 | 3/0/0 | 5/0/0 |
| V20__record_actor_attribution.sql | 0/0/0 | 31/0/0 | 0/0/0 | 31/0/0 |
| V21__study_notebooks.sql | 4/0/0 | 25/0/0 | 9/0/0 | 16/0/0 |
| V22__reminder_watermarks.sql | 1/0/0 | 2/0/0 | 1/0/0 | 1/0/0 |
| V23__task_time_remainder.sql | 0/0/0 | 1/0/0 | 0/0/0 | 1/0/0 |
| V24__goal_progress_mode.sql | 0/0/0 | 1/0/0 | 0/0/0 | 1/0/0 |
| V25__open_focus_sessions_index.sql | 0/0/0 | 0/0/0 | 1/0/0 | 0/0/0 |

## Offline history comparison

The local comparator does not connect to any database. An authorized operator can
export the following query as UTF-8 CSV with a header, preserving the values and
including every row in installation order.

```sql
SELECT installed_rank, version, description, checksum, success, type
FROM flyway_schema_history
ORDER BY installed_rank;
```

Use a read-only session for the export and keep connection details out of the
export and repository. Obtain a separate schema-only export through the same
authorized process. Record the database identity, schema and export time
separately. Neither export has been obtained from Neon in this session.

Run the comparison from the repository root with the sanitized history file.

```bash
python3 tools/recovery/compare_migration_history.py /path/to/history.csv
```

The tool compares versioned SQL descriptions and signed Flyway CRC32 checksums
with the local files. Exit 0 means all exported rows matched and any local-only
versions were above the highest applied version. Exit 1 indicates a mismatch,
failed migration, missing local version, or other row needing review. Exit 2
indicates an unreadable or unsupported input. Unversioned entries, duplicate
versions and empty history require manual review. A pending version is not an
approval to run it.

Compare the schema-only export with the disposable catalog inventory described
above, including columns, defaults, constraints, indexes and foreign keys.
Review data transformations, actual installation order and any out-of-order
history separately. File matches cannot establish data compatibility or rule
out schema drift. Have the database owner review the evidence before any
migration decision. Do not run repair or migration against the existing database.

The comparator's checksum calculation was checked against all 18 Flyway records
in the disposable PostgreSQL inventory database. Its unit tests can be run with

```bash
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s tools/recovery -p test_compare_migration_history.py -v
```

## Separate Render configuration verification

The repository Dockerfile builds with Maven and Java 25 and starts the packaged
jar with Java 25. The application binds to `PORT` with an 8080 local default.
Render's [Docker documentation](https://render.com/docs/docker) describes using
the Dockerfile command, and its [health check documentation](https://render.com/docs/health-checks)
describes the default TCP probe. The proposed new service can use those settings
without redirecting the existing service. The Docker executable is unavailable
in this workspace, so image construction and Render execution remain unverified.
No service or database was changed.

The public Docker Hub metadata returned HTTP 200 for both
`maven:3.9-eclipse-temurin-25` and `eclipse-temurin:25-jre`. A local
`mvn -q -DskipTests package` produced an executable Spring Boot jar with
`com.tandem.TandemApplication` as its start class. This checks the local
Maven build and image tag availability, not a Docker build or a running service.

## Non-security startup observations

The previous disposable startup log records successful Hikari connection,
Flyway validation and JPA initialization. The current disposable migration
probe also passed Hibernate validation on clean, V12-upgraded and V20-upgraded
databases. No independent database initialization failure was observed in those
runs. The application did not finish starting, so later initialization and
scheduled execution remain unverified.

`TandemApplication.applicationClock` provides the default UTC clock.
`ReminderScheduler.recover` and
`FocusSessionRecoveryService.recoverStaleSessions` run on schedules after
context initialization. Their business behavior is covered by the selected
recovery and accounting tests. `DemoDataSeeder` is conditional on the demo
profile and should only be selected for a disposable demo database. This
review does not establish that a full application context can start.
