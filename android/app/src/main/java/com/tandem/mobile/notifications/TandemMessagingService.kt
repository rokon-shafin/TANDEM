package com.tandem.mobile.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R
import com.tandem.mobile.TandemApplication

class TandemMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        PushTokenRegistrationWorker.enqueue(this)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val app = application as? TandemApplication ?: return
        val account = app.tokens.read()?.accountId ?: return
        // Push payloads must be explicitly addressed to the currently authenticated account.
        // The server must not send record contents; open the authenticated center instead.
        if (!notificationTargetsAccount(message.data["accountId"], account)) return
        val deliveryId = message.data["notificationId"]?.takeIf(String::isNotBlank)
            ?: message.messageId?.takeIf(String::isNotBlank) ?: return
        val runtimeGranted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!shouldPostDeviceNotification(NotificationManagerCompat.from(this).areNotificationsEnabled(), runtimeGranted)) return
        val channelId = NotificationSoundStore.channelId(this)
        createChannel(channelId)
        val sound = NotificationSoundStore.uri(this, NotificationSoundStore.read(this))
        val launch = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOTIFICATIONS, true)
        }
        val pending = PendingIntent.getActivity(this, 0, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("TANDEM")
            .setContentText("You have a productivity update. Open TANDEM to review it.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("You have a productivity update. Open TANDEM to review it."))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && sound != null) builder.setSound(sound)
        val notification = builder.build()
        runCatching {
            val dedupeId = deliveryId.toLongOrNull()?.let { "notice-$it" } ?: "fcm-$deliveryId"
            NotificationDeliveryLedger.deliverOnce(this, account, dedupeId) {
                NotificationManagerCompat.from(this).notify(deliveryId.hashCode(), notification)
            }
        }
    }

    private fun createChannel(channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val selection = NotificationSoundStore.read(this)
            val channel = NotificationChannel(channelId, "TANDEM updates · ${selection.name}", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "Private reminders and productivity updates"
            channel.setSound(NotificationSoundStore.uri(this, selection),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
