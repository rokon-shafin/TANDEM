package com.tandem.mobile.ui

import com.tandem.mobile.data.CalendarDayDto
import com.tandem.mobile.data.CalendarDaySummary
import com.tandem.mobile.data.CalendarEntryDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarEntriesTest {
    @Test fun overlappingMineAndSharedSidesRenderEachEntryOnce() {
        val plan = CalendarEntryDto("ACTIVITY", 7L, "Study", "Rokon", "09:00", "10:00")
        val task = CalendarEntryDto("TASK", 3L, "Assignment", "Rokon", "19:30", null)
        val sharedTask = CalendarEntryDto("TASK", 4L, "Partner task", "Partner", "12:00", null)
        val day = CalendarDayDto(
            date = "2026-12-25",
            mine = CalendarDaySummary(tasks = listOf(task), activities = listOf(plan)),
            // Simulates the old backend bug: shared repeated the viewer's own entries.
            shared = CalendarDaySummary(tasks = listOf(task, sharedTask), activities = listOf(plan))
        )
        val entries = calendarEntries(day)
        assertEquals(3, entries.size)
        assertEquals(1, entries.count { it.kind == "Activity" && it.id == 7L })
        assertEquals(1, entries.count { it.kind == "Task" && it.id == 3L })
    }

    private fun entry(
        kind: String, id: Long, ownerId: Long?, ownerName: String?, mine: Boolean = false
    ) = CalendarDisplayEntry(kind, id, "Item $id", "09:00", null, ownerName, ownerId, mine)

    @Test fun oneDotPerMemberHoweverManyItemsTheyHave() {
        val entries = listOf(
            entry("Class", 1, 10, "Rokon", mine = true),
            entry("Task", 2, 10, "Rokon", mine = true),
            entry("Goal", 3, 10, "Rokon", mine = true),
            entry("Activity", 4, 11, "Partner"),
            entry("Task", 5, 11, "Partner")
        )
        val members = calendarMembersOf(entries, viewerId = 10)
        assertEquals(2, members.size)
        assertEquals(listOf(10L, 11L), members.map { it.ownerId })
        assertTrue(members.first().isViewer)
    }

    @Test fun sameDisplayNameDifferentOwnerIdsAreDifferentMembers() {
        val entries = listOf(
            entry("Task", 1, 20, "Alex"),
            entry("Class", 2, 21, "Alex")
        )
        assertEquals(2, calendarMembersOf(entries, viewerId = 10).size)
    }

    @Test fun dotsCapAtFourWithMemberOverflow() {
        val entries = (1L..7L).map { entry("Task", it, 100 + it, "Member $it") }
        val members = calendarMembersOf(entries, viewerId = 10)
        assertEquals(7, members.size)
        assertEquals(4, members.take(CALENDAR_MEMBER_DOT_CAP).size)
        assertEquals(3, calendarDotOverflow(members.size))
        assertEquals(0, calendarDotOverflow(4))
        assertEquals(0, calendarDotOverflow(1))
        assertEquals(0, calendarDotOverflow(0))
    }

    @Test fun memberColourIsStableAndViewerIsFirst() {
        val viewer = calendarMemberOf(entry("Task", 1, 10, "Rokon", mine = true), viewerId = 10)
        val partner = calendarMemberOf(entry("Task", 2, 11, "Partner"), viewerId = 10)
        val third = calendarMemberOf(entry("Task", 3, 12, "Third"), viewerId = 10)
        assertEquals(0, calendarMemberColorIndex(viewer))
        // Same member, seen on another day / in another order: same slot.
        val partnerAgain = calendarMembersOf(
            listOf(entry("Goal", 9, 12, "Third"), entry("Class", 8, 11, "Partner")),
            viewerId = 10
        ).first { it.ownerId == 11L }
        assertEquals(calendarMemberColorIndex(partner), calendarMemberColorIndex(partnerAgain))
        // Distinct members in a small workspace get distinct slots.
        assertEquals(
            3,
            listOf(viewer, partner, third).map { calendarMemberColorIndex(it) }.distinct().size
        )
    }

    @Test fun selectedDayGroupsByMemberViewerFirstKeepingEveryEntryOnce() {
        val entries = listOf(
            entry("Task", 1, 11, "Partner"),
            entry("Class", 2, 10, "Rokon", mine = true),
            entry("Goal", 3, 11, "Partner"),
            entry("Activity", 4, 10, "Rokon", mine = true)
        )
        val groups = groupCalendarEntriesByMember(entries, viewerId = 10)
        assertEquals(listOf(10L, 11L), groups.map { it.first.ownerId })
        assertEquals(listOf(2, 2), groups.map { it.second.size })
        assertEquals(entries.map { it.id }.sorted(), groups.flatMap { it.second }.map { it.id }.sorted())
    }

    @Test fun olderPayloadWithoutOwnerIdStillSeparatesViewerFromShared() {
        val day = CalendarDayDto(
            date = "2026-12-30",
            mine = CalendarDaySummary(
                tasks = listOf(CalendarEntryDto("TASK", 1L, "Mine", "Rokon", "09:00", null))
            ),
            shared = CalendarDaySummary(
                tasks = listOf(CalendarEntryDto("TASK", 2L, "Theirs", "Partner", "10:00", null))
            )
        )
        val members = calendarMembersOf(calendarEntries(day), viewerId = 10)
        assertEquals(2, members.size)
        assertTrue(members.first().isViewer)
        assertEquals("Partner", members.last().name)
    }
}
