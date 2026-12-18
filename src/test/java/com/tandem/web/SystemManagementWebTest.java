package com.tandem.web;

import com.tandem.config.SecurityConfig;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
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

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(com.tandem.controller.SystemManagementController.class)
@Import(SecurityConfig.class)
class SystemManagementWebTest {
    @Autowired MockMvc mvc;
    @MockBean UserAccountRepository users;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean JdbcTemplate jdbc;

    @Test
    void regularMemberCanOpenSystemHubAndSeePersonalSettings() throws Exception {
        UserAccount member = account("member@example.test", UserAccount.Role.USER);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        mvc.perform(get("/system").with(user("member@example.test").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("System Management")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Install on this device")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Additional productivity tools"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Administration</b>"))));
    }

    @Test
    void masterAdminGetsAdministrationLinkFromSystemHub() throws Exception {
        UserAccount admin = account("admin@example.test", UserAccount.Role.MASTER_ADMIN);
        when(users.findByEmailIgnoreCase("admin@example.test")).thenReturn(Optional.of(admin));
        mvc.perform(get("/system").with(user("admin@example.test").roles("MASTER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Administration")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/admin\"")));
    }

    private static UserAccount account(String email, UserAccount.Role role) {
        UserAccount user = new UserAccount();
        user.setEmail(email);
        user.setDisplayName(role == UserAccount.Role.MASTER_ADMIN ? "Admin" : "Member");
        user.setRole(role);
        return user;
    }
}
