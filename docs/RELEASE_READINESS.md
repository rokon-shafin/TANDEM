# Release readiness and operator setup

This note records the release-blocker work on `fix/release-blockers`. It does
not mean production was changed. No Render service or database was synced,
deployed, or migrated during this work. The working branch started at
`83f6f70` (`origin/main`).

## Account sharing and CRUD rights

Cross-account visibility now requires an explicit visibility grant. The
administration sharing screen exposes the supported modules and keeps
View/Create/Edit/Delete as separate rights. The server enforces each write
operation. As confirmed by the owner, Create is only available for the
requesting user's own account; selecting another account as a data owner never
grants permission to create records there. Existing explicit visibility grants
are backfilled by V42; V41 initializes the three new write rights as false, so
the migration does not broaden Create/Edit/Delete.

The Master Admin remains unrestricted in server policy. The change is additive
and uses new Flyway files V40–V43. V43 expands the database check constraint to
include every current `SharingType`; without it, the old V33 constraint would
reject saves for GOALS, ROUTINE, JOURNAL, and other newly shared modules.
Before applying it to an established
database, verify that its Flyway history is compatible with this repository.
The older deployment notes in this repository describe migration histories
that differed from one another; this branch does not establish the current
production history. A code rollback does not reverse schema changes. Do not
remove or edit these migration files after any environment applies them.

## Authentication and account changes

Mobile access tokens now have a separate persisted expiry and are checked
against it. The migration expires currently issued access tokens so clients
refresh through the normal refresh-token route. Refresh sessions retain their
existing lifetime and grace behavior.

Android logout stores the old refresh token in an encrypted durable queue
before clearing the active account. WorkManager retries revocation using that
captured token and does not attach or refresh credentials from a newly selected
account. Pending logout operations survive process restart and are re-enqueued
when the application starts.

## Android CI and release signing

Debug CI tests and builds use the staging endpoint
`https://tandem-staging-r9pw.onrender.com/`. A debug build cannot use the
production API. CI does not publish debug APKs. It only builds a production
release when all eight secrets below exist, and only publishes that release
from a passing `main` build. This branch's workflow will not publish an APK.

Required GitHub Actions secrets:

| Secret | Value |
|---|---|
| `TANDEM_ANDROID_KEYSTORE_BASE64` | Base64 of the existing release keystore |
| `TANDEM_ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `TANDEM_ANDROID_KEY_ALIAS` | Signing key alias |
| `TANDEM_ANDROID_KEY_PASSWORD` | Signing key password |
| `TANDEM_FIREBASE_APP_ID` | Firebase Android app ID |
| `TANDEM_FIREBASE_API_KEY` | Firebase app API key |
| `TANDEM_FIREBASE_PROJECT_ID` | Firebase project ID |
| `TANDEM_FIREBASE_SENDER_ID` | Firebase messaging sender/project number |

Keep the keystore and passwords outside Git. Releases must use the same signing
key as the APK already installed on users' phones. If that key is unavailable
or differs from the existing app signature, Android cannot update the
installed app in place; affected users must uninstall and install the new
signed APK, which can remove app-local data. Check the existing signing
certificate before setting these secrets or distributing an APK.

## Update-check token

The backend reads `TANDEM_GITHUB_UPDATE_TOKEN`. Add a fine-grained GitHub
personal access token to the Render service's secret environment variables,
restricted to repository `rokon-shafin/TANDEM` with **Contents: Read-only**.
Do not add the value to source control, a build argument, or a log. Redeploy
through the approved release process after setting it. The update check is
designed to report an actionable configuration error when the token is absent.
The live Render setting was not changed here.

## Push notifications

Backend FCM delivery is disabled safely unless the Render service receives
`TANDEM_FIREBASE_SERVICE_ACCOUNT_JSON` containing the Firebase service-account
JSON for the same project as the Android app. Grant that service account the
Firebase Cloud Messaging send permission. Do not put the JSON in Git or print
it in support logs. The backend sends only the account ID and in-app
notification ID; Android fetches notification content through the authenticated
API. Tokens reported as unregistered are revoked. Android checks the OS
notification permission before registering or re-registering a token.

Until the Android Firebase values and backend service-account secret are
configured, push delivery is not available. Android local alarms and periodic
authenticated polling are separate delivery paths. Device-level notification
permission behavior has not been re-tested as part of this branch work.

## Attachment storage — owner choice required

Attachment bytes currently use `UPLOAD_DIR` on local disk. Render service
filesystem changes are lost on restart/redeploy without persistent storage.
No attachment-storage provider has been implemented or configured because the
owner must choose one first.

Prices below were checked on 2027-01-02; provider prices and billing rules may
change. These are storage/request charges only and exclude application work,
tax, other cloud services, and usage over free allowances.

| Option | Practical fit | Published cost notes |
|---|---|---|
| Cloudflare R2 Standard | Object storage; TANDEM would need an S3-compatible storage adapter and private, signed upload/download access. | 10 GB-month, 1 million Class A operations, and 10 million Class B operations included monthly. New pay-as-you-go subscriptions from 2027-01-01 list `$0.0185/GB-month` after the free allowance; egress is free. [R2 pricing](https://developers.cloudflare.com/r2/pricing/) |
| Render persistent disk | Least architectural change because existing file-path code can keep writing to a mounted directory. Tied to a service instance, so multi-instance scaling and deploy strategy need care. | Render lists `$0.25/GB-month`; the service plan/compute is separate and can be paid. [Render pricing](https://render.com/pricing), [disk behavior](https://render.com/docs/disks) |
| Amazon S3 | Mature object storage with lifecycle and access controls; requires an adapter and private object access. | Region-specific storage, requests, retrieval, and data transfer charges; estimate for the chosen region and workload using the [S3 pricing page](https://aws.amazon.com/s3/pricing/). |

No bucket, disk, account, or paid resource was created. Implementation is
blocked until the owner selects an option.

## Reminder recovery and hosting

`ReminderScheduler` runs each minute. `ReminderRecoveryService` persists a
watermark per reminder kind and advances it in the same transaction as recovery
delivery. It processes at most one day per batch and seven batches per tick;
`NotificationService` uses stable dedupe keys. Unit tests cover failure without
cursor advance, multi-day catch-up, and continuation when one reminder kind
fails.

Those checks do not make a sleeping process run. Render's free web service can
sleep while idle, so its in-process scheduled recovery is paused until the
service wakes. On wake, backlog recovery resumes in bounded batches. Android
local alarm restoration is separate; no physical-device reboot/force-stop test
was performed here. A paid always-on service or an external durable scheduler
would be needed for predictable server-side timing. No plan was changed or
chosen.

## Render Blueprint and database version

`render.yaml` now names `TANDEM`, points to
`https://github.com/rokon-shafin/TANDEM.git`, and uses
`autoDeployTrigger: checksPass`. The YAML was edited only in the checkout; it
was not synced to Render. The connected production service still has its
dashboard configuration until an authorized operator changes it. Set its
auto-deploy policy to **After CI Checks Pass** through the normal review and
deployment process.

