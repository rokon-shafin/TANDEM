package com.tandem.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RememberMeTokenService {
    private final JdbcTemplate jdbc;

    public RememberMeTokenService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void revokeAll(String username) {
        jdbc.update("DELETE FROM persistent_logins WHERE username = ?", username);
    }
}
