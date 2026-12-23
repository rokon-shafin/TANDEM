package com.tandem.api;

import com.tandem.model.Attachment;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AttachmentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Attachment endpoints for the Android client.
 *
 * <p>Attachments always hang off a task. The same rules as the web screen apply: the task owner or
 * a Master Admin may upload, downloads are visibility-checked against the owning task, and only a
 * Master Admin may delete.
 */
@RestController
@RequestMapping("/api/v1")
public class AttachmentApiController extends ApiController {
    private final AttachmentService attachments;

    public AttachmentApiController(UserAccountRepository users, AttachmentService attachments) {
        super(users);
        this.attachments = attachments;
    }

    @GetMapping("/tasks/{taskId}/attachments")
    List<ApiDtos.AttachmentDto> list(HttpServletRequest request, @PathVariable Long taskId) {
        UserAccount viewer = actor(request);
        return attachments.forTask(taskId, viewer).stream().map(attachment -> toDto(attachment)).toList();
    }

    @PostMapping("/tasks/{taskId}/attachments")
    ApiDtos.AttachmentDto upload(HttpServletRequest request, @PathVariable Long taskId,
                                 @RequestParam("file") MultipartFile file) {
        UserAccount viewer = actor(request);
        Attachment attachment = attachments.upload(taskId, file, viewer);
        return toDto(attachment);
    }

    @GetMapping("/attachments/{id}")
    ResponseEntity<StreamingResponseBody> download(HttpServletRequest request, @PathVariable Long id) {
        UserAccount viewer = actor(request);
        AttachmentService.Download download = attachments.download(id, viewer);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(download.mediaType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(download.filename(), StandardCharsets.UTF_8).build());
        headers.setContentLength(download.size());
        headers.set("X-Content-Type-Options", "nosniff");
        StreamingResponseBody body = output -> {
            try (var input = Files.newInputStream(download.path())) {
                input.transferTo(output);
            }
        };
        return new ResponseEntity<>(body, headers, HttpStatus.OK);
    }

    @DeleteMapping("/attachments/{id}")
    void delete(HttpServletRequest request, @PathVariable Long id) {
        attachments.delete(id, actor(request));
    }

    private static ApiDtos.AttachmentDto toDto(Attachment attachment) {
        return new ApiDtos.AttachmentDto(
                attachment.getId(),
                attachment.getTask() == null ? null : attachment.getTask().getId(),
                attachment.getGoal() == null ? null : attachment.getGoal().getId(),
                attachment.getOriginalName(),
                attachment.getMediaType(),
                attachment.getSizeBytes(),
                iso(attachment.getCreatedAt()));
    }
}
