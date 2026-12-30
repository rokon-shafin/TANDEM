package com.tandem.mobile.notifications

import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Last server-reminder poll outcome, surfaced in Settings.
 *
 * The poll worker used to treat HTTP 403 (Notifications module not granted
 * to the member) as silent success, so reminders simply never arrived with
 * no explanation anywhere. Every outcome is now recorded account-bound and
 * shown with a fix action; a 403 is not retried aggressively because only
 * the Master Admin granting the module (or a later periodic poll after
 * that) can fix it.
 */
internal enum class PollOutcome { OK, FORBIDDEN, UNAUTHORIZED, NETWORK, ERROR, PERMISSION_OFF }

internal data class PollHealth(
    val accountId: Long,
    val atMillis: Long,
    val outcome: PollOutcome,
    val httpCode: Int = 0
)

internal fun pollOutcomeForHttp(code: Int): PollOutcome = when (code) {
    in 200..299 -> PollOutcome.OK
    401 -> PollOutcome.UNAUTHORIZED
    403 -> PollOutcome.FORBIDDEN
    else -> PollOutcome.ERROR
}

/** Settings copy for the poll row; null when there is nothing to warn about. */
internal fun pollHealthMessage(health: PollHealth?, accountId: Long): String? {
    if (health == null || health.accountId != accountId) return null
    return when (health.outcome) {
        PollOutcome.OK -> null
        PollOutcome.FORBIDDEN ->
            "Server reminders are blocked (403): the Notifications module is " +
                "not enabled for your account. Ask the Master Admin to enable " +
                "it, then tap Retry check."
        PollOutcome.UNAUTHORIZED ->
            "Server reminder check was rejected (401): sign in again if " +
                "reminders do not resume."
        PollOutcome.NETWORK ->
            "Last server reminder check could not reach TANDEM; it will retry."
        PollOutcome.PERMISSION_OFF ->
            "Server reminders cannot be shown while notifications are off " +
                "for TANDEM on this phone."
        PollOutcome.ERROR ->
            "Last server reminder check failed" +
                (if (health.httpCode > 0) " (HTTP ${health.httpCode})" else "") +
                "; it will retry."
    }
}

/** Human label for a notification channel importance value. */
internal fun channelImportanceLabel(importance: Int?): String = when (importance) {
    null -> "not created yet"
    NotificationManager.IMPORTANCE_NONE -> "off"
    NotificationManager.IMPORTANCE_MIN -> "minimum (silent, no shade alert)"
    NotificationManager.IMPORTANCE_LOW -> "low (silent)"
    NotificationManager.IMPORTANCE_DEFAULT -> "default"
    NotificationManager.IMPORTANCE_HIGH -> "high"
    NotificationManager.IMPORTANCE_MAX -> "maximum"
    else -> "level $importance"
}

/** A channel is healthy when uncreated (first alert creates it) or loud enough. */
internal fun channelHealthy(importance: Int?, minimumExpected: Int): Boolean =
    importance == null || importance >= minimumExpected

internal data class ChannelHealth(
    val label: String,
    val channelId: String,
    val importance: Int?,
    val minimumExpected: Int
) {
    val healthy: Boolean get() = channelHealthy(importance, minimumExpected)
}

internal fun notificationChannelHealth(context: Context): List<ChannelHealth> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
    val manager = context.getSystemService(NotificationManager::class.java)
        ?: return emptyList()
    val defaults = WorkReminderScheduler.readDefaults(context)
    val workChannelId =
        "tandem_work_alerts_v2_${defaults.soundChoice.name.lowercase()}_ring"
    return listOf(
        ChannelHealth(
            label = "Reminder channel",
            channelId = NotificationSoundStore.channelId(context),
            importance = manager.getNotificationChannel(
                NotificationSoundStore.channelId(context)
            )?.importance,
            minimumExpected = NotificationManager.IMPORTANCE_DEFAULT
        ),
        ChannelHealth(
            label = "Work alert channel",
            channelId = workChannelId,
            importance = manager.getNotificationChannel(workChannelId)?.importance,
            minimumExpected = NotificationManager.IMPORTANCE_HIGH
        )
    )
}

internal object NotificationHealthStore {
    private const val PREFS = "tandem_notification_health"
    private const val KEY_ACCOUNT = "poll_account"
    private const val KEY_AT = "poll_at"
    private const val KEY_OUTCOME = "poll_outcome"
    private const val KEY_HTTP = "poll_http"

    fun record(context: Context, health: PollHealth) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ACCOUNT, health.accountId)
            .putLong(KEY_AT, health.atMillis)
            .putString(KEY_OUTCOME, health.outcome.name)
            .putInt(KEY_HTTP, health.httpCode)
            .apply()
    }

    fun read(context: Context): PollHealth? {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val outcome = prefs.getString(KEY_OUTCOME, null)?.let {
            runCatching { PollOutcome.valueOf(it) }.getOrNull()
        } ?: return null
        return PollHealth(
            accountId = prefs.getLong(KEY_ACCOUNT, 0L),
            atMillis = prefs.getLong(KEY_AT, 0L),
            outcome = outcome,
            httpCode = prefs.getInt(KEY_HTTP, 0)
        )
    }
}
