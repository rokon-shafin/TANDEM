package com.tandem.mobile.ui

import com.tandem.mobile.data.InsightTaskBucketDto
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

internal data class InsightDateRange(val key: String, val from: LocalDate, val to: LocalDate)

/** The server receives dates and applies this account timezone to its day boundaries. */
internal fun insightDateRange(key: String, now: Instant, timezone: String?, customFrom: String? = null, customTo: String? = null): InsightDateRange? {
    val zone = runCatching { ZoneId.of(timezone ?: "UTC") }.getOrDefault(ZoneId.of("UTC"))
    val today = LocalDateTime.ofInstant(now, zone).toLocalDate()
    return when (key.lowercase(Locale.ROOT)) {
        "today" -> InsightDateRange("today", today, today)
        "last30" -> InsightDateRange("last30", today.minusDays(29), today)
        "custom" -> {
            val from = runCatching { LocalDate.parse(customFrom) }.getOrNull()
            val to = runCatching { LocalDate.parse(customTo) }.getOrNull()
            if (from == null || to == null || to.isBefore(from) || to.isAfter(today) || from.isBefore(to.minusDays(365))) null
            else InsightDateRange("custom", from, to)
        }
        else -> InsightDateRange("last7", today.minusDays(6), today)
    }
}

internal fun chartBarFraction(value: Long, maximum: Long): Float =
    if (maximum <= 0L) 0f else (value.toDouble() / maximum.toDouble()).toFloat().coerceIn(0f, 1f)

internal fun insightTrendLabel(bucket: InsightTaskBucketDto, dateCount: Int): String {
    val date = runCatching { LocalDate.parse(bucket.start) }.getOrNull() ?: return ""
    val pattern = if (dateCount <= 7) "EEE" else "MMM d"
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

internal fun insightLabelStride(pointCount: Int): Int = ceil(pointCount.coerceAtLeast(1) / 6.0).toInt().coerceAtLeast(1)
