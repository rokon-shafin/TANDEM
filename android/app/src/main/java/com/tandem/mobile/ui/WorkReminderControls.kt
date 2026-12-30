package com.tandem.mobile.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tandem.mobile.notifications.ALARM_DURATION_OPTIONS_SECONDS
import com.tandem.mobile.notifications.AlarmSoundPreview
import com.tandem.mobile.notifications.NotificationSoundChoice
import com.tandem.mobile.notifications.WorkReminderDefaults
import com.tandem.mobile.notifications.WorkReminderScheduler
import com.tandem.mobile.notifications.CompletionState
import com.tandem.mobile.notifications.ReminderCompletionStore
import com.tandem.mobile.notifications.ReminderCompletionWorker
import com.tandem.mobile.notifications.WorkReminderSettings
import com.tandem.mobile.notifications.NotificationHealthStore
import com.tandem.mobile.notifications.PollOutcome
import com.tandem.mobile.notifications.NotificationPollWorker
import com.tandem.mobile.notifications.channelImportanceLabel
import com.tandem.mobile.notifications.notificationChannelHealth
import com.tandem.mobile.notifications.pollHealthMessage
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * The three user-set work alerts, shared by the task/planner sheets and Settings:
 * before the work, at the time of the work, and after finishing the work, each
 * with its own switch, plus the alert sound and vibration choices.
 */
@Composable
internal fun WorkReminderControls(
    settings: WorkReminderSettings,
    onSettingsChange: (WorkReminderSettings) -> Unit,
    soundChoice: NotificationSoundChoice,
    onSoundChange: (NotificationSoundChoice) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "ALERTS WITH SOUND",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold
        )
        ReminderSwitchRow("Before the work", settings.beforeEnabled) {
            onSettingsChange(settings.copy(beforeEnabled = it))
        }
        if (settings.beforeEnabled) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(5, 15, 30, 60).forEach { minutes ->
                    FilterChip(
                        selected = settings.beforeMinutes == minutes,
                        onClick = { onSettingsChange(settings.copy(beforeMinutes = minutes)) },
                        label = { Text("$minutes min") }
                    )
                }
            }
            var custom by remember(settings.beforeMinutes) {
                mutableStateOf(
                    if (settings.beforeMinutes in listOf(5, 15, 30, 60)) "" else settings.beforeMinutes.toString()
                )
            }
            OutlinedTextField(
                value = custom,
                onValueChange = { value ->
                    custom = value.filter { it.isDigit() }.take(4)
                    custom.toIntOrNull()?.let { minutes ->
                        if (minutes in 1..(24 * 60)) {
                            onSettingsChange(settings.copy(beforeMinutes = minutes))
                        }
                    }
                },
                label = { Text("Custom minutes before") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        ReminderSwitchRow("At the time of the work", settings.atStartEnabled) {
            onSettingsChange(settings.copy(atStartEnabled = it))
        }
        ReminderSwitchRow("After finishing the work", settings.afterEnabled) {
            onSettingsChange(settings.copy(afterEnabled = it))
        }
        ReminderSwitchRow("Vibration", settings.vibrationEnabled) {
            onSettingsChange(settings.copy(vibrationEnabled = it))
        }
        Text(
            "Alarm sound (tap to preview)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FeatureChipRow(
            options = NotificationSoundChoice.entries
                .filter { it != NotificationSoundChoice.CUSTOM }
                .map { it.name },
            selected = soundChoice.name,
            labelFor = { name ->
                NotificationSoundChoice.entries.firstOrNull { it.name == name }?.label ?: name
            },
            onSelect = { name ->
                NotificationSoundChoice.entries.firstOrNull { it.name == name }?.let { choice ->
                    onSoundChange(choice)
                    AlarmSoundPreview.play(context, choice)
                }
            }
        )
    }
}

@Composable
private fun ReminderSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Settings card for work alerts: global defaults, quiet hours, the permission
 * states Android requires for on-time alerts, the next scheduled alerts, and a
 * test alert so the user can verify sound without waiting for real work.
 */
