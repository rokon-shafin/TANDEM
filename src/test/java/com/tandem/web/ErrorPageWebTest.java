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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Guards the shared HTML error page so the API v1 work does not regress the web UI.
 *
 * <p>The page renders the shared navigation fragment, which reads account details from the
 * {@code currentUser} model attribute. When that attribute is absent the page must still render.
 */
@WebMvcTest(controllers = com.tandem.web.GlobalExceptionHandler.class)
@Import(SecurityConfig.class)
class ErrorPageWebTest {
    @Autowired MockMvc mvc;
    @MockBean UserAccountRepository users;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean JdbcTemplate jdbc;

    @Test
    void anUnmatchedWebPathRendersTheHtmlErrorPage() throws Exception {
        mvc.perform(get("/no-such-page"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(org.springframework.http.MediaType.TEXT_HTML))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Record not found")));
    }

    @Test
    void theErrorPageRendersForAnAuthenticatedMember() throws Exception {
        UserAccount member = new UserAccount();
        member.setEmail("member@example.test");
        member.setDisplayName("Member");
        member.setRole(UserAccount.Role.USER);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));

        mvc.perform(get("/tasks/999999").with(user("member@example.test").roles("USER")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Record not found")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("main-navigation")));
    }

    @Test
    void anAccountThatCannotBeLoadedIsSentToTheLoginPage() throws Exception {
        // The account status filter treats an unresolvable account as inactive, so the error
        // page is never reached for that request.
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.empty());

        mvc.perform(get("/tasks/999999").with(user("member@example.test").roles("USER")))
                .andExpect(status().is3xxRedirection())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Record not found"))));
    }
}
