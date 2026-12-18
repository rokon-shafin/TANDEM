package com.tandem.web;

import com.tandem.config.SecurityConfig;
import com.tandem.model.UserAccount;
import com.tandem.repository.ActivityRepository;
import com.tandem.repository.FocusSessionRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.HabitService;
import com.tandem.service.NotificationService;
import com.tandem.service.ScheduleService;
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

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(com.tandem.controller.DashboardController.class)
@Import(SecurityConfig.class)
class DashboardRenderingTest {
    @Autowired MockMvc mvc;
    @MockBean TaskRepository tasks;
    @MockBean ActivityRepository activities;
    @MockBean UserAccountRepository users;
    @MockBean GoalRepository goals;
    @MockBean ScheduleService schedule;
    @MockBean HabitService habits;
    @MockBean FocusSessionRepository focus;
    @MockBean com.tandem.repository.ClassRoutineRepository classRoutines;
    @MockBean NotificationService notifications;
    @MockBean com.tandem.service.MemberDataVisibilityService visibility;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean JdbcTemplate jdbc;

    @Test
    void rendersOverviewWithEmptyProductivityDataForMember() throws Exception {
        UserAccount member = new UserAccount();
        member.setEmail("member@example.test");
        member.setDisplayName("Member");
        member.setTimezone("Asia/Dhaka");
        ReflectionTestUtils.setField(member, "id", 1L);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(member));
        when(tasks.findVisibleTo(anyLong(), anyBoolean())).thenReturn(List.of());
        when(schedule.day(any(UserAccount.class), any())).thenReturn(List.of());
        when(habits.list(any(UserAccount.class))).thenReturn(List.of());
        when(focus.findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(anyLong(), any(), any(), any())).thenReturn(List.of());
        when(goals.findVisibleTo(anyLong(), anyBoolean())).thenReturn(List.of());
        when(goals.countVisibleByStatus(anyLong(), anyBoolean(), any())).thenReturn(0L);
        when(notifications.unread(anyLong())).thenReturn(0L);
        when(activities.findVisibleForDashboard(anyLong(), anyBoolean(), any())).thenReturn(List.of());

        mvc.perform(get("/").with(user("member@example.test").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Good <span id=\"greeting-period\">day</span>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<span>Member</span>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("YOUR DAY AT A GLANCE")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Today’s priorities")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Today’s schedule")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Tasks completed")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Focus hours")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Goal progress")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Next deadlines")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("YOUR TOOLKIT")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Today’s habits"))));
    }
}
