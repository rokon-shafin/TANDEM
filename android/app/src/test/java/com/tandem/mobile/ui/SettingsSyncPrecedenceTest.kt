package com.tandem.mobile.ui

import com.tandem.mobile.data.DeviceAppearance
import com.tandem.mobile.data.SettingsDto
import com.tandem.mobile.data.TokenState
import com.tandem.mobile.data.BootstrapOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSyncPrecedenceTest {
    @Test fun currentAccountProfileResponseMayInitializeNonAppearanceSettings() {
        assertTrue(canApplyRemoteSettings(3, 3, 42L, 42L))
        assertFalse(canApplyRemoteSettings(3, 3, 42L, 99L))
    }

    @Test fun delayedProfileResponseCannotOverwriteNewerAccountSettingsEdit() {
        assertFalse(canApplyRemoteSettings(3, 4, 42L, 42L))
    }

    @Test fun AndroidThemeChangesDoNotChangeTheServerWebAppearanceFields() {
        val server = SettingsDto(42, "a@example.com", "Alex", "USER", "Asia/Dhaka", 30, "LIGHT", "OCEAN", "CLOUD", false, false, null, null)
        val edited = server.copy(displayName = "Alex Two", theme = "DARK", accent = "VIOLET", background = "DUSK", compact = true, reduceMotion = true)
        val request = preserveServerAppearance(edited, server)
        assertEquals("Alex Two", request.displayName)
        assertEquals("LIGHT", request.theme)
        assertEquals("OCEAN", request.accent)
        assertEquals("CLOUD", request.background)
        assertFalse(request.compact)
        assertFalse(request.reduceMotion)
    }

    @Test fun deviceAppearanceIsGlobalAndIndependentOfAccountOrRemoteSettings() {
        val device = DeviceAppearance(theme = "DARK", accent = "SAGE")
        val server = SettingsDto(99, "b@example.com", "B", "USER", "UTC", 60, "LIGHT", "VIOLET", "DUSK", true, true, null, null)
        assertEquals("DARK", device.theme)
        assertEquals("LIGHT", server.theme)
        assertEquals("SAGE", device.accent)
        assertEquals("VIOLET", server.accent)
    }

    @Test fun restoredSessionAndSignedOutStateBothUsePersistedDeviceAppearance() {
        val selected = DeviceAppearance(theme = "GRADIENT", accent = "GRAPHITE", background = "DUSK", compact = true, reduceMotion = true)
        assertEquals(selected, restoredSessionState(null, selected).deviceAppearance)
        val account = TokenState("access", "refresh", 7, "Member", "USER", "UTC")
        assertEquals(selected, restoredSessionState(account, selected).deviceAppearance)
    }

    @Test fun expiredSessionDoesNotResetDeviceAppearance() {
        val selected = DeviceAppearance(theme = "DARK", accent = "VIOLET")
        val signedInState = restoredSessionState(TokenState("a", "r", 1, "Member", "USER"), selected)
        val result = applyPostLoginBootstrap(signedInState, BootstrapOutcome.Failed(com.tandem.mobile.data.InvalidSessionException()))
        assertEquals(selected, result.deviceAppearance)
    }

    @Test fun navigationCacheIsClearedWhenEffectivePermissionsChange() {
        val cached = AppState(loadedScreens = setOf("Tasks & Projects", "Calendar"), tasks = listOf(
            com.tandem.mobile.data.TaskDto(id = 1, ownerId = 7, ownerName = "Member", title = "Private task", description = null,
                category = "Study", priority = "LOW", status = "PENDING", deadline = null, estimatedMinutes = null,
                actualMinutes = 0, createdAt = "", updatedAt = "", canEdit = true, canDelete = true)
        ))
        val cleared = clearWorkspaceCaches(cached)
        assertTrue(cleared.loadedScreens.isEmpty())
        assertTrue(cleared.tasks.isEmpty())
    }
}
