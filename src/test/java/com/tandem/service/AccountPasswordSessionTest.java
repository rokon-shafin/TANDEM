package com.tandem.service;

import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.*;

class AccountPasswordSessionTest {
    @Test
    void passwordChangePreservesCurrentSessionAndExpiresOtherSessions() {
        UserAccount user = new UserAccount();
        user.setEmail("member@example.test");
        user.setPasswordHash("old-hash");
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.matches("Old-password-123", "old-hash")).thenReturn(true);
        when(encoder.encode("New-password-456")).thenReturn("new-hash");
        SessionRegistry sessions = mock(SessionRegistry.class);
        Object principal = org.springframework.security.core.userdetails.User.withUsername("member@example.test").password("hash").roles("USER").build();
        SessionInformation current = new SessionInformation(principal, "current", java.util.Date.from(Instant.now()));
        SessionInformation other = new SessionInformation(principal, "other", java.util.Date.from(Instant.now()));
        when(sessions.getAllPrincipals()).thenReturn(List.of(principal));
        when(sessions.getAllSessions(principal, false)).thenReturn(List.of(current, other));
        AccountService service = new AccountService(mock(UserAccountRepository.class), encoder,
                mock(AuditLogRepository.class), mock(RememberMeTokenService.class), sessions);

        service.changePassword(user, "Old-password-123", "New-password-456", "current");

        verify(sessions).getAllSessions(principal, false);
        org.junit.jupiter.api.Assertions.assertFalse(current.isExpired());
        org.junit.jupiter.api.Assertions.assertTrue(other.isExpired());
        org.junit.jupiter.api.Assertions.assertEquals("new-hash", user.getPasswordHash());
    }
}
