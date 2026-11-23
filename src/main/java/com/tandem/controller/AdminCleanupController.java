package com.tandem.controller;

import com.tandem.model.*;
import com.tandem.repository.*;
import com.tandem.service.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RequestMapping("/admin/cleanup")
@PreAuthorize("hasRole('MASTER_ADMIN')")
public class AdminCleanupController {
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final ChallengeRepository challenges;
    private final JournalEntryRepository journals;
    private final AttachmentRepository attachments;
    private final InvitationRepository invitations;
    private final UserAccountRepository users;
    private final AuditLogRepository audit;
    private final TaskService taskService;
    private final GoalService goalService;
    private final ChallengeService challengeService;
    private final JournalService journalService;
    private final AttachmentService attachmentService;

    public AdminCleanupController(TaskRepository tasks, GoalRepository goals, ChallengeRepository challenges,
            JournalEntryRepository journals, AttachmentRepository attachments, InvitationRepository invitations,
            UserAccountRepository users, AuditLogRepository audit, TaskService taskService, GoalService goalService,
            ChallengeService challengeService, JournalService journalService, AttachmentService attachmentService) {
        this.tasks = tasks; this.goals = goals; this.challenges = challenges; this.journals = journals;
        this.attachments = attachments; this.invitations = invitations; this.users = users; this.audit = audit;
        this.taskService = taskService; this.goalService = goalService; this.challengeService = challengeService;
        this.journalService = journalService; this.attachmentService = attachmentService;
    }

    @GetMapping
    String page(Model model) {
        List<TaskRecord> activeTasks = tasks.findVisibleTo(-1L, true);
        List<Goal> activeGoals = goals.findVisibleTo(-1L, true);
        List<Challenge> activeChallenges = challenges.findVisibleTo(-1L, true);
        model.addAttribute("hiddenTasks", activeTasks.stream().filter(TaskRecord::isHiddenFromMembers).toList());
        model.addAttribute("hiddenGoals", activeGoals.stream().filter(Goal::isHiddenFromMembers).toList());
        model.addAttribute("hiddenChallenges", activeChallenges.stream().filter(Challenge::isHiddenFromMembers).toList());
        model.addAttribute("hiddenJournals", journals.findAllByDeletedAtIsNullOrderByEntryDateDesc().stream().filter(JournalEntry::isHiddenFromMembers).toList());
        model.addAttribute("deletedTasks", tasks.findAllByDeletedAtIsNotNullOrderByUpdatedAtDesc());
        model.addAttribute("deletedGoals", goals.findAllByDeletedAtIsNotNullOrderByCreatedAtDesc());
        model.addAttribute("deletedChallenges", challenges.findAllByDeletedAtIsNotNullOrderByCreatedAtDesc());
        model.addAttribute("deletedJournals", journals.findAllByDeletedAtIsNotNullOrderByEntryDateDesc());
        model.addAttribute("attachments", attachments.findAllByDeletedAtIsNullOrderByCreatedAtDesc());
        model.addAttribute("invitations", invitations.findAll());
        model.addAttribute("members", users.findAll());
        model.addAttribute("auditLogs", audit.findTop100ByOrderByCreatedAtDesc());
        return "admin-cleanup";
    }

    @PostMapping("/{type}/{id}/delete")
    String delete(@PathVariable String type, @PathVariable Long id,
                  @RequestParam(defaultValue = "Admin cleanup") String reason, Authentication authentication) {
        UserAccount admin = users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        switch (type) {
            case "tasks" -> taskService.softDelete(id, reason, admin);
            case "goals" -> goalService.softDelete(id, reason, admin);
            case "challenges" -> challengeService.softDelete(id, reason, admin);
            case "journals" -> journalService.delete(id, admin);
            case "attachments" -> attachmentService.delete(id, admin);
            case "invitations" -> {
                Invitation invitation = invitations.findById(id).orElseThrow();
                audit.save(new AuditLog(admin, null, "INVITATION", id, "DELETE", "invitation revoked", "removed", reason));
                invitations.delete(invitation);
            }
            default -> throw new IllegalArgumentException("Unknown record type.");
        }
        return "redirect:/admin/cleanup";
    }

    @PostMapping("/{type}/{id}/restore")
    String restore(@PathVariable String type, @PathVariable Long id, Authentication authentication) {
        UserAccount admin = users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        switch (type) {
            case "tasks" -> taskService.restore(id, admin);
            case "goals" -> goalService.restore(id, admin);
            case "challenges" -> challengeService.restore(id, admin);
            case "journals" -> journalService.restore(id, admin);
            default -> throw new IllegalArgumentException("This record type cannot be restored.");
        }
        return "redirect:/admin/cleanup";
    }
}
