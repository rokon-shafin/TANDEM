package com.tandem.controller;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.study.StudyNotebook;
import com.tandem.study.StudyPage;
import com.tandem.study.StudyPageRevision;
import com.tandem.study.StudyTopic;
import java.time.*;
import com.tandem.study.persistence.StudyNotebookService;
import com.tandem.study.transport.StudyPayloads;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StudyNotebookPresentationFlowTest {
    @Test
    void indexRendersNotebookListAndCreateRedirects() {
        var study = mock(StudyNotebookService.class);
        var users = mock(UserAccountRepository.class);
        var user = new UserAccount();
        ReflectionTestUtils.setField(user, "id", 1L);
        var current = mock(Authentication.class);
        when(current.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(user));
        var notebook = new StudyNotebook(UUID.randomUUID(), "Biology");
        when(study.notebooks(1L)).thenReturn(List.of(new StudyNotebookService.NotebookView(notebook, 1L, null)));
        var topic = new StudyTopic(UUID.randomUUID(), "Cells", null, false, List.of())
                .transition(new StudyTopic.CompletionEvent(UUID.randomUUID(), StudyTopic.Action.COMPLETE, Instant.EPOCH));
        var page = new StudyPage(UUID.randomUUID(), notebook.id(), LocalDate.of(2026, 12, 18),
                ZoneId.of("Asia/Dhaka"), List.of(topic));
        when(study.pagesForNotebooks(List.of(notebook.id()))).thenReturn(Map.of(notebook.id(), List.of(
                new StudyNotebookService.PageView(new StudyPageRevision(page, 1), null))));
        var controller = new StudyNotebookController(study, users);
        var model = new ExtendedModelMap();
        assertEquals("study-index", controller.index(current, model));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        var context = new Context();
        context.setVariables(model);
        var html = engine.process("study-index", context);
        assertTrue(html.contains("Biology"));
        assertTrue(html.contains("Create notebook"));
        assertTrue(html.contains("Cells"));
        assertTrue(html.contains("COMPLETE · 1970-01-01T00:00:00Z"));
        assertTrue(html.contains("study-page-" + page.id()));

        var form = new StudyPayloads.NotebookTitle("Chemistry");
        var errors = new BeanPropertyBindingResult(form, "form");
        assertEquals("redirect:/study", controller.create(form, errors, current, new ExtendedModelMap()));
        verify(study).createNotebook(1L, "Chemistry");
    }
}
