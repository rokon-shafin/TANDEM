package com.tandem.mobile.data

/**
 * Staged auto-update payloads.
 *
 * A member only ever receives [MemberUpdateCheckDto.update] for a version the
 * Master Admin has approved on the server; before approval the server returns
 * no metadata at all, so there is nothing here for a member build to leak.
 * [AdminUpdateStatusDto] is only returned to the Master Admin account.
 */
data class UpdateMetadataDto(
    val versionCode: Long = 0,
    val versionName: String? = null,
    val apkUrl: String? = null,
    val sha256: String? = null,
    val sizeBytes: Long = 0,
    val notes: String? = null
)

data class MemberUpdateCheckDto(
    val updateAvailable: Boolean = false,
    val currentVersionCode: Long = 0,
    val update: UpdateMetadataDto? = null
)

data class AdminUpdateStatusDto(
    val status: String = "unavailable",
    val approved: UpdateMetadataDto? = null,
    val latest: UpdateMetadataDto? = null,
    val heldVersionCode: Long? = null,
    val fetchError: String? = null
)

data class AppUpdateVersionRequest(val versionCode: Long)
