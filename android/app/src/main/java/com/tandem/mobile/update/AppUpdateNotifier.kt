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
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R

/**
 * The one system notification for an update offer, shared by the daily
 * background check and the in-app check so a member is notified as soon
 * as an approved build is first discovered, not up to a day later.
 * Callers track once-per-version via [AppUpdateStore.markNotified];
 * tapping opens TANDEM to the update dialog. Never downloads/installs.
 */
object AppUpdateNotifier {
    private const val CHANNEL_ID = "tandem_app_updates"
    private const val NOTIFICATION_ID = 9101
    private const val REQUEST_CODE = 9101

    /** True only when the notification was actually posted. */
    fun notify(context: Context, offer: UpdateOffer): Boolean {
        val (title, text) = when (offer) {
            is UpdateOffer.Approved ->
                "Version ${offer.update.versionName ?: offer.update.versionCode} is available" to
                    "Approved by your Master Admin. Open TANDEM to update whenever you like."
            is UpdateOffer.PendingApproval ->
                "New version to check" to
                    "Version ${offer.update.versionName ?: offer.update.versionCode} is published " +
                    "and only you can see it. Install & check it, then approve or hold."
            else -> return false
        }
        val runtimeGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!runtimeGranted ||
            !NotificationManagerCompat.from(context).areNotificationsEnabled()
        ) return false
        createChannel(context)
        val launch = PendingIntent.getActivity(
            context, REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(launch)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT
            )
            channel.description =
                "Approved TANDEM updates (and pending builds for the Master Admin)"
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }
}
