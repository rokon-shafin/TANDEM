package com.tandem.service;

import com.tandem.model.AuditLog;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminModerationServiceTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditLogRepository audit = mock(AuditLogRepository.class);
    private final AttachmentService attachments = mock(AttachmentService.class);
    private final AdminModerationService service =
            new AdminModerationService(jdbc, audit, attachments);

    private static UserAccount user(long id, UserAccount.Role role) {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        return user;
    }

    private final UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
    private final UserAccount member = user(2L, UserAccount.Role.USER);
    private final UserAccount otherMember = user(3L, UserAccount.Role.USER);

    @Test
    void memberCannotClearAnotherMembersData() {
        assertThrows(AccessDeniedException.class,
                () -> service.clearCategory(member, otherMember, "tasks"));
        assertThrows(AccessDeniedException.class,
                () -> service.deleteItem(member, otherMember, "tasks", "9"));
        assertThrows(AccessDeniedException.class,
                () -> service.counts(member, otherMember));
        verifyNoInteractions(jdbc, audit);
    }

    @Test
    void masterAdminDataIsProtectedEvenFromTheAdminThemself() {
        assertThrows(AccessDeniedException.class,
                () -> service.clearCategory(admin, admin, "tasks"));
        assertThrows(AccessDeniedException.class,
                () -> service.deleteItem(admin, admin, "location", "9"));
        verifyNoInteractions(jdbc, audit);
    }

    @Test
    void unknownCategoryIsRejected() {
        // Calendar is derived from tasks/planner/goals/routines, not stored.
        assertThrows(IllegalArgumentException.class,
                () -> service.clearCategory(admin, member, "calendar"));
        assertThrows(IllegalArgumentException.class,
                () -> service.clearCategory(admin, member, "account"));
        verifyNoInteractions(jdbc, audit);
    }

    @Test
    void androidUppercaseUnderscoreCategoriesAreAcceptedAsAliases() {
        assertEquals("screen-time", AdminModerationService.requireCategory("SCREEN_TIME"));
        assertEquals("time-tracking", AdminModerationService.requireCategory("TIME_TRACKING"));
        assertEquals("tasks", AdminModerationService.requireCategory("TASKS"));
        assertEquals("tasks", AdminModerationService.requireCategory(" tasks "));
    }

    @Test
    void countsCoverEveryCategoryWithNumbersOnly() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), eq(2L))).thenReturn(4L);

        Map<String, Long> counts = service.counts(admin, member);

        assertEquals(AdminModerationService.CATEGORIES, List.copyOf(counts.keySet()));
        assertTrue(counts.values().stream().allMatch(count -> count == 4L));
        verify(audit, never()).save(any());
    }

    @Test
    void clearTasksRemovesChildrenAttachmentsAndAuditsWithoutContent() {
        when(jdbc.queryForList(contains("FROM attachments"), eq(String.class), eq(2L)))
                .thenReturn(List.of("stored-a.pdf"));
        when(jdbc.update(contains("DELETE FROM tasks WHERE owner_id"), eq(2L))).thenReturn(5);

        AdminModerationService.ModerationResult result =
                service.clearCategory(admin, member, "tasks");

        assertEquals("tasks", result.category());
        assertEquals(5, result.deletedCount());
        verify(jdbc).update(contains("DELETE FROM task_history"), eq(2L));
        verify(jdbc).update(contains("DELETE FROM attachments"), eq(2L));
        verify(attachments).deleteStoredFilesAfterCommit(List.of("stored-a.pdf"));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(audit).save(captor.capture());
        AuditLog entry = captor.getValue();
        assertEquals(admin, entry.getAdministrator());
        assertEquals(member, entry.getAffectedUser());
        assertEquals("ADMIN_DATA_MODERATION", entry.getRecordType());
        assertEquals(2L, entry.getRecordId());
        assertEquals("CLEAR_CATEGORY", entry.getAction());
        assertEquals("category=tasks, deletedCount=5", entry.getNewValues());
        assertNull(entry.getPreviousValues());
    }

    @Test
    void consentOffDoesNotBlockDeletingStoredLocationAndScreenTime() {
        // The service never reads sharing_consent: consent gates viewing, not
        // moderation deletion of stored history.
        when(jdbc.update(contains("DELETE FROM location_point"), eq(2L))).thenReturn(7);
        when(jdbc.update(contains("DELETE FROM screen_time_day"), eq(2L))).thenReturn(3);

        assertEquals(7, service.clearCategory(admin, member, "location").deletedCount());
        assertEquals(3, service.clearCategory(admin, member, "screen-time").deletedCount());

        verify(jdbc).update(contains("DELETE FROM screen_time_app"), eq(2L));
        verify(jdbc, never()).queryForObject(contains("sharing_consent"), eq(Long.class), any());
        verify(audit, times(2)).save(any(AuditLog.class));
    }

    @Test
    void deleteItemRequiresTheItemToBelongToTheSubject() {
        when(jdbc.queryForObject(contains("FROM journal_entries"), eq(Long.class), eq(9L), eq(2L)))
                .thenReturn(0L);

        assertThrows(NoSuchElementException.class,
                () -> service.deleteItem(admin, member, "journal", "9"));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
        verify(audit, never()).save(any());
    }

    @Test
    void deleteScreenTimeDayUsesIsoDateAndRemovesAppRows() {
        when(jdbc.queryForObject(contains("FROM screen_time_day"), eq(Long.class),
                eq(2L), any())).thenReturn(1L);
        when(jdbc.update(contains("DELETE FROM screen_time_day"), eq(2L), any())).thenReturn(1);

        AdminModerationService.ModerationResult result =
                service.deleteItem(admin, member, "screen-time", "2026-12-01");

        assertEquals(1, result.deletedCount());
        verify(jdbc).update(contains("DELETE FROM screen_time_app"), eq(2L), any());

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(audit).save(captor.capture());
        assertEquals("DELETE_ITEM", captor.getValue().getAction());
        assertEquals("category=screen-time, itemId=2026-12-01, deletedCount=1",
                captor.getValue().getNewValues());
    }

    @Test
    void deleteStudyNotebookUsesUuidAndRemovesPagesTopicsEvents() {
        String notebookId = "123e4567-e89b-12d3-a456-426614174000";
        when(jdbc.queryForObject(contains("FROM study_notebooks"), eq(Long.class),
                any(), eq(2L))).thenReturn(1L);
        when(jdbc.update(contains("DELETE FROM study_notebooks"), any(), eq(2L))).thenReturn(1);

        assertEquals(1, service.deleteItem(admin, member, "study-notebooks", notebookId)
                .deletedCount());
        verify(jdbc).update(contains("DELETE FROM study_completion_events"), any(Object[].class));
        verify(jdbc).update(contains("DELETE FROM study_topics"), any(Object[].class));
        verify(jdbc).update(contains("DELETE FROM study_pages"), any(Object[].class));
        assertThrows(IllegalArgumentException.class,
                () -> service.deleteItem(admin, member, "study-notebooks", "not-a-uuid"));
    }

    @Test
    void clearChallengesAlsoRemovesTheMembersParticipationElsewhere() {
        when(jdbc.update(contains("DELETE FROM challenges WHERE created_by"), eq(2L)))
                .thenReturn(2);

        assertEquals(2, service.clearCategory(admin, member, "challenges").deletedCount());
        verify(jdbc).update(contains("DELETE FROM challenge_participants"), eq(2L), eq(2L));
    }
}
