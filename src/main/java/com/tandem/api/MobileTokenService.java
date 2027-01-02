package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.MobileSessionRefreshGraceToken;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileSessionRefreshGraceTokenRepository;
import com.tandem.repository.MobileSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Issues and validates the Bearer <redacted> used by the Android client.
 *
 * <p>Access tokens are {@code sessionId.secret}, where {@code secret} is derived from the
 * session's stored secret, so no token state has to be read on every request beyond the
 * session lookup itself. Refresh tokens are random values; only their SHA-256 hash is stored.
 *
 * <p>Refreshing rotates the refresh token, but the rotated-out token stays
 * usable for a {@link #REFRESH_GRACE} grace window: a client whose refresh
 * response was lost still holds only the previous token, and retrying with
 * it must not log the member out. The window is fixed at rotation time and
 * retries never extend it, so a stolen previous token gains at most that
 * one minute; after it, the previous token is rejected like any unknown
 * token. Revoked, expired and disabled-account sessions are rejected on
 * both the current-token and the grace path.
 */
@Service
public class MobileTokenService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int ACCESS_TOKEN_TTL_MINUTES = 60;
    /** How long a rotated-out refresh token may still be retried. */
    static final Duration REFRESH_GRACE = Duration.ofSeconds(60);

    private final MobileSessionRepository sessions;
    private final MobileSessionRefreshGraceTokenRepository graceTokens;
    private final Duration refreshTokenTtl;
    private final Clock clock;

    @Autowired
    public MobileTokenService(MobileSessionRepository sessions,
                              MobileSessionRefreshGraceTokenRepository graceTokens,
                              @Value("${tandem.api.mobile.refresh-token-days:30}") long refreshTokenDays) {
        this(sessions, graceTokens, refreshTokenDays, Clock.systemUTC());
    }

    MobileTokenService(MobileSessionRepository sessions,
                       MobileSessionRefreshGraceTokenRepository graceTokens,
                       long refreshTokenDays, Clock clock) {
        this.sessions = sessions;
        this.graceTokens = graceTokens;
        this.refreshTokenTtl = Duration.ofDays(refreshTokenDays);
        this.clock = clock;
    }

    public record IssuedTokens(String accessToken, String refreshToken, Instant expiresAt) { }

    @Transactional
    public IssuedTokens issue(MobileSession session) {
        String refreshToken = randomToken();
        Instant now = clock.instant();
        session.rotate(hash(refreshToken), randomToken(), now.plus(refreshTokenTtl),
                now.plus(ACCESS_TOKEN_TTL_MINUTES, java.time.temporal.ChronoUnit.MINUTES));
        sessions.save(session);
        return new IssuedTokens(accessTokenFor(session), refreshToken, session.getExpiresAt());
    }

    /** Resolves the session and account behind a Bearer <redacted>, or empty when the token is not usable. */
    @Transactional
    public Optional<MobileSession> resolve(String bearerToken) {
        if (bearerToken == null || bearerToken.isBlank()) return Optional.empty();
        String token = bearerToken.startsWith("Bearer ") ? bearerToken.substring(7).trim() : bearerToken.trim();
        int separator = token.indexOf('.');
        if (separator <= 0 || separator == token.length() - 1) return Optional.empty();
        String sessionId = token.substring(0, separator);
        String secret = token.substring(separator + 1);

        Optional<MobileSession> found = sessions.findBySessionId(sessionId);
        if (found.isEmpty()) return Optional.empty();
        MobileSession session = found.get();
        if (!usable(session, clock.instant()) || session.getAccessExpiresAt() == null
                || !session.getAccessExpiresAt().isAfter(clock.instant())) return Optional.empty();
        if (!constantTimeEquals(session.getTokenSecret(), secret)) return Optional.empty();
        session.touch();
        sessions.save(session);
        return Optional.of(session);
    }

    /**
     * Rotates the refresh token, or accepts the previous token inside its
     * grace window as a retry of a refresh whose response was lost.
     *
     * <p>The session row is locked for the whole rotation, so concurrent
     * refreshes serialise: the first rotates normally, the next finds its
     * token in the grace table and rotates again without extending the
     * grace deadline. The token that was current in between is kept in the
     * grace table until the same deadline, so the first caller is not
     * invalidated by the second.
     */
    @Transactional
    public Optional<IssuedTokens> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) return Optional.empty();
        String presentedHash = hash(refreshToken.trim());
        Instant now = clock.instant();

        Optional<MobileSession> current = sessions.findByRefreshTokenHashForUpdate(presentedHash);
        if (current.isPresent()) {
            MobileSession session = current.get();
            if (!usable(session, now)) return Optional.empty();
            return Optional.of(rotate(session, now.plus(REFRESH_GRACE), now.plus(refreshTokenTtl), now));
        }

        Optional<MobileSessionRefreshGraceToken> grace = graceTokens.findByTokenHash(presentedHash);
        if (grace.isEmpty()) return Optional.empty();
        if (!grace.get().isValidAt(now)) {
            graceTokens.delete(grace.get());
            return Optional.empty();
        }
        Optional<MobileSession> locked = sessions.lockByIdForUpdate(grace.get().getMobileSessionId());
        if (locked.isEmpty()) return Optional.empty();
        MobileSession session = locked.get();
        // Re-check under the lock: a concurrent revoke or rotation may have
        // removed the grace row or let its fixed deadline pass meanwhile.
        Optional<MobileSessionRefreshGraceToken> stillValid = graceTokens.findByTokenHash(presentedHash)
                .filter(token -> token.isValidAt(clock.instant()));
        if (stillValid.isEmpty() || !usable(session, now)) return Optional.empty();
        // Same deadline, not a fresh window: retries never extend the grace.
        // The session expiry also stays where the original rotation put it.
        return Optional.of(rotate(session, stillValid.get().getValidUntil(), session.getExpiresAt(), now));
    }

    private boolean usable(MobileSession session, Instant now) {
        return !session.isRevoked()
                && session.getExpiresAt() != null && !session.getExpiresAt().isBefore(now)
                && session.getUser() != null && session.getUser().isActive();
    }

    /**
     * Issues fresh tokens, keeping the outgoing refresh-token hash usable
     * until {@code graceValidUntil}. Only hashes are stored.
     */
    private IssuedTokens rotate(MobileSession session, Instant graceValidUntil, Instant expiresAt, Instant now) {
        String outgoingHash = session.getRefreshTokenHash();
        if (session.getId() != null && outgoingHash != null
                && !graceTokens.existsByTokenHash(outgoingHash)) {
            graceTokens.save(new MobileSessionRefreshGraceToken(session.getId(), outgoingHash, graceValidUntil));
        }
        if (session.getId() != null) {
            graceTokens.deleteExpiredForSession(session.getId(), now);
        }
        String refreshToken = randomToken();
        session.rotate(hash(refreshToken), randomToken(), expiresAt,
                now.plus(ACCESS_TOKEN_TTL_MINUTES, java.time.temporal.ChronoUnit.MINUTES));
        sessions.save(session);
        return new IssuedTokens(accessTokenFor(session), refreshToken, session.getExpiresAt());
    }

    @Transactional
    public void revoke(MobileSession session) {
        session.revoke();
        sessions.save(session);
        if (session.getId() != null) graceTokens.deleteByMobileSessionId(session.getId());
    }

    @Transactional
    public void revokeAllFor(UserAccount user) {
        List<MobileSession> active =
                sessions.findAllByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(user.getId());
        for (MobileSession session : active) {
            session.revoke();
            if (session.getId() != null) graceTokens.deleteByMobileSessionId(session.getId());
        }
        sessions.saveAll(active);
    }

    @Transactional
    public boolean revokeSessionId(String sessionId, UserAccount user) {
        Optional<MobileSession> found = sessions.findBySessionId(sessionId);
        if (found.isEmpty() || !found.get().getUser().getId().equals(user.getId())) return false;
        found.get().revoke();
        sessions.save(found.get());
        if (found.get().getId() != null) graceTokens.deleteByMobileSessionId(found.get().getId());
        return true;
    }

    /** Revokes the session represented by a refresh token, including a token
     * still in the short retry grace window. Unknown tokens are intentionally
     * indistinguishable from already-revoked tokens to callers. */
    @Transactional
    public boolean revokeRefreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) return false;
        String tokenHash = hash(refreshToken.trim());
        Instant now = clock.instant();
        Optional<MobileSession> current = sessions.findByRefreshTokenHashForUpdate(tokenHash);
        if (current.isPresent()) {
            revoke(current.get());
            return true;
        }
        Optional<MobileSessionRefreshGraceToken> grace = graceTokens.findByTokenHash(tokenHash);
        if (grace.isEmpty()) return false;
        if (!grace.get().isValidAt(now)) {
            graceTokens.delete(grace.get());
            return false;
        }
        Optional<MobileSession> locked = sessions.lockByIdForUpdate(grace.get().getMobileSessionId());
        if (locked.isEmpty() || graceTokens.findByTokenHash(tokenHash)
                .filter(token -> token.isValidAt(clock.instant())).isEmpty()) return false;
        revoke(locked.get());
        return true;
    }

    public long accessTokenTtlSeconds() { return ACCESS_TOKEN_TTL_MINUTES * 60L; }

    private String accessTokenFor(MobileSession session) {
        return session.getSessionId() + "." + session.getTokenSecret();
    }

    static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required for token hashing.", ex);
        }
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Compares two secrets without leaking their contents through timing. */
    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
