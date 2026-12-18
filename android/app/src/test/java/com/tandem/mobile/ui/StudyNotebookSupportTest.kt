package com.tandem.mobile.ui

import com.tandem.mobile.data.StudyCompletionDto
import com.tandem.mobile.data.StudyPageDto
import com.tandem.mobile.data.StudyPageRevisionDto
import com.tandem.mobile.data.StudyTopicDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyNotebookSupportTest {
    @Test fun loadStatesPreserveContentAndHandleMalformedDates() {
        val page = StudyPageDto("p", "n", "2026-12-18", "Asia/Dhaka", emptyList())
        val revision = StudyPageRevisionDto(page, 0)
        assertEquals(StudyPageLoadState.Loading, studyPageLoadState(null, true, null, StudySyncState.SYNCED))
        assertEquals(StudyPageLoadState.Empty, studyPageLoadState(null, false, null, StudySyncState.SYNCED))
        assertTrue(studyPageLoadState(null, false, "Failed", StudySyncState.SYNCED) is StudyPageLoadState.Failure)
        val ready = studyPageLoadState(revision, false, "Refresh failed", StudySyncState.PENDING)
        assertTrue(ready is StudyPageLoadState.Ready && ready.notice == "Refresh failed")
        val invalid = revision.copy(page = page.copy(date = "invalid"))
        assertTrue(studyPageLoadState(invalid, false, null, StudySyncState.SYNCED) is StudyPageLoadState.Failure)
    }

    @Test fun progressUsesLatestEventAndExcludesArchivedTopics() {
        val complete = StudyCompletionDto("op1", "COMPLETE", "2026-12-18T12:00:00Z")
        val reopen = StudyCompletionDto("op2", "REOPEN", "2026-12-18T12:01:00Z")
        val topics = listOf(
            StudyTopicDto("1", "Read", null, false, listOf(complete)),
            StudyTopicDto("2", "Review", null, false, listOf(complete, reopen)),
            StudyTopicDto("3", "Old", null, true, listOf(complete))
        )
        val page = StudyPageDto("p", "n", "2026-12-18", "Asia/Dhaka", topics)
        val state = studyPagePresentation(StudyPageRevisionDto(page, 4), StudySyncState.PENDING)
        assertEquals(2, state.total)
        assertEquals(1, state.completed)
        assertEquals(1, state.remaining)
        assertEquals(0.5f, state.progress)
        assertFalse(state.topics[1].completed)
        assertEquals("Asia/Dhaka", state.zone.id)
        val archived = studyPagePresentation(StudyPageRevisionDto(page, 4, "2026-12-18T12:00:00Z"), StudySyncState.SYNCED)
        assertTrue(archived.archived)
    }
}
