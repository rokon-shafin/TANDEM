package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.MobileSessionRefreshGraceToken;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileSessionRefreshGraceTokenRepository;
import com.tandem.repository.MobileSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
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
    private static final Instant NOW = Instant.now();

    @Mock MobileSessionRepository sessions;
    @Mock MobileSessionRefreshGraceTokenRepository graceTokens;

    private MobileTokenService tokens;

    @BeforeEach
    void setUp() {
        tokens = new MobileTokenService(sessions, graceTokens, 30, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private MobileTokenService tokensAt(Instant instant) {
        return new MobileTokenService(sessions, graceTokens, 30, Clock.fixed(instant, ZoneOffset.UTC));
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
    void accessTokenExpiresAfterOneHourWhileRefreshSessionRemainsUsable() {
        MobileSession session = session();
        when(sessions.save(any(MobileSession.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(sessions.findBySessionId("session-1")).thenReturn(Optional.of(session));
        when(sessions.findByRefreshTokenHashForUpdate(anyString())).thenReturn(Optional.of(session));

        MobileTokenService.IssuedTokens issued = tokens.issue(session);

        assertEquals(NOW.plus(Duration.ofHours(1)), session.getAccessExpiresAt());
        assertTrue(tokens.resolve(issued.accessToken()).isPresent());
        assertTrue(tokensAt(NOW.plus(Duration.ofHours(1)).plusSeconds(1))
                .resolve(issued.accessToken()).isEmpty());
        assertTrue(tokensAt(NOW.plus(Duration.ofHours(1)).plusSeconds(1))
                .refresh(issued.refreshToken()).isPresent());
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
        when(sessions.findByRefreshTokenHashForUpdate(anyString())).thenReturn(Optional.of(session));
        when(sessions.save(any(MobileSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<MobileTokenService.IssuedTokens> refreshed = tokens.refresh("refresh-token");

        assertTrue(refreshed.isPresent());
        assertTrue(refreshed.get().accessToken().startsWith("session-1."));
    }

    @Test
    void refreshWithAnUnknownTokenIsRejected() {
        when(sessions.findByRefreshTokenHashForUpdate(anyString())).thenReturn(Optional.empty());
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

    @Test
    void refreshingKeepsThePreviousTokenUsableForSixtySeconds() {
        MobileSession session = persistedSession();
        session.rotate(MobileTokenService.hash("previous-token"), "secret", NOW.plusSeconds(3600));
        when(sessions.findByRefreshTokenHashForUpdate(MobileTokenService.hash("previous-token")))
                .thenReturn(Optional.of(session));
        when(sessions.save(any(MobileSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<MobileTokenService.IssuedTokens> refreshed = tokens.refresh("previous-token");

        assertTrue(refreshed.isPresent());
        assertNotEquals("previous-token", refreshed.get().refreshToken());
        org.mockito.ArgumentCaptor<MobileSessionRefreshGraceToken> grace =
                org.mockito.ArgumentCaptor.forClass(MobileSessionRefreshGraceToken.class);
        verify(graceTokens).save(grace.capture());
        assertEquals(MobileTokenService.hash("previous-token"), grace.getValue().getTokenHash());
        assertFalse(grace.getValue().getTokenHash().contains("previous-token"));
        assertEquals(NOW.plusSeconds(60), grace.getValue().getValidUntil());
    }

    @Test
    void thePreviousTokenCanBeRetriedInsideTheGraceWindowWithoutExtendingIt() {
        MobileSession session = persistedSession();
        session.rotate(MobileTokenService.hash("current-token"), "secret", NOW.plus(Duration.ofDays(30)));
        MobileSessionRefreshGraceToken grace = new MobileSessionRefreshGraceToken(
                9L, MobileTokenService.hash("previous-token"), NOW.plusSeconds(60));
        when(sessions.findByRefreshTokenHashForUpdate(anyString())).thenReturn(Optional.empty());
        when(graceTokens.findByTokenHash(MobileTokenService.hash("previous-token")))
                .thenReturn(Optional.of(grace));
        when(sessions.lockByIdForUpdate(9L)).thenReturn(Optional.of(session));
        when(sessions.save(any(MobileSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Retry 45 seconds after the rotation that issued current-token.
        Optional<MobileTokenService.IssuedTokens> retried =
                tokensAt(NOW.plusSeconds(45)).refresh("previous-token");

        assertTrue(retried.isPresent());
        assertNotEquals("previous-token", retried.get().refreshToken());
        assertNotEquals("current-token", retried.get().refreshToken());
        // The intermediate current token is kept only until the original
        // deadline (NOW+60), never a fresh window from the retry (NOW+105).
        org.mockito.ArgumentCaptor<MobileSessionRefreshGraceToken> kept =
                org.mockito.ArgumentCaptor.forClass(MobileSessionRefreshGraceToken.class);
        verify(graceTokens).save(kept.capture());
        assertEquals(MobileTokenService.hash("current-token"), kept.getValue().getTokenHash());
        assertEquals(NOW.plusSeconds(60), kept.getValue().getValidUntil());
        // Session expiry stays where the original rotation put it.
        assertEquals(NOW.plus(Duration.ofDays(30)), session.getExpiresAt());
    }

    @Test
    void thePreviousTokenIsRejectedAfterTheGraceWindow() {
        MobileSessionRefreshGraceToken grace = new MobileSessionRefreshGraceToken(
                9L, MobileTokenService.hash("previous-token"), NOW.plusSeconds(60));
        when(sessions.findByRefreshTokenHashForUpdate(anyString())).thenReturn(Optional.empty());
        when(graceTokens.findByTokenHash(MobileTokenService.hash("previous-token")))
                .thenReturn(Optional.of(grace));

        assertTrue(tokensAt(NOW.plusSeconds(61)).refresh("previous-token").isEmpty());
        verify(graceTokens).delete(grace);
        verify(sessions, never()).save(any(MobileSession.class));
    }

    @Test
    void aGraceRetryIsRejectedForRevokedExpiredAndDisabledSessions() {
        MobileSessionRefreshGraceToken grace = new MobileSessionRefreshGraceToken(
                9L, MobileTokenService.hash("previous-token"), NOW.plusSeconds(60));
        when(sessions.findByRefreshTokenHashForUpdate(anyString())).thenReturn(Optional.empty());
        when(graceTokens.findByTokenHash(MobileTokenService.hash("previous-token")))
                .thenReturn(Optional.of(grace));

        MobileSession revoked = persistedSession();
        revoked.revoke();
        when(sessions.lockByIdForUpdate(9L)).thenReturn(Optional.of(revoked));
        assertTrue(tokens.refresh("previous-token").isEmpty());

        MobileSession expired = persistedSession();
        expired.rotate(MobileTokenService.hash("current-token"), "secret", NOW.minusSeconds(1));
        when(sessions.lockByIdForUpdate(9L)).thenReturn(Optional.of(expired));
        assertTrue(tokens.refresh("previous-token").isEmpty());

        MobileSession disabled = persistedSession();
        disabled.getUser().setActive(false);
        when(sessions.lockByIdForUpdate(9L)).thenReturn(Optional.of(disabled));
        assertTrue(tokens.refresh("previous-token").isEmpty());

        verify(sessions, never()).save(any(MobileSession.class));
    }

    @Test
    void revokingASessionAlsoDeletesItsGraceTokens() {
        MobileSession session = persistedSession();

        tokens.revoke(session);

        verify(graceTokens).deleteByMobileSessionId(9L);
    }

    @Test
    void pendingLogoutRefreshTokenRevokesItsSessionAndGraceTokens() {
        MobileSession session = persistedSession();
        when(sessions.findByRefreshTokenHashForUpdate(MobileTokenService.hash("logout-refresh")))
                .thenReturn(Optional.of(session));

        assertTrue(tokens.revokeRefreshToken("logout-refresh"));
        assertTrue(session.isRevoked());
        verify(sessions).save(session);
        verify(graceTokens).deleteByMobileSessionId(9L);
    }

    @Test
    void unknownPendingLogoutTokenDoesNotRevokeAnySession() {
        when(sessions.findByRefreshTokenHashForUpdate(anyString())).thenReturn(Optional.empty());
        when(graceTokens.findByTokenHash(anyString())).thenReturn(Optional.empty());

        assertFalse(tokens.revokeRefreshToken("unknown-refresh"));
        verify(sessions, never()).save(any(MobileSession.class));
    }

    private MobileSession persistedSession() {
        MobileSession session = session();
        try {
            java.lang.reflect.Field field = MobileSession.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(session, 9L);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        return session;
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
