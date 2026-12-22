package com.tandem.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.Color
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
        assertEquals("OCEAN", resolveAppearance("LIGHT", null, null, false, false, false).accent)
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
        assertEquals(Color(0xFF0B1220), dark.background)
        assertEquals(Color(0xFF0D1728), gradient.background)
        assertEquals(Color(0xFF16233F).copy(alpha = .92f), gradient.surface)
        assertEquals(Color(0xFFB9C6DE), dark.onSurfaceVariant)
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
        assertEquals(Color(0xFF4A5A68), graphite.primary)
        assertEquals(Color(0xFF0B9CE8), TandemPalettes.getValue("SAGE").tertiary)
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

    @Test fun fourApprovedColorPresetsProduceDistinctPrimaryAccentsInLightAndDark() {
        val presets = listOf("OCEAN", "SAGE", "VIOLET", "GRAPHITE")
        val light = presets.map { tandemColorScheme(resolveAppearance("LIGHT", it, "CLOUD", false, false, false)).primary }
        val dark = presets.map { tandemColorScheme(resolveAppearance("DARK", it, "CLOUD", false, false, false)).primary }
        assertEquals(4, light.toSet().size)
        assertEquals(4, dark.toSet().size)
        assertTrue(tandemColorScheme(resolveAppearance("GRADIENT", "GRAPHITE", "CLOUD", false, false, false)).primary !=
            tandemColorScheme(resolveAppearance("GRADIENT", "OCEAN", "CLOUD", false, false, false)).primary)
    }

    @Test fun allPresetsProvideDistinctSemanticSurfacesAndReadableActionColors() {
        val presets = listOf("OCEAN", "SAGE", "VIOLET", "GRAPHITE")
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
