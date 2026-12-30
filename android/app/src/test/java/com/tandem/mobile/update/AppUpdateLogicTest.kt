package com.tandem.mobile.update

import com.tandem.mobile.data.AdminUpdateStatusDto
import com.tandem.mobile.data.MemberUpdateCheckDto
import com.tandem.mobile.data.UpdateMetadataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Staged-update decisions on the phone. The server gate means a member is
 * never sent unapproved metadata; these tests pin the client side too:
 * pending/held offers exist only for the Master Admin role, Later snoozes
 * one version for a day without hiding the badge, and untrusted metadata
 * is never acted on.
 */
class AppUpdateLogicTest {
    private fun metadata(code: Long) = UpdateMetadataDto(
        versionCode = code,
        versionName = "1.0.$code",
        apkUrl = TRUSTED_APK_PREFIX + code,
        sha256 = "a".repeat(64),
        sizeBytes = 18_000_000,
        notes = "- Fixes"
    )

    @Test
    fun memberGetsApprovedNewerBuild() {
        val offer = memberOffer(
            MemberUpdateCheckDto(updateAvailable = true, currentVersionCode = 142, update = metadata(143)),
            currentVersionCode = 142
        )
        assertTrue(offer is UpdateOffer.Approved)
        assertEquals(143L, offerVersionCode(offer))
        assertTrue(badgeVisible(offer))
    }

    @Test
    fun memberSeesNothingBeforeApproval() {
        // Exactly what the server returns while a build is pending/held.
        val offer = memberOffer(
            MemberUpdateCheckDto(updateAvailable = false, currentVersionCode = 142, update = null),
            currentVersionCode = 142
        )
        assertEquals(UpdateOffer.None, offer)
        assertFalse(badgeVisible(offer))
        assertFalse(shouldPrompt(offer, null, 0L, 1_000L, manual = true))
    }

    @Test
    fun memberIgnoresEqualOrOlderApprovedBuild() {
        for (current in listOf(143L, 150L)) {
            val offer = memberOffer(
                MemberUpdateCheckDto(true, current, metadata(143)), current
            )
            assertEquals(UpdateOffer.None, offer)
        }
    }

    @Test
    fun pendingBuildIsMasterAdminOnly() {
        val status = AdminUpdateStatusDto(
            status = "pending_approval", approved = metadata(142), latest = metadata(143)
        )
        val admin = adminOffer(status, ROLE_MASTER_ADMIN, currentVersionCode = 142)
        assertTrue(admin is UpdateOffer.PendingApproval)
        assertTrue(badgeVisible(admin))

        // Same payload in a member's hands produces nothing.
        assertEquals(UpdateOffer.None, adminOffer(status, "USER", 142))
        assertEquals(UpdateOffer.None, adminOffer(status, "", 142))
    }

    @Test
    fun adminOnPendingBuildStillGetsApproveHoldOffer() {
        val status = AdminUpdateStatusDto(
            status = "pending_approval", approved = metadata(142), latest = metadata(143)
        )
        val offer = adminOffer(status, ROLE_MASTER_ADMIN, currentVersionCode = 143)
        assertTrue(offer is UpdateOffer.PendingApproval)
    }

    @Test
    fun heldBuildNeverPromptsOrBadges() {
        val status = AdminUpdateStatusDto(
            status = "held", approved = metadata(142), latest = metadata(143),
            heldVersionCode = 143
        )
        val offer = adminOffer(status, ROLE_MASTER_ADMIN, 142)
        assertTrue(offer is UpdateOffer.Held)
        assertFalse(badgeVisible(offer))
        assertFalse(shouldPrompt(offer, null, 0L, 1_000L, manual = false))
        assertFalse(shouldPrompt(offer, null, 0L, 1_000L, manual = true))
        assertEquals(UpdateOffer.None, adminOffer(status, "USER", 142))
    }

    @Test
    fun approvedStatusProducesNoAdminOffer() {
        val status = AdminUpdateStatusDto(
            status = "approved", approved = metadata(143), latest = metadata(143)
        )
        assertEquals(UpdateOffer.None, adminOffer(status, ROLE_MASTER_ADMIN, 143))
    }

