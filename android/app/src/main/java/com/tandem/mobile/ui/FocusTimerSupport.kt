package com.tandem.mobile.ui

import com.tandem.mobile.data.FocusDto
import java.time.Duration
import java.time.Instant

/** Computes timer state from persisted server timestamps; safe to recalculate after process recreation. */
internal data class FocusClock(val elapsedSeconds: Long, val remainingSeconds: Long?, val progress: Float, val due: Boolean)

internal fun focusClock(session: FocusDto, now: Instant): FocusClock {
    val stop = session.pausedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: now
    val start = runCatching { Instant.parse(session.startedAt) }.getOrElse { now }
    val elapsed = if (session.completedAt != null) session.elapsedSeconds.toLong().coerceAtLeast(0)
        else (Duration.between(start, stop).seconds - session.pausedSeconds).coerceAtLeast(0)
    if (session.type == "STOPWATCH" || session.plannedSeconds <= 0) return FocusClock(elapsed, null, 0f, false)
    val remaining = (session.plannedSeconds.toLong() - elapsed).coerceAtLeast(0)
    return FocusClock(elapsed, remaining, (elapsed.toFloat() / session.plannedSeconds).coerceIn(0f, 1f), remaining == 0L && session.pausedAt == null && session.completedAt == null)
}

internal fun validFocusDuration(type: String, seconds: Int): Boolean =
    if (type == "STOPWATCH") seconds == 0 else seconds in 60..14_400

internal fun focusTimerWorkDelayMillis(clock: FocusClock): Long? = clock.remainingSeconds?.times(1000L)

internal fun focusTimerDelaySeconds(session: FocusDto, now: Instant): Long? {
    if (session.type == "STOPWATCH" || session.plannedSeconds <= 0 || session.pausedAt != null || session.completedAt != null) return null
    return focusClock(session, now).remainingSeconds
}

internal fun formatFocusClock(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val remainder = safe % 60
    return if (hours > 0) "%02d:%02d:%02d".format(hours, minutes, remainder) else "%02d:%02d".format(minutes, remainder)
}
