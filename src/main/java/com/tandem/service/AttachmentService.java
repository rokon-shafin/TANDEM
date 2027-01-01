package com.tandem.service;

import com.tandem.model.Attachment;
import com.tandem.model.AuditLog;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.AttachmentRepository;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.TaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@Service
public class AttachmentService {
    private static final Logger log = LoggerFactory.getLogger(AttachmentService.class);
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final long MAX_UNCOMPRESSED_DOCX_BYTES = 30L * 1024 * 1024;
    private static final int MAX_DOCX_ENTRIES = 500;
    private final Path root;
    private final AttachmentRepository attachments;
    private final TaskRepository tasks;
    private final AuditLogRepository audit;
    private final MemberDataVisibilityService visibility;

    public AttachmentService(@Value("${app.upload.dir:uploads}") String directory,
                             AttachmentRepository attachments, TaskRepository tasks,
                             AuditLogRepository audit, MemberDataVisibilityService visibility) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
        this.attachments = attachments;
        this.tasks = tasks;
        this.audit = audit;
        this.visibility = visibility;
    }

    @Transactional
    public Attachment upload(Long taskId, MultipartFile file, UserAccount actor) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Choose a file to attach.");
        if (file.getSize() > MAX_BYTES) throw new IllegalArgumentException("Files must be 10 MB or smaller.");
        TaskRecord task = tasks.findWithOwnerById(taskId).filter(t -> t.getDeletedAt() == null).orElseThrow();
        if (!visibility.allows(task.getOwner(), actor, "TASKS", MemberDataVisibilityService.Operation.CREATE)) {
            throw new AccessDeniedException("You may not add attachments to this task.");
        }

        String originalName = file.getOriginalFilename();
        String extension = extension(originalName);
        byte[] content = content(file);
        if (content.length == 0 || content.length > MAX_BYTES) throw new IllegalArgumentException("Files must be 10 MB or smaller.");
        String mediaType = validateContent(extension, content);
        String storedName = UUID.randomUUID() + extension;
        Path destination = root.resolve(storedName).normalize();
        if (!destination.startsWith(root)) throw new IllegalArgumentException("Invalid file name.");

        try {
            Files.createDirectories(root);
            Files.write(destination, content);
            registerRollbackCleanup(destination);
            try {
                return attachments.save(new Attachment(task, actor, safeOriginalName(originalName),
                        storedName, mediaType, content.length));
            } catch (RuntimeException e) {
                deleteQuietly(destination);
                throw e;
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unable to store the attachment.", e);
        }
    }

    @Transactional(readOnly = true)
    public java.util.List<Attachment> forTask(Long taskId) {
        return attachments.findAllByTaskIdAndDeletedAtIsNullOrderByCreatedAtDesc(taskId);
    }

    /** Visibility-checked variant for the API: same rule as download. */
    public java.util.List<Attachment> forTask(Long taskId, UserAccount actor) {
        java.util.List<Attachment> found = attachments.findAllByTaskIdAndDeletedAtIsNullOrderByCreatedAtDesc(taskId);
        if (!found.isEmpty()) {
            Attachment first = found.get(0);
            if (first.getTask() == null || !visibility.mayView(first.getTask().getOwner(), actor, "TASKS",
                    !first.getTask().isHiddenFromMembers())) {
                throw new AccessDeniedException("These attachments belong to a hidden task.");
            }
        }
        return found;
    }

    @Transactional(readOnly = true)
    public Download download(Long id, UserAccount actor) {
        Attachment attachment = attachments.findByIdAndDeletedAtIsNull(id).orElseThrow();
        if (attachment.getTask() == null || attachment.getTask().getDeletedAt() != null) {
            throw new NoSuchElementException("Attachment was not found.");
        }
        if (!visibility.mayView(attachment.getTask().getOwner(), actor, "TASKS",
                !attachment.getTask().isHiddenFromMembers())) {
            throw new AccessDeniedException("This attachment belongs to a hidden task.");
        }
        Path file = root.resolve(attachment.getStoredName()).normalize();
        if (!file.startsWith(root)) throw new AccessDeniedException("Invalid attachment path.");
        try {
            Path realRoot = root.toRealPath();
            Path realFile = file.toRealPath();
            if (!realFile.startsWith(realRoot) || !Files.isRegularFile(realFile)) {
                throw new AccessDeniedException("Invalid attachment path.");
            }
            return new Download(attachment.getOriginalName(), attachment.getMediaType(),
                    Files.size(realFile), realFile);
        } catch (IOException e) {
            throw new NoSuchElementException("Attachment file is missing.");
        }
    }

    @Transactional
    public Long delete(Long id, UserAccount actor) {
        Attachment attachment = attachments.findByIdAndDeletedAtIsNull(id).orElseThrow();
        if (attachment.getTask() == null || !visibility.allows(attachment.getTask().getOwner(), actor,
                "TASKS", MemberDataVisibilityService.Operation.DELETE)) {
            throw new AccessDeniedException("You may not delete this attachment.");
        }
        attachment.softDelete();
        Path file = root.resolve(attachment.getStoredName()).normalize();
        if (!file.startsWith(root)) throw new AccessDeniedException("Invalid attachment path.");
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { deleteQuietly(file); }
            });
        }
        audit.save(new AuditLog(actor, attachment.getOwner(), "ATTACHMENT", id,
                "DELETE", attachment.getOriginalName(), "file removed", "Admin cleanup"));
        return attachment.getTask().getId();
    }

    /**
     * Deletes the stored files for attachment rows removed by admin
     * moderation, after the surrounding transaction commits so a rollback
     * never loses a file whose row survives. Names that would escape the
     * upload directory are skipped.
     */
    public void deleteStoredFilesAfterCommit(java.util.Collection<String> storedNames) {
        if (storedNames == null || storedNames.isEmpty()) return;
        java.util.List<Path> files = new java.util.ArrayList<>();
        for (String storedName : storedNames) {
            if (storedName == null || storedName.isBlank()) continue;
            Path file = root.resolve(storedName).normalize();
            if (file.startsWith(root)) files.add(file);
        }
        if (files.isEmpty()) return;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { files.forEach(AttachmentService.this::deleteQuietly); }
            });
        } else {
            files.forEach(this::deleteQuietly);
        }
    }

    public record Download(String filename, String mediaType, long size, Path path) { }

    private byte[] content(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to inspect uploaded file.", e);
        }
    }

    private String extension(String original) {
        if (original == null) throw new IllegalArgumentException("File name is required.");
        String basename = original.replace('\\', '/');
        basename = basename.substring(basename.lastIndexOf('/') + 1);
        int dot = basename.lastIndexOf('.');
        if (dot < 1) throw new IllegalArgumentException("Allowed files are PDF, PNG, JPEG, or DOCX.");
        String ext = basename.substring(dot).toLowerCase(Locale.ROOT);
        if (!Set.of(".pdf", ".png", ".jpg", ".jpeg", ".docx").contains(ext)) {
            throw new IllegalArgumentException("Allowed files are PDF, PNG, JPEG, or DOCX.");
        }
        return ext;
    }

    private String validateContent(String extension, byte[] content) {
        boolean valid = switch (extension) {
            case ".pdf" -> validPdf(content);
            case ".png" -> validPng(content);
            case ".jpg", ".jpeg" -> validJpeg(content);
            case ".docx" -> validDocx(content);
            default -> false;
        };
        if (!valid) throw new IllegalArgumentException("The uploaded file content is not valid for its declared type.");
        return switch (extension) {
            case ".pdf" -> "application/pdf";
            case ".png" -> "image/png";
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            default -> throw new IllegalArgumentException("Unsupported file type.");
        };
    }

    private boolean validPdf(byte[] content) {
        if (content.length < 12 || content[0] != '%' || content[1] != 'P' || content[2] != 'D'
                || content[3] != 'F' || content[4] != '-') return false;
        int from = Math.max(0, content.length - 1024);
        return new String(content, from, content.length - from, StandardCharsets.ISO_8859_1).contains("%%EOF");
    }

    private boolean validPng(byte[] content) {
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        if (content.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) if (content[i] != signature[i]) return false;
        return true;
    }

    private boolean validJpeg(byte[] content) {
        return content.length >= 4 && (content[0] & 0xff) == 0xff && (content[1] & 0xff) == 0xd8
                && (content[2] & 0xff) == 0xff && (content[content.length - 2] & 0xff) == 0xff
                && (content[content.length - 1] & 0xff) == 0xd9;
    }

    private boolean validDocx(byte[] content) {
        Set<String> names = new HashSet<>();
        java.util.Map<String, byte[]> requiredXml = new java.util.HashMap<>();
        long expandedBytes = 0;
        int entries = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (name.startsWith("/") || name.contains("../") || name.equals("..")
                        || name.contains("\\") || name.contains("/..")) return false;
                if (++entries > MAX_DOCX_ENTRIES) return false;
                if (!names.add(name)) return false;
                ByteArrayOutputStream xml = name.equals("[Content_Types].xml") || name.equals("word/document.xml")
                        || name.equals("_rels/.rels") ? new ByteArrayOutputStream() : null;
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    expandedBytes += read;
                    if (expandedBytes > MAX_UNCOMPRESSED_DOCX_BYTES) return false;
                    if (xml != null) xml.write(buffer, 0, read);
                }
                if (xml != null) requiredXml.put(name, xml.toByteArray());
                zip.closeEntry();
            }
        } catch (IOException e) {
            return false;
        }
        try {
            Document contentTypes = parseXml(requiredXml.get("[Content_Types].xml"));
            Document document = parseXml(requiredXml.get("word/document.xml"));
            Document relationships = parseXml(requiredXml.get("_rels/.rels"));
            if (!hasRoot(contentTypes, "http://schemas.openxmlformats.org/package/2006/content-types", "Types")
                    || !hasRoot(document, "http://schemas.openxmlformats.org/wordprocessingml/2006/main", "document")
                    || !hasRoot(relationships, "http://schemas.openxmlformats.org/package/2006/relationships", "Relationships")) {
                return false;
            }
            boolean hasMainContentType = false;
            NodeList overrides = contentTypes.getElementsByTagNameNS(
                    "http://schemas.openxmlformats.org/package/2006/content-types", "Override");
            for (int i = 0; i < overrides.getLength(); i++) {
                Element override = (Element) overrides.item(i);
                if ("/word/document.xml".equals(override.getAttribute("PartName"))
                        && "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"
                        .equals(override.getAttribute("ContentType"))) hasMainContentType = true;
            }
            NodeList relationshipEntries = relationships.getElementsByTagNameNS(
                    "http://schemas.openxmlformats.org/package/2006/relationships", "Relationship");
            boolean linksMainDocument = false;
            for (int i = 0; i < relationshipEntries.getLength(); i++) {
                Element relationship = (Element) relationshipEntries.item(i);
                if (relationship.getAttribute("Type").endsWith("/officeDocument")
                        && "word/document.xml".equals(relationship.getAttribute("Target"))) linksMainDocument = true;
            }
            return hasMainContentType && linksMainDocument;
        } catch (Exception e) {
            return false;
        }
    }

    private Document parseXml(byte[] bytes) throws Exception {
        if (bytes == null || bytes.length == 0) throw new IllegalArgumentException("Missing DOCX package XML.");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
    }

    private boolean hasRoot(Document document, String namespace, String localName) {
        return document.getDocumentElement() != null
                && namespace.equals(document.getDocumentElement().getNamespaceURI())
                && localName.equals(document.getDocumentElement().getLocalName());
    }

    private String safeOriginalName(String original) {
        String normalized = original.replace('\\', '/');
        String name = normalized.substring(normalized.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "_");
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private void registerRollbackCleanup(Path destination) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) deleteQuietly(destination);
            }
        });
    }

    private void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.error("Could not clean up attachment file {}", file, e);
        }
    }
}
