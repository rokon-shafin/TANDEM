package com.tandem.service;

import com.tandem.model.UserAccount;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FeatureAccessServiceTest {
    private final FeatureAccessService access = new FeatureAccessService();

    @Test
    void existingAccountsKeepAllFeaturesAndCanBeRestricted() {
        UserAccount user = new UserAccount();
        assertTrue(access.enabled(user, FeatureAccessService.Feature.TASKS));

        user.setFeatureAccess("TASKS,CALENDAR");
        assertTrue(access.enabled(user, FeatureAccessService.Feature.TASKS));
        assertFalse(access.enabled(user, FeatureAccessService.Feature.FOCUS));
    }

    @Test
    void anEmptySelectionMeansNoOptionalFeaturesAndMasterAdminIsUnrestricted() {
        UserAccount user = new UserAccount();
        user.setFeatureAccess(access.encode(List.of()));
        assertFalse(access.enabled(user, FeatureAccessService.Feature.TASKS));

        user.setRole(UserAccount.Role.MASTER_ADMIN);
        assertTrue(access.enabled(user, FeatureAccessService.Feature.TASKS));
    }

    @Test
    void featureSelectionsAreValidatedAndEncodedConsistently() {
        assertEquals("TASKS,CALENDAR", access.encode(List.of("tasks", "CALENDAR")));
        assertThrows(IllegalArgumentException.class, () -> access.encode(List.of("ADMIN")));
    }

    @Test
    void attachmentRoutesUseTheirOwnFeatureGrant() {
        assertEquals(FeatureAccessService.Feature.ATTACHMENTS,
                access.requiredForPath("/tasks/42/attachments").orElseThrow());
        assertEquals(FeatureAccessService.Feature.ATTACHMENTS,
                access.requiredForPath("/attachments/17").orElseThrow());
        assertEquals(FeatureAccessService.Feature.TASKS,
                access.requiredForPath("/tasks/42").orElseThrow());
    }

    @Test
    void personalSettingsBelongToEverySignedInAccount() {
        UserAccount user = new UserAccount();
        user.setFeatureAccess(access.encode(List.of()));

        assertTrue(access.enabled(user, FeatureAccessService.Feature.SETTINGS));
    }

    @Test
    void userManagementStaysAdministratorOnly() {
        UserAccount user = new UserAccount();
        user.setFeatureAccess(access.encode(List.of("TASKS")));

        assertFalse(access.enabled(user, FeatureAccessService.Feature.USER_MANAGEMENT));

        user.setRole(UserAccount.Role.MASTER_ADMIN);
        assertTrue(access.enabled(user, FeatureAccessService.Feature.USER_MANAGEMENT));
    }

    /**
     * The phone client publishes these keys through {@code GET /api/v1/access}. A rename on the
     * server silently hides the matching phone module, so the two names are pinned together.
     */
    @Test
    void thePhoneClientModulesUseThePublishedFeatureIds() {
        assertEquals("KNOWLEDGE", FeatureAccessService.Feature.KNOWLEDGE.id());
        assertEquals("LEARNING", FeatureAccessService.Feature.LEARNING.id());
        assertEquals("JOURNAL", FeatureAccessService.Feature.JOURNAL.id());
        assertEquals("TIME_TRACKING", FeatureAccessService.Feature.TIME_TRACKING.id());
        assertEquals("QUICK_CAPTURE", FeatureAccessService.Feature.QUICK_CAPTURE.id());
        assertEquals("WEEKLY_PLAN", FeatureAccessService.Feature.WEEKLY_PLAN.id());
        assertEquals("ACHIEVEMENTS", FeatureAccessService.Feature.ACHIEVEMENTS.id());
        assertEquals("CHALLENGES", FeatureAccessService.Feature.CHALLENGES.id());
    }

    @Test
    void blankFeatureAccessMeansAllModulesForExistingMembers() {
        UserAccount user = new UserAccount();
        user.setFeatureAccess("");
        assertTrue(access.enabled(user, FeatureAccessService.Feature.NOTIFICATIONS));
        assertTrue(access.enabled(user, FeatureAccessService.Feature.TASKS));
        assertTrue(user.hasFeature("NOTIFICATIONS"));

        user.setFeatureAccess(null);
        assertTrue(access.enabled(user, FeatureAccessService.Feature.NOTIFICATIONS));
    }

    @Test
    void explicitRestrictionToNothingIsNotBlank() {
        assertEquals(FeatureAccessService.NONE, access.encode(List.of()));
        UserAccount user = new UserAccount();
        user.setFeatureAccess(access.encode(List.of()));
        assertFalse(access.enabled(user, FeatureAccessService.Feature.NOTIFICATIONS));
        assertFalse(user.hasFeature("NOTIFICATIONS"));
        // Settings still belongs to every signed-in account.
        assertTrue(access.enabled(user, FeatureAccessService.Feature.SETTINGS));
    }

    @Test
    void explicitInvitationListsGainNotificationsAndSharingModules() {
        String ensured = FeatureAccessService.ensureSharingModules("TASKS,CALENDAR");
        assertTrue(ensured.contains("TASKS"));
        assertTrue(ensured.contains("LOCATION"));
        assertTrue(ensured.contains("SCREEN_TIME"));
        assertTrue(ensured.contains("NOTIFICATIONS"));

        assertEquals("ALL", FeatureAccessService.ensureSharingModules(""));
        assertEquals("ALL", FeatureAccessService.ensureSharingModules(null));
        String fromNone = FeatureAccessService.ensureSharingModules(FeatureAccessService.NONE);
        assertTrue(fromNone.contains("NOTIFICATIONS"));
        assertFalse(fromNone.contains("TASKS"));
    }
}
