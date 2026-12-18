package com.tandem.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PersistentLoginCleanupTest {
    @Test
    void deletesRowsOlderThanRememberMeLifetime() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-18T12:00:00Z"), ZoneOffset.UTC);
        PersistentLoginCleanup cleanup = new PersistentLoginCleanup(jdbc, clock);

        cleanup.deleteExpiredTokens();

        verify(jdbc).update("DELETE FROM persistent_logins WHERE last_used < ?",
                Timestamp.from(Instant.parse("2026-11-18T12:00:00Z")));
    }
}
