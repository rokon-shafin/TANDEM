package com.tandem.mobile.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkReminderPrivacyTest {
    @Test fun onlyTheOwningAccountSeesAReminder() {
        assertTrue(reminderBelongsTo(42L, 42L))
        assertFalse(reminderBelongsTo(42L, 7L))
    }

    @Test fun loggedOutOrExpiredSessionSeesNothing() {
        assertFalse(reminderBelongsTo(42L, null))
        assertFalse(reminderBelongsTo(42L, 0L))
    }

    @Test fun legacyUnboundRemindersAreNeverShown() {
        assertFalse(reminderBelongsTo(0L, 42L))
        assertFalse(reminderBelongsTo(0L, null))
    }
}
