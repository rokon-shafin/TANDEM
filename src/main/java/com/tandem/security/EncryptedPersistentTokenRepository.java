package com.tandem.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.util.Base64;
import java.util.Date;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.security.web.authentication.rememberme.PersistentRememberMeToken;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;

/** Stores remember-me bearer tokens encrypted at rest; Spring rotates them after successful auto-login. */
public final class EncryptedPersistentTokenRepository implements PersistentTokenRepository {
    private static final String INSERT = "INSERT INTO persistent_logins (username, series, token, last_used) VALUES (?, ?, ?, ?)";
    private static final String FIND = "SELECT username, series, token, last_used FROM persistent_logins WHERE series = ?";
    private final JdbcTemplate jdbc;
    private final SecretKeySpec key;
    private final java.security.SecureRandom random = new java.security.SecureRandom();

    public EncryptedPersistentTokenRepository(JdbcTemplate jdbc, String secret) {
        this.jdbc = jdbc;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(digest, "AES");
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Unable to initialize remember-me token encryption.", e);
        }
    }

    @Override
    public void createNewToken(PersistentRememberMeToken token) {
        jdbc.update(INSERT, token.getUsername(), token.getSeries(), encrypt(token.getTokenValue()), new Timestamp(token.getDate().getTime()));
    }

    @Override
    public void updateToken(String series, String tokenValue, Date lastUsed) {
        jdbc.update("UPDATE persistent_logins SET token = ?, last_used = ? WHERE series = ?",
                encrypt(tokenValue), new Timestamp(lastUsed.getTime()), series);
    }

    @Override
    public PersistentRememberMeToken getTokenForSeries(String seriesId) {
        StoredToken stored = jdbc.query(FIND, (ResultSetExtractor<StoredToken>) rs -> {
            if (!rs.next()) return null;
            return new StoredToken(rs.getString("username"), rs.getString("series"), rs.getString("token"), rs.getTimestamp("last_used"));
        }, seriesId);
        if (stored == null) return null;
        try {
            return new PersistentRememberMeToken(stored.username(), stored.series(), decrypt(stored.token()), new Date(stored.lastUsed().getTime()));
        } catch (RuntimeException e) {
            jdbc.update("DELETE FROM persistent_logins WHERE series = ?", seriesId);
            return null;
        }
    }

    private record StoredToken(String username, String series, String token, Timestamp lastUsed) { }

    @Override
    public void removeUserTokens(String username) {
        jdbc.update("DELETE FROM persistent_logins WHERE username = ?", username);
    }

    private String encrypt(String plaintext) {
        try {
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[nonce.length + ciphertext.length];
            System.arraycopy(nonce, 0, combined, 0, nonce.length);
            System.arraycopy(ciphertext, 0, combined, nonce.length, ciphertext.length);
            return "v1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(combined);
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Unable to encrypt remember-me token.", e);
        }
    }

    private String decrypt(String stored) {
        try {
            if (stored == null || !stored.startsWith("v1:")) throw new IllegalArgumentException("Unknown token format.");
            byte[] combined = Base64.getUrlDecoder().decode(stored.substring(3));
            if (combined.length < 29) throw new IllegalArgumentException("Invalid encrypted token.");
            byte[] nonce = java.util.Arrays.copyOfRange(combined, 0, 12);
            byte[] ciphertext = java.util.Arrays.copyOfRange(combined, 12, combined.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (java.security.GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Remember-me token could not be decrypted.", e);
        }
    }
}
