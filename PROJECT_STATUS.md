# Project status

Audit date: 2026-12-18. The application source was changed in the remediation pass that followed this audit; the sections below record the audit state and then the current verified state.

## Repository state

- Git history contains only `a9e9573 baseline`. There are no Phase 0, Phase 1, or Phase 2 commits.
- The working tree contains staged report moves, unstaged documentation edits and circuit-file deletions, many uncommitted Java/test modifications from prior attempts, new Java files, cleanup notes, and an untracked `.vscode/` directory.
- Generated `target/` and Android build outputs are ignored.
- Java 25 and Maven 3.9.12 are available. Node 24 is available and npm is missing.

## Overall assessment

The baseline is a substantial Spring Boot/Thymeleaf/JPA/Flyway application plus an Android Kotlin/Compose client. The Android focus alarm subsystem is comparatively developed, with exact-alarm fallback, retry, verification, notification playback and reboot restoration; real device/OEM behavior is not established by source inspection.

## Current verified state

`mvn -o test` reports **68 tests, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS**.

Fixed in the remediation pass:

- Restored a green build. `PrimaryNavigationTest` and `DashboardRenderingTest` now assert the redesigned Overview layout instead of the pre-redesign markup, and `AuthenticationWebFlowTest` mocks `RegistrationRateLimiter`, which a `@WebMvcTest` slice does not component-scan.
- Fixed a confirmed CSP regression: the Overview greeting `<script>` was inline while `script-src 'self'` forbids it, so the browser refused to run it. The script now lives at `/js/overview-greeting.js`, and the policy adds `style-src-attr 'unsafe-inline'` for the dynamic progress widths that inline styles require.
- Restored reachability for `/capture`, `/weekly`, `/challenges`, `/learn`, `/knowledge`, and `/shutdown`, which the Overview redesign had removed from every navigation surface. They are listed under "Workspace tools" in System Management behind their existing feature checks.
- Stopped orphaned attachment files: the bytes are copied before the insert, a failed insert deletes the file, and a rollback removes it through transaction synchronization.
- Removed the hardcoded `Asia/Dhaka` timezone from five call sites and introduced `TimeZoneResolver`, which resolves the zone per account and falls back to the configured `app.time-zone`. That property was previously configured but never read.
- Made `RegistrationRateLimiter` accept an injected `Clock`, matching `LoginRateLimiter`.
- Synced README, ARCHITECTURE, BLOCKERS, and CODEBASE_AUDIT with the verified test count and migration range (V1–V12 and V20).

## Still open

The largest gap is unchanged: the Android client targets roughly 70 `api/v1/**` endpoints and the backend exposes none of them, so the mobile app cannot function against this server. That needs a product decision, not more code churn.

Also outstanding: the uncommitted mixed work (a clean checkout of `baseline` does not compile because `AuditAttribution.java`, `RegistrationRateLimiter.java`, and `ExpiredRememberMeCleanup.java` are untracked), the AuditAttribution entity-to-column mapping against a real database, security session invalidation on password change, the process-local rate limiter under multiple instances, the Study Notebook subsystem, Android device-specific behavior, and any browser or Lighthouse acceptance evidence.

See [IMPLEMENTATION_CHECKLIST.md](IMPLEMENTATION_CHECKLIST.md), [BLOCKERS.md](BLOCKERS.md), and [CODEBASE_AUDIT.md](CODEBASE_AUDIT.md).
