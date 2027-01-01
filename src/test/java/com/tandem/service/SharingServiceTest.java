package com.tandem.service;

import com.tandem.model.LocationPoint;
import com.tandem.model.ScreenTimeApp;
import com.tandem.model.ScreenTimeDay;
import com.tandem.model.SharingConsent;
import com.tandem.model.SharingPermission;
import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.model.MemberDataVisibility;
import com.tandem.repository.LocationPointRepository;
import com.tandem.repository.MemberDataVisibilityRepository;
import com.tandem.repository.ScreenTimeAppRepository;
import com.tandem.repository.ScreenTimeDayRepository;
import com.tandem.repository.SharingConsentRepository;
import com.tandem.repository.SharingPermissionRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SharingServiceTest {
    private static final SharingService.ConsentView BOTH_ON = new SharingService.ConsentView(true, true);
    private static final SharingService.ConsentView BOTH_OFF = SharingService.ConsentView.OFF;
    /** Onboarding completed with both sensitive switches off. */
    private static final SharingService.ConsentView ONBOARDED_OFF =
            new SharingService.ConsentView(false, false, true);

    // ---- pure permission + consent matrix --------------------------------------

    @Test
    void masterAdminSeesConsentingSubjectWithoutAGrant() {
        assertTrue(SharingService.canView(false, true, false, SharingType.LOCATION, BOTH_ON, false));
        assertTrue(SharingService.canView(false, true, false, SharingType.SCREEN_TIME, BOTH_ON, false));
    }

    @Test
    void memberWithoutGrantIsDeniedEvenWhenSubjectConsents() {
        assertFalse(SharingService.canView(false, false, false, SharingType.LOCATION, BOTH_ON, false));
        assertFalse(SharingService.canView(false, false, false, SharingType.SCREEN_TIME, BOTH_ON, false));
    }

    @Test
    void memberWithGrantSeesConsentingSubject() {
        assertTrue(SharingService.canView(false, false, false, SharingType.LOCATION, BOTH_ON, true));
        assertTrue(SharingService.canView(false, false, false, SharingType.SCREEN_TIME, BOTH_ON, true));
    }

    @Test
    void consentOffDeniesEveryoneIncludingMasterAdminAndGrantHolders() {
        assertFalse(SharingService.canView(false, true, false, SharingType.LOCATION, BOTH_OFF, false));
        assertFalse(SharingService.canView(false, true, false, SharingType.SCREEN_TIME, BOTH_OFF, true));
        assertFalse(SharingService.canView(false, false, false, SharingType.LOCATION, BOTH_OFF, true));
        // Each switch gates only its own type.
        SharingService.ConsentView locationOnly = new SharingService.ConsentView(true, false);
        assertTrue(SharingService.canView(false, true, false, SharingType.LOCATION, locationOnly, false));
        assertFalse(SharingService.canView(false, true, false, SharingType.SCREEN_TIME, locationOnly, false));
    }

    @Test
    void selfAlwaysSeesOwnData() {
        assertTrue(SharingService.canView(true, false, false, SharingType.LOCATION, BOTH_OFF, false));
        assertTrue(SharingService.canView(true, false, false, SharingType.SCREEN_TIME, BOTH_OFF, false));
    }

    @Test
    void moduleTypesNeedOnboardingThenAdminOrGrant() {
        for (SharingType type : SharingType.values()) {
            if (type == SharingType.LOCATION || type == SharingType.SCREEN_TIME) continue;
            // Not onboarded: nobody else sees the member, grant or not.
            assertFalse(SharingService.canView(false, true, false, type, BOTH_OFF, false), type.name());
            assertFalse(SharingService.canView(false, false, false, type, BOTH_OFF, true), type.name());
            // Onboarded (sensitive switches may stay off): admin sees all,
            // a member only with an explicit grant.
            assertTrue(SharingService.canView(false, true, false, type, ONBOARDED_OFF, false), type.name());
            assertTrue(SharingService.canView(false, false, false, type, ONBOARDED_OFF, true), type.name());
            assertFalse(SharingService.canView(false, false, false, type, ONBOARDED_OFF, false), type.name());
            // The admin as subject is shared by grant alone, no onboarding row needed.
            assertTrue(SharingService.canView(false, false, true, type, BOTH_OFF, true), type.name());
            assertFalse(SharingService.canView(false, false, true, type, BOTH_OFF, false), type.name());
        }
    }

    @Test
    void viewableTypesReflectConsentOnboardingAndGrants() {
        // Admin viewing an onboarded member with location on, screen time off.
        assertEquals(
                java.util.stream.Stream.concat(java.util.stream.Stream.of(SharingType.LOCATION),
                        java.util.Arrays.stream(SharingType.values())
                                .filter(SharingService::isModuleType)).toList(),
                SharingService.viewableTypes(false, true, false,
                        new SharingService.ConsentView(true, false, true), java.util.Set.of()));
        // Member with only a TASKS grant on the same subject.
        assertEquals(List.of(SharingType.TASKS),
                SharingService.viewableTypes(false, false, false,
                        new SharingService.ConsentView(true, false, true),
                        java.util.Set.of(SharingType.TASKS)));
        // Not onboarded: nothing, even for the admin.
        assertEquals(List.of(),
                SharingService.viewableTypes(false, true, false, BOTH_OFF, java.util.Set.of()));
    }

    @Test
    void newMemberFeatureDefaultsNeverBlockSharing() {
        assertEquals("ALL", FeatureAccessService.ensureSharingModules(null));
        assertEquals("ALL", FeatureAccessService.ensureSharingModules(""));
        assertEquals("ALL", FeatureAccessService.ensureSharingModules("ALL"));
        String explicit = FeatureAccessService.ensureSharingModules("TASKS,PLANNER");
        assertTrue(explicit.contains("LOCATION"), explicit);
        assertTrue(explicit.contains("SCREEN_TIME"), explicit);
        assertTrue(explicit.contains("TASKS"), explicit);
        // Unknown names are dropped, not fatal.
        assertTrue(FeatureAccessService.ensureSharingModules("TASKS,NOPE").contains("LOCATION"));
    }

    @Test
    void sharingDataRoutesNeedTheMatchingModuleGrant() {
        FeatureAccessService featureAccess = new FeatureAccessService();
        assertEquals(FeatureAccessService.Feature.LOCATION,
                featureAccess.requiredForApiPath("/api/v1/sharing/location").orElseThrow());
        assertEquals(FeatureAccessService.Feature.LOCATION,
                featureAccess.requiredForApiPath("/api/v1/sharing/location/live").orElseThrow());
        assertEquals(FeatureAccessService.Feature.LOCATION,
                featureAccess.requiredForApiPath("/api/v1/sharing/location/history").orElseThrow());
        assertEquals(FeatureAccessService.Feature.SCREEN_TIME,
                featureAccess.requiredForApiPath("/api/v1/sharing/screen-time").orElseThrow());
    }

    @Test
    void consentAndPermissionManagementStayReachableWithoutModuleGrants() {
        // A member whose LOCATION/SCREEN_TIME module was revoked must still be
        // able to pause/stop sharing; the admin must still manage grants.
        FeatureAccessService featureAccess = new FeatureAccessService();
        assertTrue(featureAccess.requiredForApiPath("/api/v1/sharing/me").isEmpty());
        assertTrue(featureAccess.requiredForApiPath("/api/v1/sharing/me/consent").isEmpty());
        assertTrue(featureAccess.requiredForApiPath("/api/v1/sharing/permissions").isEmpty());
        // The member picker and unified member-data reads are gated by
        // consent + grant, not module access.
        assertTrue(featureAccess.requiredForApiPath("/api/v1/sharing/members").isEmpty());
        assertTrue(featureAccess.requiredForApiPath("/api/v1/sharing/members/2/data").isEmpty());
    }

    @Test
    void locationAndScreenTimeArePublishedModuleFeatures() {
        // GET /api/v1/access publishes options() + enabledIds(); the Android
        // More modules key off these ids.
        FeatureAccessService featureAccess = new FeatureAccessService();
        assertEquals("LOCATION", FeatureAccessService.Feature.LOCATION.id());
        assertEquals("SCREEN_TIME", FeatureAccessService.Feature.SCREEN_TIME.id());
        assertTrue(featureAccess.options().stream()
                .anyMatch(option -> option.id().equals("LOCATION")));
        assertTrue(featureAccess.options().stream()
                .anyMatch(option -> option.id().equals("SCREEN_TIME")));

        UserAccount member = new UserAccount();
        member.setFeatureAccess("TASKS");
        assertFalse(featureAccess.enabled(member, FeatureAccessService.Feature.LOCATION));
        assertFalse(featureAccess.enabled(member, FeatureAccessService.Feature.SCREEN_TIME));
        member.setFeatureAccess(featureAccess.encode(List.of("LOCATION", "SCREEN_TIME")));
        assertTrue(featureAccess.enabled(member, FeatureAccessService.Feature.LOCATION));
        assertTrue(featureAccess.enabled(member, FeatureAccessService.Feature.SCREEN_TIME));

        UserAccount admin = new UserAccount();
        admin.setRole(UserAccount.Role.MASTER_ADMIN);
        admin.setFeatureAccess("");
        assertTrue(featureAccess.enabled(admin, FeatureAccessService.Feature.LOCATION));
        assertTrue(featureAccess.enabled(admin, FeatureAccessService.Feature.SCREEN_TIME));
    }

    // ---- service-level checks against mocked repositories ------------------------

    private SharingService service(SharingConsentRepository consents,
                                   SharingPermissionRepository permissions,
                                   LocationPointRepository locations,
                                   ScreenTimeDayRepository days,
                                   ScreenTimeAppRepository apps) {
        return new SharingService(consents, permissions, locations, days, apps,
                mock(AuditLogRepository.class), mock(MemberDataVisibilityRepository.class));
    }

    private static UserAccount user(long id, UserAccount.Role role) {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        return user;
    }

    @Test
    void adminSharingOwnDataNeedsConsentAndMemberGrant() {
        SharingConsentRepository consents = mock(SharingConsentRepository.class);
        SharingPermissionRepository permissions = mock(SharingPermissionRepository.class);
        SharingService service = service(consents, permissions, mock(LocationPointRepository.class),
                mock(ScreenTimeDayRepository.class), mock(ScreenTimeAppRepository.class));

        UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
        UserAccount member = user(2L, UserAccount.Role.USER);
        Long adminId = admin.getId();
        Long memberId = member.getId();

        // Admin consents to share their own location; no grant yet -> denied.
        when(consents.findById(adminId)).thenReturn(Optional.of(new SharingConsent(adminId, true, false)));
        when(permissions.findById(new SharingPermission.Id(memberId, adminId, SharingType.LOCATION)))
                .thenReturn(Optional.empty());
        assertFalse(service.canView(member, admin, SharingType.LOCATION));

        // Admin grants the member sight of the admin's location -> allowed.
        when(permissions.findById(new SharingPermission.Id(memberId, adminId, SharingType.LOCATION)))
                .thenReturn(Optional.of(new SharingPermission(memberId, adminId, SharingType.LOCATION, true, adminId)));
        assertTrue(service.canView(member, admin, SharingType.LOCATION));

        // Admin turns consent off -> the grant no longer helps.
        when(consents.findById(adminId)).thenReturn(Optional.of(new SharingConsent(adminId, false, false)));
        assertFalse(service.canView(member, admin, SharingType.LOCATION));
    }

    @Test
    void memberWithoutGrantIsDeniedAtServiceLevelAndAdminNeedsConsent() {
        SharingConsentRepository consents = mock(SharingConsentRepository.class);
        SharingPermissionRepository permissions = mock(SharingPermissionRepository.class);
        SharingService service = service(consents, permissions, mock(LocationPointRepository.class),
                mock(ScreenTimeDayRepository.class), mock(ScreenTimeAppRepository.class));

        UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
        UserAccount member = user(2L, UserAccount.Role.USER);
        UserAccount subject = user(3L, UserAccount.Role.USER);
        Long memberId = member.getId();
        Long subjectId = subject.getId();

        when(consents.findById(subjectId)).thenReturn(Optional.of(new SharingConsent(subjectId, true, true)));
        when(permissions.findById(new SharingPermission.Id(memberId, subjectId, SharingType.LOCATION)))
                .thenReturn(Optional.empty());
        assertFalse(service.canView(member, subject, SharingType.LOCATION));
        assertTrue(service.canView(admin, subject, SharingType.LOCATION));

        when(consents.findById(subjectId)).thenReturn(Optional.empty());
        assertFalse(service.canView(admin, subject, SharingType.LOCATION));
        assertFalse(service.canView(admin, subject, SharingType.SCREEN_TIME));
    }

    @Test
    void locationUploadPrunesPointsOlderThanThirtyDays() {
        LocationPointRepository locations = mock(LocationPointRepository.class);
        SharingService service = service(mock(SharingConsentRepository.class),
                mock(SharingPermissionRepository.class), locations,
                mock(ScreenTimeDayRepository.class), mock(ScreenTimeAppRepository.class));

        Instant before = Instant.now();
        int accepted = service.saveLocationPoints(7L, List.of(
                new SharingService.LocationInput(23.81, 90.41, 12.0, 80, Instant.now())));
        Instant after = Instant.now();

        assertEquals(1, accepted);
        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(locations).saveAll(any());
        verify(locations).deleteByUserIdAndRecordedAtBefore(eq(7L), cutoff.capture());
        assertFalse(cutoff.getValue().isBefore(before.minus(30, ChronoUnit.DAYS)));
        assertFalse(cutoff.getValue().isAfter(after.minus(30, ChronoUnit.DAYS)));
    }

    @Test
    void screenTimeUploadUpsertsDayAndAppRows() {
        ScreenTimeDayRepository days = mock(ScreenTimeDayRepository.class);
        ScreenTimeAppRepository apps = mock(ScreenTimeAppRepository.class);
        SharingService service = service(mock(SharingConsentRepository.class),
                mock(SharingPermissionRepository.class), mock(LocationPointRepository.class), days, apps);

        LocalDate date = LocalDate.of(2026, 12, 28);
        ScreenTimeDay existingDay = new ScreenTimeDay(7L, date, 100, 5);
        ScreenTimeApp existingApp = new ScreenTimeApp(7L, date, "com.example.app", "Example", 40);
        when(days.findById(new ScreenTimeDay.Id(7L, date))).thenReturn(Optional.of(existingDay));
        when(apps.findById(new ScreenTimeApp.Id(7L, date, "com.example.app")))
                .thenReturn(Optional.of(existingApp));
        when(apps.findById(new ScreenTimeApp.Id(7L, date, "com.example.new")))
                .thenReturn(Optional.empty());

        SharingService.ScreenTimeDayView saved = service.saveScreenTime(7L,
                new SharingService.ScreenTimeInput(date, 180, 9, List.of(
                        new SharingService.ScreenTimeAppInput("com.example.app", "Example", 75),
                        new SharingService.ScreenTimeAppInput("com.example.new", "New", 20))));

        assertEquals(180, existingDay.getTotalMinutes());
        assertEquals(9, existingDay.getUnlocks());
        assertEquals(75, existingApp.getMinutes());
        assertEquals(2, saved.apps().size());
        verify(days).save(existingDay);
        verify(apps).save(existingApp);
        verify(apps, times(2)).save(any(ScreenTimeApp.class));
    }

    @Test
    void historyReturnsAscendingOrder() {
        LocationPointRepository locations = mock(LocationPointRepository.class);
        SharingService service = service(mock(SharingConsentRepository.class),
                mock(SharingPermissionRepository.class), locations,
                mock(ScreenTimeDayRepository.class), mock(ScreenTimeAppRepository.class));

        Instant since = Instant.now().minus(24, ChronoUnit.HOURS);
        LocationPoint newer = new LocationPoint(7L, 23.82, 90.42, null, null, since.plus(2, ChronoUnit.HOURS));
        LocationPoint older = new LocationPoint(7L, 23.81, 90.41, null, null, since.plus(1, ChronoUnit.HOURS));
        when(locations.findByUserIdAndRecordedAtGreaterThanEqualOrderByRecordedAtDescIdDesc(
                eq(7L), eq(since), any())).thenReturn(List.of(newer, older));

        List<LocationPoint> history = service.history(7L, since);
        assertEquals(List.of(older, newer), history);
    }

    @Test
    void grantAndRevokeMirrorIntoLegacyVisibility() {
        SharingPermissionRepository permissions = mock(SharingPermissionRepository.class);
        MemberDataVisibilityRepository visibility = mock(MemberDataVisibilityRepository.class);
        SharingService service = new SharingService(mock(SharingConsentRepository.class), permissions,
                mock(LocationPointRepository.class), mock(ScreenTimeDayRepository.class),
                mock(ScreenTimeAppRepository.class), mock(AuditLogRepository.class), visibility);

        UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
        UserAccount viewer = user(2L, UserAccount.Role.USER);
        UserAccount subject = user(3L, UserAccount.Role.USER);
        when(permissions.findById(any())).thenReturn(Optional.empty());
        when(visibility.findByOwnerIdAndViewerIdAndModule(3L, 2L, "TASKS"))
                .thenReturn(Optional.empty());

        service.setPermission(admin, viewer, subject, SharingType.TASKS, true);
        ArgumentCaptor<MemberDataVisibility> mirrored =
                ArgumentCaptor.forClass(MemberDataVisibility.class);
        verify(visibility).save(mirrored.capture());
        assertEquals("TASKS", mirrored.getValue().getModule());
        assertTrue(mirrored.getValue().isCanView());
        assertEquals(3L, mirrored.getValue().getOwner().getId());
        assertEquals(2L, mirrored.getValue().getViewer().getId());

        // Revoking flips the legacy rule too, so module endpoints hide it.
        MemberDataVisibility existing = mirrored.getValue();
        when(visibility.findByOwnerIdAndViewerIdAndModule(3L, 2L, "TASKS"))
                .thenReturn(Optional.of(existing));
        service.setPermission(admin, viewer, subject, SharingType.TASKS, false);
        assertFalse(existing.isCanView());

        // Location grants have no legacy row; admin module data has one too.
        service.setPermission(admin, viewer, subject, SharingType.LOCATION, true);
        service.setPermission(admin, viewer, admin, SharingType.TASKS, true);
        verify(visibility, times(3)).save(any(MemberDataVisibility.class));
    }

    @Test
    void adminSeesModuleDataOnlyAfterMemberOnboards() {
        SharingConsentRepository consents = mock(SharingConsentRepository.class);
        SharingPermissionRepository permissions = mock(SharingPermissionRepository.class);
        SharingService service = service(consents, permissions, mock(LocationPointRepository.class),
                mock(ScreenTimeDayRepository.class), mock(ScreenTimeAppRepository.class));
        UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
        UserAccount member = user(2L, UserAccount.Role.USER);
        UserAccount subject = user(3L, UserAccount.Role.USER);

        when(consents.findById(3L)).thenReturn(Optional.empty());
        when(permissions.findById(any())).thenReturn(Optional.of(
                new SharingPermission(2L, 3L, SharingType.TASKS, true, 1L)));
        assertFalse(service.canView(admin, subject, SharingType.TASKS));
        assertFalse(service.canView(member, subject, SharingType.TASKS));

        // Onboarding with both sensitive switches off unlocks module types
        // for the admin and for granted members, not location/screen time.
        when(consents.findById(3L)).thenReturn(Optional.of(new SharingConsent(3L, false, false)));
        assertTrue(service.canView(admin, subject, SharingType.TASKS));
        assertTrue(service.canView(member, subject, SharingType.TASKS));
        assertFalse(service.canView(admin, subject, SharingType.LOCATION));
        assertFalse(service.canView(admin, subject, SharingType.SCREEN_TIME));
    }
}
