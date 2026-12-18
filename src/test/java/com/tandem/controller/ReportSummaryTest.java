package com.tandem.controller;

import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ReportSummaryTest {
    @Test
    void exportTotalIncludesCancelledTasksAndDisplaysAccountZone() {
        TaskRepository tasks = mock(TaskRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserAccount viewer = mock(UserAccount.class);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(viewer));
        when(viewer.getId()).thenReturn(1L);
        when(viewer.getRole()).thenReturn(UserAccount.Role.USER);
        when(viewer.getTimezone()).thenReturn("America/New_York");
        when(tasks.countVisibleByStatus(1L, false, TaskRecord.Status.PENDING)).thenReturn(2L);
        when(tasks.countVisibleByStatus(1L, false, TaskRecord.Status.IN_PROGRESS)).thenReturn(3L);
        when(tasks.countVisibleByStatus(1L, false, TaskRecord.Status.COMPLETED)).thenReturn(4L);
        when(tasks.countVisibleByStatus(1L, false, TaskRecord.Status.CANCELLED)).thenReturn(5L);
        ReportController controller = new ReportController(tasks, mock(GoalRepository.class),
                mock(ActivityRepository.class), mock(ChallengeRepository.class), users);
        ExtendedModelMap model = new ExtendedModelMap();

        controller.page(model, authentication);

        assertEquals(9L, model.get("tasks"));
        assertEquals(5L, model.get("cancelledTasks"));
        assertEquals(14L, model.get("exportedTasks"));
        assertEquals("America/New_York", model.get("reportTimezone"));
    }
}
