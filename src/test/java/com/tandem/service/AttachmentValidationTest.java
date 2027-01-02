package com.tandem.service;

import com.tandem.model.Attachment;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.AttachmentRepository;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.TaskRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttachmentValidationTest {
    private final Path directory = Path.of("target", "attachment-validation-" + java.util.UUID.randomUUID());

    @AfterEach
    void cleanWorkspaceArtifacts() throws Exception {
        if (java.nio.file.Files.exists(directory)) try (var files = java.nio.file.Files.walk(directory)) {
            files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try { java.nio.file.Files.deleteIfExists(path); }
                catch (java.io.IOException e) { throw new RuntimeException(e); }
            });
        }
    }

    @Test
    void requiresTheCompletePngSignature() {
        byte[] partialSignature = {(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0, 1};
        assertInvalid("image.png", "image/png", partialSignature);
    }

    @Test
    void requiresJpegStartAndEndMarkers() {
        assertInvalid("image.jpg", "image/jpeg", new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0});
    }

    @Test
    void requiresDocxZipPackageEntries() {
        assertInvalid("document.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                new byte[]{'P', 'K', 3, 4, 0, 0, 0, 0});
    }

    @Test
    void acceptsDocxOnlyWithLinkedAndWellFormedOfficePackageParts() throws Exception {
        TaskRepository tasks = mock(TaskRepository.class);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getDeletedAt()).thenReturn(null);
        when(tasks.findWithOwnerById(1L)).thenReturn(Optional.of(task));
        AttachmentRepository attachments = mock(AttachmentRepository.class);
        when(attachments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        UserAccount admin = mock(UserAccount.class);
        when(admin.getRole()).thenReturn(UserAccount.Role.MASTER_ADMIN);
        MemberDataVisibilityService visibility = allowMasterAdmin();
        AttachmentService service = new AttachmentService(directory.toString(), attachments, tasks,
                mock(AuditLogRepository.class), visibility);
        String types = "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>";
        String relationships = "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>";
        String document = "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body/></w:document>";
        byte[] docx = zip("[Content_Types].xml", types, "_rels/.rels", relationships,
                "word/document.xml", document);

        Attachment saved = service.upload(1L, new MockMultipartFile("file", "study.docx", "text/plain", docx), admin);

        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", saved.getMediaType());
    }

    @Test
    void derivesStoredMimeTypeFromValidatedContent() {
        TaskRepository tasks = mock(TaskRepository.class);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getDeletedAt()).thenReturn(null);
        when(tasks.findWithOwnerById(1L)).thenReturn(Optional.of(task));
        AttachmentRepository attachments = mock(AttachmentRepository.class);
        when(attachments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        UserAccount admin = mock(UserAccount.class);
        when(admin.getRole()).thenReturn(UserAccount.Role.MASTER_ADMIN);
        MemberDataVisibilityService visibility = allowMasterAdmin();
        AttachmentService service = new AttachmentService(directory.toString(), attachments, tasks,
                mock(AuditLogRepository.class), visibility);
        byte[] pdf = "%PDF-1.7\ncontent\n%%EOF".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        MockMultipartFile upload = new MockMultipartFile("file", "report.pdf", "text/plain", pdf);

        Attachment saved = service.upload(1L, upload, admin);

        assertEquals("application/pdf", saved.getMediaType());
        assertEquals(pdf.length, saved.getSizeBytes());
    }

    @Test
    void removesUploadedFileWhenDatabaseTransactionRollsBack() throws Exception {
        TaskRepository tasks = mock(TaskRepository.class);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getDeletedAt()).thenReturn(null);
        when(tasks.findWithOwnerById(1L)).thenReturn(Optional.of(task));
        AttachmentRepository attachments = mock(AttachmentRepository.class);
        when(attachments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        UserAccount admin = mock(UserAccount.class);
        when(admin.getRole()).thenReturn(UserAccount.Role.MASTER_ADMIN);
        MemberDataVisibilityService visibility = allowMasterAdmin();
        AttachmentService service = new AttachmentService(directory.toString(), attachments, tasks,
                mock(AuditLogRepository.class), visibility);
        byte[] pdf = "%PDF-1.7\ncontent\n%%EOF".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            Attachment saved = service.upload(1L,
                    new MockMultipartFile("file", "report.pdf", "application/pdf", pdf), admin);
            Path stored = directory.resolve(saved.getStoredName());
            assertTrue(java.nio.file.Files.exists(stored));
            org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
                    .forEach(sync -> sync.afterCompletion(
                            org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK));
            assertFalse(java.nio.file.Files.exists(stored));
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void deletesStoredFileOnlyAfterSoftDeleteTransactionCommits() throws Exception {
        java.nio.file.Files.createDirectories(directory);
        Path stored = directory.resolve("existing.pdf");
        java.nio.file.Files.writeString(stored, "pdf");
        Attachment attachment = mock(Attachment.class);
        TaskRecord task = mock(TaskRecord.class);
        when(attachment.getStoredName()).thenReturn("existing.pdf");
        when(attachment.getOwner()).thenReturn(mock(UserAccount.class));
        when(attachment.getOriginalName()).thenReturn("report.pdf");
        when(attachment.getTask()).thenReturn(task);
        when(task.getId()).thenReturn(9L);
        AttachmentRepository attachments = mock(AttachmentRepository.class);
        when(attachments.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(attachment));
        UserAccount admin = mock(UserAccount.class);
        when(admin.getRole()).thenReturn(UserAccount.Role.MASTER_ADMIN);
        MemberDataVisibilityService visibility = allowMasterAdmin();
        AttachmentService service = new AttachmentService(directory.toString(), attachments,
                mock(TaskRepository.class), mock(AuditLogRepository.class), visibility);

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            assertEquals(9L, service.delete(2L, admin));
            assertTrue(java.nio.file.Files.exists(stored), "file must remain until database commit");
            org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
                    .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
            assertFalse(java.nio.file.Files.exists(stored));
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private void assertInvalid(String filename, String type, byte[] bytes) {
        TaskRepository tasks = mock(TaskRepository.class);
        TaskRecord task = mock(TaskRecord.class);
        when(task.getDeletedAt()).thenReturn(null);
        when(tasks.findWithOwnerById(1L)).thenReturn(Optional.of(task));
        AttachmentRepository attachments = mock(AttachmentRepository.class);
        UserAccount admin = mock(UserAccount.class);
        when(admin.getRole()).thenReturn(UserAccount.Role.MASTER_ADMIN);
        MemberDataVisibilityService visibility = allowMasterAdmin();
        AttachmentService service = new AttachmentService(directory.toString(), attachments, tasks,
                mock(AuditLogRepository.class), visibility);

        assertThrows(IllegalArgumentException.class, () -> service.upload(1L,
                new MockMultipartFile("file", filename, type, bytes), admin));
        verify(attachments, never()).save(any());
    }

    private byte[] zip(String... nameAndContents) throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(bytes)) {
            for (int i = 0; i < nameAndContents.length; i += 2) {
                zip.putNextEntry(new java.util.zip.ZipEntry(nameAndContents[i]));
                zip.write(nameAndContents[i + 1].getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private MemberDataVisibilityService allowMasterAdmin() {
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(visibility.allows(any(), any(), any(), any())).thenAnswer(invocation -> {
            UserAccount actor = invocation.getArgument(1);
            return actor != null && actor.getRole() == UserAccount.Role.MASTER_ADMIN;
        });
        return visibility;
    }
}
