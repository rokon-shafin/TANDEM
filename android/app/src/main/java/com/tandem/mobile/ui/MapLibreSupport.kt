package com.tandem.mobile.ui

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Free MapLibre basemap configuration.
 *
 * OpenFreeMap's public instance needs no account, API key or billing and
 * allows commercial use; attribution is the requirement, and it is shown
 * both by MapLibre's attribution control and the on-map credit line. It is
 * donation-funded with no SLA, which suits TANDEM's small member group;
 * self-hosting the same open-source stack is the escape hatch if the group
 * ever outgrows the public instance.
 */
internal const val TANDEM_MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
internal const val TANDEM_MAP_ATTRIBUTION =
    "OpenFreeMap © OpenMapTiles © OpenStreetMap contributors"

/** Stable style-image id for one member marker variant. */
internal fun memberMarkerImageId(userId: Long, signature: String): String =
    "tandem-member-$userId-${signature.hashCode().toUInt().toString(16)}"

/** GeoJSON FeatureCollection of member points for the marker symbol layer. */
internal fun membersGeoJson(members: List<MapMember>, selectedUserId: Long?): String =
    buildString {
        append("{\"type\":\"FeatureCollection\",\"features\":[")
        members.forEachIndexed { index, member ->
            if (index > 0) append(',')
            val selected = member.userId == selectedUserId
            val signature = "${member.displayName}|${member.stale}|$selected"
            append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
            append(member.point.longitude).append(',').append(member.point.latitude)
            append("]},\"properties\":{\"userId\":").append(member.userId)
            append(",\"icon\":\"").append(memberMarkerImageId(member.userId, signature))
            append("\"}}")
        }
        append("]}")
    }

/** GeoJSON LineString for the selected member's trail (empty when < 2 points). */
internal fun trailGeoJson(trail: List<GeoPoint>): String =
    if (trail.size < 2) {
        EMPTY_FEATURE_COLLECTION
    } else {
        buildString {
            append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"LineString\",\"coordinates\":[")
            trail.forEachIndexed { index, point ->
                if (index > 0) append(',')
                append('[').append(point.longitude).append(',').append(point.latitude).append(']')
            }
            append("]},\"properties\":{}}")
        }
    }

/** GeoJSON Polygon approximating the accuracy circle around [center]. */
internal fun accuracyGeoJson(center: GeoPoint?, accuracyMeters: Double?): String {
    if (center == null || accuracyMeters == null || accuracyMeters <= 5.0) {
        return EMPTY_FEATURE_COLLECTION
    }
    val points = accuracyCirclePoints(center, accuracyMeters)
    return buildString {
        append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[[")
        points.forEachIndexed { index, point ->
            if (index > 0) append(',')
            append('[').append(point.longitude).append(',').append(point.latitude).append(']')
        }
        append("]]},\"properties\":{}}")
    }
}

/** Closed ring of points [radiusMeters] from [center] (equirectangular approx). */
internal fun accuracyCirclePoints(
    center: GeoPoint,
    radiusMeters: Double,
    segments: Int = 48
): List<GeoPoint> {
    val latRadius = radiusMeters / METERS_PER_DEGREE_LATITUDE
    val lngRadius = radiusMeters /
        (METERS_PER_DEGREE_LATITUDE * cos(center.latitude * PI / 180.0).coerceAtLeast(0.01))
    return (0..segments).map { step ->
        val angle = 2.0 * PI * step / segments
        GeoPoint(
            latitude = center.latitude + latRadius * sin(angle),
            longitude = center.longitude + lngRadius * cos(angle)
        )
    }
}

private const val EMPTY_FEATURE_COLLECTION =
    "{\"type\":\"FeatureCollection\",\"features\":[]}"
private const val METERS_PER_DEGREE_LATITUDE = 111_320.0
