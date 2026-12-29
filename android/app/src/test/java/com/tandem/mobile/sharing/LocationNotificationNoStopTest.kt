package com.tandem.mobile.sharing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The location-sharing notifications must never stop sharing from the shade.
 *
 * <p>The foreground-service notification and the boot-resume reminder are
 * quiet, visible notices only: no action buttons and no swipe-to-stop
 * handler, so an accidental tap or swipe cannot end sharing. Tapping either
 * one opens the Location screen (EXTRA_OPEN_LOCATION), where pause/stop is
 * a deliberate in-app control. This test reads the production sources,
 * following AccessMatrixKeyContractTest, because a notification action is
 * invisible to ordinary unit tests.
 */
class LocationNotificationNoStopTest {
    @Test fun foregroundSharingNotificationHasNoStopControl() {
        val source = source("sharing/LocationSharingService.kt")
        assertNoShadeStopControl(source)
        // Still visible and quiet, and tapping opens the Location screen.
        assertTrue(source.contains(".setContentIntent(open)"))
        assertTrue(source.contains("MainActivity.EXTRA_OPEN_LOCATION"))
        assertTrue(source.contains(".setOngoing(true)"))
        assertTrue(source.contains(".setSilent(true)"))
        assertTrue(source.contains("NotificationCompat.PRIORITY_LOW"))
        assertTrue(source.contains("NotificationManager.IMPORTANCE_LOW"))
    }

    @Test fun bootResumeReminderHasNoStopControl() {
        val source = source("notifications/FocusAlarmBootReceiver.kt")
        assertNoShadeStopControl(source)
        // Tapping opens the Location screen to resume or stay paused.
        assertTrue(source.contains(".setContentIntent(open)"))
        assertTrue(source.contains("MainActivity.EXTRA_OPEN_LOCATION"))
        assertTrue(source.contains(".setSilent(true)"))
        assertTrue(source.contains("NotificationCompat.PRIORITY_LOW"))
    }

    private fun assertNoShadeStopControl(source: String) {
        assertFalse("notification action button", source.contains("addAction"))
        assertFalse("swipe-to-stop handler", source.contains("setDeleteIntent"))
        assertFalse("swipe-to-stop handler", source.contains("deleteIntent"))
        assertFalse("stop intent action", source.contains("ACTION_STOP"))
        assertFalse("stop intent action", source.contains("STOP_LOCATION"))
    }

    /** Locates a production source regardless of the directory tests run from. */
    private fun source(relative: String): String {
        val candidates = listOf(
            File("src/main/java/com/tandem/mobile/$relative"),
            File("app/src/main/java/com/tandem/mobile/$relative")
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Cannot locate $relative")
        return file.readText()
    }
}
