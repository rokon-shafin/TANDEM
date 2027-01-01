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
    "LOCATION", "SCREEN_TIME", "TASKS", "GOALS", "PLANNER", "CALENDAR",
    "ROUTINE", "JOURNAL", "HABITS", "FOCUS", "TIME_TRACKING", "LEARNING",
    "KNOWLEDGE", "CHALLENGES", "WEEKLY_PLAN", "DAILY_REVIEW", "ACHIEVEMENTS"
)

internal fun sharingTypeLabel(type: String): String = when (type) {
    "LOCATION" -> "Live location"
    "SCREEN_TIME" -> "Screen time"
    "TASKS" -> "Tasks"
    "GOALS" -> "Goals"
    "PLANNER" -> "Planner"
    "CALENDAR" -> "Calendar"
    "ROUTINE" -> "Class routine"
    "JOURNAL" -> "Journal"
    "FOCUS" -> "Focus"
    "HABITS" -> "Habits"
    "TIME_TRACKING" -> "Time tracking"
    "LEARNING" -> "Learning paths"
    "KNOWLEDGE" -> "Knowledge library"
    "CHALLENGES" -> "Challenges"
    "WEEKLY_PLAN" -> "Weekly plan"
    "DAILY_REVIEW" -> "Daily review"
    "ACHIEVEMENTS" -> "Achievements"
    else -> type.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

// ---- onboarding + People visibility (pure, unit-tested) ----------------------

/** Permission onboarding is per account and device. Server-side consent from
 *  another phone does not mean this device's Android permissions were granted.
 *  Never show it before this account's sharing profile has loaded. Choosing
 *  "Not now" records only this device's prompt, never server onboarding. */
internal fun shouldShowSharingOnboarding(
    signedIn: Boolean,
    accountId: Long?,
    sharingMeAccountId: Long?,
    deviceOnboardingDone: Boolean
): Boolean = signedIn && accountId != null && sharingMeAccountId == accountId &&
    !deviceOnboardingDone

internal enum class OnboardingStep {
    WELCOME, NOTIFICATIONS, PRECISE_LOCATION, BACKGROUND_LOCATION,
    USAGE_ACCESS, ALARMS_AND_BATTERY, AGREEMENT
}

internal val onboardingSteps = OnboardingStep.entries.toList()

/**
 * The explicit visibility consequence of completing setup, shown on the
 * welcome and agreement steps and wherever a consent switch could otherwise
 * complete onboarding silently. Completing setup is the first consent save,
 * even with both sensitive switches off.
 */
internal fun onboardingVisibilityText(masterAdmin: Boolean): String =
    if (masterAdmin) {
        "Completing this setup saves your sharing choices. Members can see " +
            "your tasks, planner, calendar, focus and habits only where you " +
            "grant them in Sharing access. Your live location and screen " +
            "time are visible only while your own switches for them stay " +
            "on, and you can pause or turn them off later in Settings."
    } else {
        "Completing this setup makes your tasks, planner, calendar, focus " +
            "and habits visible to the Master Admin, and to any member the " +
            "Master Admin grants each category to. Your live location and " +
            "screen time are different: they are visible only while your " +
            "own switches for them stay on. You can pause or turn location " +
            "and screen-time sharing off later in Settings, and Settings " +
            "shows exactly who can see you."
    }

/** Consequence line for a sensitive switch whose Android permission is missing. */
internal fun onboardingPermissionConsequence(
    type: String,
    switchOn: Boolean,
    permissionGranted: Boolean
): String? = when {
    !switchOn -> null
    type == "LOCATION" && !permissionGranted ->
        "Location switch will be on, but nothing can upload until you allow " +
            "location permission for TANDEM on this phone."
    type == "SCREEN_TIME" && !permissionGranted ->
        "Screen-time switch will be on, but nothing can be read or uploaded " +
            "until you allow Usage Access for TANDEM on this phone."
    else -> null
}

/** Why a category of a person is or is not readable right now. */
internal enum class CategoryAccess {
    /** Your own data. */
    SELF,
    /** In the server's viewableTypes for this subject. */
    ALLOWED,
    /** Member subject has not completed sharing setup yet. */
    NOT_ONBOARDED,
    /** No admin grant for this category (blockedReason NO_GRANT). */
    LOCKED,
    /** Granted (or admin viewer), but the subject's own switch is off. */
    CONSENT_OFF
}

internal data class PeoplePerson(
    val userId: Long,
    val displayName: String,
    val masterAdmin: Boolean = false,
    val isSelf: Boolean = false,
    val viewerIsMasterAdmin: Boolean = false,
    /** Categories the server says this viewer may read right now. */
    val viewableTypes: Set<String> = emptySet(),
    /** Stored admin grants for this viewer -> subject pair. */
    val grantedTypes: Set<String> = emptySet(),
    val onboardingCompleted: Boolean = false,
    /** NOT_ONBOARDED / NO_GRANT / null, exactly as the server sent it. */
    val blockedReason: String? = null
) {
    fun accessFor(type: String): CategoryAccess = when {
        isSelf -> CategoryAccess.SELF
        type in viewableTypes -> CategoryAccess.ALLOWED
        // A member subject who never completed setup is invisible in every
        // category, grant or not. The admin as subject needs no onboarding:
        // grants (plus the admin's own sensitive switches) decide.
        !masterAdmin && !onboardingCompleted -> CategoryAccess.NOT_ONBOARDED
        // Granted but not viewable can only be the subject's sensitive
        // switch being off; same for the admin viewer, who needs no grant
        // for an onboarded member's location/screen time.
        type in grantedTypes -> CategoryAccess.CONSENT_OFF
        viewerIsMasterAdmin && !masterAdmin &&
            (type == "LOCATION" || type == "SCREEN_TIME") ->
            CategoryAccess.CONSENT_OFF
        else -> CategoryAccess.LOCKED
    }

    fun canRead(type: String): Boolean =
        accessFor(type) == CategoryAccess.SELF || accessFor(type) == CategoryAccess.ALLOWED
}

/** Plain-language reason a whole member (or one category) is not visible. */
internal fun peopleBlockedMessage(person: PeoplePerson, type: String? = null): String {
    val category = type?.let { sharingTypeLabel(it).lowercase() }
    return when (if (type == null) null else person.accessFor(type)) {
        CategoryAccess.NOT_ONBOARDED ->
            "${person.displayName} has not completed sharing setup yet, so " +
                "nothing of theirs is visible — not even to the Master Admin. " +
                "They finish it on their own phone; nobody can complete it for them."
        CategoryAccess.CONSENT_OFF ->
            "${person.displayName} has turned $category sharing off on their " +
                "phone, so it is blocked for everyone, the Master Admin included, " +
                "until they turn it back on."
        CategoryAccess.LOCKED ->
            "Not shared with you. The Master Admin has not granted you " +
                "${person.displayName}'s $category; the admin can grant it in " +
                "User Management, Sharing access."
        else -> when (person.blockedReason) {
            "NOT_ONBOARDED" ->
                "${person.displayName} has not completed sharing setup yet, so " +
                    "nothing of theirs is visible — not even to the Master Admin. " +
                    "They finish it on their own phone."
            "NO_GRANT" ->
                "The Master Admin has not granted you any of " +
                    "${person.displayName}'s data yet. The admin can grant " +
                    "categories in User Management, Sharing access."
            else -> "Nothing of ${person.displayName}'s is shared with you right now."
        }
    }
}

/**
 * Builds the People/member-selector list from GET sharing/members only.
 * The server returns everyone pickable with viewable/granted types and the
 * blocked reason, so the client never invents visibility from canView,
 * live points or the admin user list.
 */
internal fun buildPeople(
    members: List<com.tandem.mobile.data.SharingMemberDto>,
    viewerIsMasterAdmin: Boolean
): List<PeoplePerson> = members
    .filter { it.userId > 0L }
    .map { member ->
        PeoplePerson(
            userId = member.userId,
            displayName = member.safeName(),
            masterAdmin = member.masterAdmin,
            isSelf = member.self,
            viewerIsMasterAdmin = viewerIsMasterAdmin,
            viewableTypes = member.safeViewableTypes()
                .intersect(sharingTypeKeys.toSet()),
            grantedTypes = member.safeGrantedTypes()
                .intersect(sharingTypeKeys.toSet()),
            onboardingCompleted = member.onboardingCompleted,
            blockedReason = member.blockedReason
        )
    }
    // Self first, then alphabetical: stable selector order across refreshes.
    .sortedWith(
        compareByDescending<PeoplePerson> { it.isSelf }
            .thenBy { it.displayName.lowercase() }
    )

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

/** Effective (actually viewable now) matrix cell, from effectiveAllowed. */
internal fun sharingEffectiveAllowed(
    permissions: List<com.tandem.mobile.data.SharingPermissionDto>,
    viewerId: Long,
    subjectId: Long,
    type: String
): Boolean = permissions.any {
    it.viewerId == viewerId && it.subjectId == subjectId &&
        it.type.equals(type, ignoreCase = true) && it.effectiveAllowed
}

/**
 * Why a matrix cell is or is not effective right now, for the admin screen.
 * Null when the plain toggle already tells the whole story.
 */
internal fun matrixCellNote(
    viewer: com.tandem.mobile.data.SharingUserDto,
    subject: com.tandem.mobile.data.SharingUserDto,
    type: String,
    allowed: Boolean,
    effectiveAllowed: Boolean
): String? = when {
    effectiveAllowed && !allowed ->
        "Visible to the Master Admin without a grant (setup completed" +
            if (type == "LOCATION" || type == "SCREEN_TIME") {
                " and the member's switch is on)."
            } else {
                ")."
            }
    allowed && !effectiveAllowed && !subject.masterAdmin &&
        !subject.onboardingCompleted ->
        "Granted, but not visible yet: ${subject.safeName()} has not " +
            "completed sharing setup on their phone."
    allowed && !effectiveAllowed && type == "LOCATION" ->
        "Granted, but not visible: ${subject.safeName()}'s location switch is off."
    allowed && !effectiveAllowed && type == "SCREEN_TIME" ->
        "Granted, but not visible: ${subject.safeName()}'s screen-time switch is off."
    allowed && effectiveAllowed -> "Visible now."
    else -> null
}

/** Save confirmation that never claims more than effectiveAllowed allows. */
internal fun sharingPermissionNotice(
    viewerName: String,
    subjectName: String,
    type: String,
    allowed: Boolean,
    effectiveAllowed: Boolean
): String {
    val label = sharingTypeLabel(type).lowercase()
    return when {
        allowed && effectiveAllowed ->
            "Saved: $viewerName can now view $subjectName's $label."
        allowed ->
            "Saved: $viewerName is granted $subjectName's $label, but cannot " +
                "see it yet — the subject has not completed setup or their " +
                "own switch for it is off."
        effectiveAllowed ->
            "Saved: the grant for $subjectName's $label was removed, but " +
                "$viewerName can still view it as Master Admin while setup " +
                "is completed" +
                if (type == "LOCATION" || type == "SCREEN_TIME") {
                    " and the member's switch is on."
                } else {
                    "."
                }
        else ->
            "Saved: $viewerName can no longer view $subjectName's $label."
    }
}

/** "Who can see me", grouped by viewer with every category they may read.
 *  sharing/me viewer types are already effective (grant + onboarding +
 *  sensitive consent applied server-side). */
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

/** Empty "who can see me" explanation, distinguishing not-onboarded. */
internal fun whoCanSeeMeEmptyMessage(
    masterAdmin: Boolean,
    onboardingCompleted: Boolean,
    locationEnabled: Boolean,
    screenTimeEnabled: Boolean
): String = when {
    !masterAdmin && !onboardingCompleted ->
        "Nobody yet — you have not completed sharing setup, so none of your " +
            "data is visible to the Master Admin or any member. Complete " +
            "Permissions & sharing setup below to change that."
    masterAdmin && !locationEnabled && !screenTimeEnabled ->
        "Nobody right now. Members see your data only where you grant it in " +
            "Sharing access, and your location/screen time only while your " +
            "own switches are on."
    else ->
        "Nobody right now. The Master Admin chooses who may view each " +
            "member, category by category, and location/screen time only " +
            "while your own switches are on."
}

// ---- admin moderation (pure, unit-tested) ------------------------------------

/**
 * Every category the backend moderation endpoints support (PR #37), in the
 * order counts are reported. These are the canonical ids sent to
 * GET/DELETE api/v1/admin/users/{id}/data/...; People still deletes with
 * its uppercase sharing types, which the backend accepts as aliases.
 * Calendar is derived from tasks, planner, goals and routines, so it has
 * no category of its own; clearing those clears the calendar.
 */
internal val adminDataCategories = listOf(
    "tasks", "planner", "accountability", "routines", "focus", "habits",
    "goals", "weekly-plans", "learning", "knowledge", "journal",
    "daily-reviews", "time-tracking", "distractions", "challenges",
    "study-notebooks", "notifications", "quick-capture", "location",
    "screen-time", "attachments", "achievements", "activity-history"
)

/** Canonical moderation id for a category in any casing/spelling the app
 *  uses ("SCREEN_TIME" from People, "screen-time" from Member data). */
internal fun adminDataCategoryKey(category: String): String =
    category.trim().lowercase().replace('_', '-')

internal fun adminDataCategoryLabel(category: String): String =
    when (adminDataCategoryKey(category)) {
        "tasks" -> "Tasks"
        "planner" -> "Planner"
        "accountability" -> "Accountability"
        "routines" -> "Routines"
        "focus" -> "Focus"
        "habits" -> "Habits"
        "goals" -> "Goals"
        "weekly-plans" -> "Weekly plans"
        "learning" -> "Learning paths"
        "knowledge" -> "Knowledge"
        "journal" -> "Journal"
        "daily-reviews" -> "Daily reviews"
        "time-tracking" -> "Time tracking"
        "distractions" -> "Distractions"
        "challenges" -> "Challenges"
        "study-notebooks" -> "Study notebooks"
        "notifications" -> "Notifications"
        "quick-capture" -> "Quick capture"
        "location" -> "Location history"
        "screen-time" -> "Screen time"
        "attachments" -> "Attachments"
        "achievements" -> "Achievements"
        "activity-history" -> "Activity history"
        "calendar" -> "Calendar"
        else -> sharingTypeLabel(category)
    }

/** Only the Master Admin ever sees delete-others controls. */
internal fun canAdminModerate(viewerIsMasterAdmin: Boolean): Boolean =
    viewerIsMasterAdmin

/**
 * A Master Admin account's data is protected from moderation deletion
 * (the server answers 403), so the admin is never a delete subject —
 * including themself. Counts for the admin are allowed server-side, but
 * Member data only offers deletable members.
 */
internal fun canAdminDeleteSubject(
    viewerIsMasterAdmin: Boolean,
    subjectIsMasterAdmin: Boolean
): Boolean = viewerIsMasterAdmin && !subjectIsMasterAdmin

/** Calendar entries delete through the category that owns the entry. */
internal fun adminDeleteCategoryForCalendarEntry(entryType: String?): String? =
    when (entryType?.uppercase()) {
        "TASK", "TASKS" -> "TASKS"
        "PLANNER" -> "PLANNER"
        else -> null
    }

/**
 * Confirmation copy: member, category, count, irreversible. With
 * [exactCount] the count came from the server counts endpoint and is
 * stated exactly; without it (People, visible items only) the copy says
 * "at least", because stored data beyond what is shown is deleted too.
 */
internal fun adminDeleteConfirmationText(
    memberName: String,
    category: String,
    itemLabel: String?,
    knownCount: Long?,
    exactCount: Boolean = false
): String {
    val label = adminDataCategoryLabel(category).lowercase()
    return if (itemLabel != null) {
        "Delete \"$itemLabel\" from $memberName's $label? This is permanent " +
            "and cannot be undone."
    } else {
        val count = knownCount?.let {
            if (exactCount) {
                " The server counts exactly $it item(s) in this category."
            } else {
                " At least $it item(s) are currently visible; stored data " +
                    "beyond what is shown here is deleted too."
            }
        } ?: ""
        "Delete all of $memberName's $label data?$count This is permanent " +
            "and cannot be undone. The account itself is not deleted."
    }
}

internal fun adminDeleteSuccessText(
    memberName: String,
    category: String,
    itemLabel: String?,
    deletedCount: Long
): String {
    val label = adminDataCategoryLabel(category).lowercase()
    return if (itemLabel != null) {
        "Deleted \"$itemLabel\" from $memberName's $label."
    } else {
        "Deleted $deletedCount item(s) from $memberName's $label."
    }
}
