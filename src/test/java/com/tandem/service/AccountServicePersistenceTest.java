package com.tandem.service;

import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Profile changes have to be written back to the database. The account entity arrives detached
 * from the API request, so the service is responsible for saving it.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountServicePersistenceTest {
    @Mock UserAccountRepository users;
    @Mock PasswordEncoder encoder;
    @Mock AuditLogRepository audit;
    @Mock RememberMeTokenService rememberMeTokens;
    @Mock org.springframework.security.core.session.SessionRegistry sessionRegistry;

    private AccountService service;
    private UserAccount user;

    @BeforeEach
    void setUp() {
        service = new AccountService(users, encoder, audit, rememberMeTokens, sessionRegistry);
        user = new UserAccount();
        user.setEmail("member@example.test");
        user.setDisplayName("Member");
        user.setPasswordHash("stored-hash");
        when(users.save(any(UserAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void changingTheDisplayNameSavesTheAccount() {
        service.updateDisplayName(user, "  New Name  ");

        assertEquals("New Name", user.getDisplayName());
        verify(users).save(user);
    }

    @Test
    void changingThePasswordStoresTheNewHashAndSavesTheAccount() {
        when(encoder.matches("current-one", "stored-hash")).thenReturn(true);
        when(encoder.encode("brand-new-secret")).thenReturn("new-hash");

        service.changePassword(user, "current-one", "brand-new-secret");

        assertEquals("new-hash", user.getPasswordHash());
        verify(users).save(user);
        verify(rememberMeTokens).revokeAll("member@example.test");
    }

    @Test
    void aWrongCurrentPasswordIsRejectedAndNothingIsSaved() {
        when(encoder.matches("wrong", "stored-hash")).thenReturn(false);

        assertThrows(IllegalArgumentException.class,
                () -> service.changePassword(user, "wrong", "brand-new-secret"));

        verify(users, org.mockito.Mockito.never()).save(any(UserAccount.class));
    }

    @Test
    void aTooShortNewPasswordIsRejected() {
        when(encoder.matches("current-one", "stored-hash")).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
                () -> service.changePassword(user, "current-one", "short"));

        verify(users, org.mockito.Mockito.never()).save(any(UserAccount.class));
    }
}
