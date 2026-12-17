package com.tandem.mobile.notifications

internal fun notificationTargetsAccount(payloadAccount: String?, activeAccountId: Long): Boolean =
    payloadAccount?.toLongOrNull() == activeAccountId

internal fun shouldPostDeviceNotification(appNotificationsEnabled: Boolean, runtimePermissionGranted: Boolean): Boolean =
    appNotificationsEnabled && runtimePermissionGranted

internal fun notificationDeliveryKey(accountId: Long, id: String): String = "account-$accountId:$id"

internal fun nextNotificationDeliveryState(current: Set<String>, accountId: Long, id: String, limit: Int = 1000): Set<String>? {
    if (id.isBlank() || limit < 1) return null
    val scoped = notificationDeliveryKey(accountId, id)
    if (scoped in current) return null
    return (current + scoped).sorted().takeLast(limit).toSet()
}
