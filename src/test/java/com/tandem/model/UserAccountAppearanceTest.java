package com.tandem.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserAccountAppearanceTest {
    @Test void theWebAccentPalettesAreStoredUnchanged() {
        UserAccount user = new UserAccount();
        user.setAppearance("DARK", "OCEAN", "CLOUD", false, false);
        assertEquals("OCEAN", user.getAccentPalette());

        user.setAppearance("DARK", "LAVENDER", "CLOUD", false, false);
        assertEquals("LAVENDER", user.getAccentPalette());

        user.setAppearance("DARK", "FOREST", "CLOUD", false, false);
        assertEquals("FOREST", user.getAccentPalette());

        user.setAppearance("DARK", "SUNSET", "CLOUD", false, false);
        assertEquals("SUNSET", user.getAccentPalette());
    }

    /**
     * The Android client labels the accent presets SAGE, VIOLET and GRAPHITE, so those names
     * are accepted and stored under the matching web palette.
     */
    @Test void theAndroidAccentNamesAreAcceptedAndStoredUnderTheWebPalette() {
        UserAccount user = new UserAccount();

        user.setAppearance("DARK", "SAGE", "CLOUD", false, false);
        assertEquals("FOREST", user.getAccentPalette());

        user.setAppearance("DARK", "VIOLET", "CLOUD", false, false);
        assertEquals("LAVENDER", user.getAccentPalette());

        user.setAppearance("DARK", "GRAPHITE", "CLOUD", false, false);
        assertEquals("SUNSET", user.getAccentPalette());
    }

    @Test void androidAccentNamesAreAcceptedRegardlessOfCase() {
        UserAccount user = new UserAccount();
        user.setAppearance("dark", "sage", "cloud", false, false);
        assertEquals("DARK", user.getAppearanceTheme());
        assertEquals("FOREST", user.getAccentPalette());
    }

    @Test void anUnknownAccentPaletteIsRejected() {
        UserAccount user = new UserAccount();
        assertThrows(IllegalArgumentException.class,
                () -> user.setAppearance("DARK", "NEON", "CLOUD", false, false));
        assertThrows(IllegalArgumentException.class,
                () -> user.setAppearance("DARK", "OCEAN", "MIDNIGHT", false, false));
        assertThrows(IllegalArgumentException.class,
                () -> user.setAppearance("NEON", "OCEAN", "CLOUD", false, false));
    }
}
