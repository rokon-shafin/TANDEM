# TANDEM_NEW Render and Neon setup

## Current preparation state

The repository is prepared for a separate Render Docker service named
`tandem-new`, tracking `main` with auto-deploy disabled. The proposed Blueprint
is in `render.yaml`. It does not create the service or Neon project by itself.
No Render or Neon resource has been created or changed. Do not start the first
service deployment until the database settings are checked and the owner
approves the initial production migration run. Flyway runs automatically when
the application starts.

The previous startup exception was caused by Spring seeing both a public
`JdbcTemplate` constructor and a package-private test constructor on
`PersistentLoginCleanup` without an injection annotation. It then searched for
a no-argument constructor and failed. The public application constructor now
has `@Autowired`, and a Spring context regression test creates the bean
successfully. A complete application startup check was attempted against a
fresh local PostgreSQL database, but the execution reviewer rejected that
operation because it enters the authentication startup path. That approval
block is still unresolved, so full application startup is not verified and the
first Render deployment must wait for an authorized complete startup check.

## Neon database

Create a new Neon project and a new empty database. Do not select a branch
copied from the old TANDEM project. Use a dedicated application role and keep
its password in the Neon and Render consoles only.

Copy the pooled connection endpoint and direct connection endpoint for the
same new project, branch, database and role. The pooled endpoint hostname
contains `-pooler`. `DATABASE_URL` is the pooled JDBC URL for Hibernate and
application requests. `FLYWAY_DATABASE_URL` is the direct JDBC URL used by
Flyway. Both are JDBC URLs beginning with `jdbc:postgresql://` and use
`sslmode=require`. Supply role credentials separately in
`DATABASE_USERNAME` and `DATABASE_PASSWORD`. Flyway uses those same credentials
unless its optional username/password overrides are deliberately configured.

