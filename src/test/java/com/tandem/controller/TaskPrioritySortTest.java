package com.tandem.controller;

import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import com.tandem.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TaskPrioritySortTest {
    @Test
    void prioritySortUsesRequestedDirectionAndDeterministicIdTieBreak() {
        assertSort("priority-asc", org.springframework.data.domain.Sort.Direction.ASC);
        assertSort("priority-desc", org.springframework.data.domain.Sort.Direction.DESC);
    }

    @Test
    void titleAndDeadlineSortsAlsoAddIdTieBreak() {
        assertSort("title", org.springframework.data.domain.Sort.Direction.ASC);
        assertSort("deadline", org.springframework.data.domain.Sort.Direction.ASC);
    }

    private void assertSort(String requested, org.springframework.data.domain.Sort.Direction expectedDirection) {
        TaskRepository tasks = mock(TaskRepository.class);
        when(tasks.findVisiblePageTo(any(), anyBoolean(), any(), anyString(), anyString(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        UserAccount user = new UserAccount();
        UserAccountRepository users = mock(UserAccountRepository.class);
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(user));
        TaskController controller = new TaskController(tasks, users, mock(TaskService.class),
                mock(TaskHistoryRepository.class), mock(AttachmentService.class),
                mock(MemberDataVisibilityService.class));
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("member@example.test");

        controller.list("", "", null, requested, 0, new ExtendedModelMap(), authentication);

        var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(tasks).findVisiblePageTo(any(), anyBoolean(), any(), anyString(), anyString(), page.capture());
        var orders = page.getValue().getSort().stream().toList();
        assertEquals(2, orders.size());
        assertEquals(expectedDirection, orders.get(0).getDirection());
        assertEquals("id", orders.get(1).getProperty());
        assertEquals(org.springframework.data.domain.Sort.Direction.ASC, orders.get(1).getDirection());
        if (requested.startsWith("priority")) assertTrue(orders.get(0).getProperty().contains("t.priority"));
        else assertEquals(requested, orders.get(0).getProperty());
    }
}
