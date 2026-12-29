package com.tandem.mobile.data

/**
 * DTOs for the opt-in live-location / screen-time sharing API
 * (`api/v1/sharing/...`, backend PR #22).
 *
 * <p>Every field is nullable or defaulted on purpose: Gson bypasses Kotlin
 * constructors, so a missing or renamed server field must degrade to a safe
 * default (sharing off, empty lists) instead of a null hiding in a non-null
 * type. This package is kept by the R8 rules, like the other DTOs.
 */
data class SharingConsentDto(
    val locationEnabled: Boolean = false,
    val screenTimeEnabled: Boolean = false
)

data class SharingPersonTypesDto(
    val userId: Long = 0L,
    val displayName: String? = null,
    val types: List<String>? = null,
    // Optional contract fields (backend may add them): they let the People
    // view tell "consent off" apart from "no data yet" and show locked
    // members honestly. Absent = unknown, never assumed on.
    val masterAdmin: Boolean = false,
    val locationConsent: Boolean? = null,
    val screenTimeConsent: Boolean? = null,
    val onboardingCompleted: Boolean? = null
) {
    fun safeTypes(): List<String> = types.orEmpty().filter { it.isNotBlank() }
    fun safeName(): String = displayName?.takeIf { it.isNotBlank() } ?: "Member"
}

data class SharingMeDto(
    val userId: Long = 0L,
    val displayName: String? = null,
    val masterAdmin: Boolean = false,
    val consent: SharingConsentDto? = null,
    val viewers: List<SharingPersonTypesDto>? = null,
    val canView: List<SharingPersonTypesDto>? = null,
    // Optional: server-recorded onboarding completion for this account.
    // When true the device skips onboarding even on a new phone; when
    // absent the per-account device record decides.
    val onboardingCompleted: Boolean? = null
) {
    fun safeConsent(): SharingConsentDto = consent ?: SharingConsentDto()
    fun safeViewers(): List<SharingPersonTypesDto> = viewers.orEmpty()
    fun safeCanView(): List<SharingPersonTypesDto> = canView.orEmpty()
}

data class SharingConsentRequest(
    val locationEnabled: Boolean,
    val screenTimeEnabled: Boolean
)

data class SharingUserDto(
    val id: Long = 0L,
    val displayName: String? = null,
    val masterAdmin: Boolean = false,
    val locationConsent: Boolean? = null,
    val screenTimeConsent: Boolean? = null,
    val onboardingCompleted: Boolean? = null
) {
    fun safeName(): String = displayName?.takeIf { it.isNotBlank() } ?: "Member"
}

data class SharingPermissionDto(
    val viewerId: Long = 0L,
    val subjectId: Long = 0L,
    val type: String? = null,
    val allowed: Boolean = false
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
