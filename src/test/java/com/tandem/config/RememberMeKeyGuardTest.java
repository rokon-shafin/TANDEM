package com.tandem.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RememberMeKeyGuardTest {
    private final ApplicationArguments args = mock(ApplicationArguments.class);

    @Test
    void rejectsDevelopmentDefaultWithoutExplicitDevProfile() {
        Environment env = mock(Environment.class);
        when(env.getProperty("tandem.security.remember-me-key", "")).thenReturn(RememberMeKeyGuard.DEVELOPMENT_KEY);
        when(env.getActiveProfiles()).thenReturn(new String[0]);
        assertThrows(IllegalStateException.class, () -> new RememberMeKeyGuard(env).run(args));
    }

    @Test
    void acceptsDevelopmentDefaultOnlyWithDevProfile() {
        Environment env = mock(Environment.class);
        when(env.getProperty("tandem.security.remember-me-key", "")).thenReturn(RememberMeKeyGuard.DEVELOPMENT_KEY);
        when(env.getActiveProfiles()).thenReturn(new String[]{"dev"});
        assertDoesNotThrow(() -> new RememberMeKeyGuard(env).run(args));
    }

    @Test
    void rejectsBlankKeyEvenInDev() {
        Environment env = mock(Environment.class);
        when(env.getProperty("tandem.security.remember-me-key", "")).thenReturn("   ");
        when(env.getActiveProfiles()).thenReturn(new String[]{"dev"});
        assertThrows(IllegalStateException.class, () -> new RememberMeKeyGuard(env).run(args));
    }
}
