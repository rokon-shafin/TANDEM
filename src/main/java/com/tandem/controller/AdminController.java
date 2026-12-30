package com.tandem.controller;

import com.tandem.model.AuditLog;
import com.tandem.model.Invitation;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.InvitationRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AccountService;
import com.tandem.service.FeatureAccessService;
import com.tandem.service.InvitationCodes;
import com.tandem.service.MemberDataVisibilityService;
import com.tandem.service.TaskService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('MASTER_ADMIN')")
public class AdminController {
    private final InvitationRepository invitations;
    private final UserAccountRepository users;
    private final AuditLogRepository audit;
    private final AccountService accounts;
    private final TaskRepository tasks;
    private final TaskService taskService;
    private final FeatureAccessService featureAccess;
    private final MemberDataVisibilityService dataVisibility;
    private final SecureRandom random = new SecureRandom();

    AdminController(InvitationRepository invitations, UserAccountRepository users, AuditLogRepository audit,
                    AccountService accounts, TaskRepository tasks, TaskService taskService,
                    FeatureAccessService featureAccess, MemberDataVisibilityService dataVisibility) {
        this.invitations = invitations;
        this.users = users;
        this.audit = audit;
        this.accounts = accounts;
        this.tasks = tasks;
        this.taskService = taskService;
        this.featureAccess = featureAccess;
        this.dataVisibility = dataVisibility;
    }

    @GetMapping
    String index(@RequestParam(required=false) Long ownerId, @RequestParam(required=false) Long viewerId, Model model) {
        model.addAttribute("invitations", invitations.findAll());
        List<UserAccount> members=users.findAll().stream().filter(user->user.getRole()==UserAccount.Role.USER).toList();
        model.addAttribute("users", users.findAll());
        model.addAttribute("featureOptions", featureAccess.options());
        model.addAttribute("dataModules", MemberDataVisibilityService.MODULES);
        UserAccount owner=members.stream().filter(user->user.getId().equals(ownerId)).findFirst().orElseGet(()->members.stream().findFirst().orElse(null));
        UserAccount viewer=members.stream().filter(user->user.getId().equals(viewerId)&& (owner==null||!user.getId().equals(owner.getId()))).findFirst()
                .orElseGet(()->members.stream().filter(user->owner==null||!user.getId().equals(owner.getId())).findFirst().orElse(null));
        List<com.tandem.model.MemberDataVisibility> pairRules=owner==null||viewer==null?List.of():dataVisibility.pair(owner.getId(),viewer.getId());
        model.addAttribute("memberAccounts",members); model.addAttribute("selectedDataOwner",owner); model.addAttribute("selectedDataViewer",viewer);
        model.addAttribute("selectedDataModules",pairRules.stream().filter(com.tandem.model.MemberDataVisibility::isCanView).map(com.tandem.model.MemberDataVisibility::getModule).toList());
        model.addAttribute("hasDataVisibilityRules",!pairRules.isEmpty());
        model.addAttribute("auditLogs", audit.findTop100ByOrderByCreatedAtDesc());
        model.addAttribute("deletedTasks", tasks.findAllByDeletedAtIsNotNullOrderByUpdatedAtDesc());
        return "admin";
    }

    @PostMapping("/visibility")
    @Transactional
    String visibility(@RequestParam Long ownerId, @RequestParam Long viewerId,
                      @RequestParam(name="modules", required=false) List<String> modules,
                      Authentication authentication) {
        dataVisibility.save(ownerId, viewerId, modules);
        UserAccount administrator=users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        audit.save(new AuditLog(administrator, users.findById(ownerId).orElseThrow(), "MEMBER_DATA_VISIBILITY",
                ownerId, "UPDATE", null, "viewer="+viewerId+", modules="+(modules==null?"none":modules),
                "Master Admin updated owner/viewer module visibility"));
        return "redirect:/admin?ownerId="+ownerId+"&viewerId="+viewerId+"&visibilityUpdated";
    }

    @PostMapping("/invitations")
    @Transactional
    String invite(Authentication authentication, @RequestParam(defaultValue = "1") int uses,
                  @RequestParam(name = "expiryDays", required = false) Integer expiryDays,
                  @RequestParam(name = "features", required = false) List<String> features) {
        if (uses < 1 || uses > 20) throw new IllegalArgumentException("Invitation usage must be between 1 and 20.");
        // No expiryDays = never expires (the default); admin revokes to kill the code.
        if (expiryDays != null && (expiryDays < 1 || expiryDays > 90))
            throw new IllegalArgumentException("Invitation expiry must be between 1 and 90 days, or never.");
        UserAccount creator = users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        // Mirror the API invitation path: no selection means all modules,
        // an explicit selection gains the essential sharing/notification
        // modules. Storing a blank/NONE here would register the member
        // with modules silently denied.
        String selectedFeatures = features == null || features.isEmpty()
                ? "ALL"
                : FeatureAccessService.ensureSharingModules(featureAccess.encode(features));
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        Invitation invitation = new Invitation();
        invitation.setCode(InvitationCodes.hash(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)));
        invitation.setCreatedBy(creator);
        invitation.setExpiresAt(expiryDays == null ? null : Instant.now().plus(expiryDays, ChronoUnit.DAYS));
        invitation.setUsageLimit(uses);
        invitation.setAllowedFeatures(selectedFeatures);
        invitations.save(invitation);
        audit.save(new AuditLog(creator, null, "INVITATION", invitation.getId(), "CREATE", null,
                "expires=" + (invitation.getExpiresAt() == null ? "never" : invitation.getExpiresAt()) + ", uses=" + uses + ", features=" + selectedFeatures,
                "Admin created a feature-scoped registration invitation"));
        return "redirect:/admin?invited";
    }

    @PostMapping("/users/{id}/features")
    @Transactional
    String features(@PathVariable Long id, @RequestParam(name = "features", required = false) List<String> selected,
                    Authentication authentication) {
        UserAccount target = users.findById(id).orElseThrow();
        if (target.getRole() == UserAccount.Role.MASTER_ADMIN)
            throw new IllegalArgumentException("Master Admin access cannot be restricted here.");
        String encoded = featureAccess.encode(selected);
        target.setFeatureAccess(encoded);
        users.save(target);
        UserAccount administrator = users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        audit.save(new AuditLog(administrator, target, "USER_FEATURE_ACCESS", target.getId(), "UPDATE",
                null, FeatureAccessService.NONE.equals(encoded) ? "no optional features" : encoded,
                "Master Admin updated member feature access"));
        return "redirect:/admin?featuresUpdated";
    }

    @PostMapping("/users/{id}/active")
    String active(@PathVariable Long id, @RequestParam boolean active, Authentication authentication) {
        accounts.setActive(id, active, users.findByEmailIgnoreCase(authentication.getName()).orElseThrow());
        return "redirect:/admin";
    }

    @PostMapping("/tasks/{id}/restore")
    String restore(@PathVariable Long id, Authentication authentication) {
        taskService.restore(id, users.findByEmailIgnoreCase(authentication.getName()).orElseThrow());
        return "redirect:/admin";
    }
}
