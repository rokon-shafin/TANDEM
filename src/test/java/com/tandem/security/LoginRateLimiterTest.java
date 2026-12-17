package com.tandem.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class LoginRateLimiterTest {
    @Test
    void locksOutAfterFiveFailuresByAccountAndIpWithoutEmailLookup() {
        LoginRateLimiter limiter = new LoginRateLimiter(Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC")));
        for (int attempt = 0; attempt < 4; attempt++) assertFalse(limiter.failed("member@example.test", "192.0.2.1"));
        assertTrue(limiter.failed("member@example.test", "192.0.2.1"));
        assertTrue(limiter.isBlocked("different@example.test", "192.0.2.1"));
        assertTrue(limiter.isBlocked("member@example.test", "192.0.2.2"));
    }

    @Test
    void successfulLoginClearsTheAccountAndIpFailureWindow() {
        LoginRateLimiter limiter = new LoginRateLimiter(Clock.systemUTC());
        for (int attempt = 0; attempt < 5; attempt++) limiter.failed("member@example.test", "192.0.2.1");
        limiter.succeeded("member@example.test", "192.0.2.1");
        assertFalse(limiter.isBlocked("member@example.test", "192.0.2.1"));
    }
}
