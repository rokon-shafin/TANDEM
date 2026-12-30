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
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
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
 * pausing in the app, signing out, or a 401/403 from the server all stop
 * it. The ongoing notification is always visible while sharing — there is
 * no hidden mode — but it deliberately carries no stop control of its own,
 * so an accidental tap or swipe in the notification shade cannot end
 * sharing. Tapping it opens the Location screen, where pause/stop lives.
 */
class LocationSharingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var store: SharingStore
    private var locationManager: LocationManager? = null
    private var fusedClient: FusedLocationProviderClient? = null
    private var updatesRequested = false
    private var fusedActive = false
    private var lastUploaded: UploadedPoint? = null
    private var uploadInFlight = false
    private var accountId: Long? = null
    private var lastFixAtMillis: Long = 0L
    private var managerFallbackStarted: Boolean = false

    private val retryPending = object : Runnable {
        override fun run() {
            // Fused can stay silent when Play services location settings are
            // off without failing the request. If no fix arrives, add the
            // platform providers instead of sharing nothing forever.
            if (fusedActive && !managerFallbackStarted &&
                System.currentTimeMillis() - lastFixAtMillis > RETRY_MILLIS
            ) {
                managerFallbackStarted = true
                android.util.Log.w(LOG_TAG, "location_fused_no_fix_manager_fallback")
                startLocationManagerUpdates()
            }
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

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { onFix(it) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        store = SharingStore(this)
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
     * Live fixes from the Fused Location Provider when Play services is
     * available (steadier indoors and kinder to battery than raw GPS),
     * falling back to Android [LocationManager] providers when it is not.
     * Either way the cadence and upload gate are unchanged: a fix every
     * [INTERVAL_MILLIS], upload after moving >=15 m and >=10 s, else a
     * 60 s heartbeat, all enforced in [onFix]/[shouldUploadLocation].
     * Consent, permission and the visible notification are untouched.
     */
    private fun startLocationUpdates() {
        if (updatesRequested) return
        updatesRequested = true
        if (!startFusedUpdates()) {
            startLocationManagerUpdates()
        }
    }

    private fun startFusedUpdates(): Boolean {
        val client = runCatching { LocationServices.getFusedLocationProviderClient(this) }
            .getOrNull() ?: return false
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVAL_MILLIS)
            .setMinUpdateIntervalMillis(MIN_INTERVAL_MILLIS)
            .setMinUpdateDistanceMeters(MIN_DISTANCE_METERS)
            .setWaitForAccurateLocation(false)
            .build()
        return try {
            client.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
                .addOnFailureListener {
                    // Play services unavailable or refusing: fall back once.
                    if (fusedActive) {
                        fusedActive = false
                        fusedClient = null
                        android.util.Log.w(LOG_TAG, "location_fused_unavailable_fallback")
                        startLocationManagerUpdates()
                    }
                }
            fusedClient = client
            fusedActive = true
            // Seed with the freshest last-known fix so the first upload
            // does not wait for a cold lock; stale fixes are gated by
            // shouldUploadLocation like any other fix.
            runCatching { client.lastLocation }
                .getOrNull()
                ?.addOnSuccessListener { location ->
                    if (location != null &&
                        System.currentTimeMillis() - location.time < LAST_KNOWN_MAX_AGE_MILLIS
                    ) {
                        onFix(location)
                    }
                }
            true
        } catch (denied: SecurityException) {
            stopSelf()
            true
        } catch (failure: Exception) {
            android.util.Log.w(
                LOG_TAG,
                "location_fused_start_failed type=${failure.javaClass.simpleName}"
            )
            false
        }
    }

    private fun startLocationManagerUpdates() {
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
            mainHandler.postDelayed({ startLocationManagerUpdates() }, RETRY_MILLIS)
        }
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
        fusedActive = false
        managerFallbackStarted = false
        runCatching { fusedClient?.removeLocationUpdates(fusedCallback) }
        fusedClient = null
        runCatching { locationManager?.removeUpdates(locationListener) }
    }

    private fun onFix(location: Location) {
        lastFixAtMillis = System.currentTimeMillis()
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
                val errorBody = runCatching {
                    failure.response()?.errorBody()?.string().orEmpty()
                }.getOrDefault("")
                android.util.Log.w(
                    LOG_TAG,
                    "location_upload_http code=${failure.code()}"
                )
                if (failure.code() == 401 ||
                    (failure.code() == 403 && errorBody.contains("sharing is off", true))
                ) {
                    // Session gone or consent switched off server-side:
                    // stop and forget the local opt-in so nothing restarts it.
                    // A module-access 403 must NOT wipe consent: the point
                    // stays queued and retries once access is restored.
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
        // No action buttons and no swipe-to-stop handler on purpose: the
        // only tap target opens the Location screen (EXTRA_OPEN_LOCATION),
        // where the member pauses sharing deliberately in the app.
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Sharing location")
            .setContentText("Tap to pause or manage.")
            .setContentIntent(open)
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
        private const val EXTRA_ACCOUNT_ID = "account_id"
        private const val INTERVAL_MILLIS = 15_000L
        private const val MIN_INTERVAL_MILLIS = 5_000L
        private const val LAST_KNOWN_MAX_AGE_MILLIS = 120_000L
        private const val MIN_DISTANCE_METERS = 0f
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
