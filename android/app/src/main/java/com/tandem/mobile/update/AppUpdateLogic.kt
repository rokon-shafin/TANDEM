package com.tandem.mobile.update

import com.tandem.mobile.data.AdminUpdateStatusDto
import com.tandem.mobile.data.MemberUpdateCheckDto
import com.tandem.mobile.data.UpdateMetadataDto

/**
 * Pure staged-update decisions, kept free of Android types so they are unit
 * tested directly. The server is the real gate (members are never sent an
 * unapproved build); these rules only decide what this phone shows for the
 * metadata it was legitimately given.
 */

/** What this phone may offer the signed-in user right now. */
sealed interface UpdateOffer {
    /** Nothing to show: up to date, held, or not approved for this account. */
    data object None : UpdateOffer

    /** Member offer: a Master-Admin-approved build newer than this install. */
    data class Approved(val update: UpdateMetadataDto) : UpdateOffer

    /** Master Admin only: a published build waiting for check/approve/hold. */
    data class PendingApproval(val update: UpdateMetadataDto, val approvedVersionCode: Long?) : UpdateOffer

    /** Master Admin only: the latest build was held/rejected. */
    data class Held(val update: UpdateMetadataDto, val approvedVersionCode: Long?) : UpdateOffer
}

const val ROLE_MASTER_ADMIN = "MASTER_ADMIN"

/**
 * The one trusted APK location: the authenticated backend proxy path for
 * exactly that version. The GitHub repository is private, so the phone
 * never receives (or could use) a GitHub download URL; the server
 * re-checks the staged gate on download.
 */
const val TRUSTED_APK_PREFIX = "/api/v1/app-update/download/"

private val SHA256_HEX = Regex("[0-9a-fA-F]{64}")

/**
 * Defence in depth on the phone: even metadata from our own server is only
 * acted on when it points at the backend proxy for exactly that
 * version code and carries a real SHA-256 to verify after download.
 */
fun isTrustedUpdate(update: UpdateMetadataDto?): Boolean {
    if (update == null || update.versionCode <= 0) return false
    if (update.apkUrl != TRUSTED_APK_PREFIX + update.versionCode) return false
    val sha = update.sha256 ?: return false
    if (!SHA256_HEX.matches(sha)) return false
    if (update.sizeBytes <= 0) return false
    return true
}

/** Member decision: only the server-approved build, only when newer. */
fun memberOffer(check: MemberUpdateCheckDto?, currentVersionCode: Long): UpdateOffer {
    val update = check?.update ?: return UpdateOffer.None
    if (check.updateAvailable != true) return UpdateOffer.None
    if (!isTrustedUpdate(update)) return UpdateOffer.None
    if (update.versionCode <= currentVersionCode) return UpdateOffer.None
    return UpdateOffer.Approved(update)
}

/**
 * Master Admin decision from the admin status payload. A non-admin role
 * never produces a pending/held offer, whatever the payload says.
 */
fun adminOffer(status: AdminUpdateStatusDto?, role: String, currentVersionCode: Long): UpdateOffer {
    if (role != ROLE_MASTER_ADMIN || status == null) return UpdateOffer.None
    val latest = status.latest ?: return UpdateOffer.None
    if (!isTrustedUpdate(latest)) return UpdateOffer.None
    val approvedCode = status.approved?.versionCode
    return when (status.status) {
        "pending_approval" ->
            if (latest.versionCode > (approvedCode ?: 0L)) {
                UpdateOffer.PendingApproval(latest, approvedCode)
            } else UpdateOffer.None
        "held" -> UpdateOffer.Held(latest, approvedCode)
        else -> UpdateOffer.None
    }
}

/** The build a dialog/notification/badge would refer to, if any. */
fun offerVersionCode(offer: UpdateOffer): Long? = when (offer) {
    is UpdateOffer.Approved -> offer.update.versionCode
    is UpdateOffer.PendingApproval -> offer.update.versionCode
    is UpdateOffer.Held -> offer.update.versionCode
    UpdateOffer.None -> null
}

/**
 * Whether to interrupt with a dialog/notification now. "Later" snoozes that
 * exact version until [snoozedUntilMillis]; a newer version is never snoozed
 * by an older one's Later. The badge is separate and stays while an offer
 * exists (see [badgeVisible]).
 */
fun shouldPrompt(
    offer: UpdateOffer,
    snoozedVersionCode: Long?,
    snoozedUntilMillis: Long,
    nowMillis: Long,
    manual: Boolean
): Boolean {
    val code = offerVersionCode(offer) ?: return false
    if (offer is UpdateOffer.Held) return false
    if (manual) return true
    if (snoozedVersionCode == code && nowMillis < snoozedUntilMillis) return false
    return true
}

/**
 * One-time in-app popup per version: after Master Admin approval a member
 * sees the popup once for that exact version, not on every app open. A
 * newer approved version pops up again. Manual check / notification tap
 * always show the dialog (handled by the caller), and the Later badge
 * remains after the popup is dismissed.
 */
fun shouldShowPopupOnce(
    offer: UpdateOffer,
    lastPopupVersionCode: Long?,
    snoozedVersionCode: Long?,
    snoozedUntilMillis: Long,
    nowMillis: Long
): Boolean {
    val code = offerVersionCode(offer) ?: return false
    if (offer is UpdateOffer.Held) return false
    if (lastPopupVersionCode == code) return false
    if (snoozedVersionCode == code && nowMillis < snoozedUntilMillis) return false
    return true
}

/** A build can move from pending review to approved without changing its version. */
fun offerKind(offer: UpdateOffer): String? = when (offer) {
    is UpdateOffer.Approved -> "approved"
    is UpdateOffer.PendingApproval -> "pending"
    else -> null
}

/** System notification once per version, separate from the popup. */
fun shouldNotifyOnce(offer: UpdateOffer, lastNotifiedVersionCode: Long?): Boolean {
    val code = offerVersionCode(offer) ?: return false
    if (offer is UpdateOffer.Held) return false
    return lastNotifiedVersionCode != code
}

/** Quiet badge on More/Settings while an actionable offer exists. */
fun badgeVisible(offer: UpdateOffer): Boolean =
    offer is UpdateOffer.Approved || offer is UpdateOffer.PendingApproval

/** Later = remind tomorrow; never blocks, never installs by itself. */
const val LATER_SNOOZE_MILLIS: Long = 24L * 60L * 60L * 1000L

fun laterSnoozeUntil(nowMillis: Long): Long = nowMillis + LATER_SNOOZE_MILLIS

/** Human size for the dialog, e.g. "18.4 MB". */
fun updateSizeLabel(sizeBytes: Long): String {
    if (sizeBytes <= 0) return ""
    val mb = sizeBytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
    else String.format(java.util.Locale.US, "%.0f KB", sizeBytes / 1024.0)
}
