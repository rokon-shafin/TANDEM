package com.tandem.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistrationRateLimiterTest {
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void blocksTheSameEmailAfterFiveAttemptsFromDifferentAddresses() {
        var limiter = new RegistrationRateLimiter(Clock.fixed(START, ZoneOffset.UTC));
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.record("192.0.2." + attempt, "member@example.test");
        }
        assertTrue(limiter.blocked("198.51.100.1", "member@example.test"));
    }

    @Test
    void blocksOneAddressAfterFiveAttemptsWithDifferentEmails() {
        var limiter = new RegistrationRateLimiter(Clock.fixed(START, ZoneOffset.UTC));
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.record("192.0.2.10", "member" + attempt + "@example.test");
        }
        assertTrue(limiter.blocked("192.0.2.10", "someone-else@example.test"));
    }

    @Test
    void staysOpenBelowTheThreshold() {
        var limiter = new RegistrationRateLimiter(Clock.fixed(START, ZoneOffset.UTC));
        for (int attempt = 0; attempt < 4; attempt++) {
            limiter.record("192.0.2.20", "member" + attempt + "@example.test");
        }
        assertFalse(limiter.blocked("192.0.2.20", "member@example.test"));
    }

    @Test
    void windowExpiryReleasesTheBlock() {
        var limiter = new RegistrationRateLimiter(Clock.fixed(START, ZoneOffset.UTC));
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.record("192.0.2.30", "member@example.test");
        }
        assertTrue(limiter.blocked("192.0.2.30", "member@example.test"));

        var later = new RegistrationRateLimiter(Clock.fixed(START.plusSeconds(901), ZoneOffset.UTC));
        assertFalse(later.blocked("192.0.2.30", "member@example.test"));
    }
}
