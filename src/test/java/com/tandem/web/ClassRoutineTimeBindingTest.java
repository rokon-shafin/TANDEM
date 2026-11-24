package com.tandem.web;

import com.tandem.config.SecurityConfig;
import com.tandem.model.ClassRoutine;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.ClassRoutineService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(com.tandem.controller.ClassRoutineController.class)
@Import(SecurityConfig.class)
class ClassRoutineTimeBindingTest {
    @Autowired MockMvc mvc;
    @MockBean UserAccountRepository users;
    @MockBean ClassRoutineService routines;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean JdbcTemplate jdbc;

    @Test
    void routinePageKeepsVisibleNativeTimePickers() throws Exception {
        UserAccount member = account();
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(routines.list(member)).thenReturn(List.of());

        mvc.perform(get("/routine").with(user("member@example.test").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("type=\"time\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-native-time")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"startTime\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"endTime\"")));
    }

    @ParameterizedTest
    @CsvSource({"08:00,09:30", "10:00,11:30", "13:00,14:30", "15:30,17:00", "18:00,20:00"})
    void bindsNativeTimeValuesAsLocalTime(String start, String end) throws Exception {
        UserAccount member = account();
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(routines.list(member)).thenReturn(List.of());

        mvc.perform(post("/routine").with(user("member@example.test").roles("USER")).with(csrf())
                        .param("subject", "Algorithms").param("weekday", "MONDAY")
                        .param("startTime", start).param("endTime", end).param("color", "BLUE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/routine?saved"));

        verify(routines).create(eq(member), eq(DayOfWeek.MONDAY), eq(LocalTime.parse(start)),
                eq(LocalTime.parse(end)), eq("Algorithms"), isNull(), isNull(), eq(ClassRoutine.Color.BLUE));
    }

    @Test
    void rejectsEndTimeThatIsNotAfterStartAndKeepsTheFormVisible() throws Exception {
        UserAccount member = account();
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(routines.list(member)).thenReturn(List.of());

        mvc.perform(post("/routine").with(user("member@example.test").roles("USER")).with(csrf())
                        .param("subject", "Algorithms").param("weekday", "MONDAY")
                        .param("startTime", "10:00").param("endTime", "09:30"))
                .andExpect(status().isOk())
                .andExpect(view().name("routine"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("End time must be later than start time.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Algorithms")));
        verify(routines, never()).create(any(), any(), any(), any(), any(), any(), any(), any());
    }

    private static UserAccount account() {
        UserAccount member = new UserAccount();
        member.setEmail("member@example.test");
        member.setDisplayName("Member");
        ReflectionTestUtils.setField(member, "id", 1L);
        return member;
    }
}
