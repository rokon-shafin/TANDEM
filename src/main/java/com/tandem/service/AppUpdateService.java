package com.tandem.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tandem.api.ApiException;
import com.tandem.model.AppUpdateState;
import com.tandem.model.AuditLog;
import com.tandem.model.UserAccount;
import com.tandem.repository.AppUpdateStateRepository;
import com.tandem.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Staged Android auto-update gate.
 *
 * <p>CI publishes every {@code main} build to the GitHub {@code latest-debug}
 * release together with an {@code update.json} metadata file. Publishing
 * alone offers the build to nobody:
 *
 * <ul>
 *   <li>Only the Master Admin endpoints may see the latest published build.
 *       The repository is private, so the server fetches {@code update.json}
 *       through the GitHub API with the {@code TANDEM_GITHUB_UPDATE_TOKEN}
 *       Render secret (Contents: read-only) and validates every field, so
 *       neither a member nor a tampered client can invent update metadata.
 *       The token never leaves the server and is never logged.</li>
 *   <li>The admin installs/checks that build, then approves or holds it.
 *       Approving stores a full metadata snapshot (versioned APK URL +
 *       SHA-256) in {@link AppUpdateState}.</li>
 *   <li>Member update checks read only that approved snapshot and never
 *       fetch GitHub, so a pending or held build is invisible to members:
 *       no dialog, no notification, no badge, and a manual check simply
 *       reports "up to date".</li>
 * </ul>
 *
 * <p>Version codes are monotonic (CI derives them from the commit count),
 * approval only ever moves forward, and each APK asset is named
 * {@code TANDEM-<versionCode>.apk} so the approved asset stays downloadable
 * after a newer pending build is published. Phones download the APK through
 * the authenticated backend proxy endpoint, never from GitHub directly:
 * the Master Admin may fetch the pending or approved build, members only
 * the approved build, and a held or unknown version is denied to everyone.
 */
@Service
public class AppUpdateService {
    private static final Logger log = LoggerFactory.getLogger(AppUpdateService.class);

