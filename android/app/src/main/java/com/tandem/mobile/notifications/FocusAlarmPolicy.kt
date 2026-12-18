package com.tandem.mobile.notifications


internal fun shouldPlayFocusAlarm(
    requestedSessionId: Long,
    currentSessionId: Long?,
    pendingSessionId: Long?,
    timerDue: Boolean,
    alreadyHandled: Boolean
): Boolean = !alreadyHandled && timerDue && currentSessionId == requestedSessionId && pendingSessionId == requestedSessionId

internal fun alarmTriggerAtMillis(nowMillis: Long, delaySeconds: Long): Long =
    nowMillis + delaySeconds.coerceAtLeast(0L) * 1_000L

internal fun shouldUseExactAlarm(sdkInt: Int, exactPermissionGranted: Boolean): Boolean =
    sdkInt < 31 || exactPermissionGranted

internal fun focusVerificationRetryMillis(attempt: Int): Long =
    (60_000L shl attempt.coerceIn(0, 4)).coerceAtMost(15 * 60_000L)
