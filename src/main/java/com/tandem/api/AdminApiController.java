package com.tandem.api;

import com.tandem.model.AuditLog;
import com.tandem.model.Invitation;
import com.tandem.model.MemberDataVisibility;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.InvitationRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AccountService;
import com.tandem.service.AdminModerationService;
import com.tandem.service.FeatureAccessService;
import com.tandem.service.InvitationCodes;
import com.tandem.service.MemberDataVisibilityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Administrative endpoints for the Android client. All routes require the Master Admin role. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminApiController extends ApiController {
    private final AccountService accounts;
    private final MemberDataVisibilityService visibility;
    private final InvitationRepository invitations;
    private final FeatureAccessService featureAccess;
    private final AuditLogRepository audit;
    private final AdminModerationService moderation;

    public AdminApiController(UserAccountRepository users, AccountService accounts,
                              MemberDataVisibilityService visibility, InvitationRepository invitations,
                              FeatureAccessService featureAccess, AuditLogRepository audit,
                              AdminModerationService moderation) {
        super(users);
        this.accounts = accounts;
        this.visibility = visibility;
        this.invitations = invitations;
        this.featureAccess = featureAccess;
        this.audit = audit;
        this.moderation = moderation;
    }

    @GetMapping("/users")
    List<ApiDtos.AdminUserDto> listUsers(HttpServletRequest request) {
        requireAdmin(request);
        return users.findAll().stream()
                .map(user -> new ApiDtos.AdminUserDto(user.getId(), user.getEmail(), user.getDisplayName(),
                        user.getRole().name(), user.isActive(), user.getTimezone()))
                .toList();
    }

    @GetMapping("/permissions")
    List<ApiDtos.PermissionDto> permissions(@RequestParam Long ownerId, @RequestParam Long viewerId,
                                           HttpServletRequest request) {
        requireAdmin(request);
        UserAccount owner = users.findById(ownerId)
                .orElseThrow(() -> ApiException.notFound("That account could not be found."));
        UserAccount viewer = users.findById(viewerId)
                .orElseThrow(() -> ApiException.notFound("That account could not be found."));

        List<MemberDataVisibility> configured = visibility.pair(ownerId, viewerId);
        Set<String> allowed = new LinkedHashSet<>();
        for (MemberDataVisibility entry : configured) {
            if (entry.isCanView()) allowed.add(entry.getModule());
        }
        // Shared categories may be granted through the sharing matrix
        // (including the admin sharing their own data, which has no legacy
        // row); show those grants here so the two screens agree.
        for (String module : MemberDataVisibilityService.MODULES) {
            if (visibility.configured(ownerId, viewerId, module)) allowed.add(module);
        }
        boolean masterManaged = owner.getRole() == UserAccount.Role.MASTER_ADMIN
                || viewer.getRole() == UserAccount.Role.MASTER_ADMIN;

        return MemberDataVisibilityService.MODULES.stream()
                .map(module -> {
                    boolean on = allowed.contains(module);
                    return new ApiDtos.PermissionDto(module, moduleLabel(module), on, on, on, on,
                            masterManaged ? "Shared by Master Admin grant" : "Member visibility rule");
                })
                .toList();
    }

    @Transactional
    @PutMapping("/permissions")
    ResponseEntity<Void> updatePermissions(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                            @RequestBody ApiRequests.PermissionUpdate body, HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        if (body == null || body.ownerId() == null || body.viewerId() == null) {
            throw ApiException.badRequest("Choose the owner and viewer accounts.");
        }
        Set<String> selected = new LinkedHashSet<>();
        if (body.view() != null) selected.addAll(body.view());
        if (body.create() != null) selected.addAll(body.create());
        if (body.edit() != null) selected.addAll(body.edit());
        if (body.delete() != null) selected.addAll(body.delete());
        visibility.save(body.ownerId(), body.viewerId(), new ArrayList<>(selected));
        audit.save(new AuditLog(admin, users.findById(body.ownerId()).orElse(null), "MEMBER_DATA_VISIBILITY",
                body.ownerId(), "UPDATE", null,
                "viewer=" + body.viewerId() + ", modules=" + selected,
                "Master Admin updated owner/viewer module visibility"));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/users/{id}/active")
    ResponseEntity<Void> setActive(@PathVariable Long id,
                                   @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                   @RequestParam boolean active, HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        accounts.setActive(id, active, admin);
        return ResponseEntity.noContent().build();
    }

    // ---- invitations -------------------------------------------------------

    @GetMapping("/invitations")
    List<ApiDtos.InvitationDto> listInvitations(HttpServletRequest request) {
        requireAdmin(request);
        return invitations.findAll().stream()
                .sorted(Comparator.comparing(Invitation::getExpiresAt, Comparator.nullsFirst(Comparator.reverseOrder())))
                .map(invitation -> new ApiDtos.InvitationDto(invitation.getId(), iso(invitation.getExpiresAt()),
                        invitation.getUsageLimit(), invitation.getUsedCount(), invitation.getAllowedFeatures(),
                        invitation.isUsable(),
                        invitation.getCreatedBy() == null ? null : invitation.getCreatedBy().getDisplayName()))
                .toList();
    }

    @Transactional
    @PostMapping("/invitations")
    ResponseEntity<ApiDtos.CreatedInvitationDto> createInvitation(
            @RequestBody(required = false) ApiRequests.InvitationCreate body, HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        int uses = body == null || body.uses() == null ? 1 : body.uses();
        // Null expiryDays = never expires (the default); admin revokes to kill the code.
        Integer expiryDays = body == null ? null : body.expiryDays();
        if (uses < 1 || uses > 20) throw ApiException.badRequest("Invitation usage must be between 1 and 20.");
        if (expiryDays != null && (expiryDays < 1 || expiryDays > 90))
            throw ApiException.badRequest("Invitation expiry must be between 1 and 90 days, or omitted for never.");
        // No feature selection (null or empty) means all modules, matching
        // the invitation default; an explicit selection still gains the
        // sharing modules so a consenting new member is never invisible
        // behind module access. The admin can revoke modules afterwards.
        String selectedFeatures = body == null || body.features() == null || body.features().isEmpty()
                ? "ALL"
                : FeatureAccessService.ensureSharingModules(featureAccess.encode(body.features()));
        String code = InvitationCodes.generate();
        Invitation invitation = new Invitation();
        invitation.setCode(InvitationCodes.hash(code));
        invitation.setCreatedBy(admin);
        invitation.setExpiresAt(expiryDays == null ? null : Instant.now().plus(expiryDays, ChronoUnit.DAYS));
        invitation.setUsageLimit(uses);
        invitation.setAllowedFeatures(selectedFeatures);
        invitations.save(invitation);
        audit.save(new AuditLog(admin, null, "INVITATION", invitation.getId(), "CREATE", null,
                "expires=" + (invitation.getExpiresAt() == null ? "never" : invitation.getExpiresAt()) + ", uses=" + uses + ", features=" + selectedFeatures,
                "Admin created a registration invitation"));
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(new ApiDtos.CreatedInvitationDto(invitation.getId(), code, iso(invitation.getExpiresAt()),
                        uses, selectedFeatures));
    }

    @Transactional
    @DeleteMapping("/invitations/{id}")
    ResponseEntity<Void> revokeInvitation(@PathVariable Long id, HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        Invitation invitation = invitations.findById(id)
                .orElseThrow(() -> ApiException.notFound("That invitation could not be found."));
        invitations.delete(invitation);
        audit.save(new AuditLog(admin, null, "INVITATION", id, "REVOKE", null, null,
                "Admin revoked a registration invitation"));
        return ResponseEntity.noContent().build();
    }

    // ---- per-member module access -------------------------------------------

    @GetMapping("/users/{id}/features")
    List<ApiDtos.FeatureAccessDto> userFeatures(@PathVariable Long id, HttpServletRequest request) {
        requireAdmin(request);
        UserAccount target = users.findById(id)
                .orElseThrow(() -> ApiException.notFound("That account could not be found."));
        return featureAccess.options().stream()
                .map(option -> new ApiDtos.FeatureAccessDto(option.id(), option.label(),
                        featureAccess.enabled(target, FeatureAccessService.Feature.valueOf(option.id()))))
                .toList();
    }

    @Transactional
    @PutMapping("/users/{id}/features")
    ResponseEntity<Void> updateUserFeatures(@PathVariable Long id,
                                            @RequestBody ApiRequests.FeatureAccessUpdate body,
                                            HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        UserAccount target = users.findById(id)
                .orElseThrow(() -> ApiException.notFound("That account could not be found."));
        if (target.getRole() == UserAccount.Role.MASTER_ADMIN) {
            throw ApiException.badRequest("Master Admin access cannot be restricted here.");
        }
        String encoded = featureAccess.encode(body == null ? null : body.features());
        target.setFeatureAccess(encoded);
        users.save(target);
        audit.save(new AuditLog(admin, target, "USER_FEATURE_ACCESS", target.getId(), "UPDATE",
                null, FeatureAccessService.NONE.equals(encoded) ? "no optional features" : encoded,
                "Master Admin updated member feature access"));
        return ResponseEntity.noContent().build();
    }

    // ---- admin password reset ------------------------------------------------

    @PostMapping("/users/{id}/reset-password")
    ApiDtos.TemporaryPasswordDto resetPassword(@PathVariable Long id,
                                               @RequestBody(required = false) ApiRequests.AdminPasswordReset body,
                                               HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        try {
            String temporary = accounts.adminResetPassword(id,
                    body == null ? null : body.temporaryPassword(), admin);
            return new ApiDtos.TemporaryPasswordDto(temporary, true);
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest(ex.getMessage());
        }
    }

    // ---- admin data moderation -------------------------------------------------
    // Master Admin only. Hard-deletes a member's stored data by category or by
    // item, audit-logged without content. A Master Admin account's data is
    // protected from these endpoints. Location/screen-time consent gates
    // viewing, not moderation deletion of stored history; counts are numbers
    // only. There is no "calendar" category: calendar entries derive from
    // tasks, planner, goals and routines.

    @GetMapping("/users/{userId}/data/counts")
    ApiDtos.AdminDataCountsDto dataCounts(@PathVariable Long userId, HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        UserAccount target = requireUser(userId);
        return new ApiDtos.AdminDataCountsDto(target.getId(), moderation.counts(admin, target));
    }

    @DeleteMapping("/users/{userId}/data/{category}")
    ApiDtos.AdminDataDeleteDto clearData(@PathVariable Long userId, @PathVariable String category,
                                         HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        UserAccount target = requireUser(userId);
        String normalised = requireCategory(category);
        requireDeletable(target);
        AdminModerationService.ModerationResult result =
                moderation.clearCategory(admin, target, normalised);
        return new ApiDtos.AdminDataDeleteDto(target.getId(), result.category(), null,
                result.deletedCount());
    }

    @DeleteMapping("/users/{userId}/data/{category}/{itemId}")
    ApiDtos.AdminDataDeleteDto deleteDataItem(@PathVariable Long userId,
                                              @PathVariable String category,
                                              @PathVariable String itemId,
                                              HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        UserAccount target = requireUser(userId);
        String normalised = requireCategory(category);
        requireDeletable(target);
        try {
            AdminModerationService.ModerationResult result =
                    moderation.deleteItem(admin, target, normalised, itemId);
            return new ApiDtos.AdminDataDeleteDto(target.getId(), result.category(), itemId,
                    result.deletedCount());
        } catch (java.util.NoSuchElementException ex) {
            throw ApiException.notFound("That item could not be found for this member.");
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest(ex.getMessage());
        }
    }

    private UserAccount requireUser(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> ApiException.notFound("That account could not be found."));
    }

    private static String requireCategory(String category) {
        try {
            return AdminModerationService.requireCategory(category);
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Unsupported data category: " + category
                    + ". Supported categories: "
                    + String.join(", ", AdminModerationService.CATEGORIES) + ".");
        }
    }

    private static void requireDeletable(UserAccount target) {
        if (target.getRole() == UserAccount.Role.MASTER_ADMIN) {
            throw ApiException.forbidden(
                    "Master Admin data cannot be cleared or deleted here.");
        }
    }

    private static String moduleLabel(String module) {
        StringBuilder label = new StringBuilder();
        for (String word : module.split("_")) {
            if (label.length() > 0) label.append(' ');
            label.append(word.charAt(0)).append(word.substring(1).toLowerCase(java.util.Locale.ROOT));
        }
        return label.toString();
    }
}
