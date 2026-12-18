package com.tandem.service;

import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class VisibilityWriteBoundaryTest {
    @Test
    void explicitTaskDenialBlocksTaskLinkFromFocusAndTimeTracking() {
        UserAccount owner = mock(UserAccount.class);
        UserAccount member = mock(UserAccount.class);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getDeletedAt()).thenReturn(null);
        when(task.getOwner()).thenReturn(owner);
        when(owner.getId()).thenReturn(1L);
        when(member.getId()).thenReturn(2L);
        // Capture the id first: stubbing on member.getId() inside another stubbing call
        // leaves the outer stub unfinished, which Mockito rejects.
        Long memberId = member.getId();

        TaskRepository focusTasks = mock(TaskRepository.class);
        when(focusTasks.findWithOwnerById(3L)).thenReturn(Optional.of(task));
        FocusSessionRepository focusSessions = mock(FocusSessionRepository.class);
        TimeEntryRepository focusEntries = mock(TimeEntryRepository.class);
        when(focusSessions.findFirstByOwnerIdAndCompletedAtIsNullOrderByStartedAtDesc(member.getId()))
                .thenReturn(Optional.empty());
        when(focusEntries.lockTimerOwner(memberId)).thenReturn(Optional.of(memberId));
        when(focusEntries.findFirstByOwnerIdAndStoppedAtIsNull(memberId)).thenReturn(Optional.empty());
        MemberDataVisibilityService focusVisibility = mock(MemberDataVisibilityService.class);
        when(focusVisibility.mayView(owner, member, "TASKS", true)).thenReturn(false);
        UserAccountRepository focusUsers = mock(UserAccountRepository.class);
        when(focusUsers.lockByIdForUpdate(member.getId())).thenReturn(Optional.of(member));
        FocusSessionRepository savedSessions = mock(FocusSessionRepository.class);
        FocusSessionService focusService = new FocusSessionService(savedSessions, focusTasks,
                mock(DistractionEntryRepository.class), focusEntries, focusVisibility, focusUsers);

        assertThrows(AccessDeniedException.class,
                () -> focusService.start(member, com.tandem.model.FocusSession.Type.FOCUS, 600, 3L, ""));
        verify(savedSessions, never()).save(any());

        TaskRepository timeTasks = mock(TaskRepository.class);
        when(timeTasks.findWithOwnerById(3L)).thenReturn(Optional.of(task));
        TimeEntryRepository entries = mock(TimeEntryRepository.class);
        when(entries.lockTimerOwner(memberId)).thenReturn(Optional.of(memberId));
        when(entries.findFirstByOwnerIdAndStoppedAtIsNull(memberId)).thenReturn(Optional.empty());
        FocusSessionRepository noActiveFocus = mock(FocusSessionRepository.class);
        when(noActiveFocus.findFirstByOwnerIdAndCompletedAtIsNullOrderByStartedAtDesc(member.getId()))
                .thenReturn(Optional.empty());
        MemberDataVisibilityService timeVisibility = mock(MemberDataVisibilityService.class);
        when(timeVisibility.mayView(owner, member, "TASKS", true)).thenReturn(false);
        TimeTrackingService timeService = new TimeTrackingService(entries, timeTasks,
                mock(ScheduledActivityRepository.class), noActiveFocus, timeVisibility);

        assertThrows(AccessDeniedException.class, () -> timeService.start(member, 3L, null, ""));
        verify(entries, never()).save(any());
    }

    @Test
    void knowledgeLinkCannotUseTaskWhenModuleVisibilityIsDenied() {
        UserAccount owner = mock(UserAccount.class);
        UserAccount member = mock(UserAccount.class);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getDeletedAt()).thenReturn(null);
        when(task.getOwner()).thenReturn(owner);
        TaskRepository tasks = mock(TaskRepository.class);
        when(tasks.findWithOwnerById(5L)).thenReturn(Optional.of(task));
        KnowledgeItemRepository items = mock(KnowledgeItemRepository.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(visibility.mayView(owner, member, "TASKS", true)).thenReturn(false);
        KnowledgeService service = new KnowledgeService(items, mock(LearningPathRepository.class), tasks,
                mock(GoalRepository.class), mock(AuditLogRepository.class), visibility);

        assertThrows(AccessDeniedException.class,
                () -> service.create(member, "Note", "", null, "General", "", "", null, 5L, null));
        verify(items, never()).save(any());
    }
}