@Composable
internal fun WorkReminderSettingsCard(onRequestNotificationPermission: () -> Unit) {
    val context = LocalContext.current
    var defaults by remember { mutableStateOf(WorkReminderScheduler.readDefaults(context)) }
    var upcoming by remember { mutableStateOf(WorkReminderScheduler.upcoming(context)) }
    var message by remember { mutableStateOf<String?>(null) }
    fun failedCompletions() = ReminderCompletionStore.ledger(context).all().filter {
        it.target.account == WorkReminderScheduler.currentAccountId(context) && it.state == CompletionState.FAILED
    }
    var failed by remember { mutableStateOf(failedCompletions()) }

    fun save(updated: WorkReminderDefaults) {
        defaults = updated
        WorkReminderScheduler.writeDefaults(context, updated)
    }

    fun chooseQuietTime(currentMinute: Int?, update: (Int) -> Unit) {
        val hour = (currentMinute ?: 22 * 60) / 60
        val minute = (currentMinute ?: 22 * 60) % 60
        TimePickerDialog(context, { _, pickedHour, pickedMinute ->
            update(pickedHour * 60 + pickedMinute)
        }, hour, minute, false).show()
    }

    // Health rows re-read on resume so returning from Android Settings
    // shows the fixed state instead of a stale "not allowed".
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsAllowed = remember(resumeTick) {
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) &&
            androidx.core.app.NotificationManagerCompat.from(context)
                .areNotificationsEnabled()
    }
    val exactAllowed = remember(resumeTick) {
        WorkReminderScheduler.hasExactAlarmAccess(context)
    }
    val batteryUnrestricted = remember(resumeTick) {
        val power = context.getSystemService(PowerManager::class.java)
        power?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }
    val fullScreenAllowed = remember(resumeTick) {
        Build.VERSION.SDK_INT < 34 ||
            context.getSystemService(android.app.NotificationManager::class.java)
                ?.canUseFullScreenIntent() == true
    }
    val channelHealth = remember(resumeTick) { notificationChannelHealth(context) }
    var pollHealth by remember { mutableStateOf(NotificationHealthStore.read(context)) }
    LaunchedEffect(resumeTick) {
        while (true) {
            pollHealth = NotificationHealthStore.read(context)
            delay(5_000)
        }
    }
    val accountId = WorkReminderScheduler.currentAccountId(context)
    val accountPoll = pollHealth?.takeIf { it.accountId == accountId }
    val pollMessage = pollHealthMessage(accountPoll, accountId)

    FeatureCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Work alerts",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Defaults for new tasks and activities. Each item can change its own " +
                    "before, at-the-time and after-finishing alerts when you create or edit it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            WorkReminderControls(
                settings = defaults.settings,
                onSettingsChange = { save(defaults.copy(settings = it)) },
                soundChoice = defaults.soundChoice,
                onSoundChange = { save(defaults.copy(soundChoice = it)) }
            )
            ReminderSwitchRow("Ring even on silent", defaults.settings.ringEvenOnSilent) {
                save(defaults.copy(settings = defaults.settings.copy(ringEvenOnSilent = it)))
            }
            Text(
                "When on, work alerts ring through the alarm volume like an alarm clock, " +
                    "even if the phone is on silent or vibrate. Quiet hours still apply. " +
                    "Do Not Disturb can still silence alarms depending on your DND settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Ring duration",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ALARM_DURATION_OPTIONS_SECONDS.forEach { seconds ->
                    FilterChip(
                        selected = defaults.alarmDurationSeconds == seconds,
                        onClick = { save(defaults.copy(alarmDurationSeconds = seconds)) },
                        label = { Text("$seconds sec") }
                    )
                }
            }
            Text(
                "Work alerts ring like an alarm for this long (minimum 10 seconds), " +
                    "or until you tap Open, Snooze, Done or Stop. The Silent sound stays silent.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Quiet hours for work alerts",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        chooseQuietTime(defaults.quietStartMinute) { minute ->
                            save(defaults.copy(quietStartMinute = minute))
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("From ${formatMinuteOfDay(defaults.quietStartMinute)}") }
                OutlinedButton(
                    onClick = {
                        chooseQuietTime(defaults.quietEndMinute) { minute ->
                            save(defaults.copy(quietEndMinute = minute))
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Until ${formatMinuteOfDay(defaults.quietEndMinute)}") }
            }
            if (defaults.quietStartMinute != null || defaults.quietEndMinute != null) {
                TextButton(onClick = {
                    save(defaults.copy(quietStartMinute = null, quietEndMinute = null))
                }) { Text("Turn work-alert quiet hours off") }
            }
            PermissionStatusRow(
                label = "Notifications",
                granted = notificationsAllowed,
                actionLabel = "Allow",
                onAction = onRequestNotificationPermission
            )
            PermissionStatusRow(
                label = "Exact alarms (on-time alerts)",
                granted = exactAllowed,
                actionLabel = "Open settings",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    }
                }
            )
            PermissionStatusRow(
                label = "Full-screen alarm alerts",
                granted = fullScreenAllowed,
                actionLabel = "Open settings",
                onAction = {
                    if (Build.VERSION.SDK_INT >= 34) {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    }
                }
            )
            PermissionStatusRow(
                label = "Battery optimisation unrestricted",
                granted = batteryUnrestricted,
                actionLabel = "Open settings",
                onAction = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    }
                }
            )
            channelHealth.forEach { channel ->
                PermissionStatusRow(
                    label = "${channel.label}: ${channelImportanceLabel(channel.importance)}",
                    granted = channel.healthy,
                    actionLabel = "Open settings",
                    onAction = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .putExtra(Settings.EXTRA_CHANNEL_ID, channel.channelId)
                            )
                        }
                    }
                )
            }
            Text(
                accountPoll?.let {
                    val time = java.text.DateFormat.getDateTimeInstance()
                        .format(java.util.Date(it.atMillis))
                    "Last server reminder check · $time" +
                        if (it.outcome == PollOutcome.OK) " · Succeeded" else " · Needs attention"
                } ?: "No server reminder check recorded for this account yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (pollMessage != null) {
                Text(
                    pollMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = {
                    NotificationPollWorker.enqueueOnce(context)
                    message = "Checking server reminders again…"
                }) { Text("Retry check") }
            }
            Text(
                "Tasks due on a date with no set time and all-day planner " +
                    "blocks alert at 9:00 AM account time. Your own synced " +
                    "tasks, planner blocks and weekly classes alert on this " +
                    "phone even when created on the web or another device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    WorkReminderScheduler.scheduleTestAlert(context)
                    upcoming = WorkReminderScheduler.upcoming(context)
                    message = "Test alert scheduled — in about 10 seconds it will ring for ${defaults.alarmDurationSeconds} seconds" + if (defaults.settings.ringEvenOnSilent) ", even on silent." else "."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Send a test alert") }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            TextButton(onClick = { failed = failedCompletions() }) { Text("Refresh completion status") }
            if (failed.isNotEmpty()) {
                Text("Completions needing attention", style = MaterialTheme.typography.titleSmall)
                failed.forEach { completion ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(completion.target.key, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            ReminderCompletionWorker.retry(context, completion.operationId)
                            failed = failedCompletions()
                            message = "Completion queued for retry."
                        }) { Text("Retry") }
                    }
                }
            }
            Text(
                "Next scheduled alerts",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (upcoming.isEmpty()) {
                Text(
                    "No work alerts are scheduled on this phone yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val formatter = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a")
                upcoming.take(12).forEach { reminder ->
                    val whenText = Instant.ofEpochMilli(reminder.triggerAtMillis)
                        .atZone(ZoneId.systemDefault()).format(formatter)
                    Text(
                        "• $whenText — ${reminder.title} (${reminder.phase.name.lowercase().replace('_', ' ')})",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$label: ${if (granted) "allowed" else "not allowed"}",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = if (granted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
        )
        if (!granted) TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

private fun formatMinuteOfDay(minuteOfDay: Int?): String {
    if (minuteOfDay == null) return "off"
    val hour24 = (minuteOfDay / 60) % 24
    val minute = minuteOfDay % 60
    val suffix = if (hour24 < 12) "AM" else "PM"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return "%d:%02d %s".format(hour12, minute, suffix)
}

/**
 * Schedules the before/at/after alerts for one item from its local date and
 * times. A blank or unparseable date cancels the item's alerts instead, so
 * editing an item to remove its date never leaves stale alarms behind.
 */
internal fun scheduleWorkAlerts(
    context: android.content.Context,
    itemKey: String,
    title: String,
    date: String?,
    startTime: String?,
    endTime: String?,
    settings: WorkReminderSettings,
    soundChoice: NotificationSoundChoice,
    timezone: String? = null,
    explicitReschedule: Boolean = true
) {
    val zone = runCatching { ZoneId.of(timezone ?: "Asia/Dhaka") }.getOrDefault(ZoneId.of("Asia/Dhaka"))
    val times = workAlertTimes(date, startTime, endTime, zone)
    if (times == null || title.isBlank()) {
        // Explicitly removing the date/time (or making a planner item
        // all-day) is a reschedule too: the old Done completion must not
        // complete the item afterwards.
        if (explicitReschedule) ReminderCompletionWorker.supersedeItem(context, itemKey)
        WorkReminderScheduler.cancelItem(context, itemKey)
        return
    }
    val (startMillis, endMillis) = times
    WorkReminderScheduler.scheduleItem(
        context = context,
        itemKey = itemKey,
        title = title.trim(),
        startMillis = startMillis,
        endMillis = endMillis,
        settings = settings,
        soundChoice = soundChoice,
        zone = zone,
        occurrenceDate = date,
        explicitReschedule = explicitReschedule
    )
}


/** Missing or invalid start times never generate alarms. End times are optional. */
internal fun workAlertTimes(date: String?, start: String?, end: String?, zone: ZoneId): Pair<Long, Long?>? {
    val day = runCatching { java.time.LocalDate.parse(date?.take(10)) }.getOrNull() ?: return null
    fun instant(value: String?): Long? = value?.let {
        runCatching { day.atTime(java.time.LocalTime.parse(it)).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
    }
    val first = instant(start) ?: return null
    return first to instant(end)?.takeIf { it > first }
}
