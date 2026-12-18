package com.tandem.api;

import com.tandem.model.MobileDeviceToken;
import com.tandem.model.Notification;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileDeviceTokenRepository;
import com.tandem.repository.NotificationRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Notification endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationApiController extends ApiController {
    private final NotificationService notifications;
    private final NotificationRepository repository;
    private final MobileDeviceTokenRepository deviceTokens;

    public NotificationApiController(UserAccountRepository users, NotificationService notifications,
                                     NotificationRepository repository,
                                     MobileDeviceTokenRepository deviceTokens) {
        super(users);
        this.notifications = notifications;
        this.repository = repository;
        this.deviceTokens = deviceTokens;
    }

    @GetMapping
    List<ApiDtos.NoticeDto> list(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        return notifications.list(viewer.getId()).stream().map(this::dto).toList();
    }

    @GetMapping("/center")
    ApiDtos.NoticePageDto center(@RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size,
                                 @RequestParam(required = false) Boolean unread,
                                 @RequestParam(required = false) String type,
                                 HttpServletRequest request) {
        UserAccount viewer = actor(request);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        List<Notification> all = notifications.list(viewer.getId()).stream()
                .filter(notification -> unread == null || unread == notification.isRead())
                .filter(notification -> type == null || type.isBlank()
                        || type.equalsIgnoreCase(notification.getType()))
                .toList();

        int from = Math.min(safePage * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        List<ApiDtos.NoticeDto> items = all.subList(from, to).stream().map(this::dto).toList();
        int totalPages = all.isEmpty() ? 0 : (int) Math.ceil(all.size() / (double) safeSize);

        return new ApiDtos.NoticePageDto(items, safePage, safeSize, all.size(), totalPages,
                notifications.unread(viewer.getId()));
    }

    @PostMapping("/read-all")
    ResponseEntity<Void> readAll(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                 HttpServletRequest request) {
        UserAccount viewer = actor(request);
        for (Notification notification : notifications.list(viewer.getId())) {
            if (!notification.isRead()) notifications.markRead(notification.getId(), viewer);
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/read")
    ResponseEntity<Void> read(@PathVariable Long id,
                              @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                              HttpServletRequest request) {
        notifications.markRead(id, actor(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/dismiss")
    ResponseEntity<Void> dismiss(@PathVariable Long id,
                                 @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                 HttpServletRequest request) {
        UserAccount viewer = actor(request);
        Notification notification = repository.findByIdAndUserId(id, viewer.getId())
                .orElseThrow(() -> ApiException.notFound("That notification could not be found."));
        repository.delete(notification);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/snooze")
    ResponseEntity<Void> snooze(@PathVariable Long id,
                                @RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                @RequestBody ApiRequests.SnoozeRequest body, HttpServletRequest request) {
        UserAccount viewer = actor(request);
        if (body == null || body.until() == null || body.until().isBlank()) {
            throw ApiException.badRequest("Choose a time to snooze until.");
        }
        Notification notification = repository.findByIdAndUserId(id, viewer.getId())
                .orElseThrow(() -> ApiException.notFound("That notification could not be found."));
        Instant until = parseUntil(body.until(), zone(viewer));
        notification.snoozeUntil(until);
        repository.save(notification);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/device-token")
    ResponseEntity<Void> registerDeviceToken(@RequestBody ApiRequests.PushTokenRequest request,
                                             HttpServletRequest http) {
        UserAccount user = actor(http);
        if (request == null || request.token() == null || request.token().isBlank()) {
            throw ApiException.badRequest("A device token is required.");
        }
        MobileDeviceToken token = deviceTokens.findByToken(request.token().trim())
                .orElseGet(MobileDeviceToken::new);
        token.setUserForCreation(user);
        token.setTokenForCreation(request.token().trim());
        token.setPlatformForCreation("Android");
        token.touch();
        deviceTokens.save(token);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/device-token/revoke")
    ResponseEntity<Void> removeDeviceToken(@RequestBody ApiRequests.PushTokenRequest request,
                                           HttpServletRequest http) {
        UserAccount user = actor(http);
        if (request == null || request.token() == null) {
            throw ApiException.badRequest("A device token is required.");
        }
        deviceTokens.findByToken(request.token().trim()).ifPresent(token -> {
            if (owns(token, user)) {
                token.revoke();
                deviceTokens.save(token);
            }
        });
        return ResponseEntity.noContent().build();
    }

    private Instant parseUntil(String value, ZoneId zone) {
        String trimmed = value.trim();
        try {
            return LocalDateTime.parse(trimmed).atZone(zone).toInstant();
        } catch (RuntimeException ex) {
            try {
                return Instant.parse(trimmed);
            } catch (RuntimeException ignored) {
                throw ApiException.badRequest("Use an ISO timestamp such as 2026-01-31T09:30.");
            }
        }
    }

    private ApiDtos.NoticeDto dto(Notification notification) {
        return new ApiDtos.NoticeDto(notification.getId(), notification.getTitle(), notification.getBody(),
                notification.getLink(), notification.getType(), notification.isRead(),
                iso(notification.getCreatedAt()));
    }
}
