package com.tandem.service;

import com.tandem.model.MemberDataVisibility;
import com.tandem.model.SharingPermission;
import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.MemberDataVisibilityRepository;
import com.tandem.repository.SharingPermissionRepository;
import com.tandem.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The legacy module-visibility rules and the sharing permission matrix
 * must agree: a grant or revoke in either one is honoured by the other,
 * and the Master Admin's own data reaches a member only by grant.
 */
class MemberDataVisibilityServiceTest {

    private static UserAccount user(long id, UserAccount.Role role) {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        return user;
    }

    @Test
    void adminOwnSharedCategoryNeedsExplicitGrant() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingPermissionRepository sharing = mock(SharingPermissionRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(
                visibility, sharing, mock(UserAccountRepository.class));
        UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
        UserAccount member = user(2L, UserAccount.Role.USER);

        when(sharing.findById(new SharingPermission.Id(2L, 1L, SharingType.TASKS)))
                .thenReturn(Optional.empty());
        // Legacy default would have shown the admin's non-hidden tasks.
        assertFalse(service.mayView(admin, member, "TASKS", true));

        when(sharing.findById(new SharingPermission.Id(2L, 1L, SharingType.TASKS)))
                .thenReturn(Optional.of(new SharingPermission(2L, 1L, SharingType.TASKS, true, 1L)));
        assertTrue(service.mayView(admin, member, "TASKS", false));
    }

    @Test
    void missingModuleGrantDeniesEvenWhenLegacyRecordFlagSaysVisible() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingPermissionRepository sharing = mock(SharingPermissionRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(
                visibility, sharing, mock(UserAccountRepository.class));
        UserAccount owner = user(3L, UserAccount.Role.USER);
        UserAccount viewer = user(2L, UserAccount.Role.USER);

        when(sharing.findById(any())).thenReturn(Optional.empty());
        when(visibility.findByOwnerIdAndViewerIdAndModule(3L, 2L, "ROUTINE"))
                .thenReturn(Optional.empty());

        assertFalse(service.mayView(owner, viewer, "ROUTINE", true));
    }

    @Test
    void explicitLegacyModuleGrantStillAllowsReading() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingPermissionRepository sharing = mock(SharingPermissionRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(
                visibility, sharing, mock(UserAccountRepository.class));
        UserAccount owner = user(3L, UserAccount.Role.USER);
        UserAccount viewer = user(2L, UserAccount.Role.USER);
        when(sharing.findById(any())).thenReturn(Optional.empty());
        when(visibility.findByOwnerIdAndViewerIdAndModule(3L, 2L, "ROUTINE"))
                .thenReturn(Optional.of(new MemberDataVisibility(owner, viewer, "ROUTINE", true)));

        assertTrue(service.mayView(owner, viewer, "ROUTINE", false));
    }

    @Test
    void createIsSelfOnlyAndEditDeleteAreIndependent() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingPermissionRepository sharing = mock(SharingPermissionRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(
                visibility, sharing, mock(UserAccountRepository.class));
        UserAccount owner = user(3L, UserAccount.Role.USER);
        UserAccount viewer = user(2L, UserAccount.Role.USER);
        MemberDataVisibility grants = new MemberDataVisibility(owner, viewer, "TASKS", true);
        grants.setPermissions(true, true, false, true);
        when(visibility.findByOwnerIdAndViewerIdAndModule(3L, 2L, "TASKS"))
                .thenReturn(Optional.of(grants));
        when(visibility.findByOwnerIdAndViewerIdAndModule(2L, 2L, "TASKS"))
                .thenReturn(Optional.empty());

        assertTrue(service.allows(owner, viewer, "TASKS", MemberDataVisibilityService.Operation.VIEW));
        assertFalse(service.allows(owner, viewer, "TASKS", MemberDataVisibilityService.Operation.CREATE));
        assertFalse(service.allows(owner, viewer, "TASKS", MemberDataVisibilityService.Operation.EDIT));
        assertTrue(service.allows(owner, viewer, "TASKS", MemberDataVisibilityService.Operation.DELETE));
        assertTrue(service.allows(viewer, viewer, "TASKS", MemberDataVisibilityService.Operation.CREATE));
    }

    @Test
    void sharingRevokeOverridesLegacyVisibility() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingPermissionRepository sharing = mock(SharingPermissionRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(
                visibility, sharing, mock(UserAccountRepository.class));
        UserAccount owner = user(3L, UserAccount.Role.USER);
        UserAccount viewer = user(2L, UserAccount.Role.USER);

        when(sharing.findById(new SharingPermission.Id(2L, 3L, SharingType.PLANNER)))
                .thenReturn(Optional.of(new SharingPermission(2L, 3L, SharingType.PLANNER, false, 1L)));
        assertFalse(service.mayView(owner, viewer, "PLANNER", true));

        when(sharing.findById(new SharingPermission.Id(2L, 3L, SharingType.PLANNER)))
                .thenReturn(Optional.of(new SharingPermission(2L, 3L, SharingType.PLANNER, true, 1L)));
        assertTrue(service.mayView(owner, viewer, "PLANNER", false));
    }

