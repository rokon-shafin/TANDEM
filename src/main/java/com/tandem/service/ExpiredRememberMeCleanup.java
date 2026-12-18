package com.tandem.service;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.scheduling.annotation.Scheduled;import org.springframework.stereotype.Component;
@Component public class ExpiredRememberMeCleanup {private final JdbcTemplate jdbc;public ExpiredRememberMeCleanup(JdbcTemplate jdbc){this.jdbc=jdbc;}@Scheduled(cron="0 17 3 * * *") public void purge(){jdbc.update("DELETE FROM persistent_logins WHERE last_used < ?",java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(30))));}}
