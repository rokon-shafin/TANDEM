package com.tandem.security;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.Mockito.mock;

class EncryptedPersistentTokenRepositoryTest {
    @Test
    void encryptsTokensAtRestAndRoundTripsWithSameKey() throws Exception {
        EncryptedPersistentTokenRepository repository = new EncryptedPersistentTokenRepository(mock(JdbcTemplate.class), "stable-test-secret");
        Method encrypt = EncryptedPersistentTokenRepository.class.getDeclaredMethod("encrypt", String.class);
        Method decrypt = EncryptedPersistentTokenRepository.class.getDeclaredMethod("decrypt", String.class);
        encrypt.setAccessible(true);
        decrypt.setAccessible(true);

        String token = "opaque-random-token-value";
        String stored = (String) encrypt.invoke(repository, token);

        assertNotEquals(token, stored);
        assertEquals(token, decrypt.invoke(repository, stored));
    }
}
