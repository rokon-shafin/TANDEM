package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/** Shared helpers for the API v1 controllers: authentication, formatting and small conversions. */
public abstract class ApiController {
    protected final UserAccountRepository users;

    protected ApiController(UserAccountRepository users) {
        this.users = users;
    }

    /** Resolves the authenticated account for the request, or throws 401. */
    protected UserAccount actor(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        MobileSession session = ApiAuthContext.session(request);
        if (session == null) throw ApiException.unauthorized("Sign in to continue.");
        return session.getUser();
    }

    protected UserAccount requireAdmin(HttpServletRequest request) {
        UserAccount user = actor(request);
        if (user.getRole() != UserAccount.Role.MASTER_ADMIN) {
            throw ApiException.forbidden("Only the Master Admin can perform that action.");
        }
        return user;
    }

    /**
     * True when the record belongs to the given account.
     *
     * <p>Compares ids when both are persisted, and falls back to email identity otherwise so the
     * check stays null-safe for accounts that have not been flushed yet.
     */
    protected static boolean owns(Object record, UserAccount user) {
        if (record == null || user == null) return false;
        UserAccount owner = ownerOf(record);
        if (owner == null) return false;
        if (owner.getId() != null && user.getId() != null) {
            return owner.getId().equals(user.getId());
        }
        return owner.getEmail() != null && owner.getEmail().equalsIgnoreCase(user.getEmail());
    }

    private static UserAccount ownerOf(Object record) {
        if (record instanceof com.tandem.model.MobileDeviceToken token) return token.getUser();
        return null;
    }

    protected static String iso(Instant value) {
        return value == null ? null : value.toString();
    }

    protected static String isoDate(LocalDate value) {
        return value == null ? null : value.toString();
    }

    protected static String isoTime(LocalTime value) {
        return value == null ? null : value.toString();
    }

    protected static ZoneId zone(UserAccount user) {
        try {
            return ZoneId.of(user.getTimezone());
        } catch (RuntimeException ex) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    /** Parses an incoming date, defaulting to today in the account's timezone. */
    protected static LocalDate parseDate(String value, UserAccount user) {
        if (value == null || value.isBlank()) return LocalDate.now(zone(user));
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use an ISO date such as 2026-01-31.");
        }
    }

    protected static LocalTime parseTime(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalTime.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use a 24-hour time such as 09:30.");
        }
    }

    /** Maps a string onto an enum constant, rejecting unknown values with a clear message. */
    protected static <E extends Enum<E>> E parseEnum(Class<E> type, String value, E fallback, String label) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Unknown " + label + " value: " + value);
        }
    }
}
