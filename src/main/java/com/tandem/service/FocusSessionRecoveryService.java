package com.tandem.service;

import com.tandem.model.FocusSession;
import com.tandem.repository.FocusSessionRepository;
import com.tandem.repository.TaskRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Completes abandoned focus sessions after the documented maximum stopwatch lifetime. */
@Service
public class FocusSessionRecoveryService {
    private static final int BATCH_SIZE = 100;
    private final FocusSessionRepository sessions;
    private final Clock clock;
    private final TaskRepository tasks;

    @Autowired
    public FocusSessionRecoveryService(FocusSessionRepository sessions, TaskRepository tasks) {
        this(sessions, tasks, Clock.systemUTC());
    }

    FocusSessionRecoveryService(FocusSessionRepository sessions, TaskRepository tasks, Clock clock) {
        this.sessions = sessions;
        this.tasks = tasks;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public int recoverStaleSessions() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(FocusSession.MAX_STOPWATCH_SECONDS, ChronoUnit.SECONDS);
        var stale = sessions.lockStaleBefore(cutoff, PageRequest.of(0, BATCH_SIZE));
        int recovered = 0;
        for (FocusSession session : stale) {
            if (session.getCompletedAt() != null) continue;
            session.finish(now);
            if (session.getTask() != null
                    && (session.getType() == FocusSession.Type.FOCUS || session.getType() == FocusSession.Type.STOPWATCH)) {
                tasks.creditElapsedSeconds(session.getTask().getId(), session.getElapsedSeconds());
            }
            recovered++;
        }
        return recovered;
    }
}
