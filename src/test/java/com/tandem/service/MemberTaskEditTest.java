package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MemberTaskEditTest {
    @Test
    void ownerCanEditOwnTaskAndCreatesHistoryAndAuditSnapshot() {
        TaskRepository tasks = mock(TaskRepository.class);
        TaskHistoryRepository history = mock(TaskHistoryRepository.class);
        AuditLogRepository audit = mock(AuditLogRepository.class);
        TaskRecord task = new TaskRecord();
        UserAccount owner = account(1L, UserAccount.Role.USER);
        task.setOwner(owner);
        task.setTitle("Old title");
        task.setDescription("Old description");
        task.setCategory("Old category");
        task.setPriority(TaskRecord.Priority.LOW);
        task.setDeadline(LocalDate.of(2026, 1, 1));
        when(tasks.findWithOwnerById(5L)).thenReturn(Optional.of(task));
        TaskService service = service(tasks, history, audit);

        service.updateDetails(5L, "New title", "New description", "Study", TaskRecord.Priority.HIGH,
                LocalDate.of(2026, 2, 1), owner);

        org.junit.jupiter.api.Assertions.assertEquals("New title", task.getTitle());
        org.junit.jupiter.api.Assertions.assertEquals("New description", task.getDescription());
        org.junit.jupiter.api.Assertions.assertEquals("Study", task.getCategory());
        org.junit.jupiter.api.Assertions.assertEquals(TaskRecord.Priority.HIGH, task.getPriority());
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(2026, 2, 1), task.getDeadline());
        verify(history).save(argThat(entry -> "EDITED".equals(entry.getAction())
                && "Old title".equals(entry.getOldValue()) && "New title".equals(entry.getNewValue())));
        verify(audit).save(argThat(entry -> "EDIT".equals(entry.getAction())
                && entry.getPreviousValues().contains("Old description")
                && entry.getNewValues().contains("New description")));
    }

    @Test
    void anotherMemberCannotEditOrDeleteTheTask() {
        TaskRepository tasks = mock(TaskRepository.class);
        TaskRecord task = mock(TaskRecord.class);
        UserAccount owner = account(1L, UserAccount.Role.USER);
        UserAccount stranger = account(2L, UserAccount.Role.USER);
        when(task.getDeletedAt()).thenReturn(null);
        when(task.getOwner()).thenReturn(owner);
        when(tasks.findWithOwnerById(5L)).thenReturn(Optional.of(task));
        TaskService service = service(tasks, mock(TaskHistoryRepository.class), mock(AuditLogRepository.class));

        assertThrows(AccessDeniedException.class, () -> service.updateDetails(5L, "No", null,
                "Study", TaskRecord.Priority.MEDIUM, null, stranger));
        assertThrows(AccessDeniedException.class, () -> service.softDelete(5L, "No", stranger));
        verify(task, never()).setTitle(any());
        verify(task, never()).softDelete();
    }

    @Test
    void ownerMaySoftDeleteOwnTask() {
        TaskRepository tasks = mock(TaskRepository.class);
        TaskHistoryRepository history = mock(TaskHistoryRepository.class);
        TaskRecord task = mock(TaskRecord.class);
        UserAccount owner = account(1L, UserAccount.Role.USER);
        when(task.getDeletedAt()).thenReturn(null);
        when(task.getOwner()).thenReturn(owner);
        when(task.getId()).thenReturn(5L);
        when(task.getTitle()).thenReturn("Remove this task");
        when(tasks.findWithOwnerById(5L)).thenReturn(Optional.of(task));

        service(tasks, history, mock(AuditLogRepository.class)).softDelete(5L, "No longer needed", owner);

        verify(task).softDelete();
        verify(history).save(argThat(entry -> "SOFT_DELETED".equals(entry.getAction())
                && "No longer needed".equals(entry.getNewValue())));
    }

    private TaskService service(TaskRepository tasks, TaskHistoryRepository history, AuditLogRepository audit) {
        return new TaskService(tasks, mock(ActivityRepository.class), audit, history,
                mock(NotificationService.class), mock(UserAccountRepository.class), mock(AchievementService.class),
                new MemberDataVisibilityService(mock(MemberDataVisibilityRepository.class),
                        mock(SharingPermissionRepository.class), mock(UserAccountRepository.class)));
    }

    private UserAccount account(long id, UserAccount.Role role) {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        return user;
    }
}