    @Test
    fun laterSnoozesThatVersionForADayButBadgeStays() {
        val offer = UpdateOffer.Approved(metadata(143))
        val now = 1_000_000L
        val until = laterSnoozeUntil(now)
        assertEquals(now + LATER_SNOOZE_MILLIS, until)
        assertFalse(shouldPrompt(offer, 143L, until, now + 1_000L, manual = false))
        assertTrue(shouldPrompt(offer, 143L, until, until + 1L, manual = false))
        // Manual check in Settings always surfaces it.
        assertTrue(shouldPrompt(offer, 143L, until, now + 1_000L, manual = true))
        // Badge remains while snoozed.
        assertTrue(badgeVisible(offer))
    }

    @Test
    fun newerVersionIsNotSnoozedByOlderLater() {
        val offer = UpdateOffer.Approved(metadata(144))
        val now = 1_000_000L
        assertTrue(
            shouldPrompt(offer, 143L, laterSnoozeUntil(now), now + 1_000L, manual = false)
        )
    }

    @Test
    fun untrustedMetadataIsNeverOffered() {
        val good = metadata(143)
        val bad = listOf(
            good.copy(apkUrl = "https://evil.example.com/TANDEM-143.apk"),
            good.copy(apkUrl = TRUSTED_APK_PREFIX + "999"),
            good.copy(apkUrl = "http://github.com/rokon-shafin/TANDEM/releases/download/latest-debug/TANDEM-143.apk"),
            good.copy(sha256 = "not-a-hash"),
            good.copy(sha256 = null),
            good.copy(sizeBytes = 0),
            good.copy(versionCode = 0)
        )
        for (update in bad) {
            assertFalse(isTrustedUpdate(update))
            assertEquals(
                UpdateOffer.None,
                memberOffer(MemberUpdateCheckDto(true, 142, update), 142)
            )
            assertEquals(
                UpdateOffer.None,
                adminOffer(
                    AdminUpdateStatusDto("pending_approval", metadata(142), update),
                    ROLE_MASTER_ADMIN, 142
                )
            )
        }
        assertTrue(isTrustedUpdate(good))
    }

    @Test
    fun versionCompareIsStrictlyNewer() {
        // Monotonic version codes: only a higher code is an update.
        assertEquals(
            UpdateOffer.None,
            memberOffer(MemberUpdateCheckDto(true, 200, metadata(199)), 200)
        )
        assertTrue(
            memberOffer(MemberUpdateCheckDto(true, 200, metadata(201)), 200)
                is UpdateOffer.Approved
        )
    }

    @Test
    fun popupShowsOncePerApprovedVersion() {
        val offer = memberOffer(
            MemberUpdateCheckDto(true, 142L, metadata(143L)), 142L
        )
        val now = 1_000L
        assertTrue(shouldShowPopupOnce(offer, null, null, 0L, now))
        // Same version already popped up: not again on every open.
        assertFalse(shouldShowPopupOnce(offer, 143L, null, 0L, now))
        // A newer approved version pops up again.
        val newer = memberOffer(
            MemberUpdateCheckDto(true, 142L, metadata(144L)), 142L
        )
        assertTrue(shouldShowPopupOnce(newer, 143L, null, 0L, now))
        // Later snooze still defers the first popup for that version.
        assertFalse(
            shouldShowPopupOnce(offer, null, 143L, laterSnoozeUntil(now), now + 1L)
        )
    }

    @Test
    fun notificationOncePerVersionSeparateFromPopup() {
        val offer = memberOffer(
            MemberUpdateCheckDto(true, 142L, metadata(143L)), 142L
        )
        assertTrue(shouldNotifyOnce(offer, null))
        assertFalse(shouldNotifyOnce(offer, 143L))
        assertTrue(shouldNotifyOnce(offer, 142L))
        assertFalse(shouldNotifyOnce(UpdateOffer.None, null))
    }
    @Test fun approvalIsADifferentNotificationFromPendingReview() {
        val pending = UpdateOffer.PendingApproval(metadata(143L), null)
        val approved = UpdateOffer.Approved(metadata(143L))
        assertTrue(offerKind(pending) != offerKind(approved))
    }

}
