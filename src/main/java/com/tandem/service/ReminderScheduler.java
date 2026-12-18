package com.tandem.service;

import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReminderScheduler {
    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);
    private static final int MAX_BATCHES_PER_TICK = 7;
    private final ReminderRecoveryService recovery;
    private final Clock clock;

    public ReminderScheduler(ReminderRecoveryService recovery, Clock clock) {
        this.recovery = recovery;
        this.clock = clock;
    }

    @Scheduled(fixedRate = 60000)
    public void recover() {
        Instant now = clock.instant();
        for (ReminderKind kind : ReminderKind.values()) {
            try {
                for (int batch = 0; batch < MAX_BATCHES_PER_TICK; batch++) {
                    if (!recovery.recoverBatch(kind, now)) break;
                }
            } catch (RuntimeException failure) {
                log.error("Reminder recovery failed for {}", kind, failure);
            }
        }
    }
}
