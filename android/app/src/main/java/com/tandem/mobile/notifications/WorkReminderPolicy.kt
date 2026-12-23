package com.tandem.mobile.notifications

/**
 * Pure time maths for user-set work alerts: before the work, at the time of the
 * work, and after finishing the work.
 *
 * <p>Kept free of Android types so the rules can be unit-tested directly, in the
 * same style as [shouldPlayFocusAlarm]. All instants are epoch milliseconds; the
 * caller converts the user's local date/time using the account timezone.
 */
enum class WorkReminderPhase { BEFORE, AT_START, AFTER }

data class WorkReminderSettings(
    val beforeEnabled: Boolean = true,
    val beforeMinutes: Int = 15,
    val atStartEnabled: Boolean = true,
    val afterEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    /** Global Settings toggle: play through the alarm stream so it rings on silent. */
    val ringEvenOnSilent: Boolean = true
) {
    /** Clamps the before-offset into the range the UI offers (custom values included). */
    fun normalised(): WorkReminderSettings = copy(beforeMinutes = beforeMinutes.coerceIn(1, 24 * 60))
}

data class WorkReminderTrigger(val phase: WorkReminderPhase, val triggerAtMillis: Long)

/**
 * The alert instants for one piece of work.
 *
 * <p>Rules: a phase only produces a trigger when the user enabled it; triggers at
 * or before [nowMillis] are dropped so saving an item that already started never
 * fires a burst of stale alerts; the after-finishing alert needs a real end time
 * after the start, otherwise it is omitted rather than guessed.
 */
internal fun workReminderTriggers(
    startMillis: Long,
    endMillis: Long?,
    settings: WorkReminderSettings,
    nowMillis: Long
): List<WorkReminderTrigger> {
    val normalised = settings.normalised()
    val triggers = mutableListOf<WorkReminderTrigger>()
    if (normalised.beforeEnabled) {
        triggers += WorkReminderTrigger(
            WorkReminderPhase.BEFORE,
            startMillis - normalised.beforeMinutes * 60_000L
        )
    }
    if (normalised.atStartEnabled) {
        triggers += WorkReminderTrigger(WorkReminderPhase.AT_START, startMillis)
    }
    if (normalised.afterEnabled && endMillis != null && endMillis > startMillis) {
        triggers += WorkReminderTrigger(WorkReminderPhase.AFTER, endMillis)
    }
    return triggers.filter { it.triggerAtMillis > nowMillis }
        .sortedBy { it.triggerAtMillis }
}

/**
 * Stable, per-item-per-phase request codes.
 *
 * <p>PendingIntents are matched by request code plus intent identity, so reusing
 * one code for every reminder (a common cause of alerts overwriting each other)
 * must be avoided: the code mixes the item key with the phase.
 */
internal fun workReminderRequestCode(itemKey: String, phase: WorkReminderPhase): Int {
    var hash = itemKey.hashCode()
    hash = hash * 31 + phase.ordinal
    // Keep clear of the small hand-written codes used elsewhere in the app.
    return 700_000 + (hash and 0x3FFFFF)
}

/** Notification ids follow the same uniqueness rule as request codes. */
internal fun workReminderNotificationId(itemKey: String, phase: WorkReminderPhase): Int =
    workReminderRequestCode(itemKey, phase)

/**
 * Minutes to defer an alert that lands inside quiet hours, or 0 when it may fire.
 *
 * <p>Quiet hours may wrap past midnight (22:00-07:00). A null or empty window
 * (start == end) means quiet hours are off. Deferring to the end of the window
 * keeps the alert instead of dropping it silently.
 */
internal fun quietHoursDelayMinutes(
    triggerMinuteOfDay: Int,
    quietStartMinute: Int?,
    quietEndMinute: Int?
): Int {
    if (quietStartMinute == null || quietEndMinute == null) return 0
    val start = quietStartMinute.mod(24 * 60)
    val end = quietEndMinute.mod(24 * 60)
    if (start == end) return 0
    val minute = triggerMinuteOfDay.mod(24 * 60)
    val inside = if (start < end) minute in start until end else minute >= start || minute < end
    if (!inside) return 0
    return if (minute < end) end - minute else (24 * 60 - minute) + end
}

/** Human message for one phase; the notification always carries the real title. */
internal fun workReminderMessage(phase: WorkReminderPhase, title: String, beforeMinutes: Int): Pair<String, String> =
    when (phase) {
        WorkReminderPhase.BEFORE -> "Starting in $beforeMinutes min" to title
        WorkReminderPhase.AT_START -> "Starting now" to title
        WorkReminderPhase.AFTER -> "Finished?" to "$title — mark it complete in TANDEM."
    }

/** User-set alarm ring duration: at least 10 seconds, chosen in Settings. */
val ALARM_DURATION_OPTIONS_SECONDS = listOf(10, 15, 30, 60)
const val DEFAULT_ALARM_DURATION_SECONDS = 15
internal fun normalisedAlarmDurationSeconds(value: Int): Int =
    if (value in ALARM_DURATION_OPTIONS_SECONDS) value else DEFAULT_ALARM_DURATION_SECONDS
