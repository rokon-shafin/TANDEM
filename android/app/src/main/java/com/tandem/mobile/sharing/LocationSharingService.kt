package com.tandem.mobile.sharing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tandem.mobile.MainActivity
import com.tandem.mobile.R
import com.tandem.mobile.TandemApplication
import com.tandem.mobile.data.LocationPointRequest
import com.tandem.mobile.ui.GeoPoint
import com.tandem.mobile.ui.UploadedPoint
import com.tandem.mobile.ui.parseRecordedAtMillis
import com.tandem.mobile.ui.shouldUploadLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.Instant

/**
 * Visible, pausable live-location sharing.
 *
 * <p>Runs only while every condition holds: the signed-in account matches the
 * account that opted in, server consent is on (mirrored in [SharingStore]),
 * and Android location permission is granted. Revoking the permission,
 * pausing from the notification or the app, signing out, or a 401/403 from
 * the server all stop it. The ongoing notification is always visible while
 * sharing, with a Stop sharing action — there is no hidden mode.
 */
class LocationSharingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var store: SharingStore
    private var locationManager: LocationManager? = null
    private var updatesRequested = false
    private var lastUploaded: UploadedPoint? = null
    private var uploadInFlight = false
    private var accountId: Long? = null

    private val retryPending = object : Runnable {
        override fun run() {
            uploadPending()
            mainHandler.postDelayed(this, RETRY_MILLIS)
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onFix(location)
        }

        override fun onProviderDisabled(provider: String) {
            // GPS/network toggled off: keep the service and notification so
            // sharing resumes by itself when a provider returns. If every
            // provider is off the heartbeat simply has nothing new to send.
        }

        override fun onProviderEnabled(provider: String) {
            // A provider came back; updates were never unregistered.
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        store = SharingStore(this)
        if (intent?.action == ACTION_STOP) {
            pauseSharing()
            return START_NOT_STICKY
        }
        val app = application as? TandemApplication
        val sessionAccount = app?.tokens?.read()?.accountId
        val snapshot = store.snapshot()
        val requestedAccount = intent?.getLongExtra(EXTRA_ACCOUNT_ID, -1L)?.takeIf { it > 0L }
        accountId = snapshot.accountId
        val stillConsented = snapshot.locationEnabled &&
            sessionAccount != null &&
            snapshot.accountId == sessionAccount &&
            (requestedAccount == null || requestedAccount == sessionAccount)
        // Foreground FIRST, eligibility second. This service is started with
        // startForegroundService(), so Android requires startForeground()
        // within a few seconds; stopping before that call crashes the whole
        // app with ForegroundServiceDidNotStartInTimeException. That was the
        // toggle-on crash: the screen started the service before the async
        // consent save had mirrored into SharingStore, the service saw
        // consent still off, and stopSelf() ran with no foreground call.
        // Going foreground first (notification removed again immediately
        // below when ineligible) makes every start path crash-proof.
        createChannel()
        if (!tryStartForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!stillConsented || !SharingPermissions.hasForegroundLocation(this)) {
            // Consent withdrawn, account changed, or permission revoked:
            // respect it immediately and do not linger as a foreground service.
            android.util.Log.w(
                LOG_TAG,
                "location_start_ineligible consented=$stillConsented " +
                    "permission=${SharingPermissions.hasForegroundLocation(this)}"
            )
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        startLocationUpdates()
        mainHandler.removeCallbacks(retryPending)
        mainHandler.postDelayed(retryPending, RETRY_MILLIS)
        uploadPending()
        return START_STICKY
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(retryPending)
        stopLocationUpdates()
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Android [LocationManager] updates, no Play Services dependency.
     *
     * Requests GPS and network providers (plus the platform fused provider
     * on Android 12+) at the same cadence the fused client used: a fix
     * every [INTERVAL_MILLIS], no more often than the upload gate allows in
     * practice via [shouldUploadLocation], and only after moving
     * [MIN_DISTANCE_METERS]. Upload gating (moved >=15 m and >=10 s, else
     * 60 s heartbeat) is unchanged in [onFix]/[shouldUploadLocation].
     */
    private fun startLocationUpdates() {
        if (updatesRequested) return
        val manager = getSystemService(LocationManager::class.java) ?: run {
            stopSelf()
            return
        }
        locationManager = manager
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        var registered = 0
        for (provider in providers) {
            val enabled = runCatching { manager.isProviderEnabled(provider) }
                .getOrDefault(false)
            if (!enabled) continue
            try {
                manager.requestLocationUpdates(
                    provider,
                    INTERVAL_MILLIS,
                    MIN_DISTANCE_METERS,
                    locationListener,
                    Looper.getMainLooper()
                )
                registered++
                // Seed with the freshest last-known fix so the first upload
                // does not wait for a cold GPS lock; stale fixes are gated
                // by shouldUploadLocation like any other fix.
                runCatching { manager.getLastKnownLocation(provider) }
                    .getOrNull()
                    ?.takeIf { System.currentTimeMillis() - it.time < LAST_KNOWN_MAX_AGE_MILLIS }
                    ?.let { onFix(it) }
            } catch (denied: SecurityException) {
                stopSelf()
                return
            } catch (missing: IllegalArgumentException) {
                // Provider does not exist on this device; others still work.
            }
        }
        if (registered == 0) {
            // Location services are off entirely. Stay foreground with the
            // visible notification and retry on the heartbeat tick; the
            // user turning location on resumes sharing without reopening
            // the app. Consent/permission loss is still checked per fix
            // and on every start command.
            mainHandler.postDelayed({ startLocationUpdates() }, RETRY_MILLIS)
            return
        }
        updatesRequested = true
    }

    /**
     * Typed foreground start, never throwing: on Android 14+ a missing
     * location permission (or a revoked one) makes startForeground throw
     * SecurityException, and an uncaught throw here crashes the app.
     */
    private fun tryStartForeground(): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification())
        }
        true
    } catch (failure: Exception) {
        android.util.Log.w(
            LOG_TAG,
            "location_start_foreground_failed type=${failure.javaClass.simpleName}"
        )
        false
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    private fun stopLocationUpdates() {
        if (!updatesRequested) return
        updatesRequested = false
        runCatching { locationManager?.removeUpdates(locationListener) }
    }

    private fun onFix(location: Location) {
        if (!sharingStillAllowed()) {
            stopSelf()
            return
        }
        val recordedAtMillis = if (location.time > 0L) location.time else System.currentTimeMillis()
        val point = GeoPoint(location.latitude, location.longitude)
        if (!shouldUploadLocation(lastUploaded, point, recordedAtMillis)) return
        val request = LocationPointRequest(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy.toDouble() else null,
            batteryPercent = batteryPercent(),
            recordedAt = Instant.ofEpochMilli(recordedAtMillis).toString()
        )
        // Latest point wins: while offline only the freshest fix is queued.
        store.savePendingPoint(request)
        uploadPending()
    }

    private fun sharingStillAllowed(): Boolean {
        val app = application as? TandemApplication ?: return false
        val sessionAccount = app.tokens.read()?.accountId ?: return false
        val snapshot = store.snapshot()
        return snapshot.locationEnabled &&
            snapshot.accountId == sessionAccount &&
            snapshot.accountId == accountId &&
            SharingPermissions.hasForegroundLocation(this)
    }

    private fun uploadPending() {
        if (uploadInFlight) return
        val pending = store.pendingPoint() ?: return
        val app = application as? TandemApplication ?: return
        uploadInFlight = true
        scope.launch {
            try {
                app.repository.uploadLocation(listOf(pending))
                val recordedAtMillis = parseRecordedAtMillis(pending.recordedAt)
                    ?: System.currentTimeMillis()
                lastUploaded = UploadedPoint(
                    GeoPoint(pending.latitude, pending.longitude),
                    recordedAtMillis
                )
                if (store.pendingPoint() == pending) store.clearPendingPoint()
            } catch (failure: HttpException) {
                if (failure.code() == 401 || failure.code() == 403) {
                    // Session gone or consent switched off server-side:
                    // stop and forget the local opt-in so nothing restarts it.
                    store.clear()
                    stopSelf()
                }
                // Other HTTP errors keep the queued point for the next retry.
            } catch (failure: Exception) {
                // Offline or transient: the queued latest point retries on the
                // next fix and on the periodic retry tick.
                android.util.Log.w(
                    LOG_TAG,
                    "location_upload_retry type=${failure.javaClass.simpleName}"
                )
            } finally {
                uploadInFlight = false
            }
        }
    }

    /** Notification Stop action: pause consent on the server, then stop. */
    private fun pauseSharing() {
        stopLocationUpdates()
        val app = application as? TandemApplication
        val screenTimeEnabled = store.snapshot().screenTimeEnabled
        store.setLocationEnabled(false)
        scope.launch {
            try {
                app?.repository?.updateSharingConsent(
                    locationEnabled = false,
                    screenTimeEnabled = screenTimeEnabled
                )
            } catch (failure: Exception) {
                // Local sharing is already off; the server copy is reconciled
                // the next time the app loads sharing state. Uploads would be
                // rejected with 403 once the server consent is off, and this
                // service no longer sends anything either way.
                android.util.Log.w(
                    LOG_TAG,
                    "location_pause_sync_failed type=${failure.javaClass.simpleName}"
                )
            } finally {
                stopSelf()
            }
        }
    }

    private fun batteryPercent(): Int? {
        val status = runCatching {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return null
        val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return (level * 100 / scale).coerceIn(0, 100)
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_LOCATION, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, LocationSharingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Sharing location")
            .setContentText("Tap to pause or manage.")
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setDefaults(0)
            .setShowWhen(false)
            .setLocalOnly(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createChannel() {
        ensureQuietChannel(this)
    }

    companion object {
        private const val LOG_TAG = "TandemSharing"
        private const val CHANNEL_ID = "tandem-location-sharing-quiet"
        private const val LEGACY_CHANNEL_ID = "tandem-location-sharing"
        private const val NOTIFICATION_ID = 4711
        private const val ACTION_STOP = "com.tandem.mobile.sharing.STOP_LOCATION"
        private const val EXTRA_ACCOUNT_ID = "account_id"
        private const val INTERVAL_MILLIS = 15_000L
        private const val LAST_KNOWN_MAX_AGE_MILLIS = 120_000L
        private const val MIN_DISTANCE_METERS = 10f
        private const val RETRY_MILLIS = 60_000L

        /**
         * Creates the quietest channel Android allows for a foreground
         * service and migrates existing users onto it.
         *
         * IMPORTANCE_LOW is the floor here: IMPORTANCE_MIN makes Android
         * post an extra, more prominent system notification about the app
         * running in the background, which is the opposite of quiet. So
         * the channel is LOW with sound, vibration, lights and badge all
         * explicitly off. A new channel id is required because a channel's
         * importance/settings cannot be lowered after creation; the legacy
         * channel is deleted once the quiet one exists.
         */
        internal fun ensureQuietChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Location sharing",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description =
                            "Quiet notice shown while you share your live location."
                        setShowBadge(false)
                        enableLights(false)
                        enableVibration(false)
                        setSound(null, null)
                        setBypassDnd(false)
                        lockscreenVisibility = Notification.VISIBILITY_SECRET
                    }
                )
            }
            if (manager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
                manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            }
        }

        /**
         * Starts sharing for [accountId] when consent and permission already
         * hold. Callers must have recorded consent in [SharingStore] first;
         * the service re-checks everything before going foreground.
         */
        /**
         * Starts only when every eligibility condition already holds:
         * consent recorded in [SharingStore] for this account and Android
         * location permission granted. Starting earlier (for example before
         * the async consent save lands) is what crashed the app, so callers
         * must save consent first and let the consent sync start the
         * service. Returns false instead of throwing when not eligible or
         * when Android refuses a background foreground-service start, so
         * callers can tell the user sharing could not start.
         */
        fun start(context: Context, accountId: Long): Boolean {
            val snapshot = SharingStore(context).snapshot()
            if (!snapshot.locationEnabled || snapshot.accountId != accountId) {
                android.util.Log.w(
                    LOG_TAG,
                    "location_start_skipped consent_not_recorded"
                )
                return false
            }
            if (!SharingPermissions.hasForegroundLocation(context)) {
                android.util.Log.w(LOG_TAG, "location_start_skipped no_permission")
                return false
            }
            val intent = Intent(context, LocationSharingService::class.java)
                .putExtra(EXTRA_ACCOUNT_ID, accountId)
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrElse { failure ->
                // ForegroundServiceStartNotAllowedException and friends:
                // sharing stays off, the app must not crash.
                android.util.Log.w(
                    LOG_TAG,
                    "location_start_refused type=${failure.javaClass.simpleName}"
                )
                false
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, LocationSharingService::class.java))
            }
        }
    }
}
