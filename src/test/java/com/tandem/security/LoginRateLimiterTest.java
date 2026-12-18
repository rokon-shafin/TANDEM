package com.tandem.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class LoginRateLimiterTest {
    @Test
    void locksOutOnlyTheAccountAndIpPairAfterFiveFailures() {
        LoginRateLimiter limiter = new LoginRateLimiter(Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC")));
        for (int attempt = 0; attempt < 4; attempt++) assertFalse(limiter.failed("member@example.test", "192.0.2.1"));
        assertTrue(limiter.failed("member@example.test", "192.0.2.1"));
        assertTrue(limiter.isBlocked("member@example.test", "192.0.2.1"));
        assertFalse(limiter.isBlocked("different@example.test", "192.0.2.1"));
        assertFalse(limiter.isBlocked("member@example.test", "192.0.2.2"));
    }

    @Test
    void successfulLoginClearsOnlyThePairWindow() {
        LoginRateLimiter limiter = new LoginRateLimiter(Clock.systemUTC());
        for (int attempt = 0; attempt < 5; attempt++) limiter.failed("member@example.test", "192.0.2.1");
        limiter.succeeded("member@example.test", "192.0.2.1");
        assertFalse(limiter.isBlocked("member@example.test", "192.0.2.1"));
    }

    @Test
    void globalIpLimitIsHigherThanThePairLimitAndExpiresAfterWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        LoginRateLimiter limiter = new LoginRateLimiter(clock);
        for (int attempt = 0; attempt < LoginRateLimiter.MAX_IP_FAILURES - 1; attempt++)
            assertFalse(limiter.failed("user" + attempt + "@example.test", "192.0.2.9"));
        assertTrue(limiter.failed("last@example.test", "192.0.2.9"));
        assertTrue(limiter.isBlocked("another@example.test", "192.0.2.9"));
        clock.advance(Duration.ofMinutes(16));
        assertFalse(limiter.isBlocked("another@example.test", "192.0.2.9"));
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private MutableClock(Instant instant) { this.instant = instant; }
        void advance(Duration amount) { instant = instant.plus(amount); }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }
}
