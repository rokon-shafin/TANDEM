package com.tandem.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharingSupportTest {
    private val home = GeoPoint(23.8103, 90.4125)

    @Test fun firstFixAlwaysUploads() {
        assertTrue(shouldUploadLocation(null, home, 1_000L))
    }

    @Test fun stationaryFixWaitsForHeartbeat() {
        val last = UploadedPoint(home, 0L)
        assertFalse(shouldUploadLocation(last, home, 30_000L))
        assertTrue(shouldUploadLocation(last, home, 60_000L))
    }

    @Test fun movementUploadsAfterTenSecondsAndFifteenMetres() {
        val last = UploadedPoint(home, 0L)
        val moved = GeoPoint(home.latitude + 0.0003, home.longitude)
        assertTrue(distanceMeters(home, moved) > 15.0)
        assertFalse(shouldUploadLocation(last, moved, 5_000L))
        assertTrue(shouldUploadLocation(last, moved, 10_000L))
        val barelyMoved = GeoPoint(home.latitude + 0.00005, home.longitude)
        assertFalse(shouldUploadLocation(last, barelyMoved, 20_000L))
    }

    @Test fun interpolationClampsFraction() {
        val target = GeoPoint(24.0, 91.0)
        assertEquals(home, interpolateGeoPoint(home, target, -1f))
        assertEquals(target, interpolateGeoPoint(home, target, 2f))
        val middle = interpolateGeoPoint(home, target, 0.5f)
        assertEquals((home.latitude + target.latitude) / 2, middle.latitude, 0.000001)
    }

    @Test fun staleAndLastSeenLabels() {
        val now = 1_000_000_000L
        assertTrue(isLocationStale(null, now))
        assertFalse(isLocationStale(now - 60_000L, now))
        assertTrue(isLocationStale(now - 10 * 60_000L, now))
        assertEquals("Just now", lastSeenLabel(now - 5_000L, now))
        assertEquals("5 min ago", lastSeenLabel(now - 5 * 60_000L, now))
        assertEquals("2 hours ago", lastSeenLabel(now - 2 * 3_600_000L, now))
        assertEquals("No location yet", lastSeenLabel(null, now))
    }

    @Test fun recordedAtParsingRejectsGarbage() {
        assertEquals(
            0L,
            parseRecordedAtMillis("1970-01-01T00:00:00Z")
        )
        assertEquals(null, parseRecordedAtMillis("not-a-date"))
        assertEquals(null, parseRecordedAtMillis(null))
        assertEquals(null, parseRecordedAtMillis(" "))
    }

    @Test fun trailSimplificationKeepsEndsAndDropsClosePoints() {
        val points = (0..10).map { GeoPoint(home.latitude + it * 0.00005, home.longitude) }
        val simplified = simplifyTrail(points, minSpacingMeters = 20.0)
        assertEquals(points.first(), simplified.first())
        assertEquals(points.last(), simplified.last())
        assertTrue(simplified.size < points.size)
        assertEquals(points.take(2), simplifyTrail(points.take(2)))
    }

    @Test fun markerInitialsAndDirectionsUris() {
        assertEquals("RS", markerInitials("Rokon Shafin"))
        assertEquals("R", markerInitials("Rokon"))
        assertEquals("?", markerInitials("  "))
        assertEquals(
            "google.navigation:q=23.8103,90.4125",
            directionsNavigationUri(23.8103, 90.4125)
        )
        assertTrue(directionsGeoUri(1.0, 2.0, "Home").startsWith("geo:1.0,2.0"))
        assertTrue(directionsWebUri(1.0, 2.0).contains("destination=1.0,2.0"))
    }

    @Test fun usageAggregationClipsToDayAndCountsUnlocks() {
        val dayStart = 1_000_000L
        val dayEnd = dayStart + 86_400_000L
        val events = listOf(
            // Already foreground before midnight, paused 30 min into the day.
            UsageEventSample("app.a", USAGE_EVENT_RESUMED, dayStart - 600_000L),
            UsageEventSample("app.a", USAGE_EVENT_PAUSED, dayStart + 1_800_000L),
            // Normal 10-minute session.
            UsageEventSample("app.b", USAGE_EVENT_RESUMED, dayStart + 3_600_000L),
            UsageEventSample("app.b", USAGE_EVENT_PAUSED, dayStart + 4_200_000L),
            // Launcher is denied even with a long session.
            UsageEventSample("launcher", USAGE_EVENT_RESUMED, dayStart),
            UsageEventSample("launcher", USAGE_EVENT_PAUSED, dayStart + 7_200_000L),
            // Still open at day end: clipped to the window.
            UsageEventSample("app.c", USAGE_EVENT_RESUMED, dayEnd - 300_000L),
            UsageEventSample("", USAGE_EVENT_KEYGUARD_HIDDEN, dayStart + 100L),
            UsageEventSample("", USAGE_EVENT_KEYGUARD_HIDDEN, dayStart + 200L),
            UsageEventSample("", USAGE_EVENT_KEYGUARD_HIDDEN, dayStart - 100L)
        )
        val result = aggregateUsage(events, dayStart, dayEnd, setOf("launcher"))
        assertEquals(1_800_000L, result.foregroundMillisByPackage["app.a"])
        assertEquals(600_000L, result.foregroundMillisByPackage["app.b"])
        assertEquals(300_000L, result.foregroundMillisByPackage["app.c"])
        assertFalse(result.foregroundMillisByPackage.containsKey("launcher"))
        assertEquals(2, result.unlocks)
    }

    @Test fun usageAggregationIgnoresDuplicateResumesAndOrphanPauses() {
        val events = listOf(
            UsageEventSample("app.a", USAGE_EVENT_PAUSED, 100L),
            UsageEventSample("app.a", USAGE_EVENT_RESUMED, 200L),
            UsageEventSample("app.a", USAGE_EVENT_RESUMED, 300L),
            UsageEventSample("app.a", USAGE_EVENT_PAUSED, 800L)
        )
        val result = aggregateUsage(events, 0L, 10_000L, emptySet())
        assertEquals(600L, result.foregroundMillisByPackage["app.a"])
    }

    @Test fun screenTimeLabelsAndMinutes() {
        assertEquals(0, usageMinutes(0L))
        assertEquals(1, usageMinutes(45_000L))
        assertEquals(2, usageMinutes(90_000L))
        assertEquals("0m", screenTimeLabel(0))
        assertEquals("45m", screenTimeLabel(45))
        assertEquals("2h", screenTimeLabel(120))
        assertEquals("2h 15m", screenTimeLabel(135))
    }

    @Test fun sharingTypesCoverTheMatrix() {
        assertEquals(
            listOf("LOCATION", "SCREEN_TIME", "TASKS", "PLANNER", "CALENDAR", "FOCUS", "HABITS"),
            sharingTypeKeys
        )
        assertEquals("Live location", sharingTypeLabel("LOCATION"))
        assertEquals("Screen time", sharingTypeLabel("SCREEN_TIME"))
    }
}
