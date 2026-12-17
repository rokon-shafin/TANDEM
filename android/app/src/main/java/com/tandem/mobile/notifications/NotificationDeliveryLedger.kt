package com.tandem.mobile.notifications

import android.content.Context

/** Process-safe deduplication for local poll and FCM deliveries, partitioned by signed-in account. */
internal object NotificationDeliveryLedger {
    private const val PREFS = "tandem_local_notices"
    @Synchronized
    fun deliverOnce(context: Context, accountId: Long, deliveryId: String, deliver: () -> Unit): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "shown"
        val current = prefs.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        val updated = nextNotificationDeliveryState(current, accountId, deliveryId) ?: return false
        // Persist only after notify succeeds, so a permission failure can be retried later.
        deliver()
        check(prefs.edit().putStringSet(key, updated).commit()) { "Notification dedupe state could not be saved." }
        return true
    }
}
