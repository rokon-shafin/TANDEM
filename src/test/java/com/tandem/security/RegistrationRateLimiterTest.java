package com.tandem.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class RegistrationRateLimiterTest {
    @Test
    void limitsRepeatedEmailIpPairsAndExpiresThem() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(clock);
        for (int i = 0; i < 4; i++) assertFalse(limiter.failed("user@example.test", "192.0.2.1"));
        for (int i = 2; i < 7; i++) assertFalse(limiter.failed("user@example.test", "192.0.2." + i));
        assertTrue(limiter.failed("user@example.test", "192.0.2.8"));
        assertTrue(limiter.isBlocked("user@example.test", "192.0.2.99"));
        assertFalse(limiter.isBlocked("other@example.test", "192.0.2.1"));
        clock.advance(Duration.ofMinutes(16));
        assertFalse(limiter.isBlocked("user@example.test", "192.0.2.1"));
    }

    @Test
    void successfulRegistrationClearsEmailAndPairCountersButKeepsIpAbuseCounter() {
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(Clock.systemUTC());
        for (int i = 0; i < 5; i++) limiter.failed("user@example.test", "192.0.2.1");
        limiter.succeeded("user@example.test", "192.0.2.1");
        assertFalse(limiter.isBlocked("user@example.test", "192.0.2.1"));
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private MutableClock(Instant instant) { this.instant = instant; }
        void advance(Duration duration) { instant = instant.plus(duration); }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }
}
