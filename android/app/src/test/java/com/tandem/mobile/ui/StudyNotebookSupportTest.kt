package com.tandem.mobile.ui

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.tandem.mobile.data.StudyPlannerCardDto
import com.tandem.mobile.data.StudyTransitionRequest
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import com.tandem.mobile.data.StudyNotebookDto
import com.tandem.mobile.data.StudyCompletionDto
import com.tandem.mobile.data.StudyPageDto
import com.tandem.mobile.data.StudyPageRevisionDto
import com.tandem.mobile.data.StudyTopicDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyNotebookSupportTest {
    @Test fun historyUsesPageTimeZoneAndHandlesInvalidTimestamps() {
        val zone = ZoneId.of("Asia/Dhaka")
        assertEquals("Completed · Dec 18, 2026 6:00 PM",
            studyHistoryLabel("COMPLETE", "2026-12-18T12:00:00Z", zone, Locale.US))
        assertEquals("Reopened", studyHistoryLabel("REOPEN", "invalid", zone, Locale.US))
        assertEquals("Updated", studyHistoryLabel("UNKNOWN", "invalid", zone, Locale.US))
    }

    @Test fun notebookPayloadRetainsArchiveDate() {
        val gson = Gson()
        val notebook = gson.fromJson("""{"id":"n","title":"Biology","archivedAt":"2026-12-18T12:00:00Z"}""",
            StudyNotebookDto::class.java)
        assertEquals("2026-12-18T12:00:00Z", notebook.archivedAt)
        assertEquals(null, gson.fromJson("""{"id":"n","title":"Biology"}""", StudyNotebookDto::class.java).archivedAt)
    }

    @Test fun moveTargetsSkipArchivedTopicsButKeepFullListPositions() {
        val topics = listOf(
            StudyTopicDto("a", "First", null, false, emptyList()),
            StudyTopicDto("old", "Archived", null, true, emptyList()),
            StudyTopicDto("b", "Second", null, false, emptyList())
        ).map { StudyTopicPresentation(it, false) }
        val targets = studyTopicMoveTargets(topics)
        assertEquals(StudyTopicMoveTargets(null, 2), targets["a"])
        assertEquals(StudyTopicMoveTargets(0, null), targets["b"])
        assertFalse(targets.containsKey("old"))
    }

    @Test fun plannerPayloadAndTransitionUseExpectedFields() {
        val json = """{"notebookTitle":"Biology","summary":{"pageId":"p","notebookId":"n","date":"2026-12-18","completed":1,"total":2},"topics":[{"id":"t","title":"Cells","completed":true}]}"""
        val gson = Gson()
        val card = gson.fromJson(json, StudyPlannerCardDto::class.java)
        val date = LocalDate.of(2026, 12, 18)
        val visible = studyPlannerCardsForDate(listOf(card), date)
        assertEquals(1, visible.size)
        assertEquals(1L, visible[0].remaining)
        assertEquals(0.5f, visible[0].progress)
        assertTrue(studyPlannerCardsForDate(listOf(card), date.plusDays(1)).isEmpty())
        val request = JsonParser.parseString(gson.toJson(StudyTransitionRequest(3, "op", "COMPLETE"))).asJsonObject
        assertEquals(3L, request.get("revision").asLong)
        assertEquals("op", request.get("operationId").asString)
        assertEquals("COMPLETE", request.get("action").asString)
    }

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

    @Test fun invalidHistoryAndDuplicateTopicsBecomeAnError() {
        val event = StudyCompletionDto("op", "REOPEN", "2026-12-18T12:00:00Z")
        val topic = StudyTopicDto("t", "Read", null, false, listOf(event))
        val page = StudyPageDto("p", "n", "2026-12-18", "Asia/Dhaka", listOf(topic))
        assertTrue(studyPageLoadState(StudyPageRevisionDto(page, 1), false, null,
            StudySyncState.SYNCED) is StudyPageLoadState.Failure)
        val duplicate = page.copy(topics = listOf(topic.copy(history = emptyList()), topic.copy(history = emptyList())))
        assertTrue(studyPageLoadState(StudyPageRevisionDto(duplicate, 1), false, null,
            StudySyncState.SYNCED) is StudyPageLoadState.Failure)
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
