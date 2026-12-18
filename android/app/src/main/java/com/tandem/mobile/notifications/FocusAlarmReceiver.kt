package com.tandem.mobile.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tandem.mobile.R

class FocusAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_SESSION_ID, -1L) ?: -1L
        when (intent?.action) {
            ACTION_DISMISS -> if (id >= 0) {
                FocusAlarmScheduler.markHandled(context, id)
                context.stopService(Intent(context, FocusAlarmPlaybackService::class.java))
                NotificationManagerCompat.from(context).cancel(FocusAlarmPlaybackService.NOTIFICATION_ID_FOR_RECEIVER)
            }
            ACTION_VERIFY -> if (id >= 0 && FocusAlarmScheduler.pending(context)?.first == id) {
                try {
                    ContextCompat.startForegroundService(context, Intent(context, FocusAlarmPlaybackService::class.java).apply {
                        action = FocusAlarmPlaybackService.ACTION_VERIFY
                        putExtra(EXTRA_SESSION_ID, id)
                    })
                } catch (failure: Exception) {
                    android.util.Log.w("TandemFocusAlarm", "foreground_start_unavailable type=${failure.javaClass.simpleName}")
                    showFallbackNotification(context, id)
                    FocusAlarmScheduler.scheduleVerificationRetry(context, id)
                }
            }
        }
    }

    private fun showFallbackNotification(context: Context, id: Long) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(FALLBACK_CHANNEL, "Focus timer fallback", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A one-time alert if Android prevents the repeating Focus alarm service."
                }
            )
        }
        val dismiss = android.app.PendingIntent.getBroadcast(context, id.hashCode(), Intent(context, FocusAlarmReceiver::class.java).apply {
            action = ACTION_DISMISS
            putExtra(EXTRA_SESSION_ID, id)
        }, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            NotificationManagerCompat.from(context).notify(FocusAlarmPlaybackService.NOTIFICATION_ID_FOR_RECEIVER,
                NotificationCompat.Builder(context, FALLBACK_CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Focus timer complete")
                    .setContentText("Open TANDEM to confirm your session. Repeating alarm playback was blocked by Android.")
                    .setOngoing(true).addAction(0, "Dismiss", dismiss)
                    .setCategory(NotificationCompat.CATEGORY_ALARM).build())
        }.onFailure { android.util.Log.w("TandemFocusAlarm", "fallback_notification_unavailable type=${it.javaClass.simpleName}") }
    }

    companion object {
        const val ACTION_VERIFY = "com.tandem.mobile.FOCUS_ALARM_VERIFY"
        const val ACTION_DISMISS = "com.tandem.mobile.FOCUS_ALARM_DISMISS"
        const val EXTRA_SESSION_ID = "focus_session_id"
        private const val FALLBACK_CHANNEL = "tandem_focus_alarm_fallback_v1"
    }
}
