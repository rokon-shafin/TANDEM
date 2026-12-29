package com.tandem.mobile.ui

import java.time.Instant
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure logic for live-location and screen-time sharing. No Android types here,
 * so every rule that decides whether a point is uploaded, how stale a member
 * looks, or how usage events add up is unit-testable on the JVM.
 */

/** A geographic point in decimal degrees. */
internal data class GeoPoint(val latitude: Double, val longitude: Double)

/** The last point we know the server accepted, for the upload policy. */
internal data class UploadedPoint(val point: GeoPoint, val recordedAtMillis: Long)

internal const val SHARING_MOVE_METERS = 15.0
internal const val SHARING_MOVE_MIN_INTERVAL_MILLIS = 10_000L
internal const val SHARING_HEARTBEAT_MILLIS = 60_000L

/** Great-circle distance in metres. */
internal fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
    val earthRadius = 6_371_000.0
    val dLat = Math.toRadians(b.latitude - a.latitude)
    val dLng = Math.toRadians(b.longitude - a.longitude)
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val h = sin(dLat / 2) * sin(dLat / 2) + cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
    return 2 * earthRadius * atan2(sqrt(h), sqrt(1 - h))
}

/**
 * Adaptive upload policy: while moving, upload at most every 10 s and only
 * after travelling at least 15 m from the last uploaded point; while
 * stationary, send a heartbeat point every 60 s so viewers can tell
 * "still here" apart from "phone offline". The first fix always uploads.
 */
internal fun shouldUploadLocation(
    lastUploaded: UploadedPoint?,
    candidate: GeoPoint,
    candidateAtMillis: Long
): Boolean {
    if (lastUploaded == null) return true
    val elapsed = candidateAtMillis - lastUploaded.recordedAtMillis
    if (elapsed >= SHARING_HEARTBEAT_MILLIS) return true
    if (elapsed < SHARING_MOVE_MIN_INTERVAL_MILLIS) return false
    return distanceMeters(lastUploaded.point, candidate) >= SHARING_MOVE_METERS
}

/** Linear interpolation between two marker positions, fraction clamped to 0..1. */
internal fun interpolateGeoPoint(from: GeoPoint, to: GeoPoint, fraction: Float): GeoPoint {
    val f = fraction.coerceIn(0f, 1f).toDouble()
    return GeoPoint(
        latitude = from.latitude + (to.latitude - from.latitude) * f,
        longitude = from.longitude + (to.longitude - from.longitude) * f
    )
}

/** Parses an ISO instant from the API; null when absent or malformed. */
internal fun parseRecordedAtMillis(recordedAt: String?): Long? =
    recordedAt?.takeIf { it.isNotBlank() }?.let {
        runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
    }

/** A member is "live" while their last point is younger than this. */
internal const val LOCATION_STALE_MILLIS = 3 * 60_000L

internal fun isLocationStale(recordedAtMillis: Long?, nowMillis: Long): Boolean =
    recordedAtMillis == null || nowMillis - recordedAtMillis > LOCATION_STALE_MILLIS

/** Human "last seen" label for a recorded-at instant. */
internal fun lastSeenLabel(recordedAtMillis: Long?, nowMillis: Long): String {
    if (recordedAtMillis == null) return "No location yet"
    val ageSeconds = ((nowMillis - recordedAtMillis) / 1_000L).coerceAtLeast(0L)
    return when {
        ageSeconds < 45L -> "Just now"
        ageSeconds < 90L -> "1 min ago"
        ageSeconds < 3_600L -> "${ageSeconds / 60L} min ago"
        ageSeconds < 7_200L -> "1 hour ago"
        ageSeconds < 86_400L -> "${ageSeconds / 3_600L} hours ago"
        ageSeconds < 172_800L -> "1 day ago"
        else -> "${ageSeconds / 86_400L} days ago"
    }
}

/**
 * Thins a trail for drawing: keeps the first and last points and drops
 * points closer than [minSpacingMeters] to the last kept one, so a 24 h
 * history does not become thousands of polyline vertices.
 */
