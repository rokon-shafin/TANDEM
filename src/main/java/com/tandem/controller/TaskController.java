package com.tandem.controller;

import com.tandem.model.*;
import com.tandem.repository.*;
import com.tandem.service.AttachmentService;
import com.tandem.service.TaskService;
import com.tandem.service.MemberDataVisibilityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@Controller @Validated @RequestMapping("/tasks")
public class TaskController {
    private static final int PAGE_SIZE = 50;
    private final TaskRepository tasks;
    private final UserAccountRepository users;
    private final TaskService service;
    private final TaskHistoryRepository history;
    private final AttachmentService attachments;
    private final MemberDataVisibilityService dataVisibility;

    TaskController(TaskRepository tasks, UserAccountRepository users, TaskService service,
                   TaskHistoryRepository history, AttachmentService attachments, MemberDataVisibilityService dataVisibility) {
        this.tasks = tasks; this.users = users; this.service = service; this.history = history; this.attachments = attachments; this.dataVisibility=dataVisibility;
    }

    record TaskForm(@NotBlank @Size(max=160) String title, @Size(max=2000) String description,
                    @NotNull TaskCategory category, TaskRecord.Priority priority, LocalDate deadline,
                    boolean hiddenFromMembers, @Min(1) @Max(14400) Integer estimatedMinutes) { }
    record AdminEditForm(String title, String description, String category, TaskRecord.Priority priority,
                         LocalDate deadline, Long ownerId) { }

    @GetMapping String list(@RequestParam(defaultValue="") String q, @RequestParam(defaultValue="") String category,
            @RequestParam(required=false) TaskRecord.Status status, @RequestParam(defaultValue="deadline") String sort,
            @RequestParam(defaultValue="0") int page, Model model, Authentication auth) {
        UserAccount viewer = actor(auth);
        populate(model, viewer, q, category, status, sort, page);
        model.addAttribute("taskForm", new TaskForm("", "", TaskCategory.OTHER, TaskRecord.Priority.MEDIUM, null, false, null));
        return "tasks";
    }

    private void populate(Model model, UserAccount viewer) { populate(model, viewer, "", "", null, "deadline", 0); }
    private void populate(Model model, UserAccount viewer, String q, String category, TaskRecord.Status status, String sort, int page) {
        String sortKey = switch (sort) { case "title" -> "title"; case "priority", "priority-asc", "priority-desc" -> "priority"; default -> "deadline"; };
        boolean priorityAscending = "priority-asc".equals(sort);
        String selectedSort = "priority".equals(sort) ? "priority-desc" : sortKey.equals("priority") || sortKey.equals("title") ? sort : "deadline";
        Sort ordering = sortKey.equals("priority")
                ? JpaSort.unsafe(priorityAscending ? Sort.Direction.ASC : Sort.Direction.DESC,
                    TaskPriorityOrder.RANK)
                : Sort.by(sortKey).ascending();
        PageRequest request = PageRequest.of(Math.max(0, Math.min(page, 100000)), PAGE_SIZE,
                ordering.and(Sort.by("id").ascending()));
        model.addAttribute("tasks", tasks.findVisiblePageTo(viewer.getId(), viewer.getRole()==UserAccount.Role.MASTER_ADMIN,
                status, category.trim(), q.trim(), request));
        model.addAttribute("statuses", TaskRecord.Status.values());
        model.addAttribute("priorities", TaskRecord.Priority.values());
        model.addAttribute("categories", TaskCategory.values());
        model.addAttribute("currentUser", viewer);
        model.addAttribute("q", q); model.addAttribute("category", category);
        model.addAttribute("selectedStatus", status); model.addAttribute("sort", selectedSort);
    }

    @GetMapping("/{id}") String detail(@PathVariable Long id, Model model, Authentication auth) {
        TaskRecord task = tasks.findWithOwnerById(id).orElseThrow();
        UserAccount user = actor(auth); boolean admin = user.getRole() == UserAccount.Role.MASTER_ADMIN;
        if (task.getDeletedAt()!=null && !admin) throw new org.springframework.security.access.AccessDeniedException("This task has been removed.");
        if (!dataVisibility.mayView(task.getOwner(),user,"TASKS",!task.isHiddenFromMembers())) throw new org.springframework.security.access.AccessDeniedException("This task is hidden from members.");
        model.addAttribute("task", task); model.addAttribute("currentUser", user); model.addAttribute("attachments", attachments.forTask(id));
        model.addAttribute("history", history.findTop50ByTaskIdOrderByCreatedAtDesc(id));
        model.addAttribute("statuses", TaskRecord.Status.values()); model.addAttribute("members", admin ? users.findAll() : List.of());
        model.addAttribute("editForm", new AdminEditForm(task.getTitle(), task.getDescription(), task.getCategory(), task.getPriority(), task.getDeadline(), task.getOwner().getId()));
        return "task-detail";
    }

    @PostMapping String create(@Valid @ModelAttribute("taskForm") TaskForm form, BindingResult errors, Authentication auth, Model model) {
        UserAccount owner = actor(auth);
        if (errors.hasErrors()) { populate(model, owner); return "tasks"; }
        service.create(form.title(), form.description(), form.category().getLabel(), form.priority(), form.deadline(), owner, form.hiddenFromMembers(), form.estimatedMinutes());
        return "redirect:/tasks?created";
    }
    @PostMapping("/{id}/status") String status(@PathVariable Long id,@RequestParam TaskRecord.Status status,Authentication auth){service.updateStatus(id,status,actor(auth));return "redirect:/tasks";}
    @PostMapping("/{id}/delete") String delete(@PathVariable Long id,@RequestParam(defaultValue="Task removed by owner or administrator") @Size(max=500) String reason,Authentication auth){service.softDelete(id,reason,actor(auth));return "redirect:/tasks";}
    @PostMapping("/{id}/member-edit") String memberEdit(@PathVariable Long id,@RequestParam @NotBlank @Size(max=160) String title,@RequestParam(required=false) @Size(max=2000) String description,@RequestParam @NotBlank @Size(max=60) String category,@RequestParam TaskRecord.Priority priority,@RequestParam(required=false) LocalDate deadline,Authentication auth){service.updateDetails(id,title,description,category,priority,deadline,actor(auth));return "redirect:/tasks/"+id+"?saved";}
    @PostMapping("/{id}/visibility") String visibility(@PathVariable Long id,@RequestParam boolean hidden,Authentication auth){service.setHidden(id,hidden,actor(auth));return "redirect:/tasks";}
    @PostMapping("/{id}/edit") String adminEdit(@PathVariable Long id,@RequestParam @NotBlank @Size(max=160) String title,@RequestParam(required=false) @Size(max=2000) String description,@RequestParam @NotBlank @Size(max=60) String category,@RequestParam TaskRecord.Priority priority,@RequestParam(required=false) LocalDate deadline,@RequestParam Long ownerId,@RequestParam(defaultValue="Admin correction") @Size(max=500) String reason,Authentication auth){service.adminEdit(id,title,description,category,priority,deadline,ownerId,reason,actor(auth));return "redirect:/tasks/"+id;}
    private UserAccount actor(Authentication auth){return users.findByEmailIgnoreCase(auth.getName()).orElseThrow();}
}
