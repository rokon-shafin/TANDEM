package com.tandem.mobile.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.tandem.mobile.data.TokenVault
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** One stored device-local work alert. */
data class StoredWorkReminder(
    val itemKey: String,
    val title: String,
    val phase: WorkReminderPhase,
    val triggerAtMillis: Long,
    val beforeMinutes: Int,
    val soundChoice: NotificationSoundChoice,
    val vibrationEnabled: Boolean,
    /** Owning account; 0 = legacy reminder stored before account binding. */
    val accountId: Long = 0L
)

/** A reminder may only ever be shown to the account that created it. */
internal fun reminderBelongsTo(reminderAccountId: Long, currentAccountId: Long?): Boolean =
    reminderAccountId != 0L && currentAccountId != null && reminderAccountId == currentAccountId

/** The user's global defaults for new work alerts, edited in Settings. */
data class WorkReminderDefaults(
    val settings: WorkReminderSettings = WorkReminderSettings(),
    val soundChoice: NotificationSoundChoice = NotificationSoundChoice.CHIME,
    val quietStartMinute: Int? = null,
    val quietEndMinute: Int? = null,
    val alarmDurationSeconds: Int = DEFAULT_ALARM_DURATION_SECONDS
)

/**
 * Device-local exact alarms for user-set work alerts: before, at the time, and
 * after finishing.
 *
 * <p>This generalises the focus-end alarm pattern ([FocusAlarmScheduler]) from a
 * single pending session to many stored reminders. Polling and WorkManager cannot
 * deliver an alert at an exact minute, so every alert is an exact alarm (with the
 * same inexact fallback when Android withholds exact-alarm access), each with its
 * own PendingIntent request code so alerts never overwrite each other. Reminders
 * are persisted, so the boot receiver can restore them after a reboot, and they
 * are cancelled when the item is edited, deleted or marked done.
 */
object WorkReminderScheduler {
    private const val PREFS = "tandem_work_reminders_v1"
    private const val KEY_REMINDERS = "reminders"
    private const val KEY_BEFORE_ENABLED = "before_enabled"
    private const val KEY_BEFORE_MINUTES = "before_minutes"
    private const val KEY_AT_START_ENABLED = "at_start_enabled"
    private const val KEY_AFTER_ENABLED = "after_enabled"
    private const val KEY_VIBRATION = "vibration"
    private const val KEY_RING_EVEN_ON_SILENT = "ring_even_on_silent"
    private const val KEY_SOUND = "sound"
    private const val KEY_QUIET_START = "quiet_start_minute"
    private const val KEY_QUIET_END = "quiet_end_minute"
    private const val KEY_ALARM_DURATION = "alarm_duration_seconds"

    fun readDefaults(context: Context): WorkReminderDefaults {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val sound = runCatching {
            NotificationSoundChoice.valueOf(prefs.getString(KEY_SOUND, NotificationSoundChoice.CHIME.name) ?: NotificationSoundChoice.CHIME.name)
        }.getOrDefault(NotificationSoundChoice.CHIME)
        return WorkReminderDefaults(
            settings = WorkReminderSettings(
                beforeEnabled = prefs.getBoolean(KEY_BEFORE_ENABLED, true),
                beforeMinutes = prefs.getInt(KEY_BEFORE_MINUTES, 15),
                atStartEnabled = prefs.getBoolean(KEY_AT_START_ENABLED, true),
                afterEnabled = prefs.getBoolean(KEY_AFTER_ENABLED, true),
                vibrationEnabled = prefs.getBoolean(KEY_VIBRATION, true),
                ringEvenOnSilent = prefs.getBoolean(KEY_RING_EVEN_ON_SILENT, true)
            ),
            soundChoice = sound,
            quietStartMinute = prefs.getInt(KEY_QUIET_START, -1).takeIf { it >= 0 },
            quietEndMinute = prefs.getInt(KEY_QUIET_END, -1).takeIf { it >= 0 },
            alarmDurationSeconds = normalisedAlarmDurationSeconds(prefs.getInt(KEY_ALARM_DURATION, DEFAULT_ALARM_DURATION_SECONDS))
        )
    }

