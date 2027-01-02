package com.tandem.service;

import com.tandem.api.ApiAuthContext;
import com.tandem.api.ApiException;
import com.tandem.api.AppUpdateApiController;
import com.tandem.model.AppUpdateState;
import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.AppUpdateStateRepository;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.UserAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The staged-update gate: a published build is visible only to the Master
 * Admin until approval; members only ever receive the approved snapshot.
 */
class AppUpdateGateTest {
    private static final String SHA = "a".repeat(64);

    private AppUpdateState state;
    private final AtomicReference<String> published = new AtomicReference<>();
    private AppUpdateService service;
    private AppUpdateApiController controller;
    private UserAccount admin;
    private UserAccount member;

    private static String metadata(long code) {
        return """
                {"versionCode":%d,"versionName":"1.0.%d",
                 "apkUrl":"https://github.com/rokon-shafin/TANDEM/releases/download/latest/TANDEM-%d.apk",
                 "sha256":"%s","sizeBytes":12345678,"notes":"- Fixes","commit":"abc123"}
                """.formatted(code, code, code, SHA);
    }

    @BeforeEach
    void setUp() {
        state = new AppUpdateState(AppUpdateState.SINGLETON_ID);
        AppUpdateStateRepository states = mock(AppUpdateStateRepository.class);
        when(states.findById(AppUpdateState.SINGLETON_ID)).thenAnswer(inv -> Optional.of(state));
        when(states.findByIdForUpdate(AppUpdateState.SINGLETON_ID)).thenAnswer(inv -> Optional.of(state));
        when(states.save(any())).thenAnswer(inv -> inv.getArgument(0));
        AuditLogRepository audit = mock(AuditLogRepository.class);
        when(audit.save(any())).thenAnswer(inv -> inv.getArgument(0));
        service = new AppUpdateService(states, audit, published::get);
        controller = new AppUpdateApiController(mock(UserAccountRepository.class), service);

        admin = mock(UserAccount.class);
        when(admin.getRole()).thenReturn(UserAccount.Role.MASTER_ADMIN);
        when(admin.getId()).thenReturn(1L);
        member = mock(UserAccount.class);
        when(member.getRole()).thenReturn(UserAccount.Role.USER);
        when(member.getId()).thenReturn(2L);
        published.set(metadata(143));
    }

