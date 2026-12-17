package com.tandem.mobile.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Stores one pending completion per focus session and uses an exact alarm when Android allows it. */
object FocusAlarmScheduler {
    private const val PREFS = "tandem_focus_alarm_v1"
    private const val KEY_SESSION = "session"
    private const val KEY_TRIGGER = "trigger_at"
    private const val KEY_HANDLED = "handled_session"
    private const val KEY_RETRY_SESSION = "retry_session"
    private const val KEY_RETRY_COUNT = "retry_count"

    fun schedule(context: Context, sessionId: Long, triggerAtMillis: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_HANDLED, -1L) == sessionId) return
        val existingId = prefs.getLong(KEY_SESSION, -1L)
        val existingTrigger = prefs.getLong(KEY_TRIGGER, -1L)
        if (existingId != sessionId) {
            cancel(context)
            context.stopService(Intent(context, FocusAlarmPlaybackService::class.java))
        }
        check(prefs.edit().putLong(KEY_SESSION, sessionId).putLong(KEY_TRIGGER, triggerAtMillis).commit()) { "Focus alarm could not be saved." }
        val manager = context.getSystemService(AlarmManager::class.java)
        val pending = alarmPendingIntent(context, sessionId)
        val exactAllowed = shouldUseExactAlarm(Build.VERSION.SDK_INT, Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms())
        try {
            if (exactAllowed) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
        if (existingId == sessionId && existingTrigger == triggerAtMillis) return
    }

    fun cancel(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getLong(KEY_SESSION, -1L)
        if (id >= 0) context.getSystemService(AlarmManager::class.java).cancel(alarmPendingIntent(context, id))
        check(prefs.edit().remove(KEY_SESSION).remove(KEY_TRIGGER).remove(KEY_RETRY_SESSION).remove(KEY_RETRY_COUNT).commit()) { "Focus alarm could not be cancelled." }
    }

    fun cancel(context: Context, sessionId: Long) {
        if (pending(context)?.first == sessionId) cancel(context)
    }

    fun markHandled(context: Context, sessionId: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        check(prefs.edit().putLong(KEY_HANDLED, sessionId).remove(KEY_RETRY_SESSION).remove(KEY_RETRY_COUNT).commit()) { "Focus alarm dismissal could not be saved." }
        if (prefs.getLong(KEY_SESSION, -1L) == sessionId) cancel(context)
    }

    /** Persist a bounded-wakeup verification retry (60 s to 15 min) for transient network failures. */
    fun scheduleVerificationRetry(context: Context, sessionId: Long): Boolean {
        if (pending(context)?.first != sessionId) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previous = if (prefs.getLong(KEY_RETRY_SESSION, -1L) == sessionId) prefs.getInt(KEY_RETRY_COUNT, 0) else 0
        val delay = focusVerificationRetryMillis(previous)
        check(prefs.edit().putLong(KEY_RETRY_SESSION, sessionId).putInt(KEY_RETRY_COUNT, previous + 1).commit()) { "Focus alarm retry could not be saved." }
        schedule(context, sessionId, System.currentTimeMillis() + delay)
        return true
    }

    fun clearVerificationRetry(context: Context, sessionId: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_RETRY_SESSION, -1L) == sessionId)
            check(prefs.edit().remove(KEY_RETRY_SESSION).remove(KEY_RETRY_COUNT).commit()) { "Focus alarm retry state could not be cleared." }
    }

    fun pending(context: Context): Pair<Long, Long>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getLong(KEY_SESSION, -1L)
        val at = prefs.getLong(KEY_TRIGGER, -1L)
        return if (id >= 0 && at >= 0 && prefs.getLong(KEY_HANDLED, -1L) != id) id to at else null
    }

    fun hasExactAlarmAccess(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun alarmPendingIntent(context: Context, sessionId: Long) = PendingIntent.getBroadcast(
        context, sessionId.hashCode(), Intent(context, FocusAlarmReceiver::class.java).apply {
            action = FocusAlarmReceiver.ACTION_VERIFY
            putExtra(FocusAlarmReceiver.EXTRA_SESSION_ID, sessionId)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
