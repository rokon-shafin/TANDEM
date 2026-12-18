package com.tandem.mobile.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R
import com.tandem.mobile.TandemApplication
import com.tandem.mobile.data.FocusDto
import com.tandem.mobile.ui.focusClock
import java.time.Instant
import java.util.concurrent.TimeUnit

/** A best-effort, persistent local timer reminder. The server session remains authoritative. */
class FocusTimerNotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? TandemApplication ?: return Result.failure()
        val id = inputData.getLong(KEY_SESSION_ID, -1L)
        if (id < 0 || app.tokens.read() == null) return Result.success()
        return try {
            val current = app.repository.apiFocus().current
            if (current?.id == id) {
                val clock = focusClock(current, Instant.now())
                if (clock.due) {
                    FocusAlarmScheduler.schedule(applicationContext, id, System.currentTimeMillis())
                    ContextCompat.startForegroundService(applicationContext, Intent(applicationContext, FocusAlarmPlaybackService::class.java).apply {
                        action = FocusAlarmPlaybackService.ACTION_VERIFY
                        putExtra(FocusAlarmReceiver.EXTRA_SESSION_ID, id)
                    })
                }
                else clock.remainingSeconds?.let { schedule(applicationContext, current, it) }
            }
            Result.success()
        } catch (_: java.io.IOException) { if (runAttemptCount < 3) Result.retry() else Result.success() }
        catch (_: retrofit2.HttpException) { if (runAttemptCount < 3) Result.retry() else Result.success() }
    }

    companion object {
        private const val KEY_SESSION_ID = "focus_session_id"
        private fun workName(id: Long) = "tandem-focus-timer-$id"

        fun schedule(context: Context, session: FocusDto, delaySeconds: Long) {
            FocusAlarmScheduler.schedule(context, session.id, alarmTriggerAtMillis(System.currentTimeMillis(), delaySeconds))
        }

        fun cancel(context: Context, id: Long) {
            WorkManager.getInstance(context).cancelUniqueWork(workName(id))
            FocusAlarmScheduler.cancel(context, id)
            context.stopService(Intent(context, FocusAlarmPlaybackService::class.java))
        }
    }
}
