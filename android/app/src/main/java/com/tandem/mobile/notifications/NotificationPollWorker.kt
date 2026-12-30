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
import androidx.work.WorkerParameters
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R
import com.tandem.mobile.TandemApplication

/** Polls authoritative in-app notices for device-local alerts; never copies notice text to the lock screen. */
class NotificationPollWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? TandemApplication ?: return Result.failure()
        val account = app.tokens.read()?.accountId ?: return Result.success()
        val runtimeGranted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(applicationContext, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!shouldPostDeviceNotification(NotificationManagerCompat.from(applicationContext).areNotificationsEnabled(), runtimeGranted)) {
            record(account, PollOutcome.PERMISSION_OFF)
            return Result.success()
        }
        return try {
            val notices = mutableListOf<com.tandem.mobile.data.NoticeDto>()
            for (page in 0..9) {
                val result = app.repository.notificationCenter(page = page, unread = true)
                notices += result.items
                if (page + 1 >= result.totalPages || result.items.isEmpty()) break
            }
            if (notices.isNotEmpty()) {
                val channelId = NotificationSoundStore.channelId(applicationContext)
                createChannel(channelId)
                val sound = NotificationSoundStore.uri(applicationContext, NotificationSoundStore.read(applicationContext))
                val launch = PendingIntent.getActivity(applicationContext, 0, Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_NOTIFICATIONS, true)
                }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                notices.forEach { notice ->
                    val builder = NotificationCompat.Builder(applicationContext, channelId)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle("TANDEM reminder")
                        .setContentText("You have an update. Open TANDEM to review it.")
                        .setContentIntent(launch)
                        .setAutoCancel(true)
                        .setOnlyAlertOnce(true)
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && sound != null) builder.setSound(sound)
                    val local = builder.build()
                    NotificationDeliveryLedger.deliverOnce(applicationContext, account, "notice-${notice.id}") {
                        NotificationManagerCompat.from(applicationContext).notify(notice.id.toInt(), local)
                    }
                }
            }
            record(account, PollOutcome.OK)
            Result.success()
        } catch (_: java.io.IOException) {
            record(account, PollOutcome.NETWORK)
            Result.retry()
        }
        catch (failure: retrofit2.HttpException) {
            // Recorded for Settings instead of silent success: a 403 means
            // the Notifications module is not granted to this member, which
            // only the Master Admin can fix. Not retried aggressively; the
            // periodic poll (or Settings > Retry check) rechecks.
            record(account, pollOutcomeForHttp(failure.code()), failure.code())
            if (failure.code() == 401) app.tokens.clear()
            if (failure.code() in 500..599 || failure.code() == 429) Result.retry() else Result.success()
        } catch (_: SecurityException) {
            record(account, PollOutcome.PERMISSION_OFF)
            Result.success()
        }
        catch (_: IllegalStateException) {
            record(account, PollOutcome.ERROR)
            Result.retry()
        }
    }

    private fun record(account: Long, outcome: PollOutcome, httpCode: Int = 0) {
        runCatching {
            NotificationHealthStore.record(
                applicationContext,
                PollHealth(account, System.currentTimeMillis(), outcome, httpCode)
            )
        }
    }

    private fun createChannel(channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val selection = NotificationSoundStore.read(applicationContext)
            val channel = NotificationChannel(channelId, "TANDEM reminders · ${selection.name}", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "Private TANDEM reminders"
            channel.setSound(NotificationSoundStore.uri(applicationContext, selection),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        /** Settings > Retry check: one immediate poll. */
        fun enqueueOnce(context: Context) {
            val request = androidx.work.OneTimeWorkRequestBuilder<NotificationPollWorker>()
                .setConstraints(
                    androidx.work.Constraints.Builder()
                        .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                        .build()
                )
                .build()
            androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
                "tandem-notification-poll-once",
                androidx.work.ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
