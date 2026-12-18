package com.tandem.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordPolicyTest {
    @Test
    void enforcesUtf8ByteBoundsRatherThanCharacterCount() {
        assertFalse(PasswordPolicy.isValid("short"));
        assertTrue(PasswordPolicy.isValid("abcdefghijkl"));
        assertFalse(PasswordPolicy.isValid("a".repeat(73)));
        assertTrue(PasswordPolicy.isValid("é".repeat(36)));
        assertFalse(PasswordPolicy.isValid("é".repeat(37)));
    }

    @Test
    void rejectsNullAndProvidesActionableValidation() {
        assertFalse(PasswordPolicy.isValid(null));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PasswordPolicy.requireValid("short"));
        assertEquals(PasswordPolicy.MESSAGE, error.getMessage());
    }
}
