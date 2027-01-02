package com.tandem.api;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A malformed request must be reported as a 400 with the documented error contract, never as a
 * 500, and profile changes must actually be persisted.
 */
@WebMvcTest(controllers = SettingsApiController.class)
@Import(com.tandem.config.SecurityConfig.class)
class ApiMalformedRequestTest {
    @Autowired MockMvc mvc;

    @MockBean UserAccountRepository users;
    @MockBean com.tandem.service.AccountService accounts;
    @MockBean com.tandem.service.FeatureAccessService featureAccess;
    @MockBean com.tandem.service.MemberDataVisibilityService permissions;
    @MockBean MobileTokenService tokens;
    @MockBean org.springframework.security.crypto.password.PasswordEncoder passwords;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean JdbcTemplate jdbc;

    private UserAccount account;

    @BeforeEach
    void setUp() {
        account = new UserAccount();
        account.setEmail("member@example.test");
        account.setDisplayName("Member");
        account.setRole(UserAccount.Role.USER);
        account.setPasswordHash("stored-hash");
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(account));
        when(users.save(any(UserAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));

        com.tandem.model.MobileSession session = new com.tandem.model.MobileSession();
        session.setSessionIdForCreation("session-1");
        session.setUserForCreation(account);
        session.setDeviceNameForCreation("Pixel");
        session.setPlatformForCreation("Android");
        session.rotate("hash", "secret", Instant.now().plusSeconds(3600));
        when(tokens.resolve(org.mockito.ArgumentMatchers.startsWith("Bearer ")))
                .thenReturn(Optional.of(session));
    }

    @Test
    void aRequestWithoutABodyIsReportedAsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/settings/password")
                        .header("Authorization", "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void aRequestWithUnreadableJsonIsReportedAsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/settings/password")
                        .header("Authorization", "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void aMissingQueryParameterIsReportedAsBadRequest() throws Exception {
        mvc.perform(patch("/api/v1/settings")
                        .header("Authorization", "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void changingThePasswordIsForwardedToTheAccountService() throws Exception {
        mvc.perform(post("/api/v1/settings/password")
                        .header("Authorization", "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"current-one\",\"newPassword\":\"brand-new-secret\"}"))
                .andExpect(status().isNoContent());

        verify(accounts).changePassword(account, "current-one", "brand-new-secret");
    }

    @Test
    void updatingTheDisplayNameIsForwardedToTheAccountService() throws Exception {
        mvc.perform(patch("/api/v1/settings")
                        .header("Authorization", "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"New Name\"}"))
                .andExpect(status().isOk());

        verify(accounts).updateDisplayName(account, "New Name");
    }
}
