package com.tandem.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Test

class AppearanceSettingsTest {
    @Test fun explicitLightDarkAndGradientModesOverrideSystemTheme() {
        assertEquals(TandemColorMode.LIGHT, resolveAppearance("LIGHT", "OCEAN", "CLOUD", false, false, systemDark = true).mode)
        assertEquals(TandemColorMode.DARK, resolveAppearance("DARK", "OCEAN", "CLOUD", false, false, systemDark = false).mode)
        assertEquals(TandemColorMode.GRADIENT, resolveAppearance("GRADIENT", "OCEAN", "CLOUD", false, false, systemDark = false).mode)
    }

    @Test fun systemModeTracksCurrentSystemAppearance() {
        val darkSystem = resolveAppearance("SYSTEM", "VIOLET", "DUSK", false, false, systemDark = true)
        val lightSystem = resolveAppearance("SYSTEM", "VIOLET", "DUSK", false, false, systemDark = false)
        assertEquals(TandemColorMode.SYSTEM, darkSystem.mode)
        assertTrue(darkSystem.isDark)
        assertEquals(TandemColorMode.SYSTEM, lightSystem.mode)
        assertFalse(lightSystem.isDark)
        assertFalse(resolveAppearance(null, "VIOLET", "DUSK", false, false, systemDark = false).isDark)
    }

    @Test fun accentBackgroundDensityAndMotionPreferencesAreResolvedAndPersistableValuesPreserved() {
        val resolved = resolveAppearance("GRADIENT", "SAGE", "PAPER", compact = true, reduceMotion = true, systemDark = false)
        assertEquals("SAGE", resolved.accent)
        assertEquals("PAPER", resolved.background)
        assertTrue(resolved.compact)
        assertTrue(resolved.reduceMotion)
        assertFalse(resolveAppearance("LIGHT", "invalid", "invalid", false, false, false).compact)
        assertEquals("INDIGO_DUSK", resolveAppearance("LIGHT", null, null, false, false, false).accent)
    }

    @Test fun topBarThemeShortcutCyclesEverySupportedMode() {
        assertEquals("DARK", nextTheme("LIGHT"))
        assertEquals("SYSTEM", nextTheme("DARK"))
        assertEquals("GRADIENT", nextTheme("SYSTEM"))
        assertEquals("LIGHT", nextTheme("GRADIENT"))
        assertEquals("LIGHT", nextTheme(null))
    }

    @Test fun allDestinationsShareDistinctCompleteMaterialPalettes() {
        val light = tandemColorScheme(resolveAppearance("LIGHT", "OCEAN", "CLOUD", false, false, false))
        val dark = tandemColorScheme(resolveAppearance("DARK", "OCEAN", "CLOUD", false, false, false))
        val gradient = tandemColorScheme(resolveAppearance("GRADIENT", "OCEAN", "DUSK", false, false, false))
        assertEquals(Color(0xFF0B9CE8), light.primary)
        assertEquals(Color(0xFFF3F5FE), light.background)
        assertEquals(Color(0xFF071627), dark.background)
        assertEquals(Color(0xFF0D1728), gradient.background)
        assertEquals(Color(0xFF16233F).copy(alpha = .92f), gradient.surface)
        assertEquals(Color(0xFF93AEC6), dark.onSurfaceVariant)
        assertTrue(light.secondary != dark.secondary)
        assertTrue(dark.errorContainer != light.errorContainer)
        assertTrue(dark.onSurface != dark.background)
        assertEquals(TandemColorMode.SYSTEM, resolveAppearance("SYSTEM", null, null, false, false, true).mode)
        assertEquals(TandemColorMode.SYSTEM, resolveAppearance("SYSTEM", null, null, false, false, false).mode)
        assertEquals(TandemColorMode.DARK, resolveAppearance("DARK", null, null, false, false, false).mode)
        assertEquals(TandemColorMode.GRADIENT, resolveAppearance("GRADIENT", null, null, false, false, false).mode)
    }

