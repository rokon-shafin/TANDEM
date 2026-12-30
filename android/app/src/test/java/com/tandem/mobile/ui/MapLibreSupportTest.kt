package com.tandem.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MapLibreSupportTest {

    private val member = MapMember(
        userId = 7L,
        displayName = "Rokon",
        point = GeoPoint(23.8103, 90.4125),
        accuracyMeters = 12.0,
        stale = false
    )

    @Test
    fun styleIsFreeOpenFreeMapWithAttribution() {
        assertEquals("https://tiles.openfreemap.org/styles/liberty", TANDEM_MAP_STYLE_URL)
        assertTrue(TANDEM_MAP_ATTRIBUTION.contains("OpenFreeMap"))
        assertTrue(TANDEM_MAP_ATTRIBUTION.contains("OpenStreetMap"))
    }

    @Test
    fun membersGeoJsonCarriesUserIdIconAndLngLatOrder() {
        val json = membersGeoJson(listOf(member), selectedUserId = 7L)
        assertTrue(json.contains("\"userId\":7"))
        assertTrue(json.contains(memberMarkerImageId(7L, "Rokon|false|true")))
        // GeoJSON coordinates are [longitude, latitude].
        assertTrue(json.contains("[90.4125,23.8103]"))
    }

    @Test
    fun markerImageIdChangesWithSelectionAndStale() {
        val base = memberMarkerImageId(7L, "Rokon|false|false")
        assertTrue(base != memberMarkerImageId(7L, "Rokon|false|true"))
        assertTrue(base != memberMarkerImageId(7L, "Rokon|true|false"))
        assertEquals(base, memberMarkerImageId(7L, "Rokon|false|false"))
    }

    @Test
    fun trailGeoJsonEmptyBelowTwoPoints() {
        assertTrue(trailGeoJson(emptyList()).contains("\"features\":[]"))
        assertTrue(trailGeoJson(listOf(GeoPoint(23.8, 90.4))).contains("\"features\":[]"))
        val line = trailGeoJson(listOf(GeoPoint(23.8, 90.4), GeoPoint(23.81, 90.41)))
        assertTrue(line.contains("\"LineString\""))
        assertTrue(line.contains("[90.4,23.8],[90.41,23.81]"))
    }

    @Test
    fun accuracyCircleIsClosedRingAtRequestedRadius() {
        val center = GeoPoint(23.8103, 90.4125)
        val ring = accuracyCirclePoints(center, radiusMeters = 100.0)
        assertEquals(49, ring.size)
        assertEquals(ring.first().latitude, ring.last().latitude, 1e-9)
        assertEquals(ring.first().longitude, ring.last().longitude, 1e-9)
        ring.forEach { point ->
            val distance = distanceMeters(center, point)
            assertTrue("distance $distance", abs(distance - 100.0) < 2.0)
        }
    }

    @Test
    fun accuracyGeoJsonHiddenWhenMissingOrTiny() {
        assertTrue(accuracyGeoJson(null, 50.0).contains("\"features\":[]"))
        assertTrue(accuracyGeoJson(GeoPoint(23.8, 90.4), null).contains("\"features\":[]"))
        assertTrue(accuracyGeoJson(GeoPoint(23.8, 90.4), 3.0).contains("\"features\":[]"))
        assertTrue(accuracyGeoJson(GeoPoint(23.8, 90.4), 50.0).contains("\"Polygon\""))
    }
}
