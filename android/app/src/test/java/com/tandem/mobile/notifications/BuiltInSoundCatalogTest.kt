package com.tandem.mobile.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BuiltInSoundCatalogTest {
    @Test fun ordinaryNotificationsAndFocusAlarmsHaveSeparateOriginalCatalogs() {
        val notification = NotificationSoundChoice.entries.filter { it.rawId != null }
        val focus = listOf(
            FocusSoundChoice.FOCUS_GENTLE,
            FocusSoundChoice.FOCUS_WOODLAND,
            FocusSoundChoice.FOCUS_RISING,
            FocusSoundChoice.FOCUS_BRIGHT
        )
        assertEquals(6, notification.size)
        assertEquals(4, focus.size)
        assertEquals(notification.size, notification.map { it.rawId }.toSet().size)
        notification.forEach { assertTrue(it.label.isNotBlank()); assertNotNull(it.rawId) }
        focus.forEach { assertTrue(it.label.isNotBlank()) }
        assertEquals(FocusSoundChoice.FOCUS_GENTLE, normalizedFocusSoundChoice(FocusSoundChoice.DEFAULT))
        assertEquals(FocusSoundChoice.FOCUS_GENTLE, normalizedFocusSoundChoice(FocusSoundChoice.ALARM))
        assertEquals(FocusSoundChoice.CUSTOM, normalizedFocusSoundChoice(FocusSoundChoice.CUSTOM))
    }

    @Test fun notificationChannelVersionsBySoundToApplyAndroidChannelChanges() {
        assertEquals("tandem_updates_v2_bell", NotificationSoundStore.channelIdFor(NotificationSoundChoice.BELL))
        assertEquals("tandem_updates_v2_silent", NotificationSoundStore.channelIdFor(NotificationSoundChoice.SILENT))
        assertNotEquals(NotificationSoundStore.channelIdFor(NotificationSoundChoice.BELL), NotificationSoundStore.channelIdFor(NotificationSoundChoice.CHIME))
        assertNotEquals("tandem_updates", NotificationSoundStore.channelIdFor(NotificationSoundChoice.BELL))
        assertNotEquals(NotificationSoundStore.channelIdForCustom("first.audio"), NotificationSoundStore.channelIdForCustom("second.audio"))
        assertTrue(NotificationSoundStore.channelIdForCustom("x".repeat(100)).length < 80)
    }

    @Test fun allBundledOriginalSoundsAreValidLocalWaveAssets() {
        val names = listOf(
            "notice_bell", "notice_droplet", "notice_spark", "notice_pulse", "notice_chime", "notice_whistle",
            "focus_gentle", "focus_woodland", "focus_rising", "focus_bright"
        )
        names.forEach { name ->
            val file = File("src/main/res/raw/$name.wav")
            assertTrue("Missing audio asset $name", file.isFile)
            val header = file.inputStream().use { it.readNBytes(12) }
            assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(header, 8, 4, Charsets.US_ASCII))
        }
    }
}
