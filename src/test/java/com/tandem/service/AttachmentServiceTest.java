package com.tandem.service;

import com.tandem.model.Attachment;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.AttachmentRepository;
import com.tandem.repository.TaskRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Covers the attachment upload contract: accepted types are stored, rejected types are
 * refused, and a database failure must not leave an orphaned file on disk.
 */
class AttachmentServiceTest {
    /** A minimal but valid PNG: the 8-byte signature plus enough bytes to satisfy the length check. */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A,
            0, 0, 0, 13, 'I', 'H', 'D', 'R',
            0, 0, 0, 1, 0, 0, 0, 1};

    @TempDir
    Path uploadRoot;

    @Test
    void storesAnAcceptedUploadAndPersistsItsMetadata() {
        var attachments = mock(AttachmentRepository.class);
        var tasks = mock(TaskRepository.class);
        var service = service(attachments, tasks);

        when(tasks.findWithOwnerById(1L)).thenReturn(Optional.of(task()));
        when(attachments.save(any(Attachment.class))).thenAnswer(call -> call.getArgument(0));

        MultipartFile file = new MockMultipartFile("file", "notes.png", "image/png", PNG);
        Attachment saved = service.upload(1L, file, owner());

        assertEquals("notes.png", saved.getOriginalName());
        assertEquals("image/png", saved.getMediaType());
        assertEquals(1, countStoredFiles());
    }

    @Test
    void refusesAnUnsupportedFileType() {
        var attachments = mock(AttachmentRepository.class);
        var tasks = mock(TaskRepository.class);
        var service = service(attachments, tasks);

        when(tasks.findWithOwnerById(1L)).thenReturn(Optional.of(task()));

        MultipartFile file = new MockMultipartFile("file", "payload.exe", "application/octet-stream", PNG);
        assertThrows(IllegalArgumentException.class, () -> service.upload(1L, file, owner()));
        assertEquals(0, countStoredFiles());
    }

    @Test
    void refusesAMemberWhoDoesNotOwnTheTask() {
        var attachments = mock(AttachmentRepository.class);
        var tasks = mock(TaskRepository.class);
        var service = service(attachments, tasks);

        when(tasks.findWithOwnerById(1L)).thenReturn(Optional.of(task()));

        UserAccount stranger = new UserAccount();
        stranger.setEmail("stranger@example.test");
        stranger.setDisplayName("Stranger");
        ReflectionTestUtils.setField(stranger, "id", 99L);

        MultipartFile file = new MockMultipartFile("file", "notes.png", "image/png", PNG);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.upload(1L, file, stranger));
        assertEquals(0, countStoredFiles());
    }

    @Test
    void aFailedDatabaseWriteLeavesNoOrphanedFileBehind() {
        var attachments = mock(AttachmentRepository.class);
        var tasks = mock(TaskRepository.class);
        var service = service(attachments, tasks);

        when(tasks.findWithOwnerById(1L)).thenReturn(Optional.of(task()));
        when(attachments.save(any(Attachment.class)))
                .thenThrow(new IllegalStateException("database unavailable"));

        MultipartFile file = new MockMultipartFile("file", "notes.png", "image/png", PNG);
        assertThrows(IllegalStateException.class, () -> service.upload(1L, file, owner()));

        assertEquals(0, countStoredFiles(), "A failed insert must not leave a file on disk.");
    }

    private AttachmentService service(AttachmentRepository attachments, TaskRepository tasks) {
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(visibility.allows(any(), any(), any(), any())).thenAnswer(invocation -> {
            UserAccount recordOwner = invocation.getArgument(0);
            UserAccount actor = invocation.getArgument(1);
            return actor != null && (actor.getRole() == UserAccount.Role.MASTER_ADMIN
                    || (recordOwner != null && java.util.Objects.equals(recordOwner.getId(), actor.getId())));
        });
        return new AttachmentService(uploadRoot.toString(), attachments, tasks,
                mock(com.tandem.repository.AuditLogRepository.class),
                visibility);
    }

    private long countStoredFiles() {
        try (var files = Files.list(uploadRoot)) {
            return files.count();
        } catch (Exception ex) {
            return 0L;
        }
    }

    private UserAccount owner() {
        UserAccount user = new UserAccount();
        user.setEmail("owner@example.test");
        user.setDisplayName("Owner");
        ReflectionTestUtils.setField(user, "id", 1L);
        return user;
    }

    private TaskRecord task() {
        TaskRecord task = new TaskRecord();
        task.setTitle("Task");
        task.setCategory("General");
        task.setOwner(owner());
        return task;
    }
}
