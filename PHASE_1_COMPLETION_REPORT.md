# Phase 1 — durable reminder completion

## Implementation

Done now commits a completion record before canceling the occurrence's remaining alarms and posted phases. The record contains the item key, occurrence date, account identifier, operation ID and delivery state. The scheduler and fire receiver consult the record to prevent pending or failed completions from generating more alerts.

WorkManager submits the recorded operation ID on every attempt. I/O failures, HTTP 408/429 and 5xx responses retry. HTTP 409 retries up to eight attempts. Permanent failures remain in the ledger and offer Retry through a notification and the Work alerts settings card. Successful delivery marks the record synchronized and cleans up alarms and the retry notification. A short receipt remains for 24 hours to absorb delayed duplicate taps. Explicit rescheduling starts a new completion cycle.

Startup, sign-in and the existing boot receiver reconstruct pending work. Existing queued work from the previous implementation is also accepted. Dismiss continues to close the notification without completing the source record.

## Components

- `ReminderCompletionStore.kt` contains the persistent ledger and delivery transitions.
- `ReminderCompletionWorker.kt` handles delivery, recovery and retry notifications.
- `WorkReminderScheduler.kt` cancels matching occurrence phases and suppresses pending alerts.
- `WorkReminderReceiver.kt` handles Done and Retry.
- `WorkspaceRepository.kt` submits the persisted operation ID.
- `TandemApplication.kt`, `MainActivity.kt` and `FocusAlarmBootReceiver.kt` invoke recovery.
- `WorkReminderControls.kt` exposes failed completions for retry.
- `ReminderCompletionLedgerTest.kt` exercises the functional state transitions.

## Verification

From `android/`:

```bash
./gradlew :app:testDebugUnitTest --offline --tests 'com.tandem.mobile.notifications.ReminderCompletionLedgerTest' --tests 'com.tandem.mobile.notifications.WeeklyReminderPolicyTest' --tests 'com.tandem.mobile.notifications.ReminderSourceTest' --tests 'com.tandem.mobile.notifications.WorkReminderPolicyTest' --tests 'com.tandem.mobile.ui.WorkAlertTimesTest' :app:assembleDebug
```

Build successful. All 22 selected tests passed, with zero failures, errors or skips. The new ledger tests simulate online and offline responses, multiple phases, duplicate Done, reopening persisted state, boot recovery, permanent failure and response loss. The debug APK is at `android/app/build/outputs/apk/debug/app-debug.apk`.

## Limitations

- Persistence and recovery are tested with a serialized in-memory backing store. Actual WorkManager delivery, Android alarm cancellation and reboot require device or instrumentation verification.
- No device was connected according to `adb devices -l`. Physical reboot, offline operation and live server response-loss behavior remain unverified.
- Account-switching security-boundary tests were not performed. The worker retains the existing account check and recovery selects the active account's records.
- General offline mutation reconciliation and conflict handling remain outside this phase.

## Working tree

Existing changes and the intentional `circuit-diagram.svg` deletion were preserved. No commit, push or deployment was performed.