    @Test
    void saveMirrorsSharedCategoriesIntoSharingMatrix() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingPermissionRepository sharing = mock(SharingPermissionRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(
                visibility, sharing, users);
        UserAccount owner = user(3L, UserAccount.Role.USER);
        UserAccount viewer = user(2L, UserAccount.Role.USER);
        when(users.findById(3L)).thenReturn(Optional.of(owner));
        when(users.findById(2L)).thenReturn(Optional.of(viewer));
        when(visibility.findByOwnerIdAndViewerIdAndModule(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(sharing.findById(any())).thenReturn(Optional.empty());

        service.save(3L, 2L, List.of("TASKS", "HABITS", "JOURNAL"));

        ArgumentCaptor<SharingPermission> grants = ArgumentCaptor.forClass(SharingPermission.class);
        verify(sharing, times(MemberDataVisibilityService.MODULES.size())).save(grants.capture());
        var byType = new java.util.HashMap<SharingType, Boolean>();
        for (SharingPermission grant : grants.getAllValues()) {
            assertEquals(2L, grant.getViewerId());
            assertEquals(3L, grant.getSubjectId());
            byType.put(grant.getType(), grant.isAllowed());
        }
        assertEquals(Boolean.TRUE, byType.get(SharingType.TASKS));
        assertEquals(Boolean.TRUE, byType.get(SharingType.HABITS));
        assertEquals(Boolean.FALSE, byType.get(SharingType.PLANNER));
        assertEquals(Boolean.FALSE, byType.get(SharingType.CALENDAR));
        assertEquals(Boolean.FALSE, byType.get(SharingType.FOCUS));
        assertEquals(Boolean.TRUE, byType.get(SharingType.JOURNAL));
        // Legacy rows are still written for every module.
        verify(visibility, times(MemberDataVisibilityService.MODULES.size()))
                .save(any(MemberDataVisibility.class));
    }

    @Test
    void saveWithAdminOwnerSharesAdminDataByGrant() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingPermissionRepository sharing = mock(SharingPermissionRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(
                visibility, sharing, users);
        UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
        UserAccount viewer = user(2L, UserAccount.Role.USER);
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.findById(2L)).thenReturn(Optional.of(viewer));
        when(sharing.findById(any())).thenReturn(Optional.empty());

        // Previously this threw "managed by the administrator role".
        service.save(1L, 2L, List.of("TASKS", "PLANNER"));

        ArgumentCaptor<SharingPermission> grants = ArgumentCaptor.forClass(SharingPermission.class);
        verify(sharing, times(MemberDataVisibilityService.MODULES.size())).save(grants.capture());
        assertTrue(grants.getAllValues().stream()
                .anyMatch(g -> g.getType() == SharingType.TASKS && g.isAllowed()
                        && g.getViewerId().equals(2L) && g.getSubjectId().equals(1L)));
        verify(visibility, times(MemberDataVisibilityService.MODULES.size())).save(any(MemberDataVisibility.class));
    }

    @Test
    void viewOnlySavePreservesCrudWhileViewRemainsAndClearsThemWhenRevoked() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingPermissionRepository sharing = mock(SharingPermissionRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(visibility, sharing, users);
        UserAccount owner = user(3L, UserAccount.Role.USER), viewer = user(2L, UserAccount.Role.USER);
        when(users.findById(3L)).thenReturn(Optional.of(owner));
        when(users.findById(2L)).thenReturn(Optional.of(viewer));
        when(sharing.findById(any())).thenReturn(Optional.empty());
        when(visibility.findByOwnerIdAndViewerIdAndModule(any(), any(), any())).thenAnswer(call -> {
            String module = call.getArgument(2);
            MemberDataVisibility row = new MemberDataVisibility(owner, viewer, module, true);
            row.setPermissions(true, true, true, true);
            return Optional.of(row);
        });

        service.save(3L, 2L, List.of("TASKS"));

        ArgumentCaptor<MemberDataVisibility> rows = ArgumentCaptor.forClass(MemberDataVisibility.class);
        verify(visibility, times(MemberDataVisibilityService.MODULES.size())).save(rows.capture());
        MemberDataVisibility tasks = rows.getAllValues().stream().filter(r -> r.getModule().equals("TASKS")).findFirst().orElseThrow();
        assertTrue(tasks.isCanView());
        assertTrue(tasks.isCanCreate());
        assertTrue(tasks.isCanEdit());
        assertTrue(tasks.isCanDelete());
        MemberDataVisibility goals = rows.getAllValues().stream().filter(r -> r.getModule().equals("GOALS")).findFirst().orElseThrow();
        assertFalse(goals.isCanView());
        assertFalse(goals.isCanCreate());
        assertFalse(goals.isCanEdit());
        assertFalse(goals.isCanDelete());
    }

    @Test
    void deleteRequiresExplicitGrantExceptForMasterAdmin() {
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        MemberDataVisibilityService service = new MemberDataVisibilityService(
                visibility, mock(SharingPermissionRepository.class), mock(UserAccountRepository.class));
        UserAccount owner = user(3L, UserAccount.Role.USER);
        UserAccount member = user(2L, UserAccount.Role.USER);
        UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
        when(visibility.findByOwnerIdAndViewerIdAndModule(3L, 2L, "GOALS")).thenReturn(Optional.empty());
        assertFalse(service.allowsDeleteWhenExplicitlyGranted(owner, member, "GOALS"));
        MemberDataVisibility grant = new MemberDataVisibility(owner, member, "GOALS", true);
        grant.setPermissions(true, false, false, true);
        when(visibility.findByOwnerIdAndViewerIdAndModule(3L, 2L, "GOALS")).thenReturn(Optional.of(grant));
        assertTrue(service.allowsDeleteWhenExplicitlyGranted(owner, member, "GOALS"));
        assertTrue(service.allowsDeleteWhenExplicitlyGranted(owner, admin, "GOALS"));
    }
}