    /** The one trusted metadata source. Never taken from a request. */
    public static final String DEFAULT_METADATA_URL =
            "https://github.com/rokon-shafin/TANDEM/releases/download/latest-debug/update.json";
    static final String TRUSTED_APK_PREFIX =
            "https://github.com/rokon-shafin/TANDEM/releases/download/latest-debug/";
    /** Fixed GitHub API locations for the private release; never request input. */
    static final String GITHUB_RELEASE_API_URL =
            "https://api.github.com/repos/rokon-shafin/TANDEM/releases/tags/latest-debug";
    static final String GITHUB_ASSET_API_PREFIX =
            "https://api.github.com/repos/rokon-shafin/TANDEM/releases/assets/";
    /** Clear, actionable error when the Render secret has not been added yet. */
    static final String TOKEN_MISSING_MESSAGE =
            "App updates are not configured on the server yet: the "
                    + "TANDEM_GITHUB_UPDATE_TOKEN environment variable is missing in Render. "
                    + "Add a fine-grained GitHub token (repository rokon-shafin/TANDEM, "
                    + "Contents: read-only) as that variable and redeploy.";
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern VERSION_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+\\-]{0,31}");
    private static final long MAX_APK_BYTES = 200L * 1024 * 1024;
    private static final int MAX_NOTES_CHARS = 2000;
    private static final int MAX_METADATA_BYTES = 64 * 1024;
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    /** Validated release metadata, exactly as published by CI. */
    public record ReleaseMetadata(long versionCode, String versionName, String apkUrl,
                                  String sha256, long sizeBytes, String notes, String commit) { }

    /** One release asset as listed by the GitHub API. */
    public record ReleaseAsset(long id, String name, long sizeBytes) { }

    /** An opened APK stream from GitHub, with the headers needed to proxy it. */
    public record ApkStream(int statusCode, InputStream body, long contentLength,
                            String contentRange) implements AutoCloseable {
        @Override public void close() throws IOException {
            if (body != null) body.close();
        }
    }

    /**
     * Private-release access through the GitHub API; replaced by a stub in
     * tests. Implementations must never log or return the token.
     */
    public interface ReleaseClient {
        /** Raw update.json text from the latest-debug release. */
        String fetchMetadata() throws IOException, InterruptedException;

        /** Opens the named APK asset, honouring an optional Range header. */
        ApkStream openApk(String assetName, String rangeHeader)
                throws IOException, InterruptedException;

        /** False when TANDEM_GITHUB_UPDATE_TOKEN is not configured. */
        boolean configured();
    }

    /** Legacy test seam kept for the metadata-only stub. */
    @FunctionalInterface
    public interface MetadataFetcher {
        String fetch() throws IOException, InterruptedException;
    }

    /** What a member may be offered: only ever the approved snapshot. */
    public record MemberCheck(boolean updateAvailable, long currentVersionCode,
                              ReleaseMetadata approved) { }

    /** Master-Admin view: approved snapshot plus latest published build. */
    public record AdminStatus(ReleaseMetadata approved, ReleaseMetadata latest,
                              Long heldVersionCode, String status, String fetchError) { }

    private final AppUpdateStateRepository states;
    private final AuditLogRepository audit;
    private final ReleaseClient releaseClient;
    private final ObjectMapper mapper = new ObjectMapper();

    private volatile ReleaseMetadata cachedLatest;
    private volatile Instant cachedAt = Instant.EPOCH;

    @Autowired
    public AppUpdateService(AppUpdateStateRepository states, AuditLogRepository audit,
                            @Value("${TANDEM_GITHUB_UPDATE_TOKEN:}") String githubToken) {
        this(states, audit, new GitHubReleaseClient(githubToken));
    }

    AppUpdateService(AppUpdateStateRepository states, AuditLogRepository audit, ReleaseClient releaseClient) {
        this.states = states;
        this.audit = audit;
        this.releaseClient = releaseClient;
    }

    /** Metadata-only stub used by the gate tests; APK proxying is unconfigured. */
    AppUpdateService(AppUpdateStateRepository states, AuditLogRepository audit, MetadataFetcher fetcher) {
        this(states, audit, new ReleaseClient() {
            @Override public String fetchMetadata() throws IOException, InterruptedException {
                return fetcher.fetch();
            }
            @Override public ApkStream openApk(String assetName, String rangeHeader) throws IOException {
                throw new IOException("APK proxy is not configured in this test stub.");
            }
            @Override public boolean configured() { return true; }
        });
    }

    /**
     * GitHub API client for the private {@code latest-debug} release.
     *
     * <p>Asset downloads answer with a redirect to a short-lived signed URL
     * on another host; redirects are followed manually so the Authorization
     * header is only ever sent to {@code api.github.com}, never forwarded.
     */
    static final class GitHubReleaseClient implements ReleaseClient {
        private final String token;
        private final HttpClient http;
        private final ObjectMapper mapper = new ObjectMapper();
        private volatile Map<String, ReleaseAsset> cachedAssets;
        private volatile Instant assetsCachedAt = Instant.EPOCH;

        GitHubReleaseClient(String token) {
            this.token = token == null ? "" : token.trim();
            this.http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
        }

        @Override public boolean configured() {
            return !token.isBlank();
        }

        private void requireConfigured() throws IOException {
            if (!configured()) throw new IOException(TOKEN_MISSING_MESSAGE);
        }

        private HttpRequest.Builder apiRequest(String url) {
            return HttpRequest.newBuilder(URI.create(url))
                    .header("Authorization", "Bearer " + token)
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", "TANDEM-server");
        }

        /** Release assets by name, cached briefly; admin/download callers only. */
        Map<String, ReleaseAsset> assets() throws IOException, InterruptedException {
            requireConfigured();
            Map<String, ReleaseAsset> cached = cachedAssets;
            if (cached != null && assetsCachedAt.plus(CACHE_TTL).isAfter(Instant.now())) {
                return cached;
            }
            HttpRequest request = apiRequest(GITHUB_RELEASE_API_URL)
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/vnd.github+json")
                    .GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                // Status only: never echo the token or response body into logs/errors.
                throw new IOException("GitHub release lookup returned HTTP " + response.statusCode()
                        + ". Check TANDEM_GITHUB_UPDATE_TOKEN has Contents read access "
                        + "to rokon-shafin/TANDEM.");
            }
            Map<String, ReleaseAsset> parsed = parseAssets(response.body(), mapper);
            cachedAssets = parsed;
            assetsCachedAt = Instant.now();
            return parsed;
        }

        static Map<String, ReleaseAsset> parseAssets(String raw, ObjectMapper mapper) throws IOException {
            if (raw == null || raw.length() > 1024 * 1024) throw new IOException("Release lookup was invalid.");
            JsonNode assets = mapper.readTree(raw).path("assets");
            if (!assets.isArray()) throw new IOException("Release lookup was invalid.");
            Map<String, ReleaseAsset> byName = new java.util.HashMap<>();
            for (JsonNode asset : assets) {
                String name = asset.path("name").asText("");
                long id = asset.path("id").asLong(0);
                long size = asset.path("size").asLong(0);
                if (!name.isBlank() && id > 0) {
                    byName.put(name, new ReleaseAsset(id, name, size));
                }
            }
            return Map.copyOf(byName);
        }

        private ReleaseAsset asset(String name) throws IOException, InterruptedException {
            ReleaseAsset asset = assets().get(name);
            if (asset == null) {
                // CI may have just published; one uncached retry before failing.
                assetsCachedAt = Instant.EPOCH;
                asset = assets().get(name);
            }
            if (asset == null) throw new IOException("Release asset " + name + " was not found.");
            return asset;
        }

        @Override
        public String fetchMetadata() throws IOException, InterruptedException {
            ReleaseAsset metadata = asset("update.json");
            try (ApkStream stream = openAsset(metadata, null, Duration.ofSeconds(15))) {
                if (stream.statusCode() != 200) {
                    throw new IOException("Release metadata returned HTTP " + stream.statusCode());
                }
                byte[] bytes = stream.body().readNBytes(MAX_METADATA_BYTES + 1);
                return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            }
        }

        @Override
        public ApkStream openApk(String assetName, String rangeHeader)
                throws IOException, InterruptedException {
            if (!assetName.matches("TANDEM-[0-9]+\\.apk")) {
                throw new IOException("Invalid update asset name.");
            }
            return openAsset(asset(assetName), rangeHeader, Duration.ofMinutes(10));
        }

        private ApkStream openAsset(ReleaseAsset asset, String rangeHeader, Duration timeout)
                throws IOException, InterruptedException {
            requireConfigured();
            HttpRequest.Builder builder = apiRequest(GITHUB_ASSET_API_PREFIX + asset.id())
                    .timeout(timeout)
                    .header("Accept", "application/octet-stream")
                    .GET();
            if (rangeHeader != null && !rangeHeader.isBlank()) {
                builder.header("Range", rangeHeader);
            }
            HttpResponse<InputStream> response =
                    http.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            int status = response.statusCode();
            if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                String location = response.headers().firstValue("Location").orElse("");
                response.body().close();
                URI target = URI.create(location);
                if (!"https".equalsIgnoreCase(target.getScheme())) {
                    throw new IOException("Release download redirect was not HTTPS.");
                }
                // Signed URL on another host: no Authorization header here.
                HttpRequest.Builder download = HttpRequest.newBuilder(target)
                        .timeout(timeout)
                        .header("User-Agent", "TANDEM-server")
                        .GET();
                if (rangeHeader != null && !rangeHeader.isBlank()) {
                    download.header("Range", rangeHeader);
                }
                response = http.send(download.build(), HttpResponse.BodyHandlers.ofInputStream());
                status = response.statusCode();
            }
            long length = response.headers().firstValueAsLong("Content-Length").orElse(-1);
            String contentRange = response.headers().firstValue("Content-Range").orElse(null);
            return new ApkStream(status, response.body(), length, contentRange);
        }
    }

    // ---- member side: approved snapshot only, never a GitHub fetch ---------

    public MemberCheck checkForMember(long currentVersionCode) {
        if (currentVersionCode < 0) {
            throw ApiException.badRequest("currentVersionCode must not be negative.");
        }
        ReleaseMetadata approved = approvedMetadata(state());
        boolean available = approved != null && approved.versionCode() > currentVersionCode;
        // When nothing approved is newer, return no metadata at all: a member
        // cannot learn that a pending/held build exists from this response.
        return new MemberCheck(available, currentVersionCode, available ? approved : null);
    }

    // ---- Master Admin side ---------------------------------------------------

    public AdminStatus adminStatus(boolean refresh) {
        AppUpdateState state = state();
        ReleaseMetadata approved = approvedMetadata(state);
        ReleaseMetadata latest = null;
        String fetchError = null;
        try {
            latest = latestPublished(refresh);
        } catch (ApiException ex) {
            fetchError = ex.getMessage();
        }
        return new AdminStatus(approved, latest, state.getHeldVersionCode(),
                statusOf(state, approved, latest, fetchError), fetchError);
    }

    /**
     * Approves exactly the build the admin reviewed. The metadata is fetched
     * fresh from GitHub and must still match {@code versionCode}; if CI has
     * published a newer build in the meantime the admin must review that one
     * instead of approving sight unseen.
     */
    @Transactional
    public AdminStatus approve(UserAccount admin, long versionCode) {
        // Fetch before taking the row lock so a slow GitHub response never
        // holds the gate row (or a database connection) hostage.
        AppUpdateState before = state();
        Long approvedBefore = before.getApprovedVersionCode();
        if (approvedBefore != null && versionCode == approvedBefore) {
            return adminStatusLocked(before, null, null); // idempotent re-approve
        }
        if (approvedBefore != null && versionCode < approvedBefore) {
            throw ApiException.conflict("Version " + versionCode + " is older than the approved "
                    + "version " + approvedBefore + "; approval only moves forward.");
        }
        ReleaseMetadata latest = latestPublished(true);
        AppUpdateState state = stateForUpdate();
        Long approvedCode = state.getApprovedVersionCode();
        if (approvedCode != null && versionCode <= approvedCode) {
            // Another approval landed while GitHub was being read.
            if (versionCode == approvedCode) return adminStatusLocked(state, latest, null);
            throw ApiException.conflict("Version " + versionCode + " is older than the approved "
                    + "version " + approvedCode + "; approval only moves forward.");
        }
        if (latest.versionCode() != versionCode) {
            throw ApiException.conflict("The latest published build is now version "
                    + latest.versionCode() + ", not " + versionCode
                    + ". Check the new build before approving it.");
        }
        state.approve(latest.versionCode(), latest.versionName(), latest.apkUrl(), latest.sha256(),
                latest.notes(), latest.sizeBytes(), admin, Instant.now());
        states.save(state);
        audit.save(new AuditLog(admin, null, "APP_UPDATE", latest.versionCode(), "APPROVE",
                approvedCode == null ? null : String.valueOf(approvedCode),
                latest.versionCode() + " (" + latest.versionName() + ")",
                "Master Admin approved this version for all users"));
        cachedLatest = latest;
        cachedAt = Instant.now();
        return adminStatusLocked(state, latest, null);
    }

    /**
     * Holds/rejects a build: members never see it. Holding is restrictive, so
     * it needs no GitHub fetch; approving the same code later still works.
     */
    @Transactional
    public AdminStatus hold(UserAccount admin, long versionCode) {
        if (versionCode <= 0) throw ApiException.badRequest("versionCode must be positive.");
        AppUpdateState state = stateForUpdate();
        Long approvedCode = state.getApprovedVersionCode();
        if (approvedCode != null && versionCode <= approvedCode) {
            throw ApiException.conflict("Version " + versionCode
                    + " is already approved for all users and cannot be held.");
        }
        state.hold(versionCode, Instant.now());
        states.save(state);
        audit.save(new AuditLog(admin, null, "APP_UPDATE", versionCode, "HOLD", null,
                String.valueOf(versionCode),
                "Master Admin held this version; members will not be offered it"));
        ReleaseMetadata latest = null;
        String fetchError = null;
        try {
            latest = latestPublished(false);
        } catch (ApiException ex) {
            fetchError = ex.getMessage();
        }
        return adminStatusLocked(state, latest, fetchError);
    }

    // ---- APK download proxy ----------------------------------------------------

    /**
     * Decides whether {@code user} may download exactly {@code versionCode}
     * through the backend proxy, and returns its validated metadata.
     *
     * <ul>
     *   <li>Members: only the approved snapshot, exact version.</li>
     *   <li>Master Admin: the approved build, or the latest published build
     *       while it is pending approval (to install and check it).</li>
     *   <li>Held, older, newer-unapproved and unknown versions: denied.</li>
     * </ul>
     */
    public ReleaseMetadata authorizeDownload(UserAccount user, long versionCode) {
        if (versionCode <= 0) throw ApiException.badRequest("versionCode must be positive.");
        if (!releaseClient.configured()) {
            throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "update_token_missing", TOKEN_MISSING_MESSAGE);
        }
        AppUpdateState state = state();
        ReleaseMetadata approved = approvedMetadata(state);
        if (approved != null && approved.versionCode() == versionCode) {
            return approved;
        }
        boolean admin = user != null && user.getRole() == UserAccount.Role.MASTER_ADMIN;
        if (admin) {
            // Fresh fetch: a just-published pending build must be downloadable
            // immediately, not after the metadata cache expires.
            ReleaseMetadata latest = latestPublished(true);
            boolean held = state.getHeldVersionCode() != null
                    && state.getHeldVersionCode() == versionCode;
            if (!held && latest.versionCode() == versionCode
                    && (approved == null || versionCode > approved.versionCode())) {
                return latest;
            }
        }
        throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN,
                "update_not_available",
                "This version is not available for your account.");
    }

    /** Opens the gated APK stream from the private release. */
    public ApkStream openDownload(ReleaseMetadata metadata, String rangeHeader) {
        try {
            ApkStream stream = releaseClient.openApk(
                    "TANDEM-" + metadata.versionCode() + ".apk", rangeHeader);
            if (stream.statusCode() != 200 && stream.statusCode() != 206) {
                int status = stream.statusCode();
                stream.close();
                if (status == 416) {
                    throw new ApiException(org.springframework.http.HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE,
                            "update_range_invalid", "The requested download range is not available.");
                }
                throw unavailable();
            }
            return stream;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException ex) {
            log.warn("Could not open app update download: {}", ex.getMessage());
            if (ex.getMessage() != null && ex.getMessage().startsWith("App updates are not configured")) {
                throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                        "update_token_missing", ex.getMessage());
            }
            throw unavailable();
        }
    }

    // ---- internals -------------------------------------------------------------

    private AdminStatus adminStatusLocked(AppUpdateState state, ReleaseMetadata latest, String fetchError) {
        ReleaseMetadata approved = approvedMetadata(state);
        return new AdminStatus(approved, latest, state.getHeldVersionCode(),
                statusOf(state, approved, latest, fetchError), fetchError);
    }

    static String statusOf(AppUpdateState state, ReleaseMetadata approved,
                           ReleaseMetadata latest, String fetchError) {
        if (latest == null) return fetchError == null && approved != null ? "approved" : "unavailable";
        long approvedCode = approved == null ? 0 : approved.versionCode();
        if (latest.versionCode() <= approvedCode) return "approved";
        if (state.getHeldVersionCode() != null
                && state.getHeldVersionCode() == latest.versionCode()) return "held";
        return "pending_approval";
    }

    private AppUpdateState state() {
        return states.findById(AppUpdateState.SINGLETON_ID)
                .orElseGet(() -> new AppUpdateState(AppUpdateState.SINGLETON_ID));
    }

    private AppUpdateState stateForUpdate() {
        return states.findByIdForUpdate(AppUpdateState.SINGLETON_ID)
                .orElseGet(() -> states.save(new AppUpdateState(AppUpdateState.SINGLETON_ID)));
    }

    private static ReleaseMetadata approvedMetadata(AppUpdateState state) {
        if (state.getApprovedVersionCode() == null) return null;
        return new ReleaseMetadata(state.getApprovedVersionCode(), state.getApprovedVersionName(),
                state.getApprovedApkUrl(), state.getApprovedSha256(),
                state.getApprovedSizeBytes() == null ? 0 : state.getApprovedSizeBytes(),
                state.getApprovedNotes(), null);
    }

    /** Latest published build, cached briefly; admin-only callers. */
    ReleaseMetadata latestPublished(boolean refresh) {
        ReleaseMetadata cached = cachedLatest;
        if (!refresh && cached != null && cachedAt.plus(CACHE_TTL).isAfter(Instant.now())) {
            return cached;
        }
        String raw;
        try {
            raw = releaseClient.fetchMetadata();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException | RuntimeException ex) {
            log.warn("Could not fetch app update metadata: {}", ex.getMessage());
            if (ex.getMessage() != null && ex.getMessage().startsWith("App updates are not configured")) {
                throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                        "update_token_missing", ex.getMessage());
            }
            throw unavailable();
        }
        ReleaseMetadata parsed = parseAndValidate(raw);
        cachedLatest = parsed;
        cachedAt = Instant.now();
        return parsed;
    }

    private static ApiException unavailable() {
        return new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                "update_metadata_unavailable",
                "The latest published build could not be read from GitHub right now. "
                        + "Members are unaffected; try again in a few minutes.");
    }

    /**
     * Strict validation of CI-published metadata. Anything unexpected is
     * rejected whole: a member is only ever offered an APK from the trusted
     * release path whose name matches its version code, with a real SHA-256
     * the phone verifies before installing.
     */
    ReleaseMetadata parseAndValidate(String raw) {
        if (raw == null || raw.length() > MAX_METADATA_BYTES) throw unavailable();
        JsonNode root;
        try {
            root = mapper.readTree(raw);
        } catch (IOException ex) {
            throw unavailable();
        }
        if (root == null || !root.isObject()) throw unavailable();
        long versionCode = root.path("versionCode").asLong(0);
        String versionName = root.path("versionName").asText("");
        String apkUrl = root.path("apkUrl").asText("");
        String sha256 = root.path("sha256").asText("").toLowerCase(Locale.ROOT);
        long sizeBytes = root.path("sizeBytes").asLong(0);
        String notes = root.path("notes").asText("");
        String commit = root.path("commit").asText(null);

        boolean valid = versionCode > 0
                && VERSION_NAME.matcher(versionName).matches()
                && apkUrl.equals(TRUSTED_APK_PREFIX + "TANDEM-" + versionCode + ".apk")
                && SHA256.matcher(sha256).matches()
                && sizeBytes > 0 && sizeBytes <= MAX_APK_BYTES
                && notes.length() <= MAX_NOTES_CHARS;
        if (!valid) {
            log.warn("Rejected app update metadata for versionCode={} apkUrl={}", versionCode, apkUrl);
            throw unavailable();
        }
        return new ReleaseMetadata(versionCode, versionName, apkUrl, sha256, sizeBytes,
                notes.isBlank() ? null : notes, commit);
    }

    /** Test/ops visibility into whether a cached latest build exists. */
    Optional<ReleaseMetadata> cached() {
        return Optional.ofNullable(cachedLatest);
    }
}
