package com.tandem.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;

/** Removes persistent-login rows after the same 30-day lifetime used by remember-me cookies. */
@Component
public class PersistentLoginCleanup {
    private static final Duration TOKEN_LIFETIME = Duration.ofDays(30);
    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Autowired
    public PersistentLoginCleanup(JdbcTemplate jdbc) {
        this(jdbc, Clock.systemUTC());
    }

    PersistentLoginCleanup(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Scheduled(cron = "0 20 3 * * *")
    public int deleteExpiredTokens() {
        Timestamp cutoff = Timestamp.from(clock.instant().minus(TOKEN_LIFETIME));
        return jdbc.update("DELETE FROM persistent_logins WHERE last_used < ?", cutoff);
    }
}