internal fun simplifyTrail(points: List<GeoPoint>, minSpacingMeters: Double = 12.0): List<GeoPoint> {
    if (points.size <= 2) return points
    val kept = mutableListOf(points.first())
    for (index in 1 until points.lastIndex) {
        if (distanceMeters(kept.last(), points[index]) >= minSpacingMeters) kept += points[index]
    }
    kept += points.last()
    return kept
}

/** Initials for a map marker, e.g. "Rokon Shafin" -> "RS", "Rokon" -> "R". */
internal fun markerInitials(displayName: String): String {
    val words = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return "?"
    val first = words.first().first().uppercaseChar()
    val second = words.getOrNull(1)?.firstOrNull()?.uppercaseChar()
    return if (second == null) first.toString() else "$first$second"
}

/** Google Maps directions deep link for a destination. */
internal fun directionsNavigationUri(latitude: Double, longitude: Double): String =
    "google.navigation:q=$latitude,$longitude"

/** Generic geo URI fallback when Google Maps is not installed. */
internal fun directionsGeoUri(latitude: Double, longitude: Double, label: String): String =
    "geo:$latitude,$longitude?q=$latitude,$longitude(${label.replace("(", "").replace(")", "")})"

/** Web fallback that always resolves. */
internal fun directionsWebUri(latitude: Double, longitude: Double): String =
    "https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude"

// ---- screen-time aggregation -------------------------------------------------

// UsageEvents.Event type values (stable platform constants). ACTIVITY_RESUMED
// and the pre-API-29 MOVE_TO_FOREGROUND share value 1; ACTIVITY_PAUSED and
// MOVE_TO_BACKGROUND share value 2, so one replay covers every Android version.
internal const val USAGE_EVENT_RESUMED = 1
internal const val USAGE_EVENT_PAUSED = 2
internal const val USAGE_EVENT_KEYGUARD_HIDDEN = 18

/** One usage event, reduced to what the aggregation needs. */
internal data class UsageEventSample(
    val packageName: String,
    val type: Int,
    val timeMillis: Long
)

internal data class UsageAggregation(
    val foregroundMillisByPackage: Map<String, Long>,
    val unlocks: Int
)

/**
 * Replays resumed/paused events into per-package foreground time clipped to
 * [dayStartMillis, dayEndMillis]. Events before the window are honoured so an
 * app already in the foreground at midnight counts from midnight; intervals
 * still open at the end close at the window end. Denied packages (launcher,
 * System UI) never accumulate time. Unlocks count keyguard-hidden events
 * inside the window.
 */
internal fun aggregateUsage(
    events: List<UsageEventSample>,
    dayStartMillis: Long,
    dayEndMillis: Long,
    deniedPackages: Set<String>
): UsageAggregation {
    val totals = mutableMapOf<String, Long>()
    val openSince = mutableMapOf<String, Long>()
    var unlocks = 0
    val ordered = events.sortedBy { it.timeMillis }
    for (event in ordered) {
        if (event.timeMillis > dayEndMillis) break
        when (event.type) {
            USAGE_EVENT_RESUMED -> {
                if (event.packageName.isNotBlank() && event.packageName !in deniedPackages &&
                    event.packageName !in openSince
                ) {
                    openSince[event.packageName] = event.timeMillis
                }
            }
            USAGE_EVENT_PAUSED -> {
                val started = openSince.remove(event.packageName) ?: continue
                val clippedStart = maxOf(started, dayStartMillis)
                val clippedEnd = minOf(event.timeMillis, dayEndMillis)
                if (clippedEnd > clippedStart) {
                    totals[event.packageName] =
                        (totals[event.packageName] ?: 0L) + (clippedEnd - clippedStart)
                }
            }
            USAGE_EVENT_KEYGUARD_HIDDEN -> {
                if (event.timeMillis in dayStartMillis..dayEndMillis) unlocks++
            }
        }
    }
    for ((packageName, started) in openSince) {
        val clippedStart = maxOf(started, dayStartMillis)
        if (dayEndMillis > clippedStart) {
            totals[packageName] = (totals[packageName] ?: 0L) + (dayEndMillis - clippedStart)
        }
    }
    return UsageAggregation(totals.filterValues { it > 0L }, unlocks)
}

