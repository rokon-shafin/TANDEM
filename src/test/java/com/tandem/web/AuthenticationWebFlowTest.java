package com.tandem.web;

import com.tandem.config.SecurityConfig;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.RegistrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;

import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = com.tandem.controller.AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthenticationWebFlowTest.ProtectedEndpoint.class})
class AuthenticationWebFlowTest {
    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;
    @MockBean UserAccountRepository users;
    @MockBean RegistrationService registration;
    @MockBean com.tandem.security.RegistrationRateLimiter registrationRateLimiter;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean JdbcTemplate jdbc;

    @Controller
    static class ProtectedEndpoint {
        @GetMapping("/probe/protected") @ResponseBody String protectedPage() { return "ok"; }
    }

    @Test
    void requestedProtectedPageIsRememberedAndUsedAfterLogin() throws Exception {
        UserAccount user = new UserAccount();
        user.setEmail("member@example.test");
        user.setPasswordHash(encoder.encode("Strong-password-123"));
        user.setRole(UserAccount.Role.USER);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(user));

        var first = mvc.perform(get("/probe/protected"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"))
                .andReturn();
        mvc.perform(post("/login").session((MockHttpSession) first.getRequest().getSession(false))
                        .with(csrf()).param("username", "member@example.test").param("password", "Strong-password-123"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("http://localhost/probe/protected*"));
    }

    @Test
    void disabledAccountMessageIsRendered() throws Exception {
        mvc.perform(get("/login?disabled"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("This account is disabled. Contact an administrator.")));
    }

    @Test
    void responsesIncludeContentSecurityAndBrowserHardeningHeaders() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy",
                        org.hamcrest.Matchers.containsString("script-src 'self'")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy",
                        org.hamcrest.Matchers.containsString("camera=()")));
    }

    @Test
    void anonymousUnknownUrlRendersNotFoundPage() throws Exception {
        mvc.perform(get("/missing-anonymous-test"))
                .andExpect(status().isNotFound()).andExpect(content().string(org.hamcrest.Matchers.containsString("Record not found")));
    }
}
