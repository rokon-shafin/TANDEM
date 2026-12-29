package com.tandem.mobile.ui

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkAlertTimesTest {
    private val zone = ZoneId.of("Asia/Dhaka")

    @Test fun missingOrInvalidStartProducesNoAlarm() {
        assertNull(workAlertTimes("2026-12-29", null, null, zone))
        assertNull(workAlertTimes("2026-12-29", "invalid", "10:00", zone))
        assertNull(workAlertTimes("invalid", "09:00", null, zone))
    }

    @Test fun missingOrEarlierEndDoesNotInventAnEnd() {
        assertNull(workAlertTimes("2026-12-29", "09:00", null, zone)!!.second)
        assertNull(workAlertTimes("2026-12-29", "09:00", "08:00", zone)!!.second)
        assertEquals(3_600_000L, workAlertTimes("2026-12-29", "09:00", "10:00", zone)!!.let { it.second!! - it.first })
    }
}
