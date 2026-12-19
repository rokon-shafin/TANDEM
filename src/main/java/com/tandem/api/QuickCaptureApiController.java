package com.tandem.api;

import com.tandem.model.QuickCaptureItem;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.QuickCaptureService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Quick-capture endpoints for the Android client.
 *
 * <p>Captured items are a staging area: the mobile client can capture a thought in one tap and
 * later convert it into a task, goal, journal entry, learning path or knowledge note.
 */
@RestController
@RequestMapping("/api/v1/capture")
public class QuickCaptureApiController extends ApiController {
    private final QuickCaptureService capture;

    public QuickCaptureApiController(UserAccountRepository users, QuickCaptureService capture) {
        super(users);
        this.capture = capture;
    }

    @GetMapping
    List<ApiDtos.QuickCaptureItemDto> list(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        return capture.list(viewer).stream().map(this::toDto).toList();
    }

    @PostMapping
    ApiDtos.QuickCaptureItemDto create(HttpServletRequest request, @RequestBody ApiRequests.QuickCaptureCreate body) {
        UserAccount viewer = actor(request);
        if (body == null || body.title() == null || body.title().isBlank()) {
            throw ApiException.badRequest("Enter a short title for the item.");
        }
        QuickCaptureItem.Type type = parseEnum(QuickCaptureItem.Type.class, body.type(),
                QuickCaptureItem.Type.NOTE, "capture type");
        capture.capture(viewer, type, body.title(), body.details());
        return capture.list(viewer).stream()
                .filter(item -> item.getTitle().equals(body.title().trim()))
                .findFirst()
                .map(this::toDto)
                .orElseThrow(() -> ApiException.notFound("The captured item is unavailable."));
    }

    @PostMapping("/{id}/convert")
    ApiDtos.QuickCaptureItemDto convert(HttpServletRequest request, @PathVariable Long id,
                                       @RequestBody ApiRequests.QuickCaptureConvert body) {
        UserAccount viewer = actor(request);
        if (body == null || body.target() == null || body.target().isBlank()) {
            throw ApiException.badRequest("Choose what to convert the item into.");
        }
        capture.convert(id, body.target().trim().toUpperCase(java.util.Locale.ROOT), viewer);
        return capture.list(viewer).stream()
                .filter(item -> item.getId().equals(id))
                .findFirst()
                .map(this::toDto)
                .orElseThrow(() -> ApiException.notFound("The captured item is unavailable."));
    }

    private ApiDtos.QuickCaptureItemDto toDto(QuickCaptureItem item) {
        return new ApiDtos.QuickCaptureItemDto(
                item.getId(),
                item.getType() == null ? null : item.getType().name(),
                item.getTitle(),
                item.getDetails(),
                item.isConverted(),
                item.getConvertedType(),
                item.getConvertedId(),
                iso(item.getCreatedAt()));
    }
}