The Maven-managed Flyway version is pinned to 13.15.0 to support PostgreSQL
18. The repository's disposable PostgreSQL 18 migration inventory probe
validated all 36 migrations on an empty database and separately upgraded a
synthetic V39 schema with pre-existing session and explicit grant/revoke rows
through V40–V43. It checked expiry, non-widening CRUD defaults, grant/revoke
backfill, and every newly added module type. No connected database was used.
A synthetic old-schema upgrade is not proof that the real production
database has compatible history or data. Inspect an authorized, redacted
Flyway history export before any production migration.

The stale Railway URL in the Android release-build error was replaced with the
configured production Render URL. This does not verify that the live service
or database is healthy.

## Remaining gates

- Finish all backend, Android, lint, and package checks recorded in the
  verification table below after this work completes.
- The connected GitHub repository and CI must pass on the pull request branch.
- Configure the GitHub update token and Firebase secrets outside Git.
- Confirm the Android release keystore matches the installed production app.
- Select attachment storage before implementation.
- Choose an always-on scheduling approach if predictable server reminder
  timing is required.
- Inspect the production Flyway history before merging migrations.
- Review the pull request and migration rollback plan; merge and deployment
  require owner approval.

## Verification record

| Check | Command / evidence | Result |
|---|---|---|
| Backend full test suite | `mvn -B -ntp test` | Passed: 352 tests, 0 failures/errors/skips |
| Android unit tests | `TANDEM_API_BASE_URL=https://tandem-staging-r9pw.onrender.com ./gradlew --offline --no-daemon testDebugUnitTest lintDebug assembleDebug` | Passed: 306 tests, 0 failures/errors/skips |
| Android lint and debug APK | Same command as above | Passed: 0 errors, 129 warnings; debug APK assembled for staging |
| Backend package | `mvn -B -ntp package` | Passed; executable Spring Boot jar produced |
| Flyway empty + V39 upgrade probe | `PG_BIN=/usr/lib/postgresql/18/bin bash tools/recovery/run-migration-inventory.sh` | Passed: validated all 36 migrations on empty PostgreSQL 18 and synthetic V39 upgrade through V43 |
| Signed Android release | Requires signing and Firebase secrets | Not run; GitHub repository Actions secrets list was empty |
| Production schema compatibility | Requires authorized Flyway history evidence | Not run; production DB untouched |
| Device integration | Requires hardware and install/account setup | Not run |
