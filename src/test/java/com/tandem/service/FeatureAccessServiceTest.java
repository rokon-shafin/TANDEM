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
}
