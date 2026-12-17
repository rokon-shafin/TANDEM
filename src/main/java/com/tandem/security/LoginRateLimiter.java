package com.tandem.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Component
public class LoginRateLimiter {
    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_KEYS = 10_000;
    private final Clock clock;
    private final Map<String, Entry> failures = new HashMap<>();

    public LoginRateLimiter() { this(Clock.systemUTC()); }
    LoginRateLimiter(Clock clock) { this.clock = clock; }

    public synchronized boolean isBlocked(String email, String ip) {
        prune();
        return blocked("ip:" + normalize(ip)) || blocked("account:" + normalize(email));
    }

    public synchronized boolean failed(String email, String ip) {
        prune();
        Instant now = clock.instant();
        increment("ip:" + normalize(ip), now);
        increment("account:" + normalize(email), now);
        return blocked("ip:" + normalize(ip)) || blocked("account:" + normalize(email));
    }

    public synchronized void succeeded(String email, String ip) {
        failures.remove("ip:" + normalize(ip));
        failures.remove("account:" + normalize(email));
    }

    private boolean blocked(String key) { Entry entry = failures.get(key); return entry != null && entry.count >= MAX_FAILURES; }
    private void increment(String key, Instant now) {
        Entry entry = failures.get(key);
        if (entry == null || entry.started.plus(WINDOW).isBefore(now)) failures.put(key, new Entry(now, 1));
        else failures.put(key, new Entry(entry.started, entry.count + 1));
    }
    private void prune() {
        Instant cutoff = clock.instant().minus(WINDOW);
        failures.entrySet().removeIf(entry -> entry.getValue().started.isBefore(cutoff));
        while (failures.size() > MAX_KEYS) failures.remove(failures.keySet().iterator().next());
    }
    private static String normalize(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
    private record Entry(Instant started, int count) { }
}
