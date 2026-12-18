package com.tandem.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** In-process login throttling scoped to an account/IP pair plus a higher IP ceiling. */
@Component
public class LoginRateLimiter {
    static final int MAX_PAIR_FAILURES = 5;
    static final int MAX_IP_FAILURES = 30;
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final int MAX_KEYS = 10_000;

    private final Clock clock;
    private final LinkedHashMap<String, Entry> failures = new LinkedHashMap<>(128, 0.75f, true);

    public LoginRateLimiter() {
        this(Clock.systemUTC());
    }

    LoginRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized boolean isBlocked(String email, String ip) {
        prune();
        return blocked(pairKey(email, ip)) || blocked(ipKey(ip));
    }

    public synchronized boolean failed(String email, String ip) {
        Instant now = clock.instant();
        prune();
        increment(pairKey(email, ip), now);
        increment(ipKey(ip), now);
        evictOverflow();
        return blocked(pairKey(email, ip)) || blocked(ipKey(ip));
    }

    public synchronized void succeeded(String email, String ip) {
        prune();
        failures.remove(pairKey(email, ip));
    }

    private boolean blocked(String key) {
        Entry entry = failures.get(key);
        int limit = key.startsWith("ip:") ? MAX_IP_FAILURES : MAX_PAIR_FAILURES;
        return entry != null && entry.count >= limit;
    }

    private void increment(String key, Instant now) {
        Entry entry = failures.get(key);
        if (entry == null || !now.isBefore(entry.started.plus(WINDOW))) {
            failures.put(key, new Entry(now, 1));
        } else {
            failures.put(key, new Entry(entry.started, entry.count + 1));
        }
    }

    private void prune() {
        Instant now = clock.instant();
        Iterator<Map.Entry<String, Entry>> iterator = failures.entrySet().iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next().getValue();
            if (!now.isBefore(entry.started.plus(WINDOW))) iterator.remove();
        }
    }

    private void evictOverflow() {
        while (failures.size() > MAX_KEYS) {
            Iterator<String> iterator = failures.keySet().iterator();
            if (!iterator.hasNext()) return;
            iterator.next();
            iterator.remove();
        }
    }

    private static String pairKey(String email, String ip) {
        return "pair:" + normalize(email) + "@" + normalize(ip);
    }

    private static String ipKey(String ip) {
        return "ip:" + normalize(ip);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private record Entry(Instant started, int count) {
    }
}
