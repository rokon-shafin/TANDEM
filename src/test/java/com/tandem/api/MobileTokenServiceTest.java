package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies that API v1 tokens are unforgeable, revocable and correctly scoped.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MobileTokenServiceTest {
    @Mock MobileSessionRepository sessions;

    private MobileTokenService tokens;

    @BeforeEach
    void setUp() {
        tokens = new MobileTokenService(sessions, 30);
    }

    @Test
    void issuedTokensResolveBackToTheSession() {
        MobileSession session = session();
        when(sessions.save(any(MobileSession.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(sessions.findBySessionId("session-1")).thenReturn(Optional.of(session));

        MobileTokenService.IssuedTokens issued = tokens.issue(session);

        assertTrue(issued.accessToken().startsWith("session-1."));
        assertFalse(issued.refreshToken().isBlank());
        Optional<MobileSession> resolved = tokens.resolve(issued.accessToken());
        assertTrue(resolved.isPresent());
        assertEquals("session-1", resolved.get().getSessionId());
    }

    @Test
    void aTokenWithTheWrongSecretIsRejected() {
        MobileSession session = session();
        when(sessions.findBySessionId("session-1")).thenReturn(Optional.of(session));

        assertTrue(tokens.resolve("session-1.not-the-secret").isEmpty());
    }

    @Test
    void aTokenWithoutASeparatorIsRejected() {
        assertTrue(tokens.resolve("garbage").isEmpty());
        assertTrue(tokens.resolve("session-1.").isEmpty());
        assertTrue(tokens.resolve(".secret").isEmpty());
    }

    @Test
    void anUnknownSessionIsRejected() {
        when(sessions.findBySessionId("missing")).thenReturn(Optional.empty());
        assertTrue(tokens.resolve("missing.secret").isEmpty());
    }

    @Test
    void aRevokedSessionCannotResolveItsToken() {
        MobileSession session = session();
        session.revoke();
        when(sessions.findBySessionId("session-1")).thenReturn(Optional.of(session));

        assertTrue(tokens.resolve("session-1.secret").isEmpty());
    }

    @Test
    void anExpiredSessionCannotResolveItsToken() {
        MobileSession session = session();
        session.rotate("hash", "secret", Instant.now().minusSeconds(60));
        when(sessions.findBySessionId("session-1")).thenReturn(Optional.of(session));

        assertTrue(tokens.resolve("session-1.secret").isEmpty());
    }

    @Test
    void refreshRequiresAStoredHashMatch() {
        MobileSession session = session();
        when(sessions.findByRefreshTokenHash(anyString())).thenReturn(Optional.of(session));
        when(sessions.save(any(MobileSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<MobileTokenService.IssuedTokens> refreshed = tokens.refresh("refresh-token");

        assertTrue(refreshed.isPresent());
        assertTrue(refreshed.get().accessToken().startsWith("session-1."));
    }

    @Test
    void refreshWithAnUnknownTokenIsRejected() {
        when(sessions.findByRefreshTokenHash(anyString())).thenReturn(Optional.empty());
        assertTrue(tokens.refresh("unknown").isEmpty());
    }

    @Test
    void aRefreshedTokenIsDifferentFromTheOneItReplaces() {
        MobileSession session = session();
        when(sessions.findBySessionId("session-1")).thenReturn(Optional.of(session));
        when(sessions.save(any(MobileSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String first = tokens.issue(session).refreshToken();
        String second = tokens.issue(session).refreshToken();

        assertNotEquals(first, second);
    }

    @Test
    void theRefreshTokenIsStoredOnlyAsAHash() {
        MobileSession session = session();
        when(sessions.save(any(MobileSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MobileTokenService.IssuedTokens issued = tokens.issue(session);

        assertEquals(MobileTokenService.hash(issued.refreshToken()), session.getRefreshTokenHash());
        assertFalse(session.getRefreshTokenHash().contains(issued.refreshToken()));
    }

    @Test
    void revokingASessionStopsItResolving() {
        MobileSession session = session();
        when(sessions.findBySessionId("session-1")).thenReturn(Optional.of(session));

        tokens.revoke(session);

        assertTrue(session.isRevoked());
        assertTrue(tokens.resolve("session-1.secret").isEmpty());
    }

    @Test
    void revokingAnUnknownSessionIdReportsFailure() {
        when(sessions.findBySessionId("nope")).thenReturn(Optional.empty());
        assertFalse(tokens.revokeSessionId("nope", owner()));
    }

    @Test
    void revokingAnotherMembersSessionReportsFailure() {
        MobileSession session = session();
        UserAccount other = owner(99L);
        when(sessions.findBySessionId("session-1")).thenReturn(Optional.of(session));

        assertFalse(tokens.revokeSessionId("session-1", other));
        verify(sessions, never()).save(any(MobileSession.class));
    }

    private UserAccount owner() {
        return owner(42L);
    }

    /**
     * The session row must never be written before its token columns are populated: both
     * {@code refresh_token_hash} and {@code token_secret} are NOT NULL in the database.
     */
    @Test
    void issuingTokensPersistsTheSessionOnlyWithItsTokenColumnsPopulated() {
        MobileSession session = new MobileSession();
        session.setSessionIdForCreation("session-1");
        session.setUserForCreation(owner());
        session.setDeviceNameForCreation("Pixel");
        session.setPlatformForCreation("Android");

        tokens.issue(session);

        org.mockito.ArgumentCaptor<MobileSession> saved =
                org.mockito.ArgumentCaptor.forClass(MobileSession.class);
        verify(sessions, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        for (MobileSession persisted : saved.getAllValues()) {
            assertNotNull(persisted.getRefreshTokenHash(), "refresh_token_hash must never be null");
            assertNotNull(persisted.getTokenSecret(), "token_secret must never be null");
            assertNotNull(persisted.getExpiresAt(), "expires_at must never be null");
        }
    }

    private UserAccount owner(Long id) {
        UserAccount user = new UserAccount();
        user.setEmail("member@example.test");
        user.setDisplayName("Member");
        try {
            java.lang.reflect.Field field = UserAccount.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        return user;
    }

    private MobileSession session() {
        MobileSession session = new MobileSession();
        session.setSessionIdForCreation("session-1");
        session.setUserForCreation(owner());
        session.setDeviceNameForCreation("Pixel");
        session.setPlatformForCreation("Android");
        session.rotate("hash", "secret", Instant.now().plusSeconds(3600));
        return session;
    }
}
