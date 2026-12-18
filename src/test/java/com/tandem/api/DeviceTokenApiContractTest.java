package com.tandem.api;

import com.tandem.model.MobileDeviceToken;
import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileDeviceTokenRepository;
import com.tandem.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers the relocated push device-token routes, which the Android client calls
 * under /api/v1/notifications/device-token rather than /api/v1/auth/device-token.
 */
@WebMvcTest(controllers = NotificationApiController.class)
@Import(com.tandem.config.SecurityConfig.class)
class DeviceTokenApiContractTest {
    @Autowired MockMvc mvc;

    @MockBean UserAccountRepository users;
    @MockBean MobileDeviceTokenRepository deviceTokens;
    @MockBean com.tandem.repository.NotificationRepository notificationRepository;
    @MockBean com.tandem.service.NotificationService notifications;
    @MockBean com.tandem.api.MobileTokenService tokens;
    @MockBean org.springframework.security.crypto.password.PasswordEncoder passwords;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean com.tandem.service.AccountService accounts;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean JdbcTemplate jdbc;

    private UserAccount account;

    @BeforeEach
    void authenticate() {
        account = new UserAccount();
        account.setEmail("member@example.test");
        account.setDisplayName("Member");

        MobileSession session = new MobileSession();
        session.setSessionIdForCreation("session-1");
        session.setUserForCreation(account);
        session.setDeviceNameForCreation("Pixel");
        session.setPlatformForCreation("Android");
        session.rotate("hash", "secret", Instant.now().plusSeconds(3600));

        when(tokens.resolve(org.mockito.ArgumentMatchers.startsWith("Bearer ")))
                .thenReturn(Optional.of(session));
    }

    @Test
    void registeringADeviceTokenStoresItAgainstTheAuthenticatedUser() throws Exception {
        when(deviceTokens.findByToken("push-token-abc")).thenReturn(Optional.empty());

        mvc.perform(put("/api/v1/notifications/device-token")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"push-token-abc\"}"))
                .andExpect(status().isNoContent());

        verify(deviceTokens).save(any(MobileDeviceToken.class));
    }

    @Test
    void registeringADeviceTokenWithoutATokenIsRejected() throws Exception {
        mvc.perform(put("/api/v1/notifications/device-token")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"))
                .andExpect(jsonPath("$.status").value(400));

        verify(deviceTokens, never()).save(any(MobileDeviceToken.class));
    }

    @Test
    void revokingADeviceTokenMarksItRevoked() throws Exception {
        MobileDeviceToken token = new MobileDeviceToken();
        token.setUserForCreation(account);
        token.setTokenForCreation("push-token-abc");
        token.setPlatformForCreation("Android");
        when(deviceTokens.findByToken("push-token-abc")).thenReturn(Optional.of(token));

        mvc.perform(post("/api/v1/notifications/device-token/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"push-token-abc\"}"))
                .andExpect(status().isNoContent());

        verify(deviceTokens).save(token);
        org.junit.jupiter.api.Assertions.assertTrue(token.isRevoked());
    }

    @Test
    void revokingADeviceTokenWithoutATokenIsRejected() throws Exception {
        mvc.perform(post("/api/v1/notifications/device-token/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void theDeviceTokenRoutesAreNotExposedUnderTheAuthNamespace() throws Exception {
        mvc.perform(put("/api/v1/auth/device-token")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"push-token-abc\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("not_found"))
                .andExpect(jsonPath("$.status").value(404));

        mvc.perform(post("/api/v1/auth/device-token/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"push-token-abc\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("not_found"));
    }

    @Test
    void deviceTokenRoutesRequireAuthentication() throws Exception {
        mvc.perform(put("/api/v1/notifications/device-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"push-token-abc\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));

        mvc.perform(post("/api/v1/notifications/device-token/revoke")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"push-token-abc\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));
    }

    @Test
    void revokingAnotherUsersDeviceTokenLeavesItUntouched() throws Exception {
        UserAccount other = new UserAccount();
        other.setEmail("other@example.test");
        other.setDisplayName("Other");
        MobileDeviceToken token = new MobileDeviceToken();
        token.setUserForCreation(other);
        token.setTokenForCreation("push-token-abc");
        when(deviceTokens.findByToken("push-token-abc")).thenReturn(Optional.of(token));

        mvc.perform(post("/api/v1/notifications/device-token/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"push-token-abc\"}"))
                .andExpect(status().isNoContent());

        verify(deviceTokens, never()).save(any(MobileDeviceToken.class));
        org.junit.jupiter.api.Assertions.assertFalse(token.isRevoked());
    }

    @Test
    void anUnknownDeviceTokenIsAcceptedAsANoOp() throws Exception {
        when(deviceTokens.findByToken("unknown-token")).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/notifications/device-token/revoke")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"unknown-token\"}"))
                .andExpect(status().isNoContent());

        verify(deviceTokens, never()).save(any(MobileDeviceToken.class));
    }

    @Test
    void registeringADeviceTokenUpdatesTheExistingRegistration() throws Exception {
        MobileDeviceToken existing = new MobileDeviceToken();
        existing.setUserForCreation(account);
        existing.setTokenForCreation("push-token-abc");
        existing.setPlatformForCreation("Android");
        when(deviceTokens.findByToken("push-token-abc")).thenReturn(Optional.of(existing));

        mvc.perform(put("/api/v1/notifications/device-token")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"push-token-abc\"}"))
                .andExpect(status().isNoContent());

        verify(deviceTokens).save(existing);
        org.junit.jupiter.api.Assertions.assertEquals("push-token-abc", existing.getToken());
    }
}
