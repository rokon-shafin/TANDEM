package com.tandem.security;

import java.nio.charset.StandardCharsets;

/** Shared password bounds that match the BCrypt input limit in UTF-8 bytes. */
public final class PasswordPolicy {
    public static final int MIN_UTF8_BYTES = 12;
    public static final int MAX_UTF8_BYTES = 72;
    public static final String MESSAGE = "Password must be between 12 and 72 UTF-8 bytes.";

    private PasswordPolicy() { }

    public static boolean isValid(String password) {
        if (password == null) return false;
        int bytes = password.getBytes(StandardCharsets.UTF_8).length;
        return bytes >= MIN_UTF8_BYTES && bytes <= MAX_UTF8_BYTES;
    }

    public static void requireValid(String password) {
        if (!isValid(password)) throw new IllegalArgumentException(MESSAGE);
    }
}
