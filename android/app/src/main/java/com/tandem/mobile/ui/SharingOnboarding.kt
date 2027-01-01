package com.tandem.mobile.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tandem.mobile.sharing.SharingPermissions
import com.tandem.mobile.sharing.SharingStore

/**
 * Step-by-step permissions + sharing-agreement onboarding.
 *
 * Shown on first open after sign-in and once for existing users after the
 * update (per account on this phone; see [shouldShowSharingOnboarding]).
 * Every step can be granted on this phone or skipped with its consequence
 * stated. Nothing is shared until the explicit agreement at the end, and
 * pausing later from Settings, Location, Screen Time or the notification
 * always works. Reopenable from Settings at any time.
 */
@Composable
internal fun SharingOnboardingScreen(
    state: AppState,
    vm: AppViewModel,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var stepIndex by remember { mutableIntStateOf(0) }
    var agreed by remember { mutableStateOf(false) }
    // Sensitive switches chosen at the agreement step. Defaults: keep an
    // existing choice; a new account starts with both offered on, and the
    // member can turn either off before completing setup.
    val initialConsent = state.sharingMe?.safeConsent()
    var shareLocation by remember(state.accountId) {
        mutableStateOf(
            initialConsent?.locationEnabled == true ||
                state.sharingMe?.isOnboardingCompleted() != true
        )
    }
    var shareScreenTime by remember(state.accountId) {
        mutableStateOf(
            initialConsent?.screenTimeEnabled == true ||
                state.sharingMe?.isOnboardingCompleted() != true
        )
    }
    val step = onboardingSteps[stepIndex.coerceIn(0, onboardingSteps.lastIndex)]
    val spacing = LocalTandemSpacing.current

    val notifications = remember(resumeTick) { SharingPermissions.hasNotifications(context) }
    val precise = remember(resumeTick) { SharingPermissions.hasPreciseLocation(context) }
    val foreground = remember(resumeTick) { SharingPermissions.hasForegroundLocation(context) }
    val background = remember(resumeTick) { SharingPermissions.hasBackgroundLocation(context) }
    val usage = remember(resumeTick) { SharingPermissions.hasUsageAccess(context) }
    val exactAlarms = remember(resumeTick) { SharingPermissions.canScheduleExactAlarms(context) }
    val fullScreen = remember(resumeTick) { SharingPermissions.canUseFullScreenIntent(context) }
    val battery = remember(resumeTick) { SharingPermissions.isBatteryUnrestricted(context) }
    val consent = state.sharingMe?.safeConsent()

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        // Feed the app-open prompt's record so a denial here is not
        // re-asked immediately, and a permanent denial is recognised.
        NotificationPromptStore.recordAsked(context)
        if (!granted) NotificationPromptStore.recordDismissed(context)
        resumeTick++
    }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { resumeTick++ }
    val backgroundPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { resumeTick++ }

    // Records only that this phone showed the prompt (existing users are
    // prompted once). Server onboarding is completed solely by the consent
    // save at the agreement step; "Not now" never marks it.
    fun finish() {
        state.accountId?.let { SharingStore(context).markOnboardingDone(it) }
        onDone()
    }
    fun openAppSettings() {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(spacing.pagePadding),
        verticalArrangement = Arrangement.spacedBy(spacing.pageGap)
    ) {
        Text(
            "SHARING SETUP · STEP ${stepIndex + 1} OF ${onboardingSteps.size}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            when (step) {
                OnboardingStep.WELCOME -> "TANDEM is a sharing app"
                OnboardingStep.NOTIFICATIONS -> "Notifications"
                OnboardingStep.PRECISE_LOCATION -> "Precise location"
                OnboardingStep.BACKGROUND_LOCATION -> "Allow all the time"
                OnboardingStep.USAGE_ACCESS -> "Usage access"
                OnboardingStep.ALARMS_AND_BATTERY -> "Alarms and battery"
                OnboardingStep.AGREEMENT -> "Your sharing agreement"
            },
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.ExtraBold
        )

        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (step) {
                    OnboardingStep.WELCOME -> {
                        Text(
                            "TANDEM lets the Master Admin share each member's live location, " +
                                "screen time, tasks, planner, calendar, focus and habits with " +
                                "selected members. The admin chooses who may view whom, category " +
                                "by category.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            onboardingVisibilityText(
                                state.sharingMe?.masterAdmin == true
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            if (state.sharingMe?.isOnboardingCompleted() == true) {
                                "Your account already has saved sharing choices. " +
                                    "This walkthrough checks Android permissions on " +
                                    "this phone; your location and screen-time switches " +
                                    "remain available to change below. A quiet " +
                                    "notification shows while location sharing runs."
                            } else {
                                "Live location only leaves this phone while its " +
                                    "switch is on, a quiet notification always shows " +
                                    "while location sharing runs, and nobody can turn " +
                                    "your switches back on for you. Until you complete " +
                                    "this setup, none of your data is visible to the " +
                                    "Master Admin or any member."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "The next steps ask for Android permissions on this phone. " +
                                "Grant what you are comfortable with, or skip a step — each " +
                                "skip says what will not work.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OnboardingStep.NOTIFICATIONS -> {
                        StepStatus(notifications, "Notifications are allowed.")
                        Text(
                            "Reminders, alarms and the quiet sharing notification need this. " +
                                "Skip it and TANDEM cannot alert you, and Android may hide the " +
                                "sharing notification while location sharing runs.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!notifications) {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= 33) {
                                        notificationPermission.launch(
                                            Manifest.permission.POST_NOTIFICATIONS
                                        )
                                    } else {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                    .putExtra(
                                                        Settings.EXTRA_APP_PACKAGE,
                                                        context.packageName
                                                    )
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                            ) { Text("Allow notifications") }
                        }
                    }
                    OnboardingStep.PRECISE_LOCATION -> {
                        StepStatus(
                            precise,
                            if (precise) "Precise location is allowed."
                            else if (foreground) "Approximate location only — precise is better."
                            else "Location is not allowed yet."
                        )
                        Text(
                            "Choose Precise when Android asks, so people you share with see " +
                                "where you actually are instead of a wide circle. Skip it and " +
                                "live location sharing cannot start.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!precise) {
                            Button(
                                onClick = {
                                    locationPermission.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                            ) { Text("Allow precise location") }
                        }
                    }
                    OnboardingStep.BACKGROUND_LOCATION -> {
                        StepStatus(
                            background,
                            if (background) "Background location is allowed (Allow all the time)."
                            else "Background location is not allowed yet."
                        )
                        Text(
                            "For live updates while TANDEM is closed, Android needs " +
                                "\"Allow all the time\": open TANDEM settings, then Permissions, " +
                                "Location, and choose Allow all the time. Skip it and your " +
                                "location only updates while the app can run in the foreground.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!background) {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
                                        foreground
                                    ) {
                                        backgroundPermission.launch(
                                            Manifest.permission.ACCESS_BACKGROUND_LOCATION
                                        )
                                    } else {
                                        openAppSettings()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                            ) { Text("Open location settings") }
                        }
                    }
                    OnboardingStep.USAGE_ACCESS -> {
                        StepStatus(usage, "Usage access is allowed.")
                        Text(
                            "Screen-time sharing reads this phone's app usage through " +
                                "Android Usage Access. In the list, choose TANDEM and allow it. " +
                                "Skip it and no screen time can be read or uploaded.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!usage) {
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                            ) { Text("Open Usage Access settings") }
                        }
                    }
                    OnboardingStep.ALARMS_AND_BATTERY -> {
                        StepStatus(exactAlarms, "Exact alarms are allowed.")
                        Text(
                            "Work reminders ring at the exact time you set, even on silent. " +
                                "Skip exact alarms and reminders may arrive late.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!exactAlarms) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                                Uri.parse("package:" + context.packageName)
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                            ) { Text("Allow exact alarms") }
                        }
                        StepStatus(fullScreen, "Full-screen alarm alerts are allowed.")
                        Text(
                            "Full-screen alerts let a ringing reminder wake the screen. " +
                                "Skip it and alarms may only appear as a notification.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!fullScreen && Build.VERSION.SDK_INT >= 34) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                                Uri.parse("package:" + context.packageName)
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                            ) { Text("Allow full-screen alerts") }
                        }
                        StepStatus(battery, "Battery use is unrestricted.")
                        Text(
                            "If Android puts TANDEM to sleep, location updates and uploads " +
                                "pause. Set battery use to Unrestricted to keep sharing live. " +
                                "Skip it and sharing may stop while the phone sleeps.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!battery) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                            ) { Text("Open battery settings") }
                        }
                    }
                    OnboardingStep.AGREEMENT -> {
                        Text(
                            onboardingVisibilityText(
                                state.sharingMe?.masterAdmin == true
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Choose your location and screen-time switches " +
                                "below. Completing setup saves them exactly as " +
                                "chosen — even with both off, setup is completed " +
                                "and the module visibility above applies. " +
                                "Skipping an Android permission does not change " +
                                "your switch choice; it only stops that data " +
                                "from uploading until the permission is allowed.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Share my live location",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                onboardingPermissionConsequence(
                                    "LOCATION", shareLocation, foreground
                                )?.let { consequence ->
                                    Text(
                                        consequence,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Switch(
                                checked = shareLocation,
                                onCheckedChange = { shareLocation = it }
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Share my screen time",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                onboardingPermissionConsequence(
                                    "SCREEN_TIME", shareScreenTime, usage
                                )?.let { consequence ->
                                    Text(
                                        consequence,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Switch(
                                checked = shareScreenTime,
                                onCheckedChange = { shareScreenTime = it }
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                            Text(
                                "I understand and agree: completing setup makes " +
                                    "my tasks, planner, calendar, focus and habits " +
                                    "visible as described above, location and " +
                                    "screen time follow my switches, and I can " +
                                    "pause or turn those off later in Settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = {
                                // Finish only after the server confirms the
                                // consent save that completes onboarding; a
                                // failed save keeps this screen open with
                                // the error toast.
                                vm.setSharingConsent(
                                    locationEnabled = shareLocation,
                                    screenTimeEnabled = shareScreenTime
                                ) { finish() }
                            },
                            enabled = agreed && !state.loading,
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = spacing.minTouchTarget)
                        ) { Text("Agree and complete setup") }
                        OutlinedButton(
                            onClick = { finish() },
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = spacing.minTouchTarget)
                        ) {
                            Text(
                                if (state.sharingMe?.isOnboardingCompleted() == true) {
                                    "Close, keep my current sharing choices"
                                } else {
                                    "Not now — do not complete setup"
                                }
                            )
                        }
                        Text(
                            if (state.sharingMe?.isOnboardingCompleted() == true) {
                                "You can change your mind any time in Settings, " +
                                    "Sharing & privacy."
                            } else {
                                "Not now completes nothing on the server: none " +
                                    "of your data becomes visible, and you can " +
                                    "finish setup later in Settings, Sharing & " +
                                    "privacy. You can also pause or turn location " +
                                    "and screen-time sharing off there at any time."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { if (stepIndex > 0) stepIndex-- },
                enabled = stepIndex > 0,
                modifier = Modifier.heightIn(min = spacing.minTouchTarget)
            ) { Text("Back") }
            if (step != OnboardingStep.AGREEMENT) {
                TextButton(
                    onClick = { stepIndex++ },
                    modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                ) {
                    Text(
                        when (step) {
                            OnboardingStep.WELCOME -> "Start"
                            OnboardingStep.NOTIFICATIONS ->
                                if (notifications) "Next" else "Skip notifications"
                            OnboardingStep.PRECISE_LOCATION ->
                                if (precise) "Next" else "Skip location"
                            OnboardingStep.BACKGROUND_LOCATION ->
                                if (background) "Next" else "Skip background"
                            OnboardingStep.USAGE_ACCESS ->
                                if (usage) "Next" else "Skip usage access"
                            OnboardingStep.ALARMS_AND_BATTERY -> "Next"
                            OnboardingStep.AGREEMENT -> "Next"
                        }
                    )
                }
            }
        }
        if (step != OnboardingStep.AGREEMENT) {
            TextButton(
                onClick = { finish() },
                modifier = Modifier.heightIn(min = spacing.minTouchTarget)
            ) { Text("Not now — finish setup later from Settings") }
        }
    }
}

@Composable
private fun StepStatus(granted: Boolean, label: String) {
    Text(
        (if (granted) "✓ " else "○ ") + label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (granted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    )
}
