package com.tandem.controller;

import com.tandem.repository.UserAccountRepository;
import com.tandem.study.persistence.StudyNotebookService;
import com.tandem.study.transport.StudyPayloads;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Controller
@RequestMapping("/study")
public class StudyNotebookController {
    private final StudyNotebookService study;
    private final UserAccountRepository users;

    public StudyNotebookController(StudyNotebookService study, UserAccountRepository users) {
        this.study = study;
        this.users = users;
    }

    @GetMapping
    String index(Authentication current, Model model) {
        populate(current, model);
        model.addAttribute("form", new StudyPayloads.NotebookTitle(""));
        return "study-index";
    }

    @PostMapping
    String create(@Valid @ModelAttribute("form") StudyPayloads.NotebookTitle form,
                  BindingResult errors, Authentication current, Model model) {
        if (errors.hasErrors()) {
            populate(current, model);
            model.addAttribute("messages", errors.getAllErrors().stream()
                    .map(error -> error.getDefaultMessage()).toList());
            return "study-index";
        }
        study.createNotebook(currentUserId(current), form.title());
        return "redirect:/study";
    }

    private void populate(Authentication current, Model model) {
        var notebooks = study.notebooks(currentUserId(current));
        var pages = study.pagesForNotebooks(notebooks.stream().map(entry -> entry.notebook().id()).toList());
        model.addAttribute("notebooks", notebooks);
        model.addAttribute("notebookPages", pages);
        model.addAttribute("notebookLinks", Map.of());
        model.addAttribute("actions", Map.of("createNotebook", "/study"));
    }

    private long currentUserId(Authentication current) {
        return users.findByEmailIgnoreCase(current.getName()).orElseThrow().getId();
    }
}
