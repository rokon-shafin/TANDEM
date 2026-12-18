package com.tandem.study;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tandem.study.persistence.StudyNotebookService;
import com.tandem.study.transport.StudyPayloads;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StudyPayloadTest {
    @Test
    void pagePayloadUsesStableDateZoneAndHistoryStrings() throws Exception {
        var topic = new StudyTopic(UUID.randomUUID(), "Read", null, false, List.of())
                .transition(new StudyTopic.CompletionEvent(UUID.randomUUID(), StudyTopic.Action.COMPLETE, Instant.EPOCH));
        var page = new StudyPage(UUID.randomUUID(), UUID.randomUUID(), LocalDate.of(2026, 12, 18),
                ZoneId.of("Asia/Dhaka"), List.of(topic));
        var view = new StudyNotebookService.PageView(new StudyPageRevision(page, 4), null);
        var json = new ObjectMapper().valueToTree(StudyPayloads.page(view));
        assertEquals(4, json.get("version").asLong());
        assertEquals("2026-12-18", json.at("/page/date").asText());
        assertEquals("Asia/Dhaka", json.at("/page/zone").asText());
        assertEquals("COMPLETE", json.at("/page/topics/0/history/0/action").asText());
        assertEquals("1970-01-01T00:00:00Z", json.at("/page/topics/0/history/0/at").asText());
        var card = StudyPayloads.plannerCard(StudyPlannerCard.from("Biology", page));
        var planner = new ObjectMapper().valueToTree(card);
        assertEquals("Biology", planner.get("notebookTitle").asText());
        assertEquals(1, planner.at("/summary/completed").asLong());
        assertTrue(planner.at("/topics/0/completed").asBoolean());
    }

    @Test
    void rejectsInvalidCommandFields() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertFalse(validator.validate(new StudyPayloads.NotebookTitle(" ")).isEmpty());
            assertFalse(validator.validate(new StudyPayloads.TopicDetails(-1, "Read", null)).isEmpty());
            assertFalse(validator.validate(new StudyPayloads.Transition(0, null, null)).isEmpty());
            assertTrue(validator.validate(new StudyPayloads.TopicDetails(0, "Read", null)).isEmpty());
        }
    }
}
