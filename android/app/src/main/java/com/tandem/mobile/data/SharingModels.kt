package com.tandem.mobile.data

/**
 * DTOs for the sharing API (`api/v1/sharing/...`, backend PRs #22 + #35).
 *
 * Every field is nullable or defaulted on purpose: Gson bypasses Kotlin
 * constructors, so a missing or renamed server field must degrade to a safe
 * default (sharing off, empty lists) instead of a null hiding in a non-null
 * type. This package is kept by the R8 rules, like the other DTOs.
 *
 * Contract (PR #35): a member who completed onboarding (first consent save,
 * even with both sensitive switches off) is visible to the Master Admin in
 * every category, and to members the admin granted, except LOCATION /
 * SCREEN_TIME which also need that member's own consent switch on. The
 * admin's own data is visible only where the admin granted it (plus the
 * admin's own consent for the sensitive types).
 */
data class SharingConsentDto(
    val locationEnabled: Boolean = false,
    val screenTimeEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false
)

/** One viewer/subject row of sharing/me: [types] are effectively viewable now. */
data class SharingPersonTypesDto(
    val userId: Long = 0L,
    val displayName: String? = null,
    val types: List<String>? = null
) {
    fun safeTypes(): List<String> = types.orEmpty().filter { it.isNotBlank() }
    fun safeName(): String = displayName?.takeIf { it.isNotBlank() } ?: "Member"
}

data class SharingMeDto(
    val userId: Long = 0L,
    val displayName: String? = null,
    val masterAdmin: Boolean = false,
    val consent: SharingConsentDto? = null,
    val onboardingCompleted: Boolean = false,
    val viewers: List<SharingPersonTypesDto>? = null,
    val canView: List<SharingPersonTypesDto>? = null
) {
    fun safeConsent(): SharingConsentDto = consent ?: SharingConsentDto()
    fun safeViewers(): List<SharingPersonTypesDto> = viewers.orEmpty()
    fun safeCanView(): List<SharingPersonTypesDto> = canView.orEmpty()
    /** Server-recorded onboarding; consent carries the same flag. */
    fun isOnboardingCompleted(): Boolean =
        onboardingCompleted || safeConsent().onboardingCompleted
}

data class SharingConsentRequest(
    val locationEnabled: Boolean,
    val screenTimeEnabled: Boolean
)

/** Admin matrix user: consent state rides along so invisibility is explained. */
data class SharingUserDto(
    val id: Long = 0L,
    val displayName: String? = null,
    val masterAdmin: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val locationEnabled: Boolean = false,
    val screenTimeEnabled: Boolean = false
) {
    fun safeName(): String = displayName?.takeIf { it.isNotBlank() } ?: "Member"
}

data class SharingPermissionDto(
    val viewerId: Long = 0L,
    val subjectId: Long = 0L,
    val type: String? = null,
    /** Stored grant. */
    val allowed: Boolean = false,
    /** Actually viewable now after onboarding/consent/admin rules. */
    val effectiveAllowed: Boolean = false
)

data class SharingPermissionsDto(
    val users: List<SharingUserDto>? = null,
    val permissions: List<SharingPermissionDto>? = null
) {
    fun safeUsers(): List<SharingUserDto> = users.orEmpty()
    fun safePermissions(): List<SharingPermissionDto> = permissions.orEmpty()
}

data class SharingPermissionRequest(
    val viewerId: Long,
    val subjectId: Long,
    val type: String,
    val allowed: Boolean
)

/**
 * One pickable member from GET sharing/members. [viewableTypes] is what the
 * signed-in account may read right now; [grantedTypes] is the stored admin
 * grant (empty for the admin viewer, who needs none for members, and for
 * self). [blockedReason] is NOT_ONBOARDED, NO_GRANT or null.
 */
data class SharingMemberDto(
    val userId: Long = 0L,
    val displayName: String? = null,
    val masterAdmin: Boolean = false,
    val self: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val viewableTypes: List<String>? = null,
    val grantedTypes: List<String>? = null,
    val blockedReason: String? = null
) {
    fun safeName(): String = displayName?.takeIf { it.isNotBlank() } ?: "Member"
    fun safeViewableTypes(): List<String> =
        viewableTypes.orEmpty().filter { it.isNotBlank() }.map { it.uppercase() }
    fun safeGrantedTypes(): List<String> =
        grantedTypes.orEmpty().filter { it.isNotBlank() }.map { it.uppercase() }
}

