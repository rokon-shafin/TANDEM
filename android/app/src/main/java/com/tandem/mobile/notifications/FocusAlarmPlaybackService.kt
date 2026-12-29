package com.tandem.mobile.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R
import com.tandem.mobile.TandemApplication
import com.tandem.mobile.data.FocusDto
import com.tandem.mobile.data.InvalidSessionException
import com.tandem.mobile.ui.focusClock
import com.tandem.mobile.ui.focusTimerDelaySeconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import java.io.File
import java.time.Instant

/** Runs only after the persisted timer fires; the foreground service keeps looping audio until dismissal. */
class FocusAlarmPlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var player: MediaPlayer? = null
    private var sessionId: Long = -1
    private var verification: Job? = null
    private var verificationWakeLock: android.os.PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        sessionId = intent?.getLongExtra(FocusAlarmReceiver.EXTRA_SESSION_ID, -1L)
            ?.takeIf { it >= 0 } ?: FocusAlarmScheduler.pending(this)?.first ?: -1L
        createChannel()
        // Foreground first: started via startForegroundService, so stopping
        // before startForeground() crashes with
        // ForegroundServiceDidNotStartInTimeException.
        val foreground = runCatching {
            startForeground(NOTIFICATION_ID, notification(sessionId, "Checking your focus session…"))
            true
        }.getOrElse { failure ->
            android.util.Log.w(
                "TandemFocusAlarm",
                "start_foreground_failed type=${failure.javaClass.simpleName}"
            )
            false
        }
        if (!foreground) { stopSelf(); return START_NOT_STICKY }
        if (sessionId < 0) { stopSelf(); return START_NOT_STICKY }
        if (player?.isPlaying == true) return START_NOT_STICKY
        acquireVerificationWakeLock()
        verification?.cancel()
        verification = scope.launch {
            val app = application as? TandemApplication
            if (app?.tokens?.read() == null) {
                FocusAlarmScheduler.cancel(this@FocusAlarmPlaybackService, sessionId)
                releaseVerificationWakeLock()
                stopSelf()
                return@launch
            }
            val current = try {
                app.repository.apiFocus().current
            } catch (_: InvalidSessionException) {
                FocusAlarmScheduler.cancel(this@FocusAlarmPlaybackService, sessionId)
                releaseVerificationWakeLock()
                stopSelf()
                return@launch
            } catch (failure: retrofit2.HttpException) {
                if (failure.code() in 400..499 && failure.code() != 429) {
                    FocusAlarmScheduler.cancel(this@FocusAlarmPlaybackService, sessionId)
                    stopSelf()
                } else {
                    android.util.Log.w("TandemFocusAlarm", "verification_retry type=${failure.javaClass.simpleName} status=${failure.code()}")
                    FocusAlarmScheduler.scheduleVerificationRetry(this@FocusAlarmPlaybackService, sessionId)
                }
                releaseVerificationWakeLock()
                stopSelf()
                return@launch
            } catch (_: Exception) {
                // Keep the persisted alarm alive while offline; verify again before playing so a
                // session cancelled on another device does not trigger a stale local alarm.
                FocusAlarmScheduler.scheduleVerificationRetry(this@FocusAlarmPlaybackService, sessionId)
                releaseVerificationWakeLock()
                stopSelf()
                return@launch
            }
            FocusAlarmScheduler.clearVerificationRetry(this@FocusAlarmPlaybackService, sessionId)
            val handled = getSharedPreferences("tandem_focus_alarm_v1", MODE_PRIVATE).getLong("handled_session", -1L) == sessionId
            val timerDue = current?.let { focusClock(it, Instant.now()).due } == true
            val valid = shouldPlayFocusAlarm(sessionId, current?.id, FocusAlarmScheduler.pending(this@FocusAlarmPlaybackService)?.first, timerDue, handled)
            releaseVerificationWakeLock()
            if (handled || current?.id != sessionId) {
                FocusAlarmScheduler.markHandled(this@FocusAlarmPlaybackService, sessionId)
                stopSelf()
            } else if (!valid) {
                focusTimerDelaySeconds(current!!, Instant.now())?.let { delay ->
                    FocusAlarmScheduler.schedule(this@FocusAlarmPlaybackService, sessionId, System.currentTimeMillis() + delay * 1_000L)
                } ?: FocusAlarmScheduler.cancel(this@FocusAlarmPlaybackService, sessionId)
                stopSelf()
            } else {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(sessionId, "Your focus timer is complete."))
                startLoopingSound()
            }
        }
        return START_STICKY
    }

    private fun acquireVerificationWakeLock() {
        releaseVerificationWakeLock()
        verificationWakeLock = (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager)
            .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "$packageName:focus-verification")
            .apply { setReferenceCounted(false); acquire(2 * 60_000L) }
    }

    private fun releaseVerificationWakeLock() {
        verificationWakeLock?.let { lock -> if (lock.isHeld) lock.release() }
        verificationWakeLock = null
    }

    private fun startLoopingSound() {
        runCatching {
            val sound = FocusSoundStore.read(this)
            if (sound.choice == FocusSoundChoice.SILENT) return
            val media = runCatching { FocusSoundStore.createPlayer(this, sound) }
                .recoverCatching { if (sound.choice == FocusSoundChoice.CUSTOM) FocusSoundStore.createPlayer(this, FocusSoundSelection(FocusSoundChoice.FOCUS_GENTLE, FocusSoundChoice.FOCUS_GENTLE.label)) else throw it }
                .getOrThrow().apply {
                    setWakeMode(this@FocusAlarmPlaybackService, android.os.PowerManager.PARTIAL_WAKE_LOCK)
                    isLooping = true
                    start()
                }
            player?.release()
            player = media
        }.onFailure { failure ->
            android.util.Log.w("TandemFocusAlarm", "audio_start_failed type=${failure.javaClass.simpleName}")
            getSystemService(NotificationManager::class.java).notify(
                NOTIFICATION_ID,
                notification(sessionId, "The timer completed, but the selected alarm audio could not start. Check your sound settings.")
            )
        }
    }

    private fun notification(id: Long, message: String): Notification {
        val open = PendingIntent.getActivity(this, id.hashCode(), Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val dismiss = PendingIntent.getBroadcast(this, id.hashCode(), Intent(this, FocusAlarmReceiver::class.java).apply {
            action = FocusAlarmReceiver.ACTION_DISMISS
            putExtra(FocusAlarmReceiver.EXTRA_SESSION_ID, id)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Focus timer complete")
            .setContentText(message)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Dismiss", dismiss)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Focus completion alarm", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Ongoing Focus alarm; TANDEM plays the selected sound until dismissed."
                    setSound(null, null)
                }
            )
        }
    }

    override fun onDestroy() {
        player?.runCatching { stop(); release() }
        player = null
        releaseVerificationWakeLock()
        verification?.cancel()
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_VERIFY = "com.tandem.mobile.FOCUS_ALARM_SERVICE_VERIFY"
        private const val CHANNEL_ID = "tandem_focus_alarm_playback_v1"
        private const val NOTIFICATION_ID = 24001
        const val NOTIFICATION_ID_FOR_RECEIVER = NOTIFICATION_ID
    }
}
