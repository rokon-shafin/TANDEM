package com.tandem.controller;

import com.tandem.model.AuditLog;
import com.tandem.model.Invitation;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import com.tandem.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

class InvitationAuditMaskingTest {
    @Test
    void revokeAuditDoesNotStoreInvitationCode() {
        UserAccount admin = new UserAccount();
        admin.setRole(UserAccount.Role.MASTER_ADMIN);
        Invitation invitation = new Invitation();
        invitation.setCode("secret-invitation-code");
        InvitationRepository invitations = mock(InvitationRepository.class);
        when(invitations.findById(7L)).thenReturn(Optional.of(invitation));
        when(invitations.revokeById(7L)).thenReturn(1);
        UserAccountRepository users = mock(UserAccountRepository.class);
        when(users.findByEmailIgnoreCase("admin@example.test")).thenReturn(Optional.of(admin));
        AuditLogRepository audit = mock(AuditLogRepository.class);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("admin@example.test");
        AdminCleanupController controller = new AdminCleanupController(null, null, null, null, null,
                invitations, users, audit, null, null, null, null, null, null, null, null);

        controller.revokeInvitation(7L, "Routine cleanup", authentication);

        var record = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(audit).save(record.capture());
        assertFalse((record.getValue().getPreviousValues() + record.getValue().getNewValues()
                + record.getValue().getReason()).contains(invitation.getCode()));
    }
}
