package com.tandem.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;

/**
 * In-memory throttle for account registration. Both the client address and the
 * requested email are limited so that one caller cannot rotate through many
 * invitations or many addresses to register the same account.
 */
@Component
public class RegistrationRateLimiter {
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_KEYS = 10_000;
    private static final long WINDOW_SECONDS = 900;

    private final Clock clock;
    private final LinkedHashMap<String, Entry> counts = new LinkedHashMap<>(128, .75f, true);

    public RegistrationRateLimiter() {
        this(Clock.systemUTC());
    }

    RegistrationRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized boolean blocked(String ip, String email) {
        prune();
        return blocked("i:" + ip) || blocked("e:" + normalize(email));
    }

    public synchronized void record(String ip, String email) {
        prune();
        increment("i:" + ip);
        increment("e:" + normalize(email));
    }

    private boolean blocked(String key) {
        Entry entry = counts.get(key);
        return entry != null && entry.count >= MAX_ATTEMPTS;
    }

    private void increment(String key) {
        Instant now = clock.instant();
        Entry entry = counts.get(key);
        counts.put(key, entry == null || entry.start.plusSeconds(WINDOW_SECONDS).isBefore(now)
                ? new Entry(now, 1)
                : new Entry(entry.start, entry.count + 1));
        while (counts.size() > MAX_KEYS) {
            counts.remove(counts.keySet().iterator().next());
        }
    }

    private void prune() {
        if (counts.size() > MAX_KEYS / 2) {
            Instant cutoff = clock.instant().minusSeconds(WINDOW_SECONDS);
            counts.entrySet().removeIf(entry -> entry.getValue().start.isBefore(cutoff));
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private record Entry(Instant start, int count) {}
}
