package com.tandem.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Bounded registration throttling for email, IP, and email/IP pairs. */
@Component
public class RegistrationRateLimiter {
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int PAIR_LIMIT = 5;
    private static final int EMAIL_LIMIT = 10;
    private static final int IP_LIMIT = 20;
    private static final int MAX_KEYS = 10_000;

    private final Clock clock;
    private final LinkedHashMap<String, Entry> attempts = new LinkedHashMap<>(128, 0.75f, true);

    public RegistrationRateLimiter() {
        this(Clock.systemUTC());
    }

    RegistrationRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized boolean isBlocked(String email, String ip) {
        prune();
        return blocked(pairKey(email, ip), PAIR_LIMIT)
                || blocked(emailKey(email), EMAIL_LIMIT)
                || blocked(ipKey(ip), IP_LIMIT);
    }

    public synchronized boolean failed(String email, String ip) {
        Instant now = clock.instant();
        prune();
        increment(pairKey(email, ip), now);
        increment(emailKey(email), now);
        increment(ipKey(ip), now);
        evictOverflow();
        return isBlockedWithoutPrune(email, ip);
    }

    public synchronized void succeeded(String email, String ip) {
        prune();
        attempts.remove(pairKey(email, ip));
        attempts.remove(emailKey(email));
    }

    private boolean isBlockedWithoutPrune(String email, String ip) {
        return blocked(pairKey(email, ip), PAIR_LIMIT)
                || blocked(emailKey(email), EMAIL_LIMIT)
                || blocked(ipKey(ip), IP_LIMIT);
    }

    private boolean blocked(String key, int limit) {
        Entry entry = attempts.get(key);
        return entry != null && entry.count >= limit;
    }

    private void increment(String key, Instant now) {
        Entry entry = attempts.get(key);
        attempts.put(key, entry == null || !now.isBefore(entry.started.plus(WINDOW))
                ? new Entry(now, 1) : new Entry(entry.started, entry.count + 1));
    }

    private void prune() {
        Instant now = clock.instant();
        Iterator<Map.Entry<String, Entry>> iterator = attempts.entrySet().iterator();
        while (iterator.hasNext()) {
            if (!now.isBefore(iterator.next().getValue().started.plus(WINDOW))) iterator.remove();
        }
    }

    private void evictOverflow() {
        while (attempts.size() > MAX_KEYS) {
            Iterator<String> iterator = attempts.keySet().iterator();
            if (!iterator.hasNext()) return;
            iterator.next();
            iterator.remove();
        }
    }

    private static String pairKey(String email, String ip) { return "pair:" + normalize(email) + "@" + normalize(ip); }
    private static String emailKey(String email) { return "email:" + normalize(email); }
    private static String ipKey(String ip) { return "ip:" + normalize(ip); }
    private static String normalize(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }

    private record Entry(Instant started, int count) { }
}
