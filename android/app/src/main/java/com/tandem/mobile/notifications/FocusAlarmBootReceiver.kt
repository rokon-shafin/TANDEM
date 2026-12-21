package com.tandem.mobile.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.AlarmManager

class FocusAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) return
        FocusAlarmScheduler.pending(context)?.let { (id, triggerAt) -> FocusAlarmScheduler.schedule(context, id, triggerAt) }
        // Exact alarms do not survive a reboot or a clock change, so every stored
        // before/at/after work alert is restored here as well.
        WorkReminderScheduler.rescheduleAll(context)
    }
}
