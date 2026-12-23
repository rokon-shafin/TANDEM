package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileSessionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Issues and validates the Bearer tokens used by the Android client.
 *
 * <p>Access tokens are {@code sessionId.secret}, where {@code secret} is derived from the
 * session's stored secret, so no token state has to be read on every request beyond the
 * session lookup itself. Refresh tokens are random values; only their SHA-256 hash is stored.
 */
@Service
public class MobileTokenService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int ACCESS_TOKEN_TTL_MINUTES = 60;

    private final MobileSessionRepository sessions;
    private final Duration refreshTokenTtl;

    public MobileTokenService(MobileSessionRepository sessions,
                              @Value("${tandem.api.mobile.refresh-token-days:30}") long refreshTokenDays) {
        this.sessions = sessions;
        this.refreshTokenTtl = Duration.ofDays(refreshTokenDays);
    }

    public record IssuedTokens(String accessToken, String refreshToken, Instant expiresAt) { }

    @Transactional
    public IssuedTokens issue(MobileSession session) {
        String refreshToken = randomToken();
        session.rotate(hash(refreshToken), randomToken(), Instant.now().plus(refreshTokenTtl));
        sessions.save(session);
        return new IssuedTokens(accessTokenFor(session), refreshToken, session.getExpiresAt());
    }

    /** Resolves the session and account behind a Bearer token, or empty when the token is not usable. */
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
        if (session.isRevoked() || session.isExpired() || !session.getUser().isActive()) return Optional.empty();
        if (!constantTimeEquals(session.getTokenSecret(), secret)) return Optional.empty();
        session.touch();
        sessions.save(session);
        return Optional.of(session);
    }

    @Transactional
    public Optional<IssuedTokens> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) return Optional.empty();
        Optional<MobileSession> found = sessions.findByRefreshTokenHash(hash(refreshToken.trim()));
        if (found.isEmpty()) return Optional.empty();
        MobileSession session = found.get();
        if (session.isRevoked() || session.isExpired() || !session.getUser().isActive()) return Optional.empty();
        return Optional.of(issue(session));
    }

    @Transactional
    public void revoke(MobileSession session) { session.revoke(); sessions.save(session); }

    @Transactional
    public void revokeAllFor(UserAccount user) {
        for (MobileSession session : sessions.findAllByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(user.getId())) {
            session.revoke();
        }
        sessions.saveAll(sessions.findAllByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(user.getId()));
    }

    @Transactional
    public boolean revokeSessionId(String sessionId, UserAccount user) {
        Optional<MobileSession> found = sessions.findBySessionId(sessionId);
        if (found.isEmpty() || !found.get().getUser().getId().equals(user.getId())) return false;
        found.get().revoke();
        sessions.save(found.get());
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