    @Test fun surfaceContainersAndButtonContrastFollowSelectedTheme() {
        val light = tandemColorScheme(resolveAppearance("LIGHT", "OCEAN", "CLOUD", false, false, false))
        val dark = tandemColorScheme(resolveAppearance("DARK", "OCEAN", "CLOUD", false, false, false))
        val gradient = tandemColorScheme(resolveAppearance("GRADIENT", "OCEAN", "DUSK", false, false, false))
        val graphite = tandemColorScheme(resolveAppearance("LIGHT", "GRAPHITE", "CLOUD", false, false, false))
        assertTrue(light.surfaceContainerLow != dark.surfaceContainerLow)
        assertTrue(dark.surfaceContainerLow != gradient.surfaceContainerLow)
        assertEquals(Color.White, graphite.onPrimary)
        assertEquals(Color(0xFF3D5A80), graphite.primary)
        assertEquals(Color(0xFF17B97B), TandemPalettes.getValue("SAGE").tertiary)
        assertEquals(Color(0xFF17B97B), TandemPalettes.getValue("OCEAN").tertiary)
        assertEquals(Color(0xFF0B9CE8), TandemPalettes.getValue("OCEAN").primary)
        assertEquals("System default", appearanceThemeLabel("SYSTEM"))
        assertEquals("Gradient", appearanceThemeLabel("GRADIENT"))
    }

    @Test fun compactDensityChangesSharedPageAndCardSpacing() {
        val compact = tandemSpacing(true)
        val standard = tandemSpacing(false)
        assertTrue(compact.pagePadding < standard.pagePadding)
        assertTrue(compact.pageGap < standard.pageGap)
        assertTrue(compact.cardPadding < standard.cardPadding)
    }

    @Test fun indigoDuskIsAddedWithoutRemovingPreviousPresetsOrOverridingSavedChoices() {
        // Addition, not replacement: every previous theme stays selectable.
        assertEquals(
            listOf("INDIGO_DUSK", "OCEAN", "SAGE", "VIOLET", "GRAPHITE", "EMBER"),
            TandemAccentPresets
        )
        // A saved choice is preserved exactly, Ocean included.
        TandemAccentPresets.forEach { preset ->
            assertEquals(preset, resolveAppearance("LIGHT", preset, "CLOUD", false, false, false).accent)
            assertEquals(preset, normalizeAccent(preset.lowercase()))
        }
        // No saved choice (new install / unknown value) starts on Indigo Dusk.
        assertEquals(DEFAULT_TANDEM_ACCENT, resolveAppearance("LIGHT", null, null, false, false, false).accent)
        assertEquals(DEFAULT_TANDEM_ACCENT, normalizeAccent("invalid"))
        assertEquals("Indigo Dusk", appearanceAccentLabel("INDIGO_DUSK"))
        assertEquals("Ocean", appearanceAccentLabel("OCEAN"))
        assertEquals("Ember", appearanceAccentLabel("EMBER"))
    }

    @Test fun indigoPromptOfferedOnceToSavedOlderAccentsOnly() {
        // Saved pre-Indigo accent, never dismissed: offer once.
        assertTrue(shouldShowIndigoPrompt("OCEAN", dismissed = false))
        assertTrue(shouldShowIndigoPrompt("SAGE", dismissed = false))
        // Dismissed (Keep mine, or already tried): never again.
        assertFalse(shouldShowIndigoPrompt("OCEAN", dismissed = true))
        // Already on Indigo Dusk, or no saved choice (defaults to it): no prompt.
        assertFalse(shouldShowIndigoPrompt("INDIGO_DUSK", dismissed = false))
        assertFalse(shouldShowIndigoPrompt(null, dismissed = false))
        assertFalse(shouldShowIndigoPrompt("invalid", dismissed = false))
    }

