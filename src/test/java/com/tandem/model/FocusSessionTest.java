package com.tandem.model;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class FocusSessionTest {
    @Test
    void pauseTimeDoesNotCountTowardFocusDuration() {
        FocusSession session = new FocusSession(null, FocusSession.Type.FOCUS, 1_500);
        Instant start = session.getStartedAt();
        session.pause(start.plusSeconds(60));
        assertTrue(session.isPaused());
        assertEquals(60, session.elapsedAt(start.plusSeconds(600)));
        session.resume(start.plusSeconds(600));
        assertFalse(session.isPaused());
        session.finish(start.plusSeconds(660));
        assertEquals(120, session.getElapsedSeconds());
    }

    @Test
    void rejectsRepeatedPauseAndResumeWithoutPause() {
        FocusSession session = new FocusSession(null, FocusSession.Type.FOCUS, 1_500);
        Instant start = session.getStartedAt();
        assertThrows(IllegalStateException.class, () -> session.resume(start.plusSeconds(2)));
        session.pause(start.plusSeconds(1));
        assertThrows(IllegalStateException.class, () -> session.pause(start.plusSeconds(2)));
    }

    @Test
    void resetClearsElapsedAndPausedState() {
        FocusSession session = new FocusSession(null, FocusSession.Type.FOCUS, 1_500);
        Instant start = session.getStartedAt();
        session.pause(start.plusSeconds(40));
        session.reset(start.plusSeconds(100));
        assertFalse(session.isPaused());
        assertEquals(0, session.getPausedSeconds());
        assertEquals(0, session.elapsedAt(start.plusSeconds(100)));
    }

    @Test
    void plannedSessionsNeverExceedTheirPlannedDuration() {
        FocusSession session = new FocusSession(null, FocusSession.Type.FOCUS, 120);
        Instant start = session.getStartedAt();

        assertEquals(120, session.elapsedAt(start.plusSeconds(10_000)));
        session.finish(start.plusSeconds(10_000));
        assertEquals(120, session.getElapsedSeconds());
    }

    @Test
    void stopwatchHasTwelveHourElapsedCap() {
        FocusSession session = new FocusSession(null, FocusSession.Type.STOPWATCH, 0);
        Instant start = session.getStartedAt();

        assertEquals(FocusSession.MAX_STOPWATCH_SECONDS, session.elapsedAt(start.plusSeconds(50_000)));
        session.finish(start.plusSeconds(50_000));
        assertEquals(FocusSession.MAX_STOPWATCH_SECONDS, session.getElapsedSeconds());
    }
}
