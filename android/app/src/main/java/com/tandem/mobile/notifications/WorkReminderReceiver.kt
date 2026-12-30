package com.tandem.mobile.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R

/**
 * Posts the heads-up work alert when an exact alarm fires.
 *
 * <p>Unlike the polled server notices, this notification carries the real work
 * title the user asked to be reminded about, plays the sound the user picked
 * (one high-importance channel per sound, because a channel's sound cannot be
 * changed after creation), and offers Open, Snooze 5 min and Done actions.
 */
class WorkReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_RETRY_COMPLETION) {
            intent.getStringExtra(EXTRA_OPERATION_ID)?.let { ReminderCompletionWorker.retry(context, it) }
            return
        }
        val itemKey = intent?.getStringExtra(EXTRA_ITEM_KEY) ?: return
        val phase = runCatching {
            WorkReminderPhase.valueOf(intent.getStringExtra(EXTRA_PHASE) ?: return)
        }.getOrNull() ?: return
        when (intent.action) {
            ACTION_FIRE -> {
                val reminder = WorkReminderScheduler.find(context, itemKey, phase) ?: return
                val target = CompletionTarget.create(reminder.accountId, itemKey, reminder.occurrenceDate)
                if (target != null && ReminderCompletionStore.ledger(context).suppresses(target)) {
                    WorkReminderScheduler.cancelOccurrence(context, target)
                    return
                }
                WorkReminderScheduler.removePhase(context, itemKey, phase)
                // Never show another account's (or a legacy unbound) reminder:
                // after logout/expiry the vault is cleared, so this also
                // covers expiry detected while the app was in the background.
                if (!reminderBelongsTo(reminder.accountId, WorkReminderScheduler.currentAccountId(context))) {
                    WorkReminderScheduler.cancelItem(context, itemKey)
                    NotificationManagerCompat.from(context)
                        .cancel(workReminderNotificationId(itemKey, phase))
                    return
                }
                WorkReminderScheduler.advanceWeekly(context, reminder)
                showAlert(context, reminder)
            }
            ACTION_SNOOZE -> {
                if (!reminderBelongsTo(intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L),
                        WorkReminderScheduler.currentAccountId(context))) return
                WorkAlarmPlaybackService.stop(context)
                NotificationManagerCompat.from(context)
                    .cancel(workReminderNotificationId(itemKey, phase))
                val reminder = StoredWorkReminder(
                    itemKey = itemKey,
                    title = intent.getStringExtra(EXTRA_TITLE) ?: "Work reminder",
                    phase = phase,
                    triggerAtMillis = 0L,
                    beforeMinutes = intent.getIntExtra(EXTRA_BEFORE_MINUTES, 15),
                    soundChoice = runCatching {
                        NotificationSoundChoice.valueOf(intent.getStringExtra(EXTRA_SOUND) ?: NotificationSoundChoice.CHIME.name)
                    }.getOrDefault(NotificationSoundChoice.CHIME),
                    vibrationEnabled = intent.getBooleanExtra(EXTRA_VIBRATION, true),
                    accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L),
                    weeklyRule = intent.getStringExtra(EXTRA_WEEKLY_RULE)?.let {
                        runCatching { com.google.gson.Gson().fromJson(it, WeeklyReminderRule::class.java) }.getOrNull()
                    },
                    occurrenceDate = intent.getStringExtra(EXTRA_OCCURRENCE_DATE),
                    scheduledStartMillis = if (intent.hasExtra(EXTRA_SCHEDULED_START)) intent.getLongExtra(EXTRA_SCHEDULED_START, 0L) else null,
                    scheduledEndMillis = if (intent.hasExtra(EXTRA_SCHEDULED_END)) intent.getLongExtra(EXTRA_SCHEDULED_END, 0L) else null
                )
                val rule = reminder.weeklyRule
                if (rule != null && WorkReminderScheduler.weeklyRule(context, rule.seriesKey) != rule) return
                WorkReminderScheduler.snoozeFired(context, reminder)
            }
            ACTION_DISMISS -> {
                WorkAlarmPlaybackService.stop(context)
                NotificationManagerCompat.from(context).cancel(workReminderNotificationId(itemKey, phase))
            }
            ACTION_OPEN -> {
                // Legacy broadcast form only: Android 12+ blocks startActivity
                // from a notification broadcast, so Open/content now use a
                // PendingIntent.getActivity straight to MainActivity, which
                // stops the alarm via EXTRA_STOP_WORK_ALARM.
                WorkAlarmPlaybackService.stop(context)
                NotificationManagerCompat.from(context)
                    .cancel(workReminderNotificationId(itemKey, phase))
            }
            ACTION_DONE -> {
                WorkAlarmPlaybackService.stop(context)
                val account = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L)
                if (!reminderBelongsTo(account, WorkReminderScheduler.currentAccountId(context))) return
                val source = reminderSource(itemKey)
                if (source == null) {
                    WorkReminderScheduler.cancelItem(context, itemKey)
                    return
                }
                val date = intent.getStringExtra(EXTRA_OCCURRENCE_DATE)
                if (source.first == "planner" && date.isNullOrBlank()) return
                val target = CompletionTarget.create(account, itemKey, date) ?: return
                val queued = runCatching { ReminderCompletionWorker.begin(context.applicationContext, target) }.isSuccess
                android.widget.Toast.makeText(context,
                    if (queued) "Completion queued" else "Could not save completion. Please retry.",
                    android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showAlert(context: Context, reminder: StoredWorkReminder) {
        val defaults = WorkReminderScheduler.readDefaults(context)
        val ringEvenOnSilent = defaults.settings.ringEvenOnSilent
        val (alertHeadline, _) = workReminderMessage(reminder.phase, reminder.title, reminder.beforeMinutes)
        // Sound always loops through the playback service for the user-set
        // duration (alarm stream when ring-even-on-silent, notification
        // stream otherwise). Started first so it rings even if the
        // notification permission was denied.
        val serviceStarted = reminder.soundChoice != NotificationSoundChoice.SILENT &&
            WorkAlarmPlaybackService.start(
                context, alertHeadline, reminder.soundChoice,
                defaults.alarmDurationSeconds, ringEvenOnSilent, reminder.vibrationEnabled
            )
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        // v2 channel is silent because the service owns the sound; v1 (with
        // baked-in channel sound) remains only as fallback if the service
        // start was refused by Android.
        val channelId = if (serviceStarted) {
            "tandem_work_alerts_v2_${reminder.soundChoice.name.lowercase()}_ring"
        } else if (ringEvenOnSilent) {
            channelIdFor(reminder.soundChoice) + "_alarm"
        } else {
            channelIdFor(reminder.soundChoice)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val selection = NotificationSoundStore.read(context)
                .copy(choice = reminder.soundChoice, name = reminder.soundChoice.label)
            val channel = NotificationChannel(
                channelId,
                "Work alerts · ${reminder.soundChoice.label}",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Before, at the time, and after finishing your work"
                if (serviceStarted || ringEvenOnSilent) {
                    setSound(null, null)
                } else {
                    setSound(
                        NotificationSoundStore.uri(context, selection),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
                enableVibration(!serviceStarted && reminder.vibrationEnabled)
                if (!serviceStarted && reminder.vibrationEnabled) vibrationPattern = longArrayOf(0, 250, 150, 250)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val (headline, message) = workReminderMessage(reminder.phase, reminder.title, reminder.beforeMinutes)
        val open = openPendingIntent(context, reminder)
        val snooze = actionPendingIntent(context, reminder, ACTION_SNOOZE, 1)
        val canComplete = reminderSource(reminder.itemKey) != null
        val done = actionPendingIntent(context, reminder, if (canComplete) ACTION_DONE else ACTION_DISMISS, 2)
        val extras = android.os.Bundle().apply {
            putString(EXTRA_ITEM_KEY, reminder.itemKey)
            putString(EXTRA_OCCURRENCE_DATE, reminder.occurrenceDate)
            reminder.weeklyRule?.let { putString(EXTRA_SERIES_KEY, it.seriesKey) }
        }
        val builder = NotificationCompat.Builder(context, channelId)
            .addExtras(extras)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(headline)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(
                if (ringEvenOnSilent) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_REMINDER
            )
            .setDeleteIntent(actionPendingIntent(context, reminder, ACTION_DISMISS, 3))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Open", open)
            .addAction(0, "Snooze 5 min", snooze)
            .addAction(0, if (canComplete) "Done" else "Dismiss", done)
        if (ringEvenOnSilent) {
            // Alarm-style presentation: wakes the screen like a clock alarm
            // (needs USE_FULL_SCREEN_INTENT; Settings guides the grant).
            val fullScreen = PendingIntent.getActivity(
                context, workReminderRequestCode(reminder.itemKey, reminder.phase) + 9,
                openIntent(context, reminder),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setFullScreenIntent(fullScreen, true)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && !serviceStarted && !ringEvenOnSilent) {
            val selection = NotificationSoundStore.read(context)
                .copy(choice = reminder.soundChoice, name = reminder.soundChoice.label)
            NotificationSoundStore.uri(context, selection)?.let { builder.setSound(it) }
            if (reminder.vibrationEnabled) builder.setVibrate(longArrayOf(0, 250, 150, 250))
        }
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(workReminderNotificationId(reminder.itemKey, reminder.phase), builder.build())
        }.onFailure {
            android.util.Log.w("TandemWorkReminder", "alert_unavailable type=${it.javaClass.simpleName}")
        }
    }

    private fun openIntent(context: Context, reminder: StoredWorkReminder): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            workReminderOpenExtras(reminder.itemKey, reminder.phase).forEach { (key, value) ->
                when (value) {
                    is Boolean -> putExtra(key, value)
                    is String -> putExtra(key, value)
                }
            }
        }

    private fun openPendingIntent(context: Context, reminder: StoredWorkReminder): PendingIntent =
        PendingIntent.getActivity(
            context,
            workReminderRequestCode(reminder.itemKey, reminder.phase),
            openIntent(context, reminder),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun actionPendingIntent(
        context: Context,
        reminder: StoredWorkReminder,
        action: String,
        offset: Int
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        workReminderRequestCode(reminder.itemKey, reminder.phase) + offset,
        Intent(context, WorkReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_ITEM_KEY, reminder.itemKey)
            putExtra(EXTRA_PHASE, reminder.phase.name)
            putExtra(EXTRA_TITLE, reminder.title)
            putExtra(EXTRA_ACCOUNT_ID, reminder.accountId)
            putExtra(EXTRA_BEFORE_MINUTES, reminder.beforeMinutes)
            putExtra(EXTRA_WEEKLY_RULE, reminder.weeklyRule?.let { com.google.gson.Gson().toJson(it) })
            putExtra(EXTRA_OCCURRENCE_DATE, reminder.occurrenceDate)
            reminder.scheduledStartMillis?.let { putExtra(EXTRA_SCHEDULED_START, it) }
            reminder.scheduledEndMillis?.let { putExtra(EXTRA_SCHEDULED_END, it) }
            putExtra(EXTRA_SOUND, reminder.soundChoice.name)
            putExtra(EXTRA_VIBRATION, reminder.vibrationEnabled)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        const val ACTION_RETRY_COMPLETION = "com.tandem.mobile.WORK_REMINDER_RETRY_COMPLETION"
        const val EXTRA_OPERATION_ID = "work_reminder_operation_id"
        const val EXTRA_SCHEDULED_START = "work_reminder_scheduled_start"
        const val EXTRA_SCHEDULED_END = "work_reminder_scheduled_end"
        const val ACTION_FIRE = "com.tandem.mobile.WORK_REMINDER_FIRE"
        const val ACTION_SNOOZE = "com.tandem.mobile.WORK_REMINDER_SNOOZE"
        const val ACTION_DONE = "com.tandem.mobile.WORK_REMINDER_DONE"
        const val ACTION_OPEN = "com.tandem.mobile.WORK_REMINDER_OPEN"
        const val ACTION_DISMISS = "com.tandem.mobile.WORK_REMINDER_DISMISS"
        const val EXTRA_ITEM_KEY = "work_reminder_item_key"
        const val EXTRA_PHASE = "work_reminder_phase"
        const val EXTRA_SERIES_KEY = "work_reminder_series_key"
        const val EXTRA_ACCOUNT_ID = "work_reminder_account_id"
        const val EXTRA_WEEKLY_RULE = "work_reminder_weekly_rule"
        const val EXTRA_OCCURRENCE_DATE = "work_reminder_occurrence_date"
        const val EXTRA_BEFORE_MINUTES = "work_reminder_before_minutes"
        const val EXTRA_TITLE = "work_reminder_title"
        const val EXTRA_SOUND = "work_reminder_sound"
        const val EXTRA_VIBRATION = "work_reminder_vibration"

        /** Extras MainActivity needs to stop the alarm sound on Open/tap. */
        internal fun workReminderOpenExtras(itemKey: String, phase: WorkReminderPhase): Map<String, Any> =
            mapOf(
                MainActivity.EXTRA_STOP_WORK_ALARM to true,
                EXTRA_ITEM_KEY to itemKey,
                EXTRA_PHASE to phase.name,
            )

        /** One channel per sound: a channel's sound is immutable once created. */
        internal fun channelIdFor(choice: NotificationSoundChoice): String =
            "tandem_work_alerts_v1_${choice.name.lowercase()}"
    }
}


/** Parse only the item types with a completion endpoint. */
internal fun reminderSource(key: String): Pair<String, Long>? {
    val parts = key.split(":")
    if (parts.size != 2 || parts[0] !in setOf("task", "planner")) return null
    val id = parts[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
    return parts[0] to id
}