    fun writeDefaults(context: Context, defaults: WorkReminderDefaults) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        check(
            prefs.edit()
                .putBoolean(KEY_BEFORE_ENABLED, defaults.settings.beforeEnabled)
                .putInt(KEY_BEFORE_MINUTES, defaults.settings.normalised().beforeMinutes)
                .putBoolean(KEY_AT_START_ENABLED, defaults.settings.atStartEnabled)
                .putBoolean(KEY_AFTER_ENABLED, defaults.settings.afterEnabled)
                .putBoolean(KEY_VIBRATION, defaults.settings.vibrationEnabled)
                .putBoolean(KEY_RING_EVEN_ON_SILENT, defaults.settings.ringEvenOnSilent)
                .putString(KEY_SOUND, defaults.soundChoice.name)
                .putInt(KEY_QUIET_START, defaults.quietStartMinute ?: -1)
                .putInt(KEY_QUIET_END, defaults.quietEndMinute ?: -1)
                .putInt(KEY_ALARM_DURATION, normalisedAlarmDurationSeconds(defaults.alarmDurationSeconds))
                .commit()
        ) { "Work reminder settings could not be saved." }
    }

    /**
     * Replaces every alert for [itemKey] with the phases the user enabled.
     * Returns the alerts actually scheduled (past phases are dropped).
     */
    fun scheduleItem(
        context: Context,
        itemKey: String,
        title: String,
        startMillis: Long,
        endMillis: Long?,
        settings: WorkReminderSettings,
        soundChoice: NotificationSoundChoice,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<StoredWorkReminder> {
        cancelItem(context, itemKey)
        val defaults = readDefaults(context)
        val now = System.currentTimeMillis()
        val scheduled = workReminderTriggers(startMillis, endMillis, settings, now).map { trigger ->
            val zoned = Instant.ofEpochMilli(trigger.triggerAtMillis).atZone(zone)
            val delayMinutes = quietHoursDelayMinutes(
                zoned.hour * 60 + zoned.minute,
                defaults.quietStartMinute,
                defaults.quietEndMinute
            )
            StoredWorkReminder(
                itemKey = itemKey,
                title = title,
                phase = trigger.phase,
                triggerAtMillis = trigger.triggerAtMillis + delayMinutes * 60_000L,
                beforeMinutes = settings.normalised().beforeMinutes,
                soundChoice = soundChoice,
                vibrationEnabled = settings.vibrationEnabled,
                accountId = currentAccountId(context)
            )
        }
        if (scheduled.isNotEmpty()) {
            save(context, load(context) + scheduled)
            scheduled.forEach { setAlarm(context, it) }
        }
        return scheduled
    }

    /** A single alert ten seconds out, so the user can verify sound and permissions. */
    fun scheduleTestAlert(context: Context): StoredWorkReminder {
        val defaults = readDefaults(context)
        val reminder = StoredWorkReminder(
            itemKey = "test-alert",
            title = "Test work alert",
            phase = WorkReminderPhase.AT_START,
            triggerAtMillis = System.currentTimeMillis() + 10_000L,
            beforeMinutes = defaults.settings.beforeMinutes,
            soundChoice = defaults.soundChoice,
            vibrationEnabled = defaults.settings.vibrationEnabled,
            accountId = currentAccountId(context)
        )
        cancelItem(context, reminder.itemKey)
        save(context, load(context) + reminder)
        setAlarm(context, reminder)
        return reminder
    }

    fun cancelItem(context: Context, itemKey: String) {
        val existing = load(context)
        val removed = existing.filter { it.itemKey == itemKey }
        if (removed.isEmpty()) return
        removed.forEach { cancelAlarm(context, it) }
        save(context, existing - removed.toSet())
    }

    fun currentAccountId(context: Context): Long = TokenVault(context).read()?.accountId ?: 0L

    /**
     * Logout / session expiry: cancel every alarm and posted notification,
     * stop any ringing sound, and delete all stored reminders so nothing of
     * the previous account can surface for the next one.
     */
    fun cancelAll(context: Context) {
        val existing = load(context)
        existing.forEach { reminder ->
            cancelAlarm(context, reminder)
            NotificationManagerCompat.from(context)
                .cancel(workReminderNotificationId(reminder.itemKey, reminder.phase))
        }
        WorkAlarmPlaybackService.stop(context)
        save(context, emptyList())
    }

    /** Removes one fired phase, keeping the item's later phases scheduled. */
    fun removePhase(context: Context, itemKey: String, phase: WorkReminderPhase) {
        val existing = load(context)
        save(context, existing.filterNot { it.itemKey == itemKey && it.phase == phase })
    }

    fun snooze(context: Context, itemKey: String, phase: WorkReminderPhase, minutes: Long = 5L) {
        val existing = load(context)
        val target = existing.firstOrNull { it.itemKey == itemKey && it.phase == phase } ?: return
        val snoozed = target.copy(triggerAtMillis = System.currentTimeMillis() + minutes * 60_000L)
        save(context, existing - target + snoozed)
        setAlarm(context, snoozed)
    }

    fun find(context: Context, itemKey: String, phase: WorkReminderPhase): StoredWorkReminder? =
        load(context).firstOrNull { it.itemKey == itemKey && it.phase == phase }

    /** Future alerts, soonest first, for the Settings list. */
    fun upcoming(context: Context): List<StoredWorkReminder> {
        val now = System.currentTimeMillis()
        val account = currentAccountId(context)
        return load(context).filter { it.triggerAtMillis > now && reminderBelongsTo(it.accountId, account) }.sortedBy { it.triggerAtMillis }
    }

    /** Restores every future alert; called on boot and exact-alarm permission change. */
    fun rescheduleAll(context: Context) {
        val now = System.currentTimeMillis()
        val account = currentAccountId(context)
        val future = load(context).filter { it.triggerAtMillis > now && reminderBelongsTo(it.accountId, account) }
        save(context, future)
        future.forEach { setAlarm(context, it) }
    }

    fun hasExactAlarmAccess(context: Context): Boolean =
        FocusAlarmScheduler.hasExactAlarmAccess(context)

    private fun setAlarm(context: Context, reminder: StoredWorkReminder) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val pending = alarmPendingIntent(context, reminder)
        val exactAllowed = shouldUseExactAlarm(
            Build.VERSION.SDK_INT,
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        )
        try {
            if (exactAllowed) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pending)
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pending)
        }
    }

    private fun cancelAlarm(context: Context, reminder: StoredWorkReminder) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmPendingIntent(context, reminder))
    }

    private fun alarmPendingIntent(context: Context, reminder: StoredWorkReminder): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            workReminderRequestCode(reminder.itemKey, reminder.phase),
            Intent(context, WorkReminderReceiver::class.java).apply {
                action = WorkReminderReceiver.ACTION_FIRE
                putExtra(WorkReminderReceiver.EXTRA_ITEM_KEY, reminder.itemKey)
                putExtra(WorkReminderReceiver.EXTRA_PHASE, reminder.phase.name)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun load(context: Context): List<StoredWorkReminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_REMINDERS, null)
            ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                StoredWorkReminder(
                    itemKey = item.getString("itemKey"),
                    title = item.getString("title"),
                    phase = WorkReminderPhase.valueOf(item.getString("phase")),
                    triggerAtMillis = item.getLong("triggerAtMillis"),
                    beforeMinutes = item.optInt("beforeMinutes", 15),
                    soundChoice = runCatching {
                        NotificationSoundChoice.valueOf(item.optString("soundChoice", NotificationSoundChoice.CHIME.name))
                    }.getOrDefault(NotificationSoundChoice.CHIME),
                    vibrationEnabled = item.optBoolean("vibrationEnabled", true),
                    accountId = item.optLong("accountId", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, reminders: List<StoredWorkReminder>) {
        val array = JSONArray()
        reminders.forEach { reminder ->
            array.put(
                JSONObject()
                    .put("itemKey", reminder.itemKey)
                    .put("title", reminder.title)
                    .put("phase", reminder.phase.name)
                    .put("triggerAtMillis", reminder.triggerAtMillis)
                    .put("beforeMinutes", reminder.beforeMinutes)
                    .put("soundChoice", reminder.soundChoice.name)
                    .put("vibrationEnabled", reminder.vibrationEnabled)
                    .put("accountId", reminder.accountId)
            )
        }
        check(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_REMINDERS, array.toString()).commit()
        ) { "Work reminders could not be saved." }
    }
}
