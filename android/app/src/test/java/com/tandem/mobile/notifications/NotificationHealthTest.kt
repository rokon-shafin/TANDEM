package com.tandem.mobile.notifications

import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHealthTest {
    @Test fun forbiddenPollIsSurfacedWithAdminFix() {
        val health = PollHealth(7L, 1000L, pollOutcomeForHttp(403), 403)
        val message = pollHealthMessage(health, 7L)
        assertTrue(message!!.contains("403"))
        assertTrue(message.contains("Master Admin"))
        // Another account never sees this account's poll state.
        assertNull(pollHealthMessage(health, 99L))
        assertNull(pollHealthMessage(PollHealth(7L, 1000L, PollOutcome.OK), 7L))
        assertNull(pollHealthMessage(null, 7L))
    }

    @Test fun httpOutcomesMap() {
        assertEquals(PollOutcome.OK, pollOutcomeForHttp(200))
        assertEquals(PollOutcome.UNAUTHORIZED, pollOutcomeForHttp(401))
        assertEquals(PollOutcome.FORBIDDEN, pollOutcomeForHttp(403))
        assertEquals(PollOutcome.ERROR, pollOutcomeForHttp(500))
    }

    @Test fun channelImportanceHealth() {
        assertEquals("off", channelImportanceLabel(NotificationManager.IMPORTANCE_NONE))
        assertEquals("low (silent)", channelImportanceLabel(NotificationManager.IMPORTANCE_LOW))
        assertEquals("not created yet", channelImportanceLabel(null))
        assertFalse(channelHealthy(NotificationManager.IMPORTANCE_NONE, NotificationManager.IMPORTANCE_DEFAULT))
        assertFalse(channelHealthy(NotificationManager.IMPORTANCE_LOW, NotificationManager.IMPORTANCE_HIGH))
        assertTrue(channelHealthy(NotificationManager.IMPORTANCE_HIGH, NotificationManager.IMPORTANCE_HIGH))
        assertTrue(channelHealthy(null, NotificationManager.IMPORTANCE_HIGH))
    }
}
