package com.tandem.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineTaskPageTest {
    private fun task(id: Long, status: String = "PENDING", deadline: String? = null) = TaskDto(
        id, 1, "Member", "Task $id", null, "Work", "HIGH", status, deadline, null, 0, "", ""
    )

    @Test fun filtersBeforePagingAndDeduplicates() {
        val rows = listOf(task(3, "COMPLETED"), task(2, deadline = "2026-12-30"),
            task(1, deadline = "2026-12-29"), task(1, deadline = "2026-12-29"), task(4))
        val page = offlineTaskPage(rows, "work", "PENDING", 1, 2)
        assertEquals(listOf(4L), page.items.map { it.id })
        assertEquals(3L, page.totalElements)
        assertEquals(2, page.totalPages)
    }

    @Test fun emptyAndOutOfRangePages() {
        assertEquals(emptyList<TaskDto>(), offlineTaskPage(listOf(task(1)), "missing", null, 0).items)
        assertEquals(emptyList<TaskDto>(), offlineTaskPage(listOf(task(1)), "", null, Int.MAX_VALUE).items)
    }
}
