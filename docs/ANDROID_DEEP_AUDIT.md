# Android deep audit

**Review date:** 2026-12-18  
**Method:** Static review of `android/app/src/main/**`, unit test inventory, manifest, Gradle configuration, and the existing API architecture report. No emulator/device was used. No Android build/test has run yet.

## Application structure and state

`MainActivity` hosts the Compose app and most screens/dialogs in one large file. `WorkspaceModule.kt` defines module/navigation visibility and back behavior; `AppViewModel` exposes workspace state and coordinates repository calls. `TandemApplication` manually creates `TokenVault`, Room cache, `ApiClient`, and `WorkspaceRepository`; there is no DI container. UI state is a mix of Compose state and ViewModel state. Source review does not establish device performance or lifecycle correctness.

The feature set includes Today, Tasks, Goals, Planner, Calendar, Habits, Focus, Insights, Notifications, User Management, Settings, and More. `WorkspaceRepository` is the data boundary. The Android client currently has no compatible backend REST implementation in this workspace (see `API_ARCHITECTURE_INVESTIGATION.md`).

## Offline cache and sync

`CacheDatabase.kt` defines Room database `TandemCacheDatabase`, version 1, with module cache rows keyed/scoped by account, owner, module, and record identifier. `AccountCache` replaces/clears module data and applies a 15-minute freshness rule to cross-user cache access. Logout clears account cache. The only explicitly identified network-failure fallback is `WorkspaceRepository.tasks`, and it catches `IOException`; Retrofit HTTP errors such as `HttpException` do not take that fallback path. Other reads/mutations are online-first. There is no durable mutation outbox, conflict resolution, tombstone/version sync, or general offline mode in the inspected code. These limits make synchronization incomplete even if the API existed.

## Authentication and request processing

`ApiClient` attaches a stored bearer token to normal calls and refreshes after 401; `AuthenticationFlow` bounds login/bootstrap waits; `TokenVault` encrypts tokens using Android Keystore AES/GCM and stores ciphertext in SharedPreferences. `WorkspaceRepository.login` validates and persists the token response. Logout best-effort revokes FCM token and API session, then clears local account cache and tokens. Because the backend contains only session/form auth and no `/api/v1` routes, end-to-end authentication is not currently supported by the inspected server source.

## Focus completion alarm, notification, and audio

`MainActivity.WorkspaceScreen` observes the current focus session and invokes `FocusTimerNotificationWorker.schedule`. Despite its name, this helper schedules `FocusAlarmScheduler` with `AlarmManager`; it does not enqueue WorkManager. `FocusTimerNotificationWorker.doWork()` exists but no enqueue reference was found, so this worker is currently unused through the app's scheduling path.

`FocusAlarmScheduler` persists one pending session and trigger time in private preferences, uses `RTC_WAKEUP`, and calls `setExactAndAllowWhileIdle` when allowed. On Android 12+ it falls back to `setAndAllowWhileIdle` when precise alarm access is unavailable or a `SecurityException` occurs. It also persists handled state and bounded verification retries. `FocusAlarmBootReceiver` listens for `BOOT_COMPLETED` and exact-alarm permission changes and reschedules a pending alarm.

`FocusAlarmReceiver` starts `FocusAlarmPlaybackService` as a foreground service at alarm time. If Android rejects the start, it attempts a fallback notification and schedules retry. `FocusAlarmPlaybackService` validates the session with the API before playback, posts an ongoing notification with Dismiss control, holds a partial wake lock while verifying/playing, and uses the selected sound. The manifest declares `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`, `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, and `POST_NOTIFICATIONS`; playback service type is `mediaPlayback`. Dismissal marks a session handled and stops playback. MainActivity also marks a superseded focus session handled and cancels its alarm when focus state changes.

These source-level protections are confirmed; actual delivery is not. Relevant unverified conditions include exact-alarm revocation, notification denial, force-stop behavior, Android 14+ foreground-service restrictions, reboot/process death, permission-change timing, clock/time-zone changes, offline verification, audio focus/DND, battery saver, and OEM background limits. `FocusAlarmSettings` explains precise-alarm and Xiaomi/Redmi battery settings and provides settings links, but does not prove behavior on those devices. The app targets SDK 35.

## Background notifications and reboot

`TandemApplication.onCreate` enqueues unique periodic `NotificationPollWorker` work at the platform minimum 15-minute interval with CONNECTED and BATTERY_NOT_LOW constraints. Android/WorkManager may defer this further. It cancels a prior work name and enqueues a versioned name. FCM token registration is separately enqueued by `PushTokenRegistrationWorker`; `TandemMessagingService` gates delivery against the active account and a local delivery ledger. Background polling is best effort and is not a real-time guarantee. Task/planner reminders originate in backend scheduled notification generation and reach the Android client via push/poll; no separate local AlarmManager reminders for planner/task due times were found.

The focus completion alarm has explicit boot rescheduling. General periodic WorkManager work relies on WorkManager persistence; app-level behavior after force-stop, credential changes, or reboot was not device-tested. `POST_NOTIFICATIONS` is runtime-required on Android 13+, and precise alarms may be inexact if access is denied.

## Tests and crash/performance evidence

Existing Android JVM tests include `AuthenticationApiClientIntegrationTest`, `AuthenticationNetworkContractTest`, `FocusAlarmPolicyTest`, `NotificationDeliveryPolicyTest`, `AuthenticationFlowTest`, `NavigationLoadPolicyTest`, `WorkspaceModuleVisibilityTest`, `FocusTimerSupportTest`, and planner/settings/notification/insights support tests. No `androidTest` source directory was found. These are code-level JVM tests, not device/OEM alarm verification. Historical `TEST_REPORT.md` figures and prior Gradle XML are stale evidence; fresh results are pending Stage F.

No crash report, ANR trace, memory profile, or physical-device test result was found in the available evidence. MainActivity's concentration of UI code and synchronous list rendering patterns merit review, but no measured jank or crash is claimed. Potential races around concurrent ViewModel work flags and lifecycle re-entry remain unverified without targeted tests.

## Confirmed findings vs unverified areas

**Confirmed from source:** Android declares 74 `/api/v1` endpoints; there is no matching backend route in this workspace. Focus alarm scheduling, permission fallback, foreground playback, retry, and boot rescheduling are implemented in source. Notification polling is constrained periodic WorkManager work. Room cache is limited and task fallback catches IO errors. The named FocusTimerNotificationWorker is not enqueued by its scheduling helper.

**Unverified:** real API connectivity, login/session refresh against a server, alarm timing and playback on devices, reboot restoration success, FGS acceptance by each OS/OEM, notification behavior when permission is denied, process-death and force-stop scenarios, offline sync correctness beyond inspected task fallback, crash/performance rates, and battery impact.

## Recommended Android work order (not implemented)

1. Establish a compatible staging API contract and auth flow before interpreting client HTTP failures as Android defects.
2. Run current JVM unit tests, then add emulator/device tests for login/refresh, account switching, process death/reboot, exact-alarm denied/allowed, POST_NOTIFICATIONS denied/allowed, FGS starts, offline verification, and dismissal.
3. Decide whether `FocusTimerNotificationWorker` should be removed/renamed or genuinely scheduled; document AlarmManager ownership clearly.
4. Define durable offline mutation/sync semantics and consistent cache fallbacks after API availability.
5. Split MainActivity by screen and use lifecycle-aware state collection; profile before optimizing lists or work concurrency.
6. Test on supported Android versions and representative OEM power-management behavior before promising alarm delivery.
