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

    @Test
    fun darkThemeUsesDarkOpenFreeMapStyle() {
        assertEquals(TANDEM_MAP_STYLE_URL, tandemMapStyleUrl(dark = false))
        assertEquals(
            "https://tiles.openfreemap.org/styles/dark",
            tandemMapStyleUrl(dark = true)
        )
    }

    @Test
    fun labelsDeclutterByZoom() {
        // Minor street/POI names only at street zoom; main labels untouched.
        assertEquals(16.5f, declutteredLabelMinZoom("highway-name-minor", 15f))
        assertEquals(16.5f, declutteredLabelMinZoom("poi_r1", 15f))
        assertEquals(17.5f, declutteredLabelMinZoom("housenumber", 14f))
        assertEquals(null, declutteredLabelMinZoom("highway-name-major", 12.2f))
        assertEquals(null, declutteredLabelMinZoom("label_city", 3f))
        // Never lowers a style minimum that is already stricter.
        assertEquals(18f, declutteredLabelMinZoom("poi_r20", 18f))
    }

    @Test
    fun basemapLabelLayersExcludeMarkersAndShields() {
        assertTrue(isBasemapLabelLayer("label_city"))
        assertTrue(isBasemapLabelLayer("highway-name-minor"))
        assertTrue(isBasemapLabelLayer("poi_r7"))
        assertEquals(false, isBasemapLabelLayer("tandem-markers"))
        assertEquals(false, isBasemapLabelLayer("highway-shield-non-us"))
        assertEquals(false, isBasemapLabelLayer("building"))
    }

    @Test
    fun memberNameIsCarriedAndEscapedInGeoJson() {
        val named = member.copy(displayName = "A \"quoted\" name")
        val json = membersGeoJson(listOf(named), selectedUserId = null)
        assertTrue(json.contains("\"name\":\"A \\\"quoted\\\" name\""))
    }

    @Test
    fun membersGeoJsonCarriesCircleColourAndSelectedFlag() {
        val json = membersGeoJson(listOf(member), selectedUserId = member.userId)
        assertTrue(json.contains("\"color\":\"#312E81\""))
        assertTrue(json.contains("\"selected\":1"))
        assertTrue(json.contains("[90.4125,23.8103]"))
    }

    @Test
    fun localSelfMarkerAppearsWhenServerListHasNoSelf() {
        val other = member.copy(userId = 9L, displayName = "Member")
        val merged = withLocalSelfMarker(
            members = listOf(other),
            accountId = 7L,
            displayName = "Rokon",
            localPoint = GeoPoint(23.81, 90.41),
            localAccuracyMeters = 12.0,
            serverSelfRecordedAtMillis = null,
            localRecordedAtMillis = 2_000L
        )
        assertEquals(listOf(7L, 9L), merged.map { it.userId })
        assertEquals(GeoPoint(23.81, 90.41), merged.first().point)
    }

    @Test
    fun invalidMembersAreExcludedFromGeoJsonAndCamera() {
        val invalid = member.copy(userId = 8L, point = GeoPoint(Double.NaN, 90.4))
        val zero = member.copy(userId = 9L, point = GeoPoint(0.0, 0.0))
        val json = membersGeoJson(listOf(member, invalid, zero), selectedUserId = null)
        assertTrue(json.contains("\"userId\":7"))
        assertEquals(false, json.contains("\"userId\":8"))
        assertEquals(false, json.contains("\"userId\":9"))
        assertEquals(listOf(member), validMapMembers(listOf(member, invalid, zero)))
    }

    @Test
    fun cameraPlanCentersCloseMembersAndBoundsDistantMembers() {
        val close = member.copy(userId = 8L, point = GeoPoint(23.8113, 90.4135))
        val closePlan = mapCameraPlan(listOf(member, close))!!
        assertEquals(16.0, closePlan.zoom)
        assertEquals(null, closePlan.bounds)
        val distant = member.copy(userId = 9L, point = GeoPoint(22.3569, 91.7832))
        val distantPlan = mapCameraPlan(listOf(member, distant))!!
        assertEquals(null, distantPlan.zoom)
        assertEquals(2, distantPlan.bounds?.size)
        assertEquals(null, mapCameraPlan(emptyList()))
    }

    @Test
    fun initialCameraFollowsSelectedFixAndFitsEveryoneInOverview() {
        val distant = member.copy(userId = 9L, point = GeoPoint(22.3569, 91.7832))
        val followed = initialMapCameraPlan(listOf(member, distant), distant.point)!!
        assertEquals(distant.point, followed.center)
        assertEquals(16.0, followed.zoom)
        assertEquals(null, followed.bounds)
        assertEquals(2, initialMapCameraPlan(listOf(member, distant), null)?.bounds?.size)
        assertEquals(2, initialMapCameraPlan(listOf(member, distant), GeoPoint(Double.NaN, 0.0))?.bounds?.size)
    }

    @Test
    fun markerTextFontIsServedByOpenFreeMap() {
        assertEquals(listOf("Noto Sans Bold"), TANDEM_MAP_TEXT_FONT.toList())
    }

    @Test
    fun fresherServerSelfWinsOverLocalFix() {
        val merged = withLocalSelfMarker(
            members = listOf(member),
            accountId = member.userId,
            displayName = "Rokon",
            localPoint = GeoPoint(24.0, 91.0),
            localAccuracyMeters = 5.0,
            serverSelfRecordedAtMillis = 3_000L,
            localRecordedAtMillis = 2_000L
        )
        assertEquals(listOf(member), merged)
    }
    @Test
    fun oldLocalFixIsMarkedStale() {
        val merged = withLocalSelfMarker(
            members = emptyList(), accountId = 7L, displayName = "You",
            localPoint = GeoPoint(23.8, 90.4), localAccuracyMeters = 10.0,
            serverSelfRecordedAtMillis = null, localRecordedAtMillis = 1_000L,
            nowMillis = 1_000L + LOCATION_STALE_MILLIS + 1
        )
        assertTrue(merged.single().stale)
    }

}
