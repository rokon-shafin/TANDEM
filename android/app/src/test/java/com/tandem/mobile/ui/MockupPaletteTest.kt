package com.tandem.mobile.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
