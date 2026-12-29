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
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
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
 *       The server itself fetches {@code update.json} from the one fixed,
 *       trusted GitHub release URL and validates every field, so neither a
 *       member nor a tampered client can invent update metadata.</li>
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
 * after a newer pending build is published.
 */
@Service
public class AppUpdateService {
    private static final Logger log = LoggerFactory.getLogger(AppUpdateService.class);

    /** The one trusted metadata source. Never taken from a request. */
    public static final String DEFAULT_METADATA_URL =
            "https://github.com/rokon-shafin/TANDEM/releases/download/latest-debug/update.json";
    static final String TRUSTED_APK_PREFIX =
            "https://github.com/rokon-shafin/TANDEM/releases/download/latest-debug/";
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern VERSION_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+\\-]{0,31}");
    private static final long MAX_APK_BYTES = 200L * 1024 * 1024;
    private static final int MAX_NOTES_CHARS = 2000;
    private static final int MAX_METADATA_BYTES = 64 * 1024;
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    /** Validated release metadata, exactly as published by CI. */
    public record ReleaseMetadata(long versionCode, String versionName, String apkUrl,
                                  String sha256, long sizeBytes, String notes, String commit) { }

    /** Fetches raw update.json text; replaced by a stub in tests. */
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
    private final MetadataFetcher fetcher;
    private final ObjectMapper mapper = new ObjectMapper();

    private volatile ReleaseMetadata cachedLatest;
    private volatile Instant cachedAt = Instant.EPOCH;

    @Autowired
    public AppUpdateService(AppUpdateStateRepository states, AuditLogRepository audit,
                            @Value("${tandem.app-update.metadata-url:" + DEFAULT_METADATA_URL + "}")
                            String metadataUrl) {
        this(states, audit, httpFetcher(metadataUrl));
    }

    AppUpdateService(AppUpdateStateRepository states, AuditLogRepository audit, MetadataFetcher fetcher) {
        this.states = states;
        this.audit = audit;
        this.fetcher = fetcher;
    }

    private static MetadataFetcher httpFetcher(String metadataUrl) {
        // The URL is server configuration, but keep it pinned to the trusted
        // release location so a stray environment value cannot redirect the
        // update channel somewhere else.
        if (!DEFAULT_METADATA_URL.equals(metadataUrl)) {
            throw new IllegalStateException(
                    "tandem.app-update.metadata-url must stay " + DEFAULT_METADATA_URL);
        }
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        return () -> {
            HttpRequest request = HttpRequest.newBuilder(URI.create(metadataUrl))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json")
                    .header("User-Agent", "TANDEM-server")
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("Release metadata returned HTTP " + response.statusCode());
            }
            return response.body();
        };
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
            raw = fetcher.fetch();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException | RuntimeException ex) {
            log.warn("Could not fetch app update metadata: {}", ex.getMessage());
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
