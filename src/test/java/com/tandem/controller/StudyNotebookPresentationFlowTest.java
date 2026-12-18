package com.tandem.controller;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.study.StudyNotebook;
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
        when(study.notebooks(1L)).thenReturn(List.of(new StudyNotebookService.NotebookView(
                new StudyNotebook(UUID.randomUUID(), "Biology"), 1L, null)));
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

        var form = new StudyPayloads.NotebookTitle("Chemistry");
        var errors = new BeanPropertyBindingResult(form, "form");
        assertEquals("redirect:/study", controller.create(form, errors, current, new ExtendedModelMap()));
        verify(study).createNotebook(1L, "Chemistry");
    }
}
