package com.tandem.mobile.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusAlarmPolicyTest {
    @Test fun completionAlarmOnlyPlaysForCurrentDueAndPendingSession() {
        assertTrue(shouldPlayFocusAlarm(8, 8, 8, timerDue = true, alreadyHandled = false))
        assertFalse(shouldPlayFocusAlarm(8, 7, 8, timerDue = true, alreadyHandled = false))
        assertFalse(shouldPlayFocusAlarm(8, 8, null, timerDue = true, alreadyHandled = false))
        assertFalse(shouldPlayFocusAlarm(8, 8, 8, timerDue = false, alreadyHandled = false))
        assertFalse(shouldPlayFocusAlarm(8, 8, 8, timerDue = true, alreadyHandled = true))
    }

    @Test fun triggerTimeUsesPersistedAbsoluteTimeAndClampsNegativeDelay() {
        assertEquals(15_000L, alarmTriggerAtMillis(10_000L, 5L))
        assertEquals(10_000L, alarmTriggerAtMillis(10_000L, -5L))
    }

    @Test fun exactAlarmFallsBackWhenPermissionIsUnavailableAndUsesExactApiWhenGranted() {
        assertTrue(shouldUseExactAlarm(30, false))
        assertFalse(shouldUseExactAlarm(31, false))
        assertTrue(shouldUseExactAlarm(31, true))
    }

    @Test fun transientFocusVerificationRetriesBackOffAndAreCapped() {
        assertEquals(60_000L, focusVerificationRetryMillis(0))
        assertEquals(120_000L, focusVerificationRetryMillis(1))
        assertEquals(900_000L, focusVerificationRetryMillis(4))
        assertEquals(900_000L, focusVerificationRetryMillis(20))
    }
}
