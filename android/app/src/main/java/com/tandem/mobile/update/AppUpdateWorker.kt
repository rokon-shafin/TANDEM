package com.tandem.mobile.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R
import com.tandem.mobile.TandemApplication
import java.util.concurrent.TimeUnit

/**
 * Daily background update check so an approved update can wait in the
 * notification shade while the app is closed. It only ever notifies: it
 * never downloads or installs anything, tapping opens TANDEM, and a member
 * is only notified about a Master-Admin-approved build because that is all
 * the server will tell a member account. The Master Admin is notified about
 * a pending build to check. "Later" snoozes and the auto-check toggle are
 * honoured, and each version notifies at most once.
 */
class AppUpdateWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TandemApplication ?: return Result.failure()
        val session = app.tokens.read() ?: return Result.success()
        val store = AppUpdateStore(applicationContext)
        if (!store.autoCheckEnabled) return Result.success()
        val runtimeGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                applicationContext, android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!runtimeGranted ||
            !NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
        ) return Result.success()

        return try {
            val current = AppUpdateDownloader.currentVersionCode(applicationContext)
            val offer = if (session.role == ROLE_MASTER_ADMIN) {
                val status = app.repository.adminAppUpdateStatus(refresh = false)
                // Admin already on/after the pending build still needs the
                // approve/hold prompt; adminOffer covers that. If nothing is
                // pending, fall back to the approved member offer.
                adminOffer(status, session.role, current).takeIf { it != UpdateOffer.None }
                    ?: memberOffer(app.repository.appUpdateCheck(current), current)
            } else {
                memberOffer(app.repository.appUpdateCheck(current), current)
            }
            store.cacheOffer(session.accountId, offer)
            val code = offerVersionCode(offer) ?: return Result.success()
            val snooze = store.snooze(session.accountId)
            val prompt = shouldPrompt(
                offer, snooze?.first, snooze?.second ?: 0L,
                System.currentTimeMillis(), manual = false
            )
            if (!prompt) return Result.success()
            if (store.lastNotifiedVersion(session.accountId) == code) return Result.success()
            notify(offer)
            store.markNotified(session.accountId, code)
            Result.success()
        } catch (_: java.io.IOException) {
            Result.retry()
        } catch (failure: retrofit2.HttpException) {
            if (failure.code() in 500..599 || failure.code() == 429) Result.retry()
            else Result.success()
        } catch (_: SecurityException) {
            Result.success()
        } catch (_: IllegalStateException) {
            Result.retry()
        }
    }

    private fun notify(offer: UpdateOffer) {
        val (title, text) = when (offer) {
            is UpdateOffer.Approved ->
                "Version ${offer.update.versionName ?: offer.update.versionCode} is available" to
                    "Approved by your Master Admin. Open TANDEM to update whenever you like."
            is UpdateOffer.PendingApproval ->
                "New version to check" to
                    "Version ${offer.update.versionName ?: offer.update.versionCode} is published " +
                    "and only you can see it. Install & check it, then approve or hold."
            else -> return
        }
        createChannel()
        val launch = PendingIntent.getActivity(
            applicationContext, REQUEST_CODE,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(launch)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT
            )
            channel.description = "Approved TANDEM updates (and pending builds for the Master Admin)"
            applicationContext.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "tandem_app_updates"
        private const val NOTIFICATION_ID = 9101
        private const val REQUEST_CODE = 9101
        private const val WORK_NAME = "tandem-app-update-check"

        fun enqueueDaily(context: Context) {
            val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
