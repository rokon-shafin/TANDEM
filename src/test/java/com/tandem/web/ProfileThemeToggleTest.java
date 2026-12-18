package com.tandem.web;

import com.tandem.config.SecurityConfig;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(com.tandem.controller.ProfileController.class)
@Import(SecurityConfig.class)
class ProfileThemeToggleTest {
    @Autowired MockMvc mvc;
    @MockBean UserAccountRepository users;
    @MockBean AccountService accounts;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean JdbcTemplate jdbc;

    @Test
    void togglesLightAccountToDarkAndPersistsIt() throws Exception {
        UserAccount account = account("LIGHT");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(account));

        mvc.perform(post("/profile/theme").with(user("member@example.test").roles("USER")).with(csrf()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.theme").value("DARK"));

        verify(users).save(account);
        org.junit.jupiter.api.Assertions.assertEquals("DARK", account.getAppearanceTheme());
    }

    @Test
    void togglesDarkAccountBackToLightWithoutChangingOtherAppearancePreferences() throws Exception {
        UserAccount account = account("DARK");
        account.setAppearance("DARK", "FOREST", "DUSK", true, true);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(account));

        mvc.perform(post("/profile/theme").with(user("member@example.test").roles("USER")).with(csrf()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.theme").value("LIGHT"));

        verify(users).save(account);
        org.junit.jupiter.api.Assertions.assertEquals("LIGHT", account.getAppearanceTheme());
        org.junit.jupiter.api.Assertions.assertEquals("FOREST", account.getAccentPalette());
        org.junit.jupiter.api.Assertions.assertEquals("DUSK", account.getBackgroundStyle());
        org.junit.jupiter.api.Assertions.assertTrue(account.isCompactDensity());
        org.junit.jupiter.api.Assertions.assertTrue(account.isReduceMotion());
    }

    @Test
    void savesAValidatedIanaTimezoneToTheAccount() throws Exception {
        UserAccount account = account("LIGHT");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(account));

        mvc.perform(post("/profile/timezone").param("timezone", "America/New_York")
                        .with(user("member@example.test").roles("USER")).with(csrf()))
                .andExpect(status().is3xxRedirection());

        org.junit.jupiter.api.Assertions.assertEquals("America/New_York", account.getTimezone());
        verify(users).save(account);
    }

    private static UserAccount account(String theme) {
        UserAccount account = new UserAccount();
        account.setEmail("member@example.test");
        account.setDisplayName("Member");
        account.setAppearance(theme, "OCEAN", "CLOUD", false, false);
        return account;
    }
}
