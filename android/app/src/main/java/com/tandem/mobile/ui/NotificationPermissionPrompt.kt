package com.tandem.mobile.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** What the app-open notification prompt should do on this open. */
internal enum class NotificationPromptAction { NONE, REQUEST, OPEN_SETTINGS }

/** Re-ask at most once in this window after the member says "Not now". */
internal const val NOTIFICATION_PROMPT_COOLDOWN_MILLIS: Long = 3L * 24 * 60 * 60 * 1000

/**
 * Pure decision for the app-open POST_NOTIFICATIONS prompt.
 *
 * This is deliberately independent of sharing onboarding: skipping (or
 * completing) onboarding, or having completed it on another phone, must not
 * silence the prompt on a phone where notifications are not allowed, because
 * reminders, work alarms and the quiet sharing notification all need it.
 *
 * [allowed] is the full device state (runtime permission granted on API 33+
 * and notifications enabled for the app). [hasAsked] distinguishes "never
 * asked" (rationale flag is also false then) from a permanent denial, where
 * Android will not show the system dialog again and only Settings can help.
 * A dismissal starts a cooldown so the prompt never nags on every open.
 */
internal fun notificationPromptAction(
    sdkInt: Int,
    allowed: Boolean,
    hasAsked: Boolean,
    shouldShowRationale: Boolean,
    lastDismissedAtMillis: Long,
    nowMillis: Long,
    cooldownMillis: Long = NOTIFICATION_PROMPT_COOLDOWN_MILLIS
): NotificationPromptAction {
    if (allowed) return NotificationPromptAction.NONE
    if (lastDismissedAtMillis > 0L && nowMillis - lastDismissedAtMillis < cooldownMillis) {
        return NotificationPromptAction.NONE
    }
    // Before API 33 there is no runtime permission to request; the only fix
    // for notifications switched off for the app is the Settings screen.
    if (sdkInt < 33) return NotificationPromptAction.OPEN_SETTINGS
    if (hasAsked && !shouldShowRationale) return NotificationPromptAction.OPEN_SETTINGS
    return NotificationPromptAction.REQUEST
}

/**
 * Device-local record of notification-permission asks. Permission state is
 * per phone, so this is not account-bound: a new phone has no record and is
 * asked, and one account's dismissal does not hide the prompt from the next
 * account beyond the short cooldown.
 */
internal object NotificationPromptStore {
    private const val PREFS = "tandem_notification_prompt"
    private const val KEY_HAS_ASKED = "has_asked"
    private const val KEY_LAST_DISMISSED_AT = "last_dismissed_at"

    fun hasAsked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HAS_ASKED, false)

    fun lastDismissedAtMillis(context: Context): Long =
        prefs(context).getLong(KEY_LAST_DISMISSED_AT, 0L)

    fun recordAsked(context: Context) {
        prefs(context).edit().putBoolean(KEY_HAS_ASKED, true).apply()
    }

    fun recordDismissed(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_DISMISSED_AT, nowMillis).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

internal fun notificationsFullyAllowed(context: Context): Boolean {
    val runtimeGranted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

internal fun openAppNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/**
 * App-open prompt shown once per cooldown window while notifications are not
 * allowed. [enabled] gates it to a signed-in member past onboarding, so it
 * never stacks on the login or sharing-setup screens.
 */
@Composable
internal fun NotificationPermissionPromptGate(enabled: Boolean) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    var dismissedThisSession by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        resumeTick++
        // A denial is also a dismissal for cooldown purposes: do not
        // re-prompt on the next open straight after the member said no.
        if (!granted) {
            NotificationPromptStore.recordDismissed(context)
            dismissedThisSession = true
        }
    }
    if (!enabled || dismissedThisSession) return
    val action = remember(resumeTick, enabled) {
        val activity = context as? Activity
        val rationale = activity != null && Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.shouldShowRequestPermissionRationale(
                activity, Manifest.permission.POST_NOTIFICATIONS
            )
        notificationPromptAction(
            sdkInt = Build.VERSION.SDK_INT,
            allowed = notificationsFullyAllowed(context),
            hasAsked = NotificationPromptStore.hasAsked(context),
            shouldShowRationale = rationale,
            lastDismissedAtMillis = NotificationPromptStore.lastDismissedAtMillis(context),
            nowMillis = System.currentTimeMillis()
        )
    }
    if (action == NotificationPromptAction.NONE) return
    AlertDialog(
        onDismissRequest = {
            NotificationPromptStore.recordDismissed(context)
            dismissedThisSession = true
        },
        title = { Text("Allow notifications?") },
        text = {
            Text(
                if (action == NotificationPromptAction.OPEN_SETTINGS) {
                    "Notifications are turned off for TANDEM on this phone, so task, " +
                        "planner and class alarms cannot alert you. Turn them on in " +
                        "Android Settings to receive reminders."
                } else {
                    "TANDEM needs notification permission on this phone for task, " +
                        "planner and class alarms, and for the quiet notification shown " +
                        "while location sharing runs."
                }
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (action == NotificationPromptAction.OPEN_SETTINGS) {
                    NotificationPromptStore.recordDismissed(context)
                    dismissedThisSession = true
                    openAppNotificationSettings(context)
                } else {
                    NotificationPromptStore.recordAsked(context)
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }) {
                Text(
                    if (action == NotificationPromptAction.OPEN_SETTINGS) {
                        "Open Settings"
                    } else {
                        "Allow"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = {
                NotificationPromptStore.recordDismissed(context)
                dismissedThisSession = true
            }) { Text("Not now") }
        }
    )
}
