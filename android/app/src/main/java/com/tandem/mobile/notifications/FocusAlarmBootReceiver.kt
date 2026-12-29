package com.tandem.mobile.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.AlarmManager
import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R
import com.tandem.mobile.TandemApplication
import com.tandem.mobile.sharing.LocationSharingService
import com.tandem.mobile.sharing.ScreenTimeUploadWorker
import com.tandem.mobile.sharing.SharingPermissions
import com.tandem.mobile.sharing.SharingStore

class FocusAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) return
        // Each step is isolated: a completion-ledger (or any other) failure
        // must not block work-alarm restore or location-sharing resumption.
        // Exact alarms do not survive a reboot or a clock change, so every
        // stored before/at/after work alert is restored here as well.
        runIsolatedRecoverySteps(
            listOf(
                "focus_alarm_restore" to {
                    FocusAlarmScheduler.pending(context)?.let { (id, triggerAt) ->
                        FocusAlarmScheduler.schedule(context, id, triggerAt)
                    }
                },
                "completion_recovery" to { ReminderCompletionWorker.recover(context) },
                "work_alarm_restore" to { WorkReminderScheduler.rescheduleAll(context) },
                "sharing_resume" to { resumeSharing(context) }
            )
        ) { step, failure ->
            android.util.Log.w("TandemBoot", "recovery_step_failed step=$step type=${failure.javaClass.simpleName}")
        }
    }

    /**
     * After a reboot, location sharing resumes only when consent is still on
     * for the signed-in account and background location permission allows a
     * foreground-service start. Otherwise the member gets a plain reminder
     * to reopen TANDEM — sharing never restarts silently without permission.
     */
    private fun resumeSharing(context: Context) {
        val app = context.applicationContext as? TandemApplication ?: return
        val accountId = app.tokens.read()?.accountId ?: return
        val snapshot = SharingStore(context).snapshot()
        if (snapshot.accountId != accountId) return
        if (snapshot.screenTimeEnabled) {
            ScreenTimeUploadWorker.enqueuePeriodic(context)
        }
        if (!snapshot.locationEnabled) return
        if (SharingPermissions.hasForegroundLocation(context) &&
            SharingPermissions.hasBackgroundLocation(context)
        ) {
            LocationSharingService.start(context, accountId)
        } else {
            postResumeReminder(context)
        }
    }

    /**
     * Boot-resume reminder: like the sharing notification it has no action
     * buttons and no swipe-to-stop handler, so nothing in the shade can
     * change sharing state by accident. Tapping it opens the Location
     * screen, where the member resumes or leaves sharing paused.
     */
    private fun postResumeReminder(context: Context) {
        val channelId = "tandem-location-sharing-quiet"
        LocationSharingService.ensureQuietChannel(context)
        val open = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_LOCATION, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Location sharing paused")
            .setContentText(
                "Open TANDEM to resume sharing, or leave it paused. " +
                    "Allow all the time lets it resume after a restart."
            )
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(true)
            .setDefaults(0)
            .setShowWhen(false)
            .setLocalOnly(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(4712, notification)
        }
    }
}
