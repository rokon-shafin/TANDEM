package com.tandem.service;

import com.tandem.model.Invitation;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

class AdminAccessTest {
    @Test
    void invitationCodesAreHashedDeterministically() {
        String code = InvitationCodes.generate();
        assertEquals(32, code.length());
        assertEquals(64, InvitationCodes.hash(code).length());
        assertEquals(InvitationCodes.hash(code), InvitationCodes.hash(" " + code + " "));
        assertNotEquals(code, InvitationCodes.hash(code));
    }

    @Test
    void apiPathsMapToModules() {
        FeatureAccessService service = new FeatureAccessService();
        assertEquals(FeatureAccessService.Feature.TASKS, service.requiredForApiPath("/api/v1/tasks/3").orElseThrow());
        assertEquals(FeatureAccessService.Feature.PLANNER, service.requiredForApiPath("/api/v1/planner").orElseThrow());
        assertEquals(FeatureAccessService.Feature.USER_MANAGEMENT, service.requiredForApiPath("/api/v1/admin/users").orElseThrow());
        assertTrue(service.requiredForApiPath("/api/v1/settings/password").isEmpty());
        assertTrue(service.requiredForApiPath("/api/v1/auth/login").isEmpty());
        assertTrue(service.requiredForApiPath("/tasks").isEmpty());
    }

    @Test
    void invitationWithNoExpiryNeverExpires() {
        Invitation invitation = new Invitation();
        invitation.setUsageLimit(1);
        invitation.setExpiresAt(null); // never expires; admin revokes to kill it
        assertTrue(invitation.isUsable());
        invitation.setUsedCount(1);
        assertFalse(invitation.isUsable()); // uses limit still applies
    }

    @Test
    void invitationWithPastExpiryIsUnusable() {
        Invitation invitation = new Invitation();
        invitation.setUsageLimit(5);
        invitation.setExpiresAt(Instant.now().minus(1, ChronoUnit.DAYS));
        assertFalse(invitation.isUsable());
        invitation.setExpiresAt(Instant.now().plus(1, ChronoUnit.DAYS));
        assertTrue(invitation.isUsable());
    }
}
