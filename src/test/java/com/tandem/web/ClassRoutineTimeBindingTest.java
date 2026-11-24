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
    void routinePageUsesTheSharedTwelveHourTimePickerEnhancement() throws Exception {
        UserAccount member = account();
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(routines.list(member)).thenReturn(List.of());

        mvc.perform(get("/routine").with(user("member@example.test").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("type=\"time\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/js/time-picker.js?v=20261125-12h-fix1")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"startTime\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"endTime\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"_csrf\"")));
    }

    @Test
    void routinePageRendersExistingClassRows() throws Exception {
        UserAccount member = account();
        ClassRoutine routine = new ClassRoutine(member, DayOfWeek.MONDAY, LocalTime.of(9, 0),
                LocalTime.of(10, 30), "Algorithms", "B-204", "Instructor", ClassRoutine.Color.BLUE);
        ReflectionTestUtils.setField(routine, "id", 12L);
        ClassRoutine secondMonday = new ClassRoutine(member, DayOfWeek.MONDAY, LocalTime.of(13, 0),
                LocalTime.of(14, 0), "Databases", "C-101", null, ClassRoutine.Color.VIOLET);
        ReflectionTestUtils.setField(secondMonday, "id", 14L);
        UserAccount partner = account();
        partner.setEmail("partner@example.test");
        partner.setDisplayName("Nadia Rahman");
        ReflectionTestUtils.setField(partner, "id", 2L);
        ClassRoutine partnerRoutine = new ClassRoutine(partner, DayOfWeek.MONDAY, LocalTime.of(11, 0),
                LocalTime.of(12, 0), "Statistics", null, null, ClassRoutine.Color.MINT);
        ReflectionTestUtils.setField(partnerRoutine, "id", 13L);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(users.findAll()).thenReturn(List.of(member, partner));
        when(routines.list(member)).thenReturn(List.of(routine, secondMonday, partnerRoutine));

        String html = mvc.perform(get("/routine").with(user("member@example.test").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Algorithms")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("9:00 AM – 10:30 AM")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Databases")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("B-204")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Statistics")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Nadia Rahman · Weekly schedule")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Weekly schedule")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Room not set")))
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertEquals(14, html.split("class=\"routine-chart-day\"", -1).length - 1);
        org.junit.jupiter.api.Assertions.assertEquals(2, html.split(">Monday</h3>", -1).length - 1);
        org.junit.jupiter.api.Assertions.assertFalse(html.contains("My Routine</h3>"));
        int ownChart = html.indexOf("Member · Weekly schedule");
        int partnerChart = html.indexOf("Nadia Rahman · Weekly schedule");
        org.junit.jupiter.api.Assertions.assertTrue(ownChart >= 0 && partnerChart > ownChart);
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

    @Test
    void databaseConstraintFailureReturnsToTheRoutineFormWithAnActionableMessage() throws Exception {
        UserAccount member = account();
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(routines.list(member)).thenReturn(List.of());
        when(routines.create(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("constraint"));

        mvc.perform(post("/routine").with(user("member@example.test").roles("USER")).with(csrf())
                        .param("subject", "Algorithms").param("weekday", "MONDAY")
                        .param("startTime", "08:00").param("endTime", "09:30").param("color", "BLUE"))
                .andExpect(status().isOk())
                .andExpect(view().name("routine"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("TANDEM could not save this class to the database.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Algorithms")));
    }

    @Test
    void routineFormSurvivesWhenDatabaseAlsoFailsWhileReloadingSchedule() throws Exception {
        UserAccount member = account();
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(routines.create(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("constraint"));
        when(routines.list(member)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("database unavailable"));

        mvc.perform(post("/routine").with(user("member@example.test").roles("USER")).with(csrf())
                        .param("subject", "Algorithms").param("weekday", "MONDAY")
                        .param("startTime", "08:00").param("endTime", "09:30").param("color", "BLUE"))
                .andExpect(status().isOk())
                .andExpect(view().name("routine"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("TANDEM could not save this class to the database.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("weekly schedule could not be loaded")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Algorithms")));
    }

    private static UserAccount account() {
        UserAccount member = new UserAccount();
        member.setEmail("member@example.test");
        member.setDisplayName("Member");
        ReflectionTestUtils.setField(member, "id", 1L);
        return member;
    }
}
