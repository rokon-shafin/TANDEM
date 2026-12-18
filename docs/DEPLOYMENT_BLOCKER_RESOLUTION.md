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
