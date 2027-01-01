# User notification diagnosis

Date: 30 December 2026

## Device checks

Tested the connected Samsung SM-A207F on Android 11, signed in to a regular
user account. The installed package matched the local debug APK byte-for-byte.

- The Notifications screen loaded one unread item.
- Android reports TANDEM notifications allowed.
- Exact alarms and full-screen alerts report allowed.
- The work alert channel reports high importance.
- The app's local test alert was posted by Android on the work alert channel.
- Settings showed the task reminder interval as Off.
- Battery optimization exemption reports not allowed.
- The app recorded a successful server reminder poll at 11:18 on 30 December.
- Existing future work alerts were present in the user's schedule.

## Confirmed causes and limits

### Immediate push delivery is not configured

The installed APK matches the local debug APK. Its generated Firebase
configuration fields are empty. TandemApplication.configureFirebaseIfPresent
returns without initializing Firebase in that state, and
PushTokenRegistrationWorker exits without registering a token when no Firebase
app exists.

The backend has token registration and revocation endpoints, but no Firebase
Cloud Messaging sender. The current code therefore cannot send immediate
server push notifications. It relies on the Android app polling its inbox.

TandemApplication schedules that poll every 15 minutes with a connected-network
constraint. The user's most recent poll succeeded. Delivery can still be
delayed by Android scheduling and battery optimization, but the poll no longer
waits for Android to report that the battery is not low.

### Incomplete task reminders are disabled in this account

The account's Reminder interval setting is Off. The backend skips incomplete
task reminder generation when that value is zero. This setting does not disable
the notification inbox or the separate per-item work alerts.

## Recommended follow-up

1. Configure Firebase values in the build environment and provide an actual
   backend FCM sender before promising immediate push delivery.
2. Keep the 15-minute inbox poll as a fallback and make its delayed timing
   clear in the app.
3. If the user wants periodic incomplete-task reminders, choose an interval in
   Settings and save account preferences.
4. On this Samsung, consider allowing TANDEM to run without battery
   optimization if scheduled reminders are delayed.

No account data or reminder preferences were changed during this check.

## Follow-up verification

The periodic poll's `BatteryNotLow` requirement was removed, and its unique
WorkManager name was advanced so upgraded installs replace the older
battery-constrained job. Android unit tests and `assembleDebug` passed. The
updated debug APK installed over the connected phone's existing app without
clearing app data and launched successfully. On-device WorkManager inspection
confirmed the old battery-constrained poll was cancelled and the new poll was
enqueued with network required and battery-not-low disabled. A forced run of
the new job recorded a successful server check.

Verification command: `./gradlew --offline --no-daemon testDebugUnitTest
assembleDebug` (Android unit tests and debug APK build passed).

Immediate FCM delivery remains unverified and unavailable until Firebase
Android client configuration and backend sender credentials are supplied and
configured. The account's incomplete-task reminder interval remains Off; this
is a saved preference, not a device delivery failure, and was not changed.
