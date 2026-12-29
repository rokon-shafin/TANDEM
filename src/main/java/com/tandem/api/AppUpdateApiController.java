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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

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
            // The repository is private: phones never receive a GitHub URL.
            // apkUrl is the authenticated backend proxy path for exactly
            // this version; the gate is re-checked on download.
            return new UpdateMetadataDto(metadata.versionCode(), metadata.versionName(),
                    "/api/v1/app-update/download/" + metadata.versionCode(),
                    metadata.sha256(), metadata.sizeBytes(), metadata.notes());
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

    /**
     * Authenticated APK proxy. The service re-checks the staged gate for
     * this exact version (Master Admin: pending or approved; members:
     * approved only; held/unknown denied), then streams the private
     * release asset. Range requests are passed through for resume.
     */
    @GetMapping("/app-update/download/{versionCode}")
    public ResponseEntity<InputStreamResource> download(@PathVariable long versionCode,
                                                        HttpServletRequest request) {
        UserAccount user = actor(request);
        AppUpdateService.ReleaseMetadata metadata = updates.authorizeDownload(user, versionCode);
        String range = request.getHeader(HttpHeaders.RANGE);
        AppUpdateService.ApkStream stream = updates.openDownload(metadata, range);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/vnd.android.package-archive"));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"TANDEM-" + versionCode + ".apk\"");
        headers.set(HttpHeaders.ACCEPT_RANGES, "bytes");
        headers.setETag("\"" + metadata.sha256() + "\"");
        if (stream.contentRange() != null) {
            headers.set(HttpHeaders.CONTENT_RANGE, stream.contentRange());
        }
        if (stream.contentLength() >= 0) {
            headers.setContentLength(stream.contentLength());
        } else if (stream.statusCode() == 200 && metadata.sizeBytes() > 0) {
            headers.setContentLength(metadata.sizeBytes());
        }
        HttpStatus status = stream.statusCode() == 206 ? HttpStatus.PARTIAL_CONTENT : HttpStatus.OK;
        return new ResponseEntity<>(new InputStreamResource(stream.body()), headers, status);
    }

    private static long requiredVersionCode(VersionCodeRequest body) {
        if (body == null || body.versionCode() == null || body.versionCode() <= 0) {
            throw ApiException.badRequest("versionCode is required.");
        }
        return body.versionCode();
    }
}
