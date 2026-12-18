package com.tandem.web;

import com.tandem.config.SecurityConfig;
import com.tandem.model.ClassRoutine;
import com.tandem.model.Goal;
import com.tandem.model.ScheduledActivity;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.ClassRoutineRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.ScheduledActivityRepository;
import com.tandem.repository.TaskRepository;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(com.tandem.controller.CalendarController.class)
@Import(SecurityConfig.class)
class CalendarRenderingTest {
    @Autowired MockMvc mvc;
    @MockBean TaskRepository tasks;
    @MockBean GoalRepository goals;
    @MockBean UserAccountRepository users;
    @MockBean ScheduledActivityRepository scheduledActivities;
    @MockBean ClassRoutineRepository classRoutines;
    @MockBean com.tandem.service.MemberDataVisibilityService visibility;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean JdbcTemplate jdbc;

    @Test
    void monthViewIncludesAccessibleDateAndItemCountForCompactCalendar() throws Exception {
        UserAccount member = new UserAccount();
        member.setEmail("member@example.test");
        member.setDisplayName("Member");
        ReflectionTestUtils.setField(member, "id", 1L);
        LocalDate date = LocalDate.of(2026, 11, 24);
        ScheduledActivity activity = new ScheduledActivity(member, "Study algorithms", "Review trees", date,
                LocalTime.of(9, 0), LocalTime.of(10, 0), false, "Study", TaskRecord.Priority.HIGH,
                null, null, null, ScheduledActivity.Recurrence.NONE, null, null, -1);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(tasks.findCalendarVisibleTo(any(), any(), anyLong(), anyBoolean())).thenReturn(List.of());
        when(goals.findCalendarVisibleTo(any(), any(), anyLong(), anyBoolean())).thenReturn(List.of());
        when(scheduledActivities.findPotentialOccurrencesBetween(anyLong(), anyBoolean(), any(), any(), any()))
                .thenReturn(List.of(activity));
        when(classRoutines.findVisibleToWorkspace()).thenReturn(List.of());

        mvc.perform(get("/calendar").param("month", "2026-11")
                        .with(user("member@example.test").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "aria-label=\"Tuesday, November 24, 2026, 1 item\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-current=\"page\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("class=\"calendar-mobile-count\"")));
    }

    @Test
    void dayViewRendersScheduleBlocksAndRecurringClassRecords() throws Exception {
        UserAccount member = new UserAccount();
        member.setEmail("member@example.test");
        member.setDisplayName("Member");
        ReflectionTestUtils.setField(member, "id", 1L);
        LocalDate date = LocalDate.of(2026, 11, 24);
        ScheduledActivity activity = new ScheduledActivity(member, "Study algorithms", "Review trees", date,
                LocalTime.of(9, 0), LocalTime.of(10, 0), false, "Study", TaskRecord.Priority.HIGH,
                null, null, null, ScheduledActivity.Recurrence.NONE, null, null, -1);
        ClassRoutine course = new ClassRoutine(member, DayOfWeek.TUESDAY, LocalTime.of(11, 0),
                LocalTime.of(12, 15), "Data Structures", "B-204", "Prof. Rahman", ClassRoutine.Color.BLUE);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(tasks.findCalendarVisibleTo(any(), any(), anyLong(), anyBoolean())).thenReturn(List.of());
        when(goals.findCalendarVisibleTo(any(), any(), anyLong(), anyBoolean())).thenReturn(List.of());
        when(scheduledActivities.findPotentialOccurrencesBetween(anyLong(), anyBoolean(), any(), any(), any()))
                .thenReturn(List.of(activity));
        when(classRoutines.findVisibleToWorkspace()).thenReturn(List.of(course));
        when(visibility.mayView(any(), any(), anyString(), anyBoolean())).thenReturn(true);

        mvc.perform(get("/calendar").param("view", "day").param("date", date.toString())
                        .with(user("member@example.test").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Study algorithms")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Data Structures")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("B-204")));
    }
}
