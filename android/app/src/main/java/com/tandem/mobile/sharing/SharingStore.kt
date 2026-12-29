package com.tandem.mobile.sharing

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.os.PowerManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import androidx.core.content.ContextCompat
import com.tandem.mobile.data.LocationPointRequest

/**
 * Device-local record of the sharing choices, bound to one account.
 *
 * <p>The server consent is authoritative; this store mirrors it so the
 * foreground service and the upload worker can decide after a reboot or
 * process death without a network round trip. Everything is cleared on
 * sign-out, on account change, and when the server answers 401/403, so
 * sharing can never silently continue for a different person on this phone.
 */
class SharingStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    data class Snapshot(
        val accountId: Long?,
        val locationEnabled: Boolean,
        val screenTimeEnabled: Boolean
    )

    fun snapshot(): Snapshot = Snapshot(
        accountId = prefs.getLong(KEY_ACCOUNT_ID, -1L).takeIf { it > 0L },
        locationEnabled = prefs.getBoolean(KEY_LOCATION, false),
        screenTimeEnabled = prefs.getBoolean(KEY_SCREEN_TIME, false)
    )

    /** Records the signed-in account and its server consent. */
    fun bind(accountId: Long, locationEnabled: Boolean, screenTimeEnabled: Boolean) {
        val previous = snapshot().accountId
        val editor = prefs.edit()
        if (previous != null && previous != accountId) editor.clear()
        editor.putLong(KEY_ACCOUNT_ID, accountId)
            .putBoolean(KEY_LOCATION, locationEnabled)
            .putBoolean(KEY_SCREEN_TIME, screenTimeEnabled)
            .apply()
    }

    fun setConsent(locationEnabled: Boolean, screenTimeEnabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_LOCATION, locationEnabled)
            .putBoolean(KEY_SCREEN_TIME, screenTimeEnabled)
            .apply()
    }

    fun setLocationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCATION, enabled).apply()
    }

    fun clear() {
        // Only the live consent mirror is cleared. The per-account
        // onboarding record lives in its own preferences file so signing
        // out and back in on this phone does not re-run onboarding, while
        // a different account on the same phone still gets its own.
        prefs.edit().clear().apply()
    }

    fun onboardingDone(accountId: Long): Boolean =
        onboardingPrefs().getBoolean(onboardingKey(accountId), false)

    fun markOnboardingDone(accountId: Long) {
        onboardingPrefs().edit().putBoolean(onboardingKey(accountId), true).apply()
    }

    private fun onboardingPrefs() = appContext
        .getSharedPreferences(ONBOARDING_PREFS_NAME, Context.MODE_PRIVATE)

    private fun onboardingKey(accountId: Long) = "done_v1_account_$accountId"

    /** Latest point that could not be uploaded yet (offline queue of one). */
    fun savePendingPoint(point: LocationPointRequest) {
        prefs.edit()
            .putString(KEY_PENDING_LAT, point.latitude.toString())
            .putString(KEY_PENDING_LNG, point.longitude.toString())
            .putString(KEY_PENDING_ACCURACY, point.accuracyMeters?.toString())
            .putInt(KEY_PENDING_BATTERY, point.batteryPercent ?: -1)
            .putString(KEY_PENDING_RECORDED_AT, point.recordedAt)
            .apply()
    }

    fun pendingPoint(): LocationPointRequest? {
        val lat = prefs.getString(KEY_PENDING_LAT, null)?.toDoubleOrNull() ?: return null
        val lng = prefs.getString(KEY_PENDING_LNG, null)?.toDoubleOrNull() ?: return null
        val recordedAt = prefs.getString(KEY_PENDING_RECORDED_AT, null)
            ?.takeIf { it.isNotBlank() } ?: return null
        return LocationPointRequest(
            latitude = lat,
            longitude = lng,
            accuracyMeters = prefs.getString(KEY_PENDING_ACCURACY, null)?.toDoubleOrNull(),
            batteryPercent = prefs.getInt(KEY_PENDING_BATTERY, -1).takeIf { it in 0..100 },
            recordedAt = recordedAt
        )
    }

    fun clearPendingPoint() {
        prefs.edit()
            .remove(KEY_PENDING_LAT)
            .remove(KEY_PENDING_LNG)
            .remove(KEY_PENDING_ACCURACY)
            .remove(KEY_PENDING_BATTERY)
            .remove(KEY_PENDING_RECORDED_AT)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "tandem-sharing"
        const val ONBOARDING_PREFS_NAME = "tandem-onboarding"
        const val KEY_ACCOUNT_ID = "account_id"
        const val KEY_LOCATION = "location_enabled"
        const val KEY_SCREEN_TIME = "screen_time_enabled"
        const val KEY_PENDING_LAT = "pending_lat"
        const val KEY_PENDING_LNG = "pending_lng"
        const val KEY_PENDING_ACCURACY = "pending_accuracy"
        const val KEY_PENDING_BATTERY = "pending_battery"
        const val KEY_PENDING_RECORDED_AT = "pending_recorded_at"
    }
}

/** Runtime-permission checks for sharing; revocation is always respected. */
object SharingPermissions {
    fun hasForegroundLocation(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
            granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

    fun hasPreciseLocation(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasBackgroundLocation(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            granted(context, Manifest.permission.POST_NOTIFICATIONS)

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return runCatching { alarms.canScheduleExactAlarms() }.getOrDefault(false)
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 34) return true
        val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return false
        return runCatching { notifications.canUseFullScreenIntent() }.getOrDefault(false)
    }

    fun isBatteryUnrestricted(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return runCatching {
            power.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
}
