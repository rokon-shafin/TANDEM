package com.tandem.service;

import com.tandem.model.MemberDataVisibility;
import com.tandem.model.SharingPermission;
import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.MemberDataVisibilityRepository;
import com.tandem.repository.SharingPermissionRepository;
import com.tandem.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

/**
 * Legacy per-module visibility rules (owner -&gt; viewer) consulted by the
 * module endpoints and their queries.
 *
 * <p>These rules and the newer sharing permission matrix
 * ({@link SharingService}) used to be two disjoint systems: granting TASKS
 * in the sharing matrix changed nothing on the task endpoints, and a rule
 * saved here was invisible in the matrix — one account simply could not see
 * the other's data with no explanation. They are now kept in step both
 * ways for the shared categories (TASKS, PLANNER, CALENDAR, FOCUS, HABITS):
 * saving here mirrors into {@code sharing_permission}, and
 * {@link SharingService#setPermission} mirrors back into this table.
 *
 * <p>Pairs involving the Master Admin have no row here. The admin sees a
 * member who completed sharing onboarding, and the admin's own data reaches
 * a member only through an explicit sharing grant; {@link #mayView} and
 * {@link #save} translate those cases onto the sharing matrix instead of
 * refusing them.
 */
@Service
public class MemberDataVisibilityService {
    public static final List<String> MODULES = List.of("TASKS", "GOALS", "PLANNER", "CALENDAR", "ROUTINE", "JOURNAL", "HABITS", "FOCUS", "TIME_TRACKING", "LEARNING", "KNOWLEDGE", "CHALLENGES", "WEEKLY_PLAN", "DAILY_REVIEW", "ACHIEVEMENTS");
    private final MemberDataVisibilityRepository permissions;
    private final SharingPermissionRepository sharingPermissions;
    private final UserAccountRepository users;
    public MemberDataVisibilityService(MemberDataVisibilityRepository permissions,
                                       SharingPermissionRepository sharingPermissions,
                                       UserAccountRepository users) {
        this.permissions = permissions;
        this.sharingPermissions = sharingPermissions;
        this.users = users;
    }

    /** The sharing category for a module name, when the module is one of the shared categories. */
    public static Optional<SharingType> sharingTypeFor(String module) {
        if (module == null) return Optional.empty();
        return switch (module.toUpperCase()) {
            case "TASKS" -> Optional.of(SharingType.TASKS);
            case "PLANNER" -> Optional.of(SharingType.PLANNER);
            case "CALENDAR" -> Optional.of(SharingType.CALENDAR);
            case "FOCUS" -> Optional.of(SharingType.FOCUS);
            case "HABITS" -> Optional.of(SharingType.HABITS);
            default -> Optional.empty();
        };
    }

    @Transactional(readOnly = true)
    public boolean mayView(UserAccount owner, UserAccount viewer, String module, boolean legacyVisible) {
        if (owner.getId().equals(viewer.getId())) return true;
        if (viewer.getRole() == UserAccount.Role.MASTER_ADMIN) return true;
        Optional<SharingType> type = sharingTypeFor(module);
        if (owner.getRole() == UserAccount.Role.MASTER_ADMIN) {
            // The admin's own shared-category data reaches a member only by
            // explicit grant; other modules keep their legacy behaviour.
            return type.map(t -> sharingAllowed(viewer.getId(), owner.getId(), t))
                    .orElse(legacyVisible);
        }
        // An explicit sharing grant/revoke for a shared category wins over
        // the legacy default, so the matrix the admin edits is authoritative.
        if (type.isPresent()) {
            Optional<SharingPermission> grant = sharingPermissions.findById(
                    new SharingPermission.Id(viewer.getId(), owner.getId(), type.get()));
            if (grant.isPresent()) return grant.get().isAllowed();
        }
        // An explicit Admin rule is the module-level source of truth. With no
        // rule, retain the application's existing visibility behavior.
        return permissions.findByOwnerIdAndViewerIdAndModule(owner.getId(), viewer.getId(), module.toUpperCase())
                .map(MemberDataVisibility::isCanView).orElse(legacyVisible);
    }

    private boolean sharingAllowed(Long viewerId, Long subjectId, SharingType type) {
        return sharingPermissions.findById(new SharingPermission.Id(viewerId, subjectId, type))
                .map(SharingPermission::isAllowed).orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean configured(Long owner, Long viewer, String module) {
        Optional<SharingType> type = sharingTypeFor(module);
        if (type.isPresent() && sharingAllowed(viewer, owner, type.get())) return true;
        return permissions.findByOwnerIdAndViewerIdAndModule(owner, viewer, module)
                .map(MemberDataVisibility::isCanView).orElse(false);
    }

    @Transactional(readOnly = true) public List<MemberDataVisibility> all() { return permissions.findAllByOrderByOwnerIdAscViewerIdAscModuleAsc(); }
    @Transactional(readOnly = true) public List<MemberDataVisibility> pair(Long owner, Long viewer) {
        return all().stream().filter(rule -> rule.getOwner().getId().equals(owner) && rule.getViewer().getId().equals(viewer)).toList();
    }

    /**
     * Saves the selected modules for one owner/viewer pair. Shared
     * categories are mirrored into the sharing matrix; when either side is
     * the Master Admin only the matrix is written (the admin's own data is
     * shared by grant, and the admin needs no grant to view a member).
     */
    @Transactional public void save(Long ownerId, Long viewerId, List<String> selected) {
        if (ownerId.equals(viewerId)) throw new IllegalArgumentException("An owner does not need a visibility rule for their own data.");
        UserAccount owner = users.findById(ownerId).orElseThrow(), viewer = users.findById(viewerId).orElseThrow();
        List<String> allowed = selected == null ? List.of()
                : selected.stream().map(String::toUpperCase).filter(MODULES::contains).distinct().toList();
        boolean adminPair = owner.getRole() == UserAccount.Role.MASTER_ADMIN
                || viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        for (String module : MODULES) {
            boolean canView = allowed.contains(module);
            if (!adminPair) {
                MemberDataVisibility entry = permissions.findByOwnerIdAndViewerIdAndModule(ownerId, viewerId, module)
                        .orElseGet(() -> new MemberDataVisibility(owner, viewer, module, false));
                entry.setCanView(canView);
                permissions.save(entry);
            }
            sharingTypeFor(module).ifPresent(type -> {
                SharingPermission.Id id = new SharingPermission.Id(viewerId, ownerId, type);
                SharingPermission grant = sharingPermissions.findById(id)
                        .orElseGet(() -> new SharingPermission(viewerId, ownerId, type, canView, null));
                grant.update(canView, grant.getUpdatedBy());
                sharingPermissions.save(grant);
            });
        }
    }
}
