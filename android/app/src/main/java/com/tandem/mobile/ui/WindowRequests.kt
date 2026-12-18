package com.tandem.mobile.ui

import java.time.LocalDate
import java.time.YearMonth

// Used on the ViewModel's main thread. Only the latest response may update a window.
internal class WindowRequests {
    private var generation = 0L
    fun begin(): Long = ++generation
    fun isCurrent(request: Long): Boolean = request == generation
}

internal fun calendarSelectionAfterLoad(requested: LocalDate, selected: LocalDate): LocalDate =
    if (YearMonth.from(requested) == YearMonth.from(selected)) selected else requested