    @Test fun indigoDuskSchemeUsesExactPreviewTokensInLightAndDark() {
        val light = tandemColorScheme(resolveAppearance("LIGHT", "INDIGO_DUSK", "CLOUD", false, false, false))
        assertEquals(Color(0xFFF4F5FA), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surface)
        assertEquals(Color(0xFF1B1D33), light.onSurface)
        assertEquals(Color(0xFF5B5E7A), light.onSurfaceVariant)
        assertEquals(Color(0xFF4F46E5), light.primary)
        assertEquals(Color(0xFFFFFFFF), light.onPrimary)
        assertEquals(Color(0xFFE4E4FB), light.primaryContainer)
        assertEquals(Color(0xFF3730A3), light.onPrimaryContainer)
        assertEquals(Color(0xFFDEE0F0), light.outlineVariant)
        assertEquals(Color(0xFFECECF6), light.surfaceVariant)
        assertEquals(Color(0xFFB42318), light.error)
        assertEquals(Color(0xFFFDECEA), light.errorContainer)
        assertEquals(Color(0xFFDDF3F0), light.tertiaryContainer)
        assertEquals(Color(0xFF0F5B4D), light.onTertiaryContainer)

        val dark = tandemColorScheme(resolveAppearance("DARK", "INDIGO_DUSK", "CLOUD", false, false, false))
        assertEquals(Color(0xFF10101F), dark.background)
        assertEquals(Color(0xFF1C1C31), dark.surface)
        assertEquals(Color(0xFF25253F), dark.surfaceContainerLow)
        assertEquals(Color(0xFFEEF0FF), dark.onSurface)
        assertEquals(Color(0xFFB0B3D6), dark.onSurfaceVariant)
        assertEquals(Color(0xFFA5B4FC), dark.primary)
        assertEquals(Color(0xFF1E1B4B), dark.onPrimary)
        assertEquals(Color(0xFF2A2A52), dark.primaryContainer)
        assertEquals(Color(0xFFC7D2FE), dark.onPrimaryContainer)
        assertEquals(Color(0xFF313152), dark.outlineVariant)
        assertEquals(Color(0xFF262642), dark.surfaceVariant)
        assertEquals(Color(0xFFF3A79E), dark.error)
        assertEquals(Color(0xFF3D2320), dark.errorContainer)
        assertEquals(Color(0xFF173A34), dark.tertiaryContainer)
        assertEquals(Color(0xFF8FE0CE), dark.onTertiaryContainer)
    }

    @Test fun typographyAndSpacingFollowPreviewScaleAcrossThemes() {
        val type = tandemTypography()
        assertEquals(28.sp, type.displayLarge.fontSize); assertEquals(34.sp, type.displayLarge.lineHeight)
        assertEquals(24.sp, type.headlineLarge.fontSize); assertEquals(30.sp, type.headlineLarge.lineHeight)
        assertEquals(15.5.sp, type.bodyLarge.fontSize); assertEquals(22.sp, type.bodyLarge.lineHeight)
        assertEquals(12.sp, type.labelMedium.fontSize); assertEquals(16.sp, type.labelMedium.lineHeight)
        assertEquals(12.sp, type.labelSmall.fontSize); assertEquals(16.sp, type.labelSmall.lineHeight)
        assertNotEquals(type.bodyLarge.fontFamily, tandemTypography(useSystemFont = true).bodyLarge.fontFamily)
        assertEquals("tnum", type.bodyLarge.fontFeatureSettings)
        val spacing = tandemSpacing(false)
        assertEquals(20.dp, spacing.pagePadding)
        assertEquals(16.dp, spacing.cardPadding)
        assertEquals(12.dp, spacing.pageGap)
        assertEquals(8.dp, spacing.rowGap)
        assertEquals(48.dp, spacing.minTouchTarget)
        assertEquals(42.dp, spacing.iconTile)
    }

    @Test fun sixApprovedColorPresetsProduceDistinctPrimaryAccentsInLightAndDark() {
        val presets = TandemAccentPresets
        val light = presets.map { tandemColorScheme(resolveAppearance("LIGHT", it, "CLOUD", false, false, false)).primary }
        val dark = presets.map { tandemColorScheme(resolveAppearance("DARK", it, "CLOUD", false, false, false)).primary }
        assertEquals(6, light.toSet().size)
        assertEquals(6, dark.toSet().size)
        assertTrue(tandemColorScheme(resolveAppearance("GRADIENT", "GRAPHITE", "CLOUD", false, false, false)).primary !=
            tandemColorScheme(resolveAppearance("GRADIENT", "OCEAN", "CLOUD", false, false, false)).primary)
    }

    @Test fun allPresetsProvideDistinctSemanticSurfacesAndReadableActionColors() {
        val presets = TandemAccentPresets
        presets.forEach { preset ->
            listOf("LIGHT", "DARK", "GRADIENT", "SYSTEM").forEach { mode ->
                val scheme = tandemColorScheme(resolveAppearance(mode, preset, "CLOUD", false, false, systemDark = mode == "SYSTEM"))
                assertTrue("$preset/$mode primary differs from background", scheme.primary != scheme.background)
                assertTrue("$preset/$mode surface differs from background", scheme.surface != scheme.background)
                assertTrue("$preset/$mode text differs from surface", scheme.onSurface != scheme.surface)
                assertTrue("$preset/$mode action text differs from action", scheme.onPrimary != scheme.primary)
            }
        }
    }
}
