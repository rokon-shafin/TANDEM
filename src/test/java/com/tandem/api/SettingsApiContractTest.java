package com.tandem.api;

import com.tandem.model.MobileSession;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The quiet-hours window and the accountability early reminder are part of the Android
 * profile contract, so the API has to store and return them.
 */
@WebMvcTest(controllers = SettingsApiController.class)
@Import(com.tandem.config.SecurityConfig.class)
class SettingsApiContractTest {
    @Autowired MockMvc mvc;

    @MockBean UserAccountRepository users;
    @MockBean com.tandem.service.AccountService accounts;
    @MockBean com.tandem.service.FeatureAccessService featureAccess;
    @MockBean com.tandem.service.MemberDataVisibilityService permissions;
    @MockBean com.tandem.api.MobileTokenService tokens;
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
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(account));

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
    void settingsStartWithoutQuietHoursAndUseTheDefaultEarlyReminder() throws Exception {
        mvc.perform(get("/api/v1/settings").header("Authorization", "Bearer abc.def"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quietHoursStart").doesNotExist())
                .andExpect(jsonPath("$.quietHoursEnd").doesNotExist())
                .andExpect(jsonPath("$.accountabilityEarlyReminderMinutes").value(15));
    }

    @Test
    void quietHoursAndTheEarlyReminderAreStoredAndReturned() throws Exception {
        mvc.perform(patch("/api/v1/settings")
                        .header("Authorization", "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quietHoursStart\":\"22:30\",\"quietHoursEnd\":\"07:00\","
                                + "\"accountabilityEarlyReminderMinutes\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quietHoursStart").value("22:30"))
                .andExpect(jsonPath("$.quietHoursEnd").value("07:00"))
                .andExpect(jsonPath("$.accountabilityEarlyReminderMinutes").value(30));

        org.junit.jupiter.api.Assertions.assertEquals("22:30", account.getQuietHoursStart().toString());
        org.junit.jupiter.api.Assertions.assertEquals("07:00", account.getQuietHoursEnd().toString());
        org.junit.jupiter.api.Assertions.assertEquals(30, account.getAccountabilityEarlyReminderMinutes());
    }

    @Test
    void anInvalidQuietHourIsRejected() throws Exception {
        mvc.perform(patch("/api/v1/settings")
                        .header("Authorization", "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quietHoursStart\":\"25:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void anUnsupportedEarlyReminderIsRejected() throws Exception {
        mvc.perform(patch("/api/v1/settings")
                        .header("Authorization", "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountabilityEarlyReminderMinutes\":7}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }
}
