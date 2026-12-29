package com.tandem.mobile.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the palette and shape language to the values sampled from the approved mockup.
 *
 * <p>The mockup in `Demo Design/TANDEM Productivity App UI Mockup.png` is the design reference for
 * the mobile app. These assertions stop a later edit from silently drifting away from it.
 */
class MockupPaletteTest {

    @Test fun oceanAccentUsesTheMockupHeaderGradient() {
        val ocean = TandemPalettes.getValue("OCEAN")
        assertEquals(Color(0xFF014B8C), ocean.gradient[0])
        assertEquals(Color(0xFF0B9CE8), ocean.gradient[1])
        assertEquals(Color(0xFF48CBF9), ocean.gradient[2])
        assertEquals(Color(0xFF0B9CE8), ocean.primary)
        assertEquals(Color(0xFF3EC5F7), ocean.secondary)
        assertEquals(Color(0xFF17B97B), ocean.tertiary)
    }

    @Test fun violetAccentUsesTheMockupIndigoHeader() {
        val violet = TandemPalettes.getValue("VIOLET")
        assertEquals(Color(0xFF17135F), violet.gradient[0])
        assertEquals(Color(0xFF262190), violet.gradient[1])
        assertNotEquals(violet.gradient[0], violet.gradient[2])
    }

    @Test fun pageGroundMatchesTheMockupBackground() {
        assertEquals(Color(0xFFF3F5FE), TandemPageGround)
    }

    @Test fun headerTileUsesTheDeepNavyBlock() {
        assertEquals(Color(0xFF013561), TandemDeepNavy)
    }

    @Test fun indigoDuskAccentUsesThePreviewPaletteAndStatusTokens() {
        val indigo = TandemPalettes.getValue("INDIGO_DUSK")
        assertEquals(Color(0xFF312E81), indigo.gradient[0])
        assertEquals(Color(0xFF4F46E5), indigo.primary)
        assertEquals(Color(0xFFA5B4FC), indigo.secondary)
        val light = tandemSurfaceTokens("INDIGO_DUSK", isDark = false)
        assertEquals(Color(0xFF312E81), light.navy)
        assertEquals(Color(0xFFC7C9F5), light.heroSub)
        assertEquals(Color(0xFFA5B4FC), light.heroKicker)
        assertEquals(Color(0xFFFEF0D6), light.amberSoft)
        assertEquals(Color(0xFF7C4A03), light.amberText)
        assertEquals(Color(0xFFF2B544), light.amberFill)
        assertEquals(Color(0xFFFFFFFF), light.nav)
        val dark = tandemSurfaceTokens("INDIGO_DUSK", isDark = true)
        assertEquals(Color(0xFF25225E), dark.navy)
        assertEquals(Color(0xFF151528), dark.nav)
        assertEquals(Color(0xFF3A2D15), dark.amberSoft)
        assertEquals(Color(0xFFF5C877), dark.amberText)
        assertEquals(Color(0xFFF2B544), dark.amberFill)
        // Previous presets remain present alongside Indigo Dusk.
        listOf("OCEAN", "SAGE", "VIOLET", "GRAPHITE", "EMBER").forEach {
            assertTrue("$it preset must remain available", TandemPalettes.containsKey(it))
        }
    }

    @Test fun everyAccentKeepsADistinctGradient() {
        TandemPalettes.forEach { (name, palette) ->
            assertNotEquals(
                "$name gradient must run from a deep tone to a bright one",
                palette.gradient[0],
                palette.gradient[2]
            )
        }
    }
}
