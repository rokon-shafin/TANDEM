package com.tandem.service;

import com.tandem.model.UserAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.ZoneId;

/**
 * Resolves the timezone used to evaluate "today" for a given account.
 *
 * <p>Each account stores its own timezone so that members in different regions see
 * their own day boundary. The application-wide {@code app.time-zone} setting is the
 * fallback for accounts that have no valid zone configured.
 */
@Component
public class TimeZoneResolver {
    private final ZoneId fallback;

    public TimeZoneResolver(@Value("${app.time-zone:Asia/Dhaka}") String defaultZone) {
        this.fallback = parse(defaultZone, ZoneId.of("Asia/Dhaka"));
    }

    /** The application-wide fallback zone, used when an account has no usable timezone. */
    public ZoneId fallback() {
        return fallback;
    }

    /** The zone that applies to the given account. */
    public ZoneId forAccount(UserAccount account) {
        if (account == null) return fallback;
        return parse(account.getTimezone(), fallback);
    }

    private static ZoneId parse(String value, ZoneId fallback) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return ZoneId.of(value.trim());
        } catch (RuntimeException ex) {
            return fallback;
        }
    }
}
