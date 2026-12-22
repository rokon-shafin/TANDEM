package com.tandem.mobile.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R
import java.io.File

/**
 * Plays a work-alert sound through the ALARM stream when the user enabled
 * "Ring even on silent", so it rings in silent/vibrate mode like an alarm
 * clock. The heads-up notification itself is posted by [WorkReminderReceiver];
 * this foreground service only owns the looping sound (same pattern as
 * [FocusAlarmPlaybackService]) and stops on tap/Snooze/Done or after 30s.
 */
class WorkAlarmPlaybackService : Service() {
    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { stopSelf() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Work alert"
        val choice = runCatching {
            NotificationSoundChoice.valueOf(
                intent?.getStringExtra(EXTRA_SOUND) ?: NotificationSoundChoice.CHIME.name
            )
        }.getOrDefault(NotificationSoundChoice.CHIME)
        createChannel()
        startForeground(NOTIFICATION_ID, notification(title))
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, TIMEOUT_MILLIS)
        startLoopingSound(choice)
        return START_NOT_STICKY
    }

    private fun startLoopingSound(choice: NotificationSoundChoice) {
        stopPlayer()
        if (choice == NotificationSoundChoice.SILENT) return
        runCatching {
            requestAudioFocus()
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val media = createPlayer(choice, attributes).apply {
                setWakeMode(this@WorkAlarmPlaybackService, android.os.PowerManager.PARTIAL_WAKE_LOCK)
                isLooping = true
                start()
            }
            player = media
        }.onFailure { failure ->
            android.util.Log.w("TandemWorkAlarm", "audio_start_failed type=${failure.javaClass.simpleName}")
            // Fall back to the system alarm tone so the alert still rings.
            runCatching {
                val fallback = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(
                        this@WorkAlarmPlaybackService,
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    )
                    setWakeMode(this@WorkAlarmPlaybackService, android.os.PowerManager.PARTIAL_WAKE_LOCK)
                    isLooping = true
                    prepare()
                    start()
                }
                player = fallback
            }.onFailure { stopSelf() }
        }
    }

    private fun createPlayer(choice: NotificationSoundChoice, attributes: AudioAttributes): MediaPlayer {
        choice.rawId?.let { rawId ->
            return MediaPlayer.create(this, rawId, attributes, 0)
                ?: throw IllegalStateException("Built-in alert sound could not be prepared.")
        }
        val selection = NotificationSoundStore.read(this)
        val path = selection.path?.takeIf { selection.choice == NotificationSoundChoice.CUSTOM && File(it).isFile }
            ?: throw IllegalStateException("Custom alert sound is unavailable.")
        return MediaPlayer().apply {
            setAudioAttributes(attributes)
            setDataSource(path)
            prepare()
        }
    }

    private fun requestAudioFocus() {
        val manager = getSystemService(AudioManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS) stopSelf()
                }
                .build()
            focusRequest = request
            manager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            )
        }
    }

    private fun abandonAudioFocus() {
        val manager = getSystemService(AudioManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(null)
        }
    }

    private fun notification(title: String): Notification {
        val open = PendingIntent.getActivity(
            this, NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, NOTIFICATION_ID + 1,
            Intent(this, WorkAlarmPlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("Work alert ringing — tap to stop")
            .setContentIntent(stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Open", open)
            .addAction(0, "Stop", stop)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Work alert ringing", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while a work alert rings through the alarm volume."
                    setSound(null, null)
                }
            )
        }
    }

    private fun stopPlayer() {
        player?.runCatching { stop(); release() }
        player = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        stopPlayer()
        abandonAudioFocus()
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.tandem.mobile.WORK_ALARM_STOP"
        private const val EXTRA_TITLE = "work_alarm_title"
        private const val EXTRA_SOUND = "work_alarm_sound"
        private const val CHANNEL_ID = "tandem_work_alarm_playback_v1"
        private const val NOTIFICATION_ID = 24002
        private const val TIMEOUT_MILLIS = 30_000L

        fun start(context: Context, title: String, choice: NotificationSoundChoice) {
            val intent = Intent(context, WorkAlarmPlaybackService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SOUND, choice.name)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure {
                    android.util.Log.w("TandemWorkAlarm", "service_start_failed type=${it.javaClass.simpleName}")
                }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, WorkAlarmPlaybackService::class.java)) }
        }
    }
}