data class SharingCalendarEntryDto(
    val type: String? = null,
    val id: Long = 0L,
    val title: String? = null,
    val date: String? = null,
    val start: String? = null,
    val end: String? = null,
    val allDay: Boolean = false,
    val status: String? = null
) {
    fun safeTitle(): String = title?.takeIf { it.isNotBlank() } ?: "Calendar entry"
}

data class SharingFocusDataDto(
    val current: FocusDto? = null,
    val recent: List<FocusDto>? = null,
    val totalFocusedSeconds: Long = 0L,
    val todayFocusedSeconds: Long = 0L
) {
    fun safeRecent(): List<FocusDto> = recent.orEmpty()
}

/**
 * GET sharing/members/{subjectId}/data. A denied category is null and listed
 * in [deniedTypes]; a permitted category with no data yet is an empty list
 * (location: null with [hasLocationData] false). Nothing viewable still
 * returns 200 with [blockedReason] set.
 */
data class SharingMemberDataDto(
    val subject: SharingMemberDto? = null,
    val viewableTypes: List<String>? = null,
    val deniedTypes: List<String>? = null,
    val blockedReason: String? = null,
    val location: LiveLocationDto? = null,
    val hasLocationData: Boolean = false,
    val screenTime: List<ScreenTimeDayDto>? = null,
    val tasks: List<TaskDto>? = null,
    val planner: List<PlannerDto>? = null,
    val calendar: List<SharingCalendarEntryDto>? = null,
    val focus: SharingFocusDataDto? = null,
    val habits: List<HabitDto>? = null
) {
    fun safeViewableTypes(): List<String> =
        viewableTypes.orEmpty().filter { it.isNotBlank() }.map { it.uppercase() }
    fun safeDeniedTypes(): List<String> =
        deniedTypes.orEmpty().filter { it.isNotBlank() }.map { it.uppercase() }
}

data class LocationPointRequest(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double?,
    val batteryPercent: Int?,
    val recordedAt: String
)

data class LocationUploadRequest(val points: List<LocationPointRequest>)

data class LocationAcceptedDto(val accepted: Int = 0)

data class LiveLocationDto(
    val userId: Long = 0L,
    val displayName: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double? = null,
    val batteryPercent: Int? = null,
    val recordedAt: String? = null,
    val sharing: Boolean = false
) {
    fun safeName(): String = displayName?.takeIf { it.isNotBlank() } ?: "Member"
}

data class ScreenTimeAppRequest(
    val packageName: String,
    val appName: String,
    val minutes: Int
)

data class ScreenTimeUploadRequest(
    val date: String,
    val totalMinutes: Int,
    val unlocks: Int,
    val apps: List<ScreenTimeAppRequest>
)

data class ScreenTimeAppDto(
    val packageName: String? = null,
    val appName: String? = null,
    val minutes: Int = 0
) {
    fun safeName(): String = appName?.takeIf { it.isNotBlank() }
        ?: packageName?.substringAfterLast('.')?.takeIf { it.isNotBlank() }
        ?: "App"
}

data class ScreenTimeDayDto(
    val date: String? = null,
    val totalMinutes: Int = 0,
    val unlocks: Int = 0,
    val apps: List<ScreenTimeAppDto>? = null
) {
    fun safeApps(): List<ScreenTimeAppDto> = apps.orEmpty()
}

/**
 * GET api/v1/admin/users/{id}/data/counts (backend PR #37): exact
 * primary-row counts per moderation category, numbers only. Gson bypasses
 * constructors, so [counts] stays nullable and [safeCounts] normalises it:
 * canonical category ids only, negative values dropped to zero.
 */
data class AdminDataCountsDto(
    val userId: Long = 0L,
    val counts: Map<String, Long>? = null
) {
    fun safeCounts(): Map<String, Long> = counts.orEmpty()
        .mapKeys { (key, _) -> key.trim().lowercase().replace('_', '-') }
        .mapValues { (_, value) -> value.coerceAtLeast(0L) }
}

/** Result of an admin data delete (backend PR #37 contract). */
data class AdminDataDeleteResultDto(
    val userId: Long = 0L,
    val category: String? = null,
    val itemId: String? = null,
    val deletedCount: Long = 0L
)
