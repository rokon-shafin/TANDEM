# TANDEM recovery audit — Android client and release readiness

**Review date:** 2026-12-18  
**Method:** Static inspection of Android Gradle configuration, manifest, and client source inventory; no build/device/network activity.

## Observed client

The workspace contains a native Kotlin/Jetpack Compose Android app with Retrofit/OkHttp networking, Room cache, DataStore preferences/token components, WorkManager jobs, and Firebase Messaging components. The manifest disables backup, disallows cleartext traffic, and declares notification, alarm, boot, wake-lock, and foreground media playback permissions. The app is therefore materially beyond the older `MOBILE_ROADMAP.md`, which says no Android app exists; that roadmap is stale relative to this workspace.

`android/app/build.gradle.kts` declares application ID `com.tandem.mobile`, min SDK 26, target/compile SDK 35, and release checks for a valid public HTTPS API URL, Firebase app/project credentials, and signing keystore settings. When no API URL is configured, both debug and release configuration resolve to `https://tandem-8o56.onrender.com/`. Release defaults can therefore target a live service; this is a release configuration risk requiring explicit endpoint review.

## Recovery risks and checks

1. **Backend compatibility:** The Android API interface declares many routes; server-side support and auth semantics must be reconciled in the backend audit.
2. **Endpoint targeting:** Require an explicit reviewed staging/production URL for release builds; inspect the resulting BuildConfig and packaged artifact before distribution.
3. **Secrets and signing:** Firebase values and signing credentials are supplied by Gradle/environment properties. Confirm no credentials are embedded in tracked files, build logs, or artifacts; use managed CI secret storage.
4. **Local cache privacy:** Inspect account scoping, logout clearing, grant-revocation invalidation, and cache encryption/backup behavior. The manifest disables app backup, but this alone does not establish database encryption or correct cache invalidation.
5. **Notification behavior:** Validate permission denial, reboot rescheduling, exact-alarm availability, duplicate delivery prevention, invalid push tokens, logout, and account switching on supported Android versions.
6. **Release artifact:** No APK/AAB signing, install, upgrade, minification, or device/network test was run in this audit.
7. **Version targeting:** SDK and dependency declarations are source facts; current Play policy compliance and dependency compatibility were not assessed.

## Required isolated verification

- Build debug and release variants from a trusted source revision with controlled dependencies.
- Point a staging build only to a disposable/staging backend and synthetic accounts; verify login, refresh rotation, logout, sessions, offline read cache, account switching, and representative module flows.
- Test notifications and alarms across permission states, process death, reboot, and API levels 26 through the currently supported target range.
- Confirm release URL, Firebase config, signing identity, minification, exported components, and manifest permissions from the packaged artifact.
- Verify that logout/revocation clears tokens and account-scoped cached data and that the client cannot use stale cached grants to authorize a server operation.

No Android source, Gradle configuration, or manifest was modified. No Gradle task, emulator, device, or external API was used.
