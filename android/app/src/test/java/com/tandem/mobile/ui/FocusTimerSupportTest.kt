package com.tandem.mobile.ui

import com.tandem.mobile.data.FocusDto
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class FocusTimerSupportTest {
    private fun session(type: String = "FOCUS", started: String = "2026-01-01T10:00:00Z", paused: String? = null,
                       pausedSeconds: Int = 0, planned: Int = 1500, completed: String? = null, elapsed: Int = 0) =
        FocusDto(1, 2, "Owner", type, planned, elapsed, started, completed, paused, pausedSeconds, null, null, null, 0)

    @Test fun runningClockAndProgressUseServerStartTimestamp() {
        val clock = focusClock(session(), Instant.parse("2026-01-01T10:10:00Z"))
        assertEquals(600L, clock.elapsedSeconds)
        assertEquals(900L, clock.remainingSeconds)
        assertEquals(.4f, clock.progress, .001f)
        assertFalse(clock.due)
    }

    @Test fun pausedClockAndRecoveryExcludePausedTime() {
        val clock = focusClock(session(paused = "2026-01-01T10:05:00Z", pausedSeconds = 120), Instant.parse("2026-01-01T12:00:00Z"))
        assertEquals(180L, clock.elapsedSeconds)
        assertEquals(1320L, clock.remainingSeconds)
        assertFalse(clock.due)
    }

    @Test fun resumedClockUsesAccumulatedPauseAndBecomesDueOnceTimestampPassesDuration() {
        val clock = focusClock(session(pausedSeconds = 300), Instant.parse("2026-01-01T10:25:00Z"))
        assertEquals(1200L, clock.elapsedSeconds)
        assertEquals(300L, clock.remainingSeconds)
        val due = focusClock(session(pausedSeconds = 300), Instant.parse("2026-01-01T10:30:00Z"))
        assertEquals(0L, due.remainingSeconds)
        assertTrue(due.due)
    }

    @Test fun stopwatchHasNoDeadlineAndCompletedSessionUsesPersistedElapsed() {
        val watch = focusClock(session("STOPWATCH", planned = 0), Instant.parse("2026-01-01T10:03:00Z"))
        assertEquals(180L, watch.elapsedSeconds)
        assertNull(watch.remainingSeconds)
        assertFalse(watch.due)
        val finished = focusClock(session(completed = "2026-01-01T10:04:00Z", elapsed = 222), Instant.parse("2026-01-01T11:00:00Z"))
        assertEquals(222L, finished.elapsedSeconds)
        assertFalse(finished.due)
    }

    @Test fun customDurationsAreValidatedWithinBackendBounds() {
        assertTrue(validFocusDuration("FOCUS", 60))
        assertTrue(validFocusDuration("FOCUS", 14_400))
        assertFalse(validFocusDuration("FOCUS", 59))
        assertFalse(validFocusDuration("FOCUS", 14_401))
        assertTrue(validFocusDuration("STOPWATCH", 0))
        assertFalse(validFocusDuration("STOPWATCH", 60))
        assertEquals("01:01:01", formatFocusClock(3661))
        assertEquals("25:00", formatFocusClock(1500))
    }

    @Test fun localReminderSchedulingHonorsPauseStopwatchAndServerDeadline() {
        val now = Instant.parse("2026-01-01T10:10:00Z")
        assertEquals(900L, focusTimerDelaySeconds(session(), now))
        assertNull(focusTimerDelaySeconds(session("STOPWATCH", planned = 0), now))
        assertNull(focusTimerDelaySeconds(session(paused = "2026-01-01T10:05:00Z"), now))
        assertEquals(0L, focusTimerDelaySeconds(session(started = "2026-01-01T09:30:00Z"), now))
    }
}