/** Whole minutes for a duration, rounded, never negative. */
internal fun usageMinutes(millis: Long): Int =
    if (millis <= 0L) 0 else ((millis + 30_000L) / 60_000L).toInt()

/** "2h 15m" / "45m" / "0m" label for a minute total. */
internal fun screenTimeLabel(totalMinutes: Int): String {
    val minutes = totalMinutes.coerceAtLeast(0)
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours > 0 && rest > 0 -> "${hours}h ${rest}m"
        hours > 0 -> "${hours}h"
        else -> "${rest}m"
    }
}

/** Sharing types the admin matrix can grant, in display order. */
internal val sharingTypeKeys = listOf(
    "LOCATION", "SCREEN_TIME", "TASKS", "PLANNER", "CALENDAR", "FOCUS", "HABITS"
)

internal fun sharingTypeLabel(type: String): String = when (type) {
    "LOCATION" -> "Live location"
    "SCREEN_TIME" -> "Screen time"
    "TASKS" -> "Tasks"
    "PLANNER" -> "Planner"
    "CALENDAR" -> "Calendar"
    "FOCUS" -> "Focus"
    "HABITS" -> "Habits"
    else -> type.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

// ---- onboarding + People visibility (pure, unit-tested) ----------------------

/** Onboarding shows once per account on this phone (or until the server
 *  records it done), never before sign-in and never for another account. */
internal fun shouldShowSharingOnboarding(
    signedIn: Boolean,
    accountId: Long?,
    sharingMeAccountId: Long?,
    serverOnboardingCompleted: Boolean?,
    deviceOnboardingDone: Boolean
): Boolean = signedIn && accountId != null && sharingMeAccountId == accountId &&
    serverOnboardingCompleted != true && !deviceOnboardingDone

internal enum class OnboardingStep {
    WELCOME, NOTIFICATIONS, PRECISE_LOCATION, BACKGROUND_LOCATION,
    USAGE_ACCESS, ALARMS_AND_BATTERY, AGREEMENT
}

internal val onboardingSteps = OnboardingStep.entries.toList()

/** Why a category of a person is or is not readable right now. */
internal enum class CategoryAccess {
    /** Your own data. */
    SELF,
    /** The admin granted you this category (and consent, where needed, is on or unknown). */
    ALLOWED,
    /** No grant: the admin has not shared this category with you. */
    LOCKED,
    /** Granted, but the member's own location/screen-time switch is off. */
    CONSENT_OFF
}

internal data class PeoplePerson(
    val userId: Long,
    val displayName: String,
    val masterAdmin: Boolean = false,
    val isSelf: Boolean = false,
    /** Categories the viewer may read, before consent checks. */
    val grantedTypes: Set<String> = emptySet(),
    val locationConsent: Boolean? = null,
    val screenTimeConsent: Boolean? = null,
    val onboardingCompleted: Boolean? = null
) {
    fun accessFor(type: String): CategoryAccess = when {
        isSelf -> CategoryAccess.SELF
        type !in grantedTypes -> CategoryAccess.LOCKED
        type == "LOCATION" && locationConsent == false -> CategoryAccess.CONSENT_OFF
        type == "SCREEN_TIME" && screenTimeConsent == false -> CategoryAccess.CONSENT_OFF
        else -> CategoryAccess.ALLOWED
    }

    fun canRead(type: String): Boolean =
        accessFor(type) == CategoryAccess.SELF || accessFor(type) == CategoryAccess.ALLOWED
}

/**
 * Builds the People list from what the server already returns.
 *
 * Direction is always viewer -> subject: [canView] rows are subjects the
 * signed-in viewer may read, per category. The Master Admin additionally
 * sees every member (from the admin user list) in every category, with
 * location/screen time still blocked when that member's consent is off.
 * A live point implies a LOCATION grant even if canView lagged behind.
 * Members the viewer has no grant for are not invented: without a server
 * people list the app cannot know they exist, and says so in the UI.
 */
internal fun buildPeople(
    selfId: Long?,
    selfName: String,
    viewerIsMasterAdmin: Boolean,
    canView: List<com.tandem.mobile.data.SharingPersonTypesDto>,
    liveUserIds: Map<Long, String>,
    adminUsers: List<com.tandem.mobile.data.SharingUserDto>
): List<PeoplePerson> {
    val people = linkedMapOf<Long, PeoplePerson>()
    if (selfId != null) {
        people[selfId] = PeoplePerson(
            userId = selfId,
            displayName = selfName.ifBlank { "You" },
            masterAdmin = viewerIsMasterAdmin,
            isSelf = true,
            grantedTypes = sharingTypeKeys.toSet()
        )
    }
    canView.forEach { row ->
        if (row.userId <= 0L || row.userId == selfId) return@forEach
        val existing = people[row.userId]
        people[row.userId] = PeoplePerson(
            userId = row.userId,
            displayName = row.safeName(),
            masterAdmin = row.masterAdmin || existing?.masterAdmin == true,
            grantedTypes = (existing?.grantedTypes.orEmpty() +
                row.safeTypes().map { it.uppercase() }).intersect(sharingTypeKeys.toSet()),
            locationConsent = row.locationConsent ?: existing?.locationConsent,
            screenTimeConsent = row.screenTimeConsent ?: existing?.screenTimeConsent,
            onboardingCompleted = row.onboardingCompleted ?: existing?.onboardingCompleted
        )
    }
    liveUserIds.forEach { (userId, name) ->
        if (userId <= 0L || userId == selfId) return@forEach
        val existing = people[userId]
        people[userId] = (existing ?: PeoplePerson(userId, name)).copy(
            displayName = existing?.displayName ?: name,
            grantedTypes = (existing?.grantedTypes.orEmpty() + "LOCATION")
        )
    }
    if (viewerIsMasterAdmin) {
        adminUsers.forEach { user ->
            if (user.id <= 0L || user.id == selfId) return@forEach
            val existing = people[user.id]
            people[user.id] = PeoplePerson(
                userId = user.id,
                displayName = user.safeName(),
                masterAdmin = user.masterAdmin,
                grantedTypes = sharingTypeKeys.toSet(),
                locationConsent = user.locationConsent ?: existing?.locationConsent,
                screenTimeConsent = user.screenTimeConsent ?: existing?.screenTimeConsent,
                onboardingCompleted = user.onboardingCompleted ?: existing?.onboardingCompleted
            )
        }
    }
    // Self first, then alphabetical: stable selector order across refreshes.
    return people.values.sortedWith(
        compareByDescending<PeoplePerson> { it.isSelf }
            .thenBy { it.displayName.lowercase() }
    )
}

/** One matrix cell lookup; direction is viewer -> subject, never reversed. */
internal fun sharingGrantAllowed(
    permissions: List<com.tandem.mobile.data.SharingPermissionDto>,
    viewerId: Long,
    subjectId: Long,
    type: String
): Boolean = permissions.any {
    it.viewerId == viewerId && it.subjectId == subjectId &&
        it.type.equals(type, ignoreCase = true) && it.allowed
}

/** "Who can see me", grouped by viewer with every category they may read. */
internal fun whoCanSeeMe(
    viewers: List<com.tandem.mobile.data.SharingPersonTypesDto>
): List<Pair<String, List<String>>> = viewers
    .filter { it.userId > 0L }
    .map { viewer ->
        viewer.safeName() to sharingTypeKeys.filter { type ->
            viewer.safeTypes().any { it.equals(type, ignoreCase = true) }
        }
    }
    .filter { it.second.isNotEmpty() }
    .sortedBy { it.first.lowercase() }
