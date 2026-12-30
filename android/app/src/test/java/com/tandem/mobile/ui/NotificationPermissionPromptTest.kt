package com.tandem.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationPermissionPromptTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    @Test fun neverAskedOnNewPhoneIsPrompted() {
        // Server onboarding done on another phone leaves no local record:
        // hasAsked=false and the rationale flag is false before any ask.
        assertEquals(
            NotificationPromptAction.REQUEST,
            notificationPromptAction(34, allowed = false, hasAsked = false,
                shouldShowRationale = false, lastDismissedAtMillis = 0L, nowMillis = now)
        )
    }

    @Test fun onboardingSkipStillPromptsAfterCooldown() {
        // Denied once in onboarding (rationale now true), dismissed then:
        // quiet during the cooldown, asked again after it.
        assertEquals(
            NotificationPromptAction.NONE,
            notificationPromptAction(34, allowed = false, hasAsked = true,
                shouldShowRationale = true, lastDismissedAtMillis = now - day, nowMillis = now)
        )
        assertEquals(
            NotificationPromptAction.REQUEST,
            notificationPromptAction(34, allowed = false, hasAsked = true,
                shouldShowRationale = true, lastDismissedAtMillis = now - 4 * day, nowMillis = now)
        )
    }

    @Test fun permanentDenialGoesToSettings() {
        assertEquals(
            NotificationPromptAction.OPEN_SETTINGS,
            notificationPromptAction(34, allowed = false, hasAsked = true,
                shouldShowRationale = false, lastDismissedAtMillis = 0L, nowMillis = now)
        )
    }

    @Test fun allowedNeverPrompts() {
        assertEquals(
            NotificationPromptAction.NONE,
            notificationPromptAction(34, allowed = true, hasAsked = false,
                shouldShowRationale = false, lastDismissedAtMillis = 0L, nowMillis = now)
        )
    }

    @Test fun preApi33UsesSettings() {
        assertEquals(
            NotificationPromptAction.OPEN_SETTINGS,
            notificationPromptAction(32, allowed = false, hasAsked = false,
                shouldShowRationale = false, lastDismissedAtMillis = 0L, nowMillis = now)
        )
    }
}
