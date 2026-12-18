package com.tandem.mobile.ui

import com.tandem.mobile.data.InsightTaskBucketDto
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class InsightsSupportTest {
    @Test fun todayAndPresetRangesUseAccountTimezone() {
        val now = Instant.parse("2026-01-01T18:30:00Z") // 00:30 the next day in Dhaka.
        assertEquals("2026-01-02", insightDateRange("today", now, "Asia/Dhaka")?.from.toString())
        val seven = insightDateRange("last7", now, "Asia/Dhaka")!!
        assertEquals("2025-12-27", seven.from.toString())
        assertEquals("2026-01-02", seven.to.toString())
        val thirty = insightDateRange("last30", now, "Asia/Dhaka")!!
        assertEquals("2025-12-04", thirty.from.toString())
        assertEquals("2026-01-02", thirty.to.toString())
    }

    @Test fun customRangesRequireOrderedDatesWithinTheAccountDayAnd366DayLimit() {
        val now = Instant.parse("2026-06-15T12:00:00Z")
        assertNotNull(insightDateRange("custom", now, "Asia/Dhaka", "2025-06-16", "2026-06-15"))
        assertNull(insightDateRange("custom", now, "Asia/Dhaka", "2025-06-14", "2026-06-15"))
        assertNull(insightDateRange("custom", now, "Asia/Dhaka", "2026-06-16", "2026-06-15"))
        assertNull(insightDateRange("custom", now, "Asia/Dhaka", "2026-06-01", "2026-06-16"))
        assertNull(insightDateRange("custom", now, "Asia/Dhaka", "bad-date", "2026-06-15"))
    }

    @Test fun chartFormattingHandlesZeroValuesAndKeepsLabelsReadable() {
        assertEquals(0f, chartBarFraction(0, 0), .001f)
        assertEquals(.5f, chartBarFraction(5, 10), .001f)
        assertEquals(1f, chartBarFraction(20, 10), .001f)
        assertEquals(1, insightLabelStride(6))
        assertEquals(5, insightLabelStride(30))
        val bucket = InsightTaskBucketDto("2026-06-15", "2026-06-15", 3, 2)
        assertEquals("Jun 15", insightTrendLabel(bucket, 30))
        assertEquals("Mon", insightTrendLabel(bucket, 7))
    }
}
