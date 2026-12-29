package com.tandem.mobile.data

import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OfflineFallbackTest {
    private fun planner(id: Long, date: String) = PlannerDto(
        id = id, ownerId = 1, ownerName = "A", title = "Block $id", description = null,
        date = date, start = "09:00", end = "10:00", allDay = false, category = "Study",
        priority = "MEDIUM", status = "PLANNED", conflict = false, taskId = null,
        goalId = null, recurrence = "NONE",
    )

    @Test fun networkFailureServesCache() = runBlocking {
        val result = offlineFallback(remote = { throw IOException("offline") }, cached = { listOf("cached") })
        assertEquals(listOf("cached"), result)
    }

    @Test fun cachedLambdaMayCallSuspendFunctions() = runBlocking {
        // Regression: WorkspaceRepository reads the Room cache (a suspend
        // function) inside the cached lambda; it must be a suspend lambda.
        suspend fun readCache(): List<String> { delay(1); return listOf("cached") }
        val result = offlineFallback(remote = { throw IOException("offline") }, cached = { readCache() })
        assertEquals(listOf("cached"), result)
    }

    @Test fun sessionExpiryIsNeverHiddenByCache() {
        assertThrows(InvalidSessionException::class.java) {
            runBlocking { offlineFallback(remote = { throw InvalidSessionException() }, cached = { listOf("cached") }) }
        }
    }

    @Test fun serverErrorIsNeverHiddenByCache() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { offlineFallback(remote = { throw IllegalStateException("HTTP 500") }, cached = { listOf("cached") }) }
        }
    }

    @Test fun plannerCacheIsFilteredToRequestedDateAndRange() {
        val rows = listOf(
            planner(1, "2026-12-29"), planner(1, "2026-12-29"),
            planner(2, "2026-12-30"), planner(3, "2027-01-05"),
        )
        assertEquals(listOf(1L), plannerForDate(rows, "2026-12-29").map { it.id })
        assertEquals(listOf(1L, 2L), plannerForRange(rows, "2026-12-29", "2026-12-31").map { it.id })
    }
}
