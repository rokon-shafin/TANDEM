# Release verification

## Latest checkpoint

### Own map marker investigation

- The connected phone reported two shared locations, a fresh local fix and no
  location-service or upload warnings in the inspected log window.
- The map's location camera and self marker previously depended on the
  MapLibre style layers. The update adds a separate on-screen self marker,
  starts following the signed-in member, and identifies when only a local fix
  is available.
- Android unit tests and debug APK assembly passed after the change.
- Installing the updated APK on the connected device was blocked by the
  automatic review because it would replace the installed
  `com.tandem.mobile` package. Physical confirmation of the new marker is
  pending approval to update that installed app.

### Reminder follow-up

- Six Android reminder test classes passed, with 54 tests and no failures.
- Nine backend reminder and task test classes passed, with 52 tests and no
  failures or skips.
- A separate Xiaomi test installation displayed a synthetic weekly alert.
  The following week's occurrence was retained.
- Offline Done left a pending completion and canceled all three synthetic
  phases. Offline Snooze retained three scheduled phases. These checks did
  not submit a real completion to the backend.
- Physical reboot was attempted with a timed synthetic snooze. No delivery
  or boot-recovery event was observed before opening the app. The subsequent
  app launch failed in the test harness, so reboot restoration remains
  inconclusive. The unmodified test installation was reinstalled afterward.
- Wi-Fi and mobile-data settings were restored. The original app installation
  was left in place.

### Earlier checkpoint

- Android unit tests and debug assembly passed.
- Backend Maven tests passed, with 343 tests and no failures or skips.
- The connected Xiaomi M2101K6P opened all five main tabs on a separate
  test installation. The planner heading and location freshness status appeared.
- The offline banner appeared with Wi-Fi and mobile data disabled. Both
  connectivity settings were restored afterward.
- A test work alert appeared. An offline task save retained the draft and
  offered retry. The draft was canceled before restoring connectivity.
- Release Kotlin compilation passed. Release APK assembly failed because
  the release signing configuration lacked a keystore file.
- Reboot, recurring alert, Done and Snooze delivery on hardware remain
  unverified in this checkpoint.

## Functional checks

- Run `cd android && ./gradlew testDebugUnitTest assembleDebug`.
- Run `mvn -B -ntp test` from the repository root.
- On a connected Android device with a signed-in test installation, run
  `python3 tools/android_navigation_smoke.py --package com.tandem.mobile.testdevice`.
  The script opens the main tabs without submitting forms. Its coordinate
  fallback assumes the current five-tab layout when Compose reports empty bounds.
- Check task and planner editing with connectivity unavailable. A failed save
  should leave the editor and its inputs available for retry. Ordinary edits
  are not automatically queued for later synchronization.
- In Settings, send a test work alert and inspect the last server reminder
  check. Test real recurring alerts, Done and Snooze across a reboot on a
  dedicated device and test account before release.

## Operational checks

- Review backend logs and request failure rates in the hosting dashboard
  during rollout. Investigate sustained errors and latency increases.
- Review Android crash reports in the distribution console when available.
  Configure a crash reporting service separately if distributing outside a
  console that provides crash reports.
- Check reminder poll health and pending completion failures in Android
  Settings. Track repeated delivery failures separately from notification
  permission or battery restrictions.
- Confirm monitoring ownership and alert routing before production rollout.
  No external monitoring service is provisioned by this repository.

## Release limitations

Cached reads and retained editor inputs do not provide a general durable
offline write queue. Synchronization cursors, tombstones and conflict resolution
for all modules remain separate work. Validate release signing and push delivery
with the configured release environment before publishing.
