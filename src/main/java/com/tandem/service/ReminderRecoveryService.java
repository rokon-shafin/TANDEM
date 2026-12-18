package com.tandem.service;

import com.tandem.repository.ReminderWatermarkRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReminderRecoveryService {
    private static final Duration INITIAL_LOOKBACK = Duration.ofMinutes(6);
    private static final Duration BATCH_SIZE = Duration.ofDays(1);
    private final ReminderWatermarkRepository watermarks;
    private final NotificationService notifications;

    public ReminderRecoveryService(ReminderWatermarkRepository watermarks, NotificationService notifications) {
        this.watermarks = watermarks;
        this.notifications = notifications;
    }

    /** Returns true when another batch is ready. The cursor and deliveries commit together. */
    @Transactional
    public boolean recoverBatch(ReminderKind kind, Instant now) {
        Instant throughNow = now.truncatedTo(ChronoUnit.MINUTES);
        watermarks.initialize(kind.name(), throughNow.minus(INITIAL_LOOKBACK));
        var watermark = watermarks.lock(kind.name());
        Instant from = watermark.getProcessedThrough();
        if (!throughNow.isAfter(from)) return false;
        Instant end = from.plus(BATCH_SIZE);
        if (end.isAfter(throughNow)) end = throughNow;
        notifications.recover(kind, from, end);
        watermark.advance(end);
        return end.isBefore(throughNow);
    }
}
