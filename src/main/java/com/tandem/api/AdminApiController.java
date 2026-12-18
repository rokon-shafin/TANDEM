package com.tandem.api;

import com.tandem.model.MemberDataVisibility;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AccountService;
import com.tandem.service.MemberDataVisibilityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Administrative endpoints for the Android client. All routes require the Master Admin role. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminApiController extends ApiController {
    private final AccountService accounts;
    private final MemberDataVisibilityService visibility;

    public AdminApiController(UserAccountRepository users, AccountService accounts,
                              MemberDataVisibilityService visibility) {
        super(users);
        this.accounts = accounts;
        this.visibility = visibility;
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
        boolean masterManaged = owner.getRole() == UserAccount.Role.MASTER_ADMIN
                || viewer.getRole() == UserAccount.Role.MASTER_ADMIN;

        return MemberDataVisibilityService.MODULES.stream()
                .map(module -> {
                    boolean on = allowed.contains(module);
                    return new ApiDtos.PermissionDto(module, moduleLabel(module), on, on, on, on,
                            masterManaged ? "Managed by the Master Admin role" : "Member visibility rule");
                })
                .toList();
    }

    @PutMapping("/permissions")
    ResponseEntity<Void> updatePermissions(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                            @RequestBody ApiRequests.PermissionUpdate body, HttpServletRequest request) {
        requireAdmin(request);
        if (body == null || body.ownerId() == null || body.viewerId() == null) {
            throw ApiException.badRequest("Choose the owner and viewer accounts.");
        }
        Set<String> selected = new LinkedHashSet<>();
        if (body.view() != null) selected.addAll(body.view());
        if (body.create() != null) selected.addAll(body.create());
        if (body.edit() != null) selected.addAll(body.edit());
        if (body.delete() != null) selected.addAll(body.delete());
        visibility.save(body.ownerId(), body.viewerId(), new ArrayList<>(selected));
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

    private static String moduleLabel(String module) {
        StringBuilder label = new StringBuilder();
        for (String word : module.split("_")) {
            if (label.length() > 0) label.append(' ');
            label.append(word.charAt(0)).append(word.substring(1).toLowerCase(java.util.Locale.ROOT));
        }
        return label.toString();
    }
}