    private HttpServletRequest requestAs(UserAccount user) {
        MobileSession session = mock(MobileSession.class);
        when(session.getUser()).thenReturn(user);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getAttribute(ApiAuthContext.class.getName())).thenReturn(session);
        return request;
    }

    @Test
    void memberSeesNothingBeforeApproval() {
        var check = controller.check(142, requestAs(member));
        assertFalse(check.updateAvailable());
        assertNull(check.update(), "unapproved metadata must never reach a member");
    }

    @Test
    void missingGitHubTokenProducesAnActionableConfigurationError() throws Exception {
        AppUpdateService.GitHubReleaseClient client = new AppUpdateService.GitHubReleaseClient("");
        assertFalse(client.configured());
        java.io.IOException failure = assertThrows(java.io.IOException.class, client::fetchMetadata);
        assertTrue(failure.getMessage().contains("TANDEM_GITHUB_UPDATE_TOKEN"));
        assertTrue(failure.getMessage().contains("Contents: read-only"));
    }

    @Test
    void memberManualCheckStillFindsNothingWhilePending() {
        // Same endpoint the Settings "Check for updates" button uses.
        assertFalse(controller.check(1, requestAs(member)).updateAvailable());
        assertNull(controller.check(1, requestAs(member)).update());
    }

    @Test
    void adminSeesPendingBuild() {
        var status = controller.adminStatus(false, requestAs(admin));
        assertEquals("pending_approval", status.status());
        assertEquals(143, status.latest().versionCode());
        assertNull(status.approved());
    }

    @Test
    void memberIsForbiddenFromAdminEndpoints() {
        ApiException status = assertThrows(ApiException.class,
                () -> controller.adminStatus(false, requestAs(member)));
        assertEquals(HttpStatus.FORBIDDEN, status.getStatus());
        assertThrows(ApiException.class, () -> controller.approve(
                new AppUpdateApiController.VersionCodeRequest(143L), requestAs(member)));
        assertThrows(ApiException.class, () -> controller.hold(
                new AppUpdateApiController.VersionCodeRequest(143L), requestAs(member)));
        assertNull(state.getApprovedVersionCode());
        assertNull(state.getHeldVersionCode());
    }

    @Test
    void approvalOffersExactlyThatBuildToMembers() {
        var status = controller.approve(
                new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        assertEquals("approved", status.status());
        assertEquals(143, status.approved().versionCode());

        var memberCheck = controller.check(142, requestAs(member));
        assertTrue(memberCheck.updateAvailable());
        assertEquals(143, memberCheck.update().versionCode());
        assertEquals(SHA, memberCheck.update().sha256());
        assertEquals("/api/v1/app-update/download/143", memberCheck.update().apkUrl(),
                "phones get the backend proxy path, never a private GitHub URL");

        // Already on it (or ahead of it): up to date, no metadata.
        assertFalse(controller.check(143, requestAs(member)).updateAvailable());
        assertNull(controller.check(143, requestAs(member)).update());
        assertFalse(controller.check(150, requestAs(member)).updateAvailable());
    }

    @Test
    void newerPendingBuildStaysHiddenAfterEarlierApproval() {
        controller.approve(new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        published.set(metadata(144));

        // Member on 142 is offered the approved 143 snapshot, never 144.
        var memberCheck = controller.check(142, requestAs(member));
        assertEquals(143, memberCheck.update().versionCode());
        // Member already on 143 sees nothing until 144 is approved.
        assertFalse(controller.check(143, requestAs(member)).updateAvailable());
        assertNull(controller.check(143, requestAs(member)).update());
        // Admin sees 144 pending.
        var status = controller.adminStatus(true, requestAs(admin));
        assertEquals("pending_approval", status.status());
        assertEquals(144, status.latest().versionCode());
        assertEquals(143, status.approved().versionCode());
    }

    @Test
    void holdHidesBuildFromMembersAndAdminPending() {
        var status = controller.hold(
                new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        assertEquals("held", status.status());
        assertEquals(143, status.heldVersionCode());
        assertFalse(controller.check(142, requestAs(member)).updateAvailable());

        // The next published build becomes pending again.
        published.set(metadata(144));
        assertEquals("pending_approval",
                controller.adminStatus(true, requestAs(admin)).status());
        assertFalse(controller.check(142, requestAs(member)).updateAvailable());
    }

    @Test
    void adminCanApproveAfterHolding() {
        controller.hold(new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        var status = controller.approve(
                new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        assertEquals("approved", status.status());
        assertNull(status.heldVersionCode());
        assertTrue(controller.check(142, requestAs(member)).updateAvailable());
    }

    @Test
    void approveRejectsVersionThatIsNoLongerLatest() {
        published.set(metadata(144));
        ApiException ex = assertThrows(ApiException.class, () -> controller.approve(
                new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin)));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertNull(state.getApprovedVersionCode());
    }

    @Test
    void approvalOnlyMovesForwardAndReapproveIsIdempotent() {
        controller.approve(new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        // Re-approving the same version is a no-op success.
        assertEquals("approved", controller.approve(
                new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin)).status());
        // Approving/holding an older or approved version is refused.
        assertThrows(ApiException.class, () -> controller.approve(
                new AppUpdateApiController.VersionCodeRequest(142L), requestAs(admin)));
        assertThrows(ApiException.class, () -> controller.hold(
                new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin)));
        assertEquals(143, state.getApprovedVersionCode());
    }

    @Test
    void untrustedMetadataIsRejectedWhole() {
        String[] bad = {
                metadata(143).replace("github.com/rokon-shafin/TANDEM", "evil.example.com/x"),
                metadata(143).replace("TANDEM-143.apk", "TANDEM-999.apk"),
                metadata(143).replace(SHA, "not-a-hash"),
                metadata(143).replace("\"sizeBytes\":12345678", "\"sizeBytes\":0"),
                metadata(0),
                "not json",
        };
        for (String raw : bad) {
            published.set(raw);
            var status = controller.adminStatus(true, requestAs(admin));
            assertEquals("unavailable", status.status(), raw);
            assertNull(status.latest(), raw);
            assertFalse(controller.check(1, requestAs(member)).updateAvailable());
        }
    }

    @Test
    void githubOutageDoesNotAffectMembersOrApprovedSnapshot() {
        controller.approve(new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        published.set(null); // fetcher now fails to produce metadata
        var status = controller.adminStatus(true, requestAs(admin));
        assertEquals("unavailable", status.status());
        assertEquals(143, status.approved().versionCode());
        assertTrue(controller.check(142, requestAs(member)).updateAvailable());
    }

    @Test
    void downloadGateAdminPendingMemberApprovedOnly() {
        // Pending 143: admin may download to check it, member may not.
        assertEquals(143, service.authorizeDownload(admin, 143).versionCode());
        ApiException memberDenied = assertThrows(ApiException.class,
                () -> service.authorizeDownload(member, 143));
        assertEquals(HttpStatus.FORBIDDEN, memberDenied.getStatus());
        // Unknown version denied to both.
        assertThrows(ApiException.class, () -> service.authorizeDownload(admin, 999));
        assertThrows(ApiException.class, () -> service.authorizeDownload(member, 999));

        // After approval the member may download exactly 143.
        controller.approve(new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        assertEquals(143, service.authorizeDownload(member, 143).versionCode());
        assertEquals(143, service.authorizeDownload(admin, 143).versionCode());

        // A newer pending build stays admin-only.
        published.set(metadata(144));
        assertEquals(144, service.authorizeDownload(admin, 144).versionCode());
        assertThrows(ApiException.class, () -> service.authorizeDownload(member, 144));
        // Approved older build remains downloadable by members.
        assertEquals(143, service.authorizeDownload(member, 143).versionCode());
    }

    @Test
    void heldVersionDownloadDeniedToEveryone() {
        controller.hold(new AppUpdateApiController.VersionCodeRequest(143L), requestAs(admin));
        assertThrows(ApiException.class, () -> service.authorizeDownload(admin, 143));
        assertThrows(ApiException.class, () -> service.authorizeDownload(member, 143));
    }

    @Test
    void missingGithubTokenIsAClearAdminErrorAndBlocksDownloads() {
        AppUpdateStateRepository states = mock(AppUpdateStateRepository.class);
        when(states.findById(AppUpdateState.SINGLETON_ID)).thenAnswer(inv -> Optional.of(state));
        AuditLogRepository audit = mock(AuditLogRepository.class);
        AppUpdateService unconfigured = new AppUpdateService(states, audit,
                new AppUpdateService.GitHubReleaseClient(""));
        var status = unconfigured.adminStatus(true);
        assertEquals("unavailable", status.status());
        assertTrue(status.fetchError().contains("TANDEM_GITHUB_UPDATE_TOKEN"),
                "admin must be told exactly which Render variable to add");
        ApiException ex = assertThrows(ApiException.class,
                () -> unconfigured.authorizeDownload(admin, 143));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("TANDEM_GITHUB_UPDATE_TOKEN"));
        // Members are unaffected: still simply up to date.
        assertFalse(unconfigured.checkForMember(1).updateAvailable());
    }

    @Test
    void githubReleaseAssetsParseByName() throws Exception {
        String raw = """
                {"tag_name":"latest","assets":[
                  {"id":11,"name":"update.json","size":321},
                  {"id":12,"name":"TANDEM-231.apk","size":12345678},
                  {"id":0,"name":"broken","size":1}]}
                """;
        var assets = AppUpdateService.GitHubReleaseClient.parseAssets(
                raw, new com.fasterxml.jackson.databind.ObjectMapper());
        assertEquals(11, assets.get("update.json").id());
        assertEquals(12, assets.get("TANDEM-231.apk").id());
        assertEquals(12345678, assets.get("TANDEM-231.apk").sizeBytes());
        assertNull(assets.get("broken"));
    }
}
