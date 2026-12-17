package com.tandem.model;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class InvitationTest {
    @Test void invitationExpiresAndStopsAtUseLimit() {
        Invitation invitation = new Invitation();
        invitation.setExpiresAt(Instant.now().plusSeconds(60));
        invitation.setUsageLimit(2);
        invitation.setUsedCount(1);
        assertTrue(invitation.isUsable());
        invitation.setUsedCount(2);
        assertFalse(invitation.isUsable());
        invitation.setUsedCount(0);
        invitation.setExpiresAt(Instant.now().minusSeconds(1));
        assertFalse(invitation.isUsable());
    }
}
