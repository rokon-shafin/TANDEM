package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the API v1 authentication boundary and the JSON error contract.
 */
@WebMvcTest(controllers = AuthApiController.class)
@Import(com.tandem.config.SecurityConfig.class)
class ApiAuthContractTest {
    @Autowired MockMvc mvc;

    @MockBean com.tandem.repository.UserAccountRepository users;
    @MockBean MobileSessionRepository sessions;
    @MockBean com.tandem.api.MobileTokenService tokens;
    @MockBean org.springframework.security.crypto.password.PasswordEncoder passwords;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean com.tandem.service.AccountService accounts;
    @MockBean com.tandem.service.RegistrationService registration;
    @MockBean com.tandem.security.RegistrationRateLimiter registrationRateLimiter;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean JdbcTemplate jdbc;

    @Test
    void unauthenticatedRequestIsRejectedWithJsonErrorBody() throws Exception {
        mvc.perform(get("/api/v1/auth/me").header("X-Request-ID", "req-123"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication is required."))
                .andExpect(jsonPath("$.requestId").value("req-123"));
    }

    @Test
    void protectedDataEndpointRejectsRequestWithoutBearerToken() throws Exception {
        mvc.perform(get("/api/v1/tasks"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("unauthorized"));
    }

    @Test
    void loginWithWrongPasswordIsRejectedAsUnauthorizedJson() throws Exception {
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"member@example.test\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void loginRequiresEmailAndPassword() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void refreshWithoutTokenIsRejected() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void validBearerTokenReachesTheAuthenticatedEndpoint() throws Exception {
        UserAccount account = new UserAccount();
        account.setEmail("member@example.test");
        account.setDisplayName("Member");
        MobileSession session = session(account);

        when(tokens.resolve(org.mockito.ArgumentMatchers.startsWith("Bearer ")))
                .thenReturn(Optional.of(session));

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer abc.def"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("member@example.test"))
                .andExpect(jsonPath("$.displayName").value("Member"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void loginDoesNotPersistTheSessionBeforeItsTokenColumnsAreSet() throws Exception {
        UserAccount account = new UserAccount();
        account.setEmail("member@example.test");
        account.setDisplayName("Member");
        account.setPasswordHash("stored-hash");
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(account));
        when(passwords.matches(anyString(), anyString())).thenReturn(true);

        MobileSession issued = session(account);
        when(tokens.issue(org.mockito.ArgumentMatchers.any(MobileSession.class)))
                .thenReturn(new MobileTokenService.IssuedTokens("sid.secret", "refresh-value",
                        Instant.now().plusSeconds(3600)));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"member@example.test\",\"password\":\"correct-password\"}"))
                .andExpect(status().isOk());

        // The controller must not insert the session row itself: the token service persists it
        // after setting the NOT NULL token columns.
        verify(sessions, never()).save(any(MobileSession.class));
    }

    @Test
    void revokedSessionsAreNotListedAmongTheActiveSessions() throws Exception {
        UserAccount account = new UserAccount();
        account.setEmail("member@example.test");
        account.setDisplayName("Member");
        MobileSession active = session(account);

        when(tokens.resolve(startsWith("Bearer ")))
                .thenReturn(Optional.of(active));
        // Only the live sessions are returned; a revoked session has been filtered out by the query.
        when(sessions.findAllByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(any()))
                .thenReturn(List.of(active));

        mvc.perform(get("/api/v1/auth/sessions").header(HttpHeaders.AUTHORIZATION, "Bearer abc.def"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sessionId").value("session-1"));

        verify(sessions, never()).findAllByUserIdOrderByCreatedAtDesc(any());
    }

    @Test
    void registerWithInvitationCodeCreatesAccount() throws Exception {
        when(registration.register(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(null);

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"New Member\",\"email\":\"new@example.test\","
                                + "\"password\":\"correct-password\",\"invitationCode\":\"invite-code\"}"))
                .andExpect(status().isCreated());

        verify(registration).register("new@example.test", "New Member", "correct-password", "invite-code");
        verify(registrationRateLimiter).succeeded(anyString(), anyString());
    }

    private MobileSession session(UserAccount account) {
        MobileSession session = new MobileSession();
        session.setSessionIdForCreation("session-1");
        session.setUserForCreation(account);
        session.setDeviceNameForCreation("Pixel");
        session.setPlatformForCreation("Android");
        session.rotate("hash", "secret", Instant.now().plusSeconds(3600));
        return session;
    }
}
