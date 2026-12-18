package com.tandem.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PersistentLoginCleanupTest {
    @Test
    void springCanCreateScheduledCleanupWithItsApplicationConstructor() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class));
            context.register(PersistentLoginCleanup.class);
            context.refresh();

            org.junit.jupiter.api.Assertions.assertNotNull(context.getBean(PersistentLoginCleanup.class));
        }
    }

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
