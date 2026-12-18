package com.tandem.study;

import com.tandem.study.persistence.StudyNotebookService;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class StudyPresentationTest {
    private SpringTemplateEngine engine() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    @Test
    void rendersPageControlsHistoryAndPlannerSummary() {
        var notebook = new StudyNotebook(UUID.randomUUID(), "Biology");
        var topic = new StudyTopic(UUID.randomUUID(), "Cells", "Read chapter", false, List.of())
                .transition(new StudyTopic.CompletionEvent(UUID.randomUUID(), StudyTopic.Action.COMPLETE, Instant.EPOCH));
        var page = new StudyPage(UUID.randomUUID(), notebook.id(), LocalDate.of(2026, 12, 18),
                ZoneId.of("Asia/Dhaka"), List.of(topic));
        var notebookView = new StudyNotebookService.NotebookView(notebook, 1, null);
        var pageView = new StudyNotebookService.PageView(new StudyPageRevision(page, 3), null);
        var context = new Context();
        context.setVariable("notebooks", List.of(notebookView));
        context.setVariable("selectedNotebook", notebookView);
        context.setVariable("pages", List.of(pageView));
        context.setVariable("selectedPage", pageView);
        context.setVariable("notebookLinks", Map.of(notebook.id(), "/study/notebook"));
        context.setVariable("pageLinks", Map.of(page.id(), "/study/page"));
        context.setVariable("actions", Map.of("createNotebook", "/study/create", "addTopic", "/study/add"));
        context.setVariable("topicActions", Map.of(topic.id(), Map.of("transition", "/study/transition",
                "edit", "/study/edit", "move", "/study/move", "archive", "/study/archive")));
        context.setVariable("operationIds", Map.of(topic.id(), UUID.randomUUID()));
        String html = engine().process("study-notebook", context);
        assertTrue(html.contains("Biology"));
        assertTrue(html.contains("Cells"));
        assertTrue(html.contains("0 topics remaining"));
        assertTrue(html.contains("REOPEN"));
        assertTrue(html.contains("COMPLETE"));
        assertTrue(html.contains("/study/edit"));
        assertTrue(html.contains("value=\"3\""));

        var planner = new Context();
        planner.setVariable("studySummaries", List.of(StudyPlannerCard.from(notebook.title(), page)));
        planner.setVariable("studyPageLinks", Map.of(page.id(), "/study/page"));
        String card = engine().process("study-planner", planner);
        assertTrue(card.contains("1 / 1 topics completed"));
        assertTrue(card.contains("0 topics remaining"));
        assertTrue(card.contains("value=\"100\""));
        assertTrue(card.contains("Cells"));
        assertTrue(card.contains("Completed"));
    }
}
