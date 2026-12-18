package com.tandem.mobile.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.AlarmManager

class FocusAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED && intent?.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) return
        FocusAlarmScheduler.pending(context)?.let { (id, triggerAt) -> FocusAlarmScheduler.schedule(context, id, triggerAt) }
    }
}
