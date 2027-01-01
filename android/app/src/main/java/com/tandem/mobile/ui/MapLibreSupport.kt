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
internal const val TANDEM_MAP_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"

/** Light/dark OpenFreeMap style for the app theme (both free, no key). */
internal fun tandemMapStyleUrl(dark: Boolean): String =
    if (dark) TANDEM_MAP_DARK_STYLE_URL else TANDEM_MAP_STYLE_URL

/**
 * Label declutter by zoom, applied over the stock style on the phone.
 *
 * The stock Liberty style stacks a Latin name over a non-Latin name (in
 * Dhaka that is English over Bengali on every road/place) and shows POI and
 * minor-road labels from zoom 15, which in a phone-width map reads as
 * broken, overlapping names. The view rewrites label text to a single
 * Latin/English line and raises these layers' minimum zooms so small
 * street/POI names only appear when zoomed in, as in the approved preview
 * (city: areas + main roads, street: minor names). Returns null to keep
 * the style's own minimum zoom.
 */
internal fun declutteredLabelMinZoom(layerId: String, currentMinZoom: Float): Float? {
    val id = layerId.lowercase()
    val floor = when {
        id.startsWith("poi") -> 16.5f
        id.contains("housenumber") -> 17.5f
        id.contains("highway-name-minor") || id.contains("highway-name-path") -> 16.5f
        id.contains("waterway") && id.contains("label") -> 14f
        id.contains("airport") -> 12f
        else -> return null
    }
    return maxOf(currentMinZoom, floor)
}

/** True for basemap label layers whose text should be one Latin line. */
internal fun isBasemapLabelLayer(layerId: String): Boolean {
    val id = layerId.lowercase()
    if (id.startsWith("tandem-") || id.contains("shield")) return false
    return id.startsWith("label_") || id.startsWith("poi") ||
        id.contains("highway-name") || id.contains("waterway") ||
        id.contains("airport") || id.contains("housenumber")
}

/** Minimal JSON string escaping for member names in GeoJSON properties. */
internal fun jsonEscape(value: String): String = buildString {
    value.forEach { ch ->
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
        }
    }
}
internal const val TANDEM_MAP_ATTRIBUTION =
    "OpenFreeMap © OpenMapTiles © OpenStreetMap contributors"

/** Stable style-image id for one member marker variant. */
internal fun memberMarkerImageId(userId: Long, signature: String): String =
    "tandem-member-$userId-${signature.hashCode().toUInt().toString(16)}"

/** GeoJSON FeatureCollection of member points for the marker symbol layer. */
internal fun membersGeoJson(members: List<MapMember>, selectedUserId: Long?): String =
    buildString {
        append("{\"type\":\"FeatureCollection\",\"features\":[")
        validMapMembers(members).forEachIndexed { index, member ->
            if (index > 0) append(',')
            val selected = member.userId == selectedUserId
            val signature = "${member.displayName}|${member.stale}|$selected"
            append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
            append(member.point.longitude).append(',').append(member.point.latitude)
            append("]},\"properties\":{\"userId\":").append(member.userId)
            append(",\"name\":\"").append(jsonEscape(member.displayName)).append("\"")
            append(",\"icon\":\"").append(memberMarkerImageId(member.userId, signature))
            append("\",\"color\":\"")
                .append(memberMarkerColorHex(member.userId, member.stale, selected))
            append("\",\"selected\":").append(if (selected) 1 else 0)
            append("}}")
        }
        append("]}")
    }

/** GeoJSON LineString for the selected member's trail (empty when < 2 points). */
internal fun trailGeoJson(trail: List<GeoPoint>): String =
    if (trail.filter { it.isValidMapPoint() }.size < 2) {
        EMPTY_FEATURE_COLLECTION
    } else {
        buildString {
            append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"LineString\",\"coordinates\":[")
            trail.filter { it.isValidMapPoint() }.forEachIndexed { index, point ->
                if (index > 0) append(',')
                append('[').append(point.longitude).append(',').append(point.latitude).append(']')
            }
            append("]},\"properties\":{}}")
        }
    }

