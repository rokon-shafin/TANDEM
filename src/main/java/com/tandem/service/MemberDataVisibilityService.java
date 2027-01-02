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
 * ways for every workspace module:
 * saving here mirrors into {@code sharing_permission}, and
 * {@link SharingService#setPermission} mirrors back into this table.
 *
 * <p>Every cross-account pair has an explicit legacy row, including pairs
 * involving the Master Admin. Missing rows deny member access. The Master
 * Admin keeps their existing read/write override.
 */
@Service
public class MemberDataVisibilityService {
    public enum Operation { VIEW, CREATE, EDIT, DELETE }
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
            case "GOALS" -> Optional.of(SharingType.GOALS);
            case "PLANNER" -> Optional.of(SharingType.PLANNER);
            case "CALENDAR" -> Optional.of(SharingType.CALENDAR);
            case "ROUTINE" -> Optional.of(SharingType.ROUTINE);
            case "JOURNAL" -> Optional.of(SharingType.JOURNAL);
            case "FOCUS" -> Optional.of(SharingType.FOCUS);
            case "HABITS" -> Optional.of(SharingType.HABITS);
            case "TIME_TRACKING" -> Optional.of(SharingType.TIME_TRACKING);
            case "LEARNING" -> Optional.of(SharingType.LEARNING);
            case "KNOWLEDGE" -> Optional.of(SharingType.KNOWLEDGE);
            case "CHALLENGES" -> Optional.of(SharingType.CHALLENGES);
            case "WEEKLY_PLAN" -> Optional.of(SharingType.WEEKLY_PLAN);
            case "DAILY_REVIEW" -> Optional.of(SharingType.DAILY_REVIEW);
            case "ACHIEVEMENTS" -> Optional.of(SharingType.ACHIEVEMENTS);
            default -> Optional.empty();
        };
    }

    @Transactional(readOnly = true)
    public boolean mayView(UserAccount owner, UserAccount viewer, String module, boolean legacyVisible) {
        if (owner.getId().equals(viewer.getId())) return true;
        if (viewer.getRole() == UserAccount.Role.MASTER_ADMIN) return true;
        Optional<SharingType> type = sharingTypeFor(module);
        // An explicit sharing grant/revoke wins over legacy rows. Legacy
        // positive rows remain valid explicit grants for migrated data.
        if (type.isPresent()) {
            Optional<SharingPermission> grant = sharingPermissions.findById(
                    new SharingPermission.Id(viewer.getId(), owner.getId(), type.get()));
            if (grant.isPresent()) return grant.get().isAllowed();
        }
        // An explicit Admin rule is the module-level source of truth. Missing
        // rows deny cross-account access; only the owner and Master Admin have
        // an unconditional view override above.
        return permissions.findByOwnerIdAndViewerIdAndModule(owner.getId(), viewer.getId(), module.toUpperCase())
                .map(MemberDataVisibility::isCanView).orElse(false);
    }

    /** Effective per-module operation rights. New members retain owner access
     * until an Admin saves an explicit self row; cross-account writes default
     * denied and Create is never granted against another account's records. */
    @Transactional(readOnly = true)
    public boolean allows(UserAccount owner, UserAccount viewer, String module, Operation operation) {
        if (owner == null || viewer == null || module == null || operation == null) return false;
        if (viewer.getRole() == UserAccount.Role.MASTER_ADMIN) return true;
        boolean self = owner.getId() != null && owner.getId().equals(viewer.getId());
        if (operation == Operation.VIEW) return self || mayView(owner, viewer, module, false);
        if (operation == Operation.CREATE && !self) return false;
        Optional<MemberDataVisibility> configured = permissions.findByOwnerIdAndViewerIdAndModule(
                owner.getId(), viewer.getId(), module.toUpperCase());
        if (configured.isEmpty()) return self;
        MemberDataVisibility access = configured.get();
        return switch (operation) {
            case VIEW -> self || access.isCanView();
            case CREATE -> access.isCanCreate();
            case EDIT -> access.isCanEdit();
            case DELETE -> access.isCanDelete();
        };
    }

    /** Delete is a destructive cross-module capability and is never implied by ownership. */
    @Transactional(readOnly = true)
    public boolean allowsDeleteWhenExplicitlyGranted(UserAccount owner, UserAccount actor, String module) {
        if (owner == null || actor == null || module == null) return false;
        if (actor.getRole() == UserAccount.Role.MASTER_ADMIN) return true;
        return permissions.findByOwnerIdAndViewerIdAndModule(owner.getId(), actor.getId(), module.toUpperCase())
                .map(MemberDataVisibility::isCanDelete).orElse(false);
    }

    private boolean sharingAllowed(Long viewerId, Long subjectId, SharingType type) {
        return sharingPermissions.findById(new SharingPermission.Id(viewerId, subjectId, type))
                .map(SharingPermission::isAllowed).orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean configured(Long owner, Long viewer, String module) {
        Optional<SharingType> type = sharingTypeFor(module);
        if (type.isPresent()) {
            Optional<SharingPermission> grant = sharingPermissions.findById(
                    new SharingPermission.Id(viewer, owner, type.get()));
            if (grant.isPresent()) return grant.get().isAllowed();
        }
        return permissions.findByOwnerIdAndViewerIdAndModule(owner, viewer, module)
                .map(MemberDataVisibility::isCanView).orElse(false);
    }

    @Transactional(readOnly = true) public List<MemberDataVisibility> all() { return permissions.findAllByOrderByOwnerIdAscViewerIdAscModuleAsc(); }
    @Transactional(readOnly = true) public List<MemberDataVisibility> pair(Long owner, Long viewer) {
        return all().stream().filter(rule -> rule.getOwner().getId().equals(owner) && rule.getViewer().getId().equals(viewer)).toList();
    }

    /**
     * Saves the selected modules for one owner/viewer pair. Shared
     * categories are mirrored into the sharing matrix. The same explicit
     * view value is stored in the legacy table so older module queries apply
     * the same permission boundary.
     */
    @Transactional public void save(Long ownerId, Long viewerId, List<String> selected) {
        UserAccount owner = users.findById(ownerId).orElseThrow(), viewer = users.findById(viewerId).orElseThrow();
        List<String> allowedView = selectedModules(selected);
        for (String module : MODULES) {
            boolean canView = ownerId.equals(viewerId) || allowedView.contains(module);
            MemberDataVisibility entry = permissions.findByOwnerIdAndViewerIdAndModule(ownerId, viewerId, module)
                    .orElseGet(() -> new MemberDataVisibility(owner, viewer, module, false));
            // This form edits View only. Keep other grants while View remains; revoke
            // every dependent operation when the module itself is no longer visible.
            entry.setPermissions(canView, canView && entry.isCanCreate(), canView && entry.isCanEdit(), canView && entry.isCanDelete());
            permissions.save(entry);
            if (!ownerId.equals(viewerId)) sharingTypeFor(module).ifPresent(type -> {
                SharingPermission.Id id = new SharingPermission.Id(viewerId, ownerId, type);
                SharingPermission grant = sharingPermissions.findById(id)
                        .orElseGet(() -> new SharingPermission(viewerId, ownerId, type, canView, null));
                grant.update(canView, grant.getUpdatedBy());
                sharingPermissions.save(grant);
            });
        }
    }

    @Transactional public void savePermissions(Long ownerId, Long viewerId, List<String> view,
                                               List<String> create, List<String> edit, List<String> delete) {
        UserAccount owner = users.findById(ownerId).orElseThrow(), viewer = users.findById(viewerId).orElseThrow();
        if (!ownerId.equals(viewerId) && create != null && !create.isEmpty()) {
            throw new IllegalArgumentException("Create permission applies only to the viewer's own account.");
        }
        List<String> allowedView = selectedModules(view);
        List<String> allowedCreate = selectedModules(create);
        List<String> allowedEdit = selectedModules(edit);
        List<String> allowedDelete = selectedModules(delete);
        for (String module : MODULES) {
            boolean canView = ownerId.equals(viewerId) || allowedView.contains(module);
            boolean canCreate = allowedCreate.contains(module);
            boolean canEdit = allowedEdit.contains(module);
            boolean canDelete = allowedDelete.contains(module);
            MemberDataVisibility entry = permissions.findByOwnerIdAndViewerIdAndModule(ownerId, viewerId, module)
                    .orElseGet(() -> new MemberDataVisibility(owner, viewer, module, false));
            entry.setPermissions(canView, canCreate, canEdit, canDelete);
            permissions.save(entry);
            if (!ownerId.equals(viewerId)) sharingTypeFor(module).ifPresent(type -> {
                SharingPermission.Id id = new SharingPermission.Id(viewerId, ownerId, type);
                SharingPermission grant = sharingPermissions.findById(id)
                        .orElseGet(() -> new SharingPermission(viewerId, ownerId, type, canView, null));
                grant.update(canView, grant.getUpdatedBy());
                sharingPermissions.save(grant);
            });
        }
    }

    private static List<String> selectedModules(List<String> selected) {
        return selected == null ? List.of()
                : selected.stream().map(value -> value.toUpperCase(java.util.Locale.ROOT))
                .filter(MODULES::contains).distinct().toList();
    }
}
