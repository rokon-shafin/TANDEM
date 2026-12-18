package com.tandem.service;

import com.tandem.model.Invitation;
import com.tandem.repository.InvitationRepository;
import com.tandem.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class RegistrationTransactionServiceTest {
    @Test
    void validatesInvitationBeforeCheckingWhetherEmailExists() {
        InvitationRepository invitations = mock(InvitationRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        RegistrationTransactionService service = new RegistrationTransactionService(users, invitations, mock(PasswordEncoder.class));
        when(invitations.findByCodeForUpdate("bad-code")).thenReturn(Optional.empty());

        assertEquals(RegistrationService.GENERIC_FAILURE,
                service.register("known@example.test", "Known User", "Strong-password-123", "bad-code"));
        verify(invitations).findByCodeForUpdate("bad-code");
        verifyNoInteractions(users);
    }

    @Test
    void duplicateEmailAndInvalidInvitationUseTheSamePublicMessage() {
        InvitationRepository invitations = mock(InvitationRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        RegistrationTransactionService service = new RegistrationTransactionService(users, invitations, encoder);
        Invitation invite = new Invitation();
        invite.setCode("valid-code");
        invite.setExpiresAt(Instant.now().plusSeconds(3600));
        invite.setUsageLimit(1);
        when(invitations.findByCodeForUpdate("valid-code")).thenReturn(Optional.of(invite));
        when(users.existsByEmailIgnoreCase("known@example.test")).thenReturn(true);

        assertEquals(RegistrationService.GENERIC_FAILURE,
                service.register("known@example.test", "Known User", "Strong-password-123", "valid-code"));
        verify(users).existsByEmailIgnoreCase("known@example.test");
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(encoder);
    }
}
