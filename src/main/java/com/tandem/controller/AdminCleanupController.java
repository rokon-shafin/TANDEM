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
import java.util.LinkedHashMap;
import java.util.Map;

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
    private final FocusSessionRepository focusSessions;
    private final DistractionEntryRepository distractions;
    private final UserAchievementRepository userAchievements;

    public AdminCleanupController(TaskRepository tasks, GoalRepository goals, ChallengeRepository challenges,
            JournalEntryRepository journals, AttachmentRepository attachments, InvitationRepository invitations,
            UserAccountRepository users, AuditLogRepository audit, TaskService taskService, GoalService goalService,
            ChallengeService challengeService, JournalService journalService, AttachmentService attachmentService,
            FocusSessionRepository focusSessions, DistractionEntryRepository distractions,
            UserAchievementRepository userAchievements) {
        this.tasks = tasks; this.goals = goals; this.challenges = challenges; this.journals = journals;
        this.attachments = attachments; this.invitations = invitations; this.users = users; this.audit = audit;
        this.taskService = taskService; this.goalService = goalService; this.challengeService = challengeService;
        this.journalService = journalService; this.attachmentService = attachmentService;
        this.focusSessions=focusSessions; this.distractions=distractions; this.userAchievements=userAchievements;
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
        Map<Long,Long> focusHistoryCounts=new LinkedHashMap<>(), achievementCounts=new LinkedHashMap<>();
        users.findAll().forEach(member->{focusHistoryCounts.put(member.getId(),focusSessions.countByOwnerId(member.getId()));achievementCounts.put(member.getId(),userAchievements.countByUserId(member.getId()));});
        model.addAttribute("focusHistoryCounts",focusHistoryCounts);
        model.addAttribute("achievementCounts",achievementCounts);
        model.addAttribute("auditLogs", audit.findTop100ByOrderByCreatedAtDesc());
        return "admin-cleanup";
    }

    @PostMapping("/{type}/{id}/delete")
    @org.springframework.transaction.annotation.Transactional
    String delete(@PathVariable("type") String type, @PathVariable("id") Long id,
                  @RequestParam(defaultValue = "Admin cleanup") String reason, Authentication authentication) {
        UserAccount admin = users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        if (reason == null || reason.isBlank() || reason.length() > 500)
            throw new IllegalArgumentException("Enter a cleanup reason up to 500 characters.");
        switch (type) {
            case "tasks" -> taskService.softDelete(id, reason, admin);
            case "goals" -> goalService.softDelete(id, reason, admin);
            case "challenges" -> challengeService.softDelete(id, reason, admin);
            case "journals" -> journalService.delete(id, admin);
            case "attachments" -> attachmentService.delete(id, admin);
            case "invitations" -> {
                Invitation invitation = invitations.findById(id).orElseThrow();
                audit.save(new AuditLog(admin, null, "INVITATION", id, "DELETE", "invitation revoked", "removed", reason));
                if(invitations.revokeById(id)==0) throw new IllegalStateException("The invitation was already removed.");
            }
            default -> throw new IllegalArgumentException("Unknown record type.");
        }
        return "redirect:/admin/cleanup" + ("invitations".equals(type) ? "?invitationRevoked" : "?recordRemoved");
    }

    @PostMapping("/{type}/{id}/restore")
    String restore(@PathVariable("type") String type, @PathVariable("id") Long id, Authentication authentication) {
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

    @PostMapping("/invitations/{id}/revoke")
    @org.springframework.transaction.annotation.Transactional
    String revokeInvitation(@PathVariable("id") Long id,
                            @RequestParam(defaultValue="Invitation revoked by Admin") String reason,
                            Authentication authentication) {
        UserAccount admin=users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        if (admin.getRole()!=UserAccount.Role.MASTER_ADMIN) throw new org.springframework.security.access.AccessDeniedException("Only Master Admin can revoke invitations.");
        if (reason==null || reason.isBlank() || reason.length()>500) throw new IllegalArgumentException("Enter a cleanup reason up to 500 characters.");
        Invitation invitation=invitations.findById(id).orElseThrow();
        audit.save(new AuditLog(admin,null,"INVITATION",id,"REVOKE","invitation code ****"+invitation.getCode().substring(Math.max(0,invitation.getCode().length()-4)),"removed",reason));
        if(invitations.revokeById(id)==0) throw new IllegalStateException("The invitation was already removed.");
        return "redirect:/admin/cleanup?invitationRevoked";
    }

    @PostMapping("/focus-history/{userId}/clear")
    @org.springframework.transaction.annotation.Transactional
    String clearFocusHistory(@PathVariable("userId") Long userId,
                        @RequestParam(defaultValue="Admin cleanup") String reason,
                        Authentication authentication) {
        UserAccount admin=users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        UserAccount owner=users.findById(userId).orElseThrow();
        requireCleanupTarget(admin,owner,reason);
        long sessions=focusSessions.countByOwnerId(userId);
        long entries=distractions.deleteHistoryByOwnerId(userId);
        focusSessions.deleteHistoryByOwnerId(userId);
        audit.save(new AuditLog(admin,owner,"FOCUS_HISTORY",userId,"CLEAR",sessions+" sessions, "+entries+" interruptions","cleared",reason));
        return "redirect:/admin/cleanup?focusHistoryCleared";
    }

    @PostMapping("/achievements/{userId}/clear")
    @org.springframework.transaction.annotation.Transactional
    String clearAchievements(@PathVariable("userId") Long userId,
                             @RequestParam(defaultValue="Admin cleanup") String reason,
                             Authentication authentication) {
        UserAccount admin=users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        UserAccount owner=users.findById(userId).orElseThrow();
        requireCleanupTarget(admin,owner,reason);
        long count=userAchievements.countByUserId(userId);
        userAchievements.deleteHistoryByUserId(userId);
        audit.save(new AuditLog(admin,owner,"ACHIEVEMENTS",userId,"CLEAR",count+" earned achievements","cleared",reason));
        return "redirect:/admin/cleanup?achievementsCleared";
    }

    private void requireCleanupTarget(UserAccount admin,UserAccount owner,String reason) {
        if (admin.getRole()!=UserAccount.Role.MASTER_ADMIN) throw new org.springframework.security.access.AccessDeniedException("Only Master Admin can clear history.");
        if (owner.getRole()==UserAccount.Role.MASTER_ADMIN) throw new IllegalArgumentException("Choose a member account.");
        if (reason==null || reason.isBlank() || reason.length()>500) throw new IllegalArgumentException("Enter a cleanup reason up to 500 characters.");
    }
}
