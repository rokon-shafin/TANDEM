package com.tandem.mobile.update

import android.content.Context
import com.tandem.mobile.data.UpdateMetadataDto
import org.json.JSONObject

/**
 * Device-local update preferences and the last known offer (for the badge).
 *
 * Everything is scoped to the signed-in account: an offer cached for the
 * Master Admin (a pending, unapproved build) must never surface after a
 * member signs in on the same phone, so reads for a different account
 * return nothing and the stale entry is dropped.
 */
class AppUpdateStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Auto-check on app open + daily background check; user can turn it off. */
    var autoCheckEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CHECK, value).apply()

    fun snoozeLater(accountId: Long, versionCode: Long, nowMillis: Long) {
        prefs.edit()
            .putLong(KEY_SNOOZE_ACCOUNT, accountId)
            .putLong(KEY_SNOOZE_CODE, versionCode)
            .putLong(KEY_SNOOZE_UNTIL, laterSnoozeUntil(nowMillis))
            .apply()
    }

    /** (versionCode, untilMillis) for this account, or null. */
    fun snooze(accountId: Long): Pair<Long, Long>? {
        if (prefs.getLong(KEY_SNOOZE_ACCOUNT, -1L) != accountId) return null
        val code = prefs.getLong(KEY_SNOOZE_CODE, -1L)
        if (code <= 0) return null
        return code to prefs.getLong(KEY_SNOOZE_UNTIL, 0L)
    }

    fun lastNotifiedVersion(accountId: Long): Long? =
        if (prefs.getLong(KEY_NOTIFIED_ACCOUNT, -1L) == accountId) {
            prefs.getLong(KEY_NOTIFIED_CODE, -1L).takeIf { it > 0 }
        } else null

    fun lastNotifiedVersion(accountId: Long, offer: UpdateOffer): Long? =
        lastNotifiedVersion(accountId)?.takeIf {
            prefs.getString(KEY_NOTIFIED_KIND, "approved") == offerKind(offer)
        }

    fun markNotified(accountId: Long, versionCode: Long, offer: UpdateOffer) {
        prefs.edit()
            .putLong(KEY_NOTIFIED_ACCOUNT, accountId)
            .putLong(KEY_NOTIFIED_CODE, versionCode)
            .putString(KEY_NOTIFIED_KIND, offerKind(offer))
            .apply()
    }

    fun lastPopupVersion(accountId: Long): Long? =
        if (prefs.getLong(KEY_POPUP_ACCOUNT, -1L) == accountId) {
            prefs.getLong(KEY_POPUP_CODE, -1L).takeIf { it > 0 }
        } else null

    fun lastPopupVersion(accountId: Long, offer: UpdateOffer): Long? =
        lastPopupVersion(accountId)?.takeIf {
            prefs.getString(KEY_POPUP_KIND, "approved") == offerKind(offer)
        }

    fun markPopupShown(accountId: Long, versionCode: Long, offer: UpdateOffer) {
        prefs.edit()
            .putLong(KEY_POPUP_ACCOUNT, accountId)
            .putLong(KEY_POPUP_CODE, versionCode)
            .putString(KEY_POPUP_KIND, offerKind(offer))
            .apply()
    }

    /**
     * Caches the current offer so the More/Settings badge is right on the
     * next open before the network check lands. Held offers are not cached
     * as a badge; [UpdateOffer.None] clears the cache.
     */
    fun cacheOffer(accountId: Long, offer: UpdateOffer) {
        val (kind, update) = when (offer) {
            is UpdateOffer.Approved -> KIND_APPROVED to offer.update
            is UpdateOffer.PendingApproval -> KIND_PENDING to offer.update
            else -> {
                prefs.edit().remove(KEY_OFFER).apply()
                return
            }
        }
        val json = JSONObject()
            .put("accountId", accountId)
            .put("kind", kind)
            .put("versionCode", update.versionCode)
            .put("versionName", update.versionName ?: JSONObject.NULL)
            .put("apkUrl", update.apkUrl ?: JSONObject.NULL)
            .put("sha256", update.sha256 ?: JSONObject.NULL)
            .put("sizeBytes", update.sizeBytes)
            .put("notes", update.notes ?: JSONObject.NULL)
        prefs.edit().putString(KEY_OFFER, json.toString()).apply()
    }

    /** Cached offer for exactly this account and role; anything else is dropped. */
    fun cachedOffer(accountId: Long, role: String, currentVersionCode: Long): UpdateOffer {
        val raw = prefs.getString(KEY_OFFER, null) ?: return UpdateOffer.None
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return UpdateOffer.None
        if (json.optLong("accountId", -1L) != accountId) {
            prefs.edit().remove(KEY_OFFER).apply()
            return UpdateOffer.None
        }
        val update = UpdateMetadataDto(
            versionCode = json.optLong("versionCode", 0L),
            versionName = json.optString("versionName").takeIf { it.isNotBlank() },
            apkUrl = json.optString("apkUrl").takeIf { it.isNotBlank() },
            sha256 = json.optString("sha256").takeIf { it.isNotBlank() },
            sizeBytes = json.optLong("sizeBytes", 0L),
            notes = json.optString("notes").takeIf { it.isNotBlank() }
        )
        if (!isTrustedUpdate(update)) return UpdateOffer.None
        return when (json.optString("kind")) {
            KIND_APPROVED ->
                if (update.versionCode > currentVersionCode) UpdateOffer.Approved(update)
                else UpdateOffer.None
            // A pending build is Master-Admin-only, even from cache.
            KIND_PENDING ->
                if (role == ROLE_MASTER_ADMIN) UpdateOffer.PendingApproval(update, null)
                else UpdateOffer.None
            else -> UpdateOffer.None
        }
    }

    fun clearAccountState() {
        prefs.edit()
            .remove(KEY_OFFER)
            .remove(KEY_SNOOZE_ACCOUNT).remove(KEY_SNOOZE_CODE).remove(KEY_SNOOZE_UNTIL)
            .remove(KEY_NOTIFIED_ACCOUNT).remove(KEY_NOTIFIED_CODE)
            .remove(KEY_POPUP_ACCOUNT).remove(KEY_POPUP_CODE)
            .remove(KEY_POPUP_KIND).remove(KEY_NOTIFIED_KIND)
            .apply()
    }

    private companion object {
        const val PREFS = "tandem_app_update"
        const val KEY_AUTO_CHECK = "auto_check"
        const val KEY_SNOOZE_ACCOUNT = "snooze_account"
        const val KEY_SNOOZE_CODE = "snooze_code"
        const val KEY_SNOOZE_UNTIL = "snooze_until"
        const val KEY_NOTIFIED_ACCOUNT = "notified_account"
        const val KEY_NOTIFIED_CODE = "notified_code"
        const val KEY_NOTIFIED_KIND = "notified_kind"
        const val KEY_POPUP_KIND = "popup_kind"
        const val KEY_POPUP_ACCOUNT = "popup_account"
        const val KEY_POPUP_CODE = "popup_code"
        const val KEY_OFFER = "cached_offer"
        const val KIND_APPROVED = "approved"
        const val KIND_PENDING = "pending"
    }
}
