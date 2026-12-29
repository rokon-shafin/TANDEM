package com.tandem.api;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AppUpdateService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Staged Android auto-update endpoints.
 *
 * <p>{@code GET /api/v1/app-update/check} is the member check: it only ever
 * returns the version the Master Admin has approved, and returns no metadata
 * at all when nothing approved is newer — a pending or held build cannot be
 * discovered through it. The {@code /api/v1/admin/app-update} routes are
 * Master Admin only ({@link #requireAdmin}) and are the only place the latest
 * published, still-unapproved build is visible.
 */
@RestController
@RequestMapping("/api/v1")
public class AppUpdateApiController extends ApiController {
    private final AppUpdateService updates;

    public AppUpdateApiController(UserAccountRepository users, AppUpdateService updates) {
        super(users);
        this.updates = updates;
    }

    public record UpdateMetadataDto(long versionCode, String versionName, String apkUrl,
                                    String sha256, long sizeBytes, String notes) {
        static UpdateMetadataDto of(AppUpdateService.ReleaseMetadata metadata) {
            if (metadata == null) return null;
            return new UpdateMetadataDto(metadata.versionCode(), metadata.versionName(),
                    metadata.apkUrl(), metadata.sha256(), metadata.sizeBytes(), metadata.notes());
        }
    }

    /** Member response. {@code update} is null unless an approved build is newer. */
    public record MemberUpdateCheckDto(boolean updateAvailable, long currentVersionCode,
                                       UpdateMetadataDto update) { }

    /** Master-Admin response: approved snapshot + latest published build. */
    public record AdminUpdateStatusDto(String status, UpdateMetadataDto approved,
                                       UpdateMetadataDto latest, Long heldVersionCode,
                                       String fetchError) {
        static AdminUpdateStatusDto of(AppUpdateService.AdminStatus status) {
            return new AdminUpdateStatusDto(status.status(),
                    UpdateMetadataDto.of(status.approved()),
                    UpdateMetadataDto.of(status.latest()),
                    status.heldVersionCode(), status.fetchError());
        }
    }

    public record VersionCodeRequest(Long versionCode) { }

    @GetMapping("/app-update/check")
    public MemberUpdateCheckDto check(@RequestParam(defaultValue = "0") long currentVersionCode,
                               HttpServletRequest request) {
        actor(request); // any signed-in account; approved metadata only
        AppUpdateService.MemberCheck result = updates.checkForMember(currentVersionCode);
        return new MemberUpdateCheckDto(result.updateAvailable(), result.currentVersionCode(),
                UpdateMetadataDto.of(result.approved()));
    }

    @GetMapping("/admin/app-update")
    public AdminUpdateStatusDto adminStatus(@RequestParam(defaultValue = "false") boolean refresh,
                                     HttpServletRequest request) {
        requireAdmin(request);
        return AdminUpdateStatusDto.of(updates.adminStatus(refresh));
    }

    @PostMapping("/admin/app-update/approve")
    public AdminUpdateStatusDto approve(@RequestBody(required = false) VersionCodeRequest body,
                                 HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        return AdminUpdateStatusDto.of(updates.approve(admin, requiredVersionCode(body)));
    }

    @PostMapping("/admin/app-update/hold")
    public AdminUpdateStatusDto hold(@RequestBody(required = false) VersionCodeRequest body,
                              HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        return AdminUpdateStatusDto.of(updates.hold(admin, requiredVersionCode(body)));
    }

    private static long requiredVersionCode(VersionCodeRequest body) {
        if (body == null || body.versionCode() == null || body.versionCode() <= 0) {
            throw ApiException.badRequest("versionCode is required.");
        }
        return body.versionCode();
    }
}