Flyway performs schema changes and takes migration locks, so this configuration
keeps migrations on a direct connection. Neon provides its managed PgBouncer
pooler for application connections. Runtime pooled-connection behavior still
needs a post-approval smoke test against the new Neon project. See Neon's
[connection pooling documentation](https://neon.com/docs/connect/connection-pooling).

The clean disposable database check applied 18 local migrations: V1–V12 and
V20–V25. V13–V19 are absent from the repository. A clean local install proves
this migration sequence can initialize an empty database, not compatibility
with a different database's history. The deployed empty Neon database is
expected to record those same 18 versions after the first approved startup.

## Render service settings

Create a new Web Service from `rokon-shafin2974/TANDEM`, branch `main`. Select
Docker, set the Dockerfile path to `./Dockerfile`, and keep auto-deploy disabled.
Set the health check path to `/login`. Render supplies `PORT`. Spring Boot
binds its embedded server to that port and, with its default unspecified server
address, listens on the container interfaces. The `/login` page is public and
returns the normal login page without exposing database status or other details.

The Docker build context is the repository root. `.dockerignore` allows only
`Dockerfile`, `pom.xml` and `src/`, which are the files copied by the Dockerfile.
The Dockerfile builds with Maven and Java 25, then runs the Spring Boot jar with
Java 25. No Maven start command is needed in Render.

Configure these service variables in the Render dashboard. Do not put values in
GitHub, a Render build argument, or a shared log.

| Variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `DATABASE_URL` | Pooled Neon JDBC URL for the new database, `jdbc:postgresql://<pooled-host>/<database>?sslmode=require` |
| `DATABASE_USERNAME` | Dedicated Neon role name |
| `DATABASE_PASSWORD` | Dedicated Neon role password |
| `FLYWAY_DATABASE_URL` | Direct Neon JDBC URL for that same database, `jdbc:postgresql://<direct-host>/<database>?sslmode=require` |
| `TANDEM_REMEMBER_ME_KEY` | A unique, high-entropy random secret. Do not use the development default. |
| `TANDEM_ADMIN_EMAIL` | Initial Master Admin email for the empty database |
| `TANDEM_ADMIN_PASSWORD` | Initial Master Admin password, 12–72 UTF-8 bytes |

Set both initial admin variables together. The startup bootstrap creates the
administrator only if that email does not already exist. If either is absent,
the admin bootstrap is skipped. `PORT` is assigned by Render and should not be
manually set. `APP_TIME_ZONE` is optional and defaults to `Asia/Dhaka`.
`THYMELEAF_CACHE` is optional and is enabled by the production profile.
`FLYWAY_DATABASE_USERNAME` and `FLYWAY_DATABASE_PASSWORD` can override the
application role credentials, but should be omitted when Flyway and the app use
the same Neon role. `TANDEM_DEMO_PASSWORD` is only for the demo profile and
must not be set for this production service.

`UPLOAD_DIR` defaults to the container's `uploads` directory. That directory
does not persist across container replacement unless the service has a
persistent disk. Decide whether attachments must survive deploys before
launching. If so, add a Render persistent disk, mount it at `/var/data`, and set
`UPLOAD_DIR=/var/data/uploads`. Persistent disks affect deployment behavior and
service plan requirements, so this Blueprint leaves the disk choice to the
owner.

Spring Boot graceful shutdown is enabled in the production profile with a
20-second phase timeout. Render sends SIGTERM and allows 30 seconds by default.
The HTTP health check verifies that `/login` responds, while startup itself
must establish the database connection, run Flyway and pass Hibernate schema
validation.

## CORS and Android

The web application serves its pages and assets from the same origin, so it
does not need cross-origin browser access. A native Android app is not subject
to browser CORS rules. However, the Android client calls `/api/v1/...` using a
bearer-token contract, and the current Spring source tree has no matching
versioned API controllers. Pointing the Android build at the new Render URL
therefore does not provide working Android login or synchronization. That API
integration must be implemented and verified separately. Do not add permissive
CORS headers to compensate for missing routes.

Android build variables belong in Gradle properties or the local build
environment, not in Render. Set `TANDEM_API_BASE_URL` to the new HTTPS URL when
building an APK after the backend API contract exists. A release APK also
requires `TANDEM_FIREBASE_APP_ID`, `TANDEM_FIREBASE_API_KEY`,
`TANDEM_FIREBASE_PROJECT_ID`, `TANDEM_FIREBASE_SENDER_ID`,
`TANDEM_ANDROID_KEYSTORE_PATH`, `TANDEM_ANDROID_KEYSTORE_PASSWORD`,
`TANDEM_ANDROID_KEY_ALIAS`, and `TANDEM_ANDROID_KEY_PASSWORD`. The four Firebase
values are optional in a debug build. Signing values are for Android release
builds and must never be added to the repository or Render service.

## Manual dashboard steps

1. In Neon, create the new project and empty database, then copy direct and
   pooled endpoints for the same role and database.
2. Wait for a complete local application startup check. Do not create the
   Render service before this gate because creating it starts an initial
   deployment, which runs Flyway automatically.
3. After the local startup gate passes and you approve that initial production
   migration run, create `tandem-new` from the repository's `main` branch using
   `render.yaml`. Confirm `autoDeployTrigger: off` and provide the environment
   values before saving. Leave both old Render services unchanged.
4. Do not include database usernames or passwords in JDBC URLs when the
   separate Render variables supply them.
5. After the approved startup, check logs for all 18 migrations, Hibernate
   validation, successful application startup and a passing `/login` health
   check. Then test sign-in and basic web workflows.
6. Keep auto-deploy disabled until an intentional deployment workflow is
   selected. The repository's `main` branch already contains the project.

## Local verification evidence

The repository's deployment work should be checked using a disposable local
PostgreSQL cluster. Do not use Neon credentials for these commands.

```bash
mvn -q -Dtest=PersistentLoginCleanupTest test
PG_BIN="$PWD/target/recovery-db/install/bin" bash tools/recovery/run-migration-probe.sh
mvn -q -DskipTests package
```

The completed disposable database probe applied the 18 local migrations to a
clean database and synthetic V12 and V20 baselines. Hibernate validation
passed on the clean and upgraded schemas, and the persistence probes passed.
The independent package build passed. The `PersistentLoginCleanupTest` passed,
including Spring bean creation. The complete application startup, live `/login`
health request, and SIGTERM shutdown check remain unverified because of the
execution reviewer block described above. Docker is not installed in the
workspace, so the container image itself was not built. The Maven package and
Docker context file list were checked separately.

These local checks do not authorize a production migration or deployment.
