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
        assertEquals(0.5f, state.progress)
        assertFalse(state.topics[1].completed)
        assertEquals("Asia/Dhaka", state.zone.id)
        val archived = studyPagePresentation(StudyPageRevisionDto(page, 4, "2026-12-18T12:00:00Z"), StudySyncState.SYNCED)
        assertTrue(archived.archived)
    }
}
