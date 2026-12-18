package com.tandem.mobile.notifications

import org.junit.Assert.*
import org.junit.Test

class NotificationDeliveryPolicyTest {
    @Test fun accountMismatchOrMissingAccountFailsClosed() {
        assertTrue(notificationTargetsAccount("42", 42))
        assertFalse(notificationTargetsAccount("41", 42))
        assertFalse(notificationTargetsAccount(null, 42))
        assertFalse(notificationTargetsAccount("not-a-number", 42))
    }

    @Test fun deviceDeliveryRequiresBothAppSettingAndRuntimePermission() {
        assertTrue(shouldPostDeviceNotification(true, true))
        assertFalse(shouldPostDeviceNotification(false, true))
        assertFalse(shouldPostDeviceNotification(true, false))
    }

    @Test fun dedupeKeyIsPartitionedByAccount() {
        assertNotEquals(notificationDeliveryKey(1, "notice-9"), notificationDeliveryKey(2, "notice-9"))
        assertEquals(notificationDeliveryKey(1, "notice-9"), notificationDeliveryKey(1, "notice-9"))
    }

    @Test fun deliveryStateSuppressesDuplicatesAndRetainsAccountIsolation() {
        val first = nextNotificationDeliveryState(emptySet(), 1, "notice-9")!!
        assertNull(nextNotificationDeliveryState(first, 1, "notice-9"))
        val otherAccount = nextNotificationDeliveryState(first, 2, "notice-9")!!
        assertEquals(2, otherAccount.size)
        assertNull(nextNotificationDeliveryState(first, 1, " "))
        assertEquals(1, nextNotificationDeliveryState(emptySet(), 1, "n", limit = 1)!!.size)
    }
}