/** GeoJSON Polygon approximating the accuracy circle around [center]. */
internal fun accuracyGeoJson(center: GeoPoint?, accuracyMeters: Double?): String {
    if (center == null || !center.isValidMapPoint() || accuracyMeters == null || accuracyMeters <= 5.0) {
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

/** Colour used by the always-visible circle under each member icon. */
internal fun memberMarkerColorHex(userId: Long, stale: Boolean, selected: Boolean): String =
    when {
        stale -> "#8A94A6"
        selected -> "#312E81"
        else -> MARKER_COLOR_HEX[(userId.mod(MARKER_COLOR_HEX.size.toLong())).toInt()]
    }

private val MARKER_COLOR_HEX = listOf(
    "#0B7BC0", "#0E9F6E", "#6D5EF0", "#E07B24", "#D64570", "#0E7490"
)

/**
 * Adds this phone's own fix when the server list has no self row (upload
 * still in flight, backend unreachable, or sharing just turned on). This is
 * display-only: it never uploads anything and never invents other members.
 * A fresher server self row wins so the shared position stays authoritative.
 */
internal fun withLocalSelfMarker(
    members: List<MapMember>,
    accountId: Long?,
    displayName: String,
    localPoint: GeoPoint?,
    localAccuracyMeters: Double?,
    serverSelfRecordedAtMillis: Long?,
    localRecordedAtMillis: Long?,
    nowMillis: Long = System.currentTimeMillis()
): List<MapMember> {
    if (accountId == null || localPoint == null) return members
    val serverSelf = members.firstOrNull { it.userId == accountId }
    if (serverSelf != null && serverSelfRecordedAtMillis != null &&
        (localRecordedAtMillis == null || serverSelfRecordedAtMillis >= localRecordedAtMillis)
    ) {
        return members
    }
    val local = MapMember(
        userId = accountId,
        displayName = displayName.ifBlank { "You" },
        point = localPoint,
        accuracyMeters = localAccuracyMeters,
        stale = isLocationStale(localRecordedAtMillis, nowMillis)
    )
    return if (serverSelf == null) listOf(local) + members
    else members.map { if (it.userId == accountId) local else it }
}

/** Font actually served by OpenFreeMap glyphs; MapLibre's default is not. */
internal val TANDEM_MAP_TEXT_FONT = arrayOf("Noto Sans Bold")

/** Reject NaN/out-of-range fixes before they can poison GeoJSON or camera. */
internal fun GeoPoint.isValidMapPoint(): Boolean =
    latitude.isFinite() && longitude.isFinite() &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
        !(latitude == 0.0 && longitude == 0.0)

internal fun validMapMembers(members: List<MapMember>): List<MapMember> =
    members.filter { it.point.isValidMapPoint() }

/** Camera target for first load: center+zoom for close members, bounds otherwise. */
internal data class MapCameraPlan(
    val center: GeoPoint,
    val zoom: Double?,
    val bounds: List<GeoPoint>?
)

/** Start on the followed member at street zoom, or fit everyone in overview. */
internal fun initialMapCameraPlan(members: List<MapMember>, followPoint: GeoPoint?): MapCameraPlan? =
    followPoint?.takeIf { it.isValidMapPoint() }?.let { MapCameraPlan(it, 16.0, null) }
        ?: mapCameraPlan(members)

internal fun mapCameraPlan(members: List<MapMember>): MapCameraPlan? {
    val points = validMapMembers(members).map { it.point }
    if (points.isEmpty()) return null
    val center = GeoPoint(
        latitude = points.map { it.latitude }.average(),
        longitude = points.map { it.longitude }.average()
    )
    val latSpread = points.maxOf { it.latitude } - points.minOf { it.latitude }
    val lngSpread = points.maxOf { it.longitude } - points.minOf { it.longitude }
    return if (points.size == 1 || (latSpread < 0.004 && lngSpread < 0.004)) {
        MapCameraPlan(center = center, zoom = 16.0, bounds = null)
    } else {
        MapCameraPlan(center = center, zoom = null, bounds = points)
    }
}
