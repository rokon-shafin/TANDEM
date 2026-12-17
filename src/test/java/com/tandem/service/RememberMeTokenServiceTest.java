package com.tandem.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RememberMeTokenServiceTest {
    @Test
    void revokesPersistentTokensForExactAccount() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RememberMeTokenService service = new RememberMeTokenService(jdbc);

        service.revokeAll("member@example.test");

        verify(jdbc).update("DELETE FROM persistent_logins WHERE username = ?", "member@example.test");
    }
}
