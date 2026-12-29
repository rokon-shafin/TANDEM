package com.tandem.api;

import com.tandem.model.LocationPoint;
import com.tandem.model.SharingPermission;
import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.SharingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Live location + screen-time sharing for the Android client.
 *
 * <p>Enforcement lives in {@link SharingService#canView}: self always;
 * otherwise the subject's consent must be on (LOCATION / SCREEN_TIME) and the
 * viewer must be the Master Admin or hold an explicit admin grant. Uploads
 * are rejected with 403 while the uploader's own consent is off, so turning
 * consent off both hides existing data and stops new data arriving.
 *
 * <p>Location/screen-time reads and uploads additionally need the matching
 * LOCATION / SCREEN_TIME module grant (ApiFeatureAccessFilter), but
 * /sharing/me, the consent switch and the admin permission matrix stay
 * reachable for every signed-in account so sharing can always be paused or
 * stopped, even after a module grant is revoked. Sharing is opt-in only:
 * consent defaults off and turning it off blocks reads and uploads at once.
 */
@RestController
@RequestMapping("/api/v1/sharing")
public class SharingApiController extends ApiController {
    private final SharingService sharing;

    public SharingApiController(UserAccountRepository users, SharingService sharing) {
        super(users);
        this.sharing = sharing;
    }

    // ---- wire shapes ------------------------------------------------------------

    public record ConsentDto(boolean locationEnabled, boolean screenTimeEnabled) {
    }

    public record PersonTypesDto(Long userId, String displayName, List<String> types) {
    }

    public record MeDto(Long userId, String displayName, boolean masterAdmin, ConsentDto consent,
                        List<PersonTypesDto> viewers, List<PersonTypesDto> canView) {
    }

    public record ConsentRequest(Boolean locationEnabled, Boolean screenTimeEnabled) {
    }

    public record UserDto(Long id, String displayName, boolean masterAdmin) {
    }

    public record PermissionDto(Long viewerId, Long subjectId, String type, boolean allowed) {
    }

    public record PermissionsDto(List<UserDto> users, List<PermissionDto> permissions) {
    }

    public record PermissionRequest(Long viewerId, Long subjectId, String type, Boolean allowed) {
    }

    public record PointRequest(Double latitude, Double longitude, Double accuracyMeters,
                               Integer batteryPercent, String recordedAt) {
    }

    public record LocationUploadRequest(List<PointRequest> points) {
    }

    public record AcceptedDto(int accepted) {
    }

    public record LocationDto(Long userId, String displayName, double latitude, double longitude,
                              Double accuracyMeters, Integer batteryPercent, String recordedAt,
                              boolean sharing) {
    }

    public record AppRequest(String packageName, String appName, Integer minutes) {
    }

    public record ScreenTimeRequest(String date, Integer totalMinutes, Integer unlocks,
                                    List<AppRequest> apps) {
    }

    public record AppDto(String packageName, String appName, int minutes) {
    }

    public record ScreenTimeDayDto(String date, int totalMinutes, int unlocks, List<AppDto> apps) {
    }

    // ---- me / consent -------------------------------------------------------------

    @GetMapping("/me")
    MeDto me(HttpServletRequest request) {
        UserAccount actor = actor(request);
        List<UserAccount> people = peopleIncluding(actor);
        Map<Long, SharingService.ConsentView> consents = sharing.consentMap(
                people.stream().map(UserAccount::getId).toList());
        // Stored grants involving me, keyed "viewerId:subjectId" -> allowed types.
        Map<String, Set<SharingType>> grants = new HashMap<>();
        for (SharingPermission permission : sharing.permissionsInvolving(actor.getId())) {
            if (permission.isAllowed()) {
                grants.computeIfAbsent(permission.getViewerId() + ":" + permission.getSubjectId(),
                        key -> new HashSet<>()).add(permission.getType());
            }
        }

        List<PersonTypesDto> viewers = new ArrayList<>();
        List<PersonTypesDto> canView = new ArrayList<>();
        for (UserAccount person : people) {
            if (person.getId().equals(actor.getId())) continue;
            List<String> theySeeOfMine = viewableTypes(person,
                    consents.getOrDefault(actor.getId(), SharingService.ConsentView.OFF),
                    grants.getOrDefault(person.getId() + ":" + actor.getId(), Set.of()));
            if (!theySeeOfMine.isEmpty()) {
                viewers.add(new PersonTypesDto(person.getId(), person.getDisplayName(), theySeeOfMine));
            }
            List<String> iSeeOfTheirs = viewableTypes(actor,
                    consents.getOrDefault(person.getId(), SharingService.ConsentView.OFF),
                    grants.getOrDefault(actor.getId() + ":" + person.getId(), Set.of()));
            if (!iSeeOfTheirs.isEmpty()) {
                canView.add(new PersonTypesDto(person.getId(), person.getDisplayName(), iSeeOfTheirs));
            }
        }

        SharingService.ConsentView mine = consents.getOrDefault(actor.getId(), SharingService.ConsentView.OFF);
        return new MeDto(actor.getId(), actor.getDisplayName(), isAdmin(actor),
                new ConsentDto(mine.locationEnabled(), mine.screenTimeEnabled()), viewers, canView);
    }

    @PutMapping("/me/consent")
    ConsentDto updateConsent(@RequestBody ConsentRequest body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || body.locationEnabled() == null || body.screenTimeEnabled() == null) {
            throw ApiException.badRequest("Send both locationEnabled and screenTimeEnabled.");
        }
        SharingService.ConsentView saved = sharing.updateConsent(
                actor, body.locationEnabled(), body.screenTimeEnabled());
        return new ConsentDto(saved.locationEnabled(), saved.screenTimeEnabled());
    }

    // ---- admin permission matrix ----------------------------------------------------

    @GetMapping("/permissions")
    PermissionsDto permissions(HttpServletRequest request) {
        requireAdmin(request);
        List<UserAccount> people = activeUsers();
        Map<String, Boolean> stored = new HashMap<>();
        for (SharingPermission permission : sharing.allPermissions()) {
            stored.put(permission.getViewerId() + ":" + permission.getSubjectId() + ":" + permission.getType(),
                    permission.isAllowed());
        }
        // Full viewer x subject x type matrix (self pairs excluded, they are
        // implicit), defaulting to not allowed. The admin appears as a subject
        // so the admin's own data can be granted to members; admin-as-viewer
        // rows show the stored value but the admin may view regardless once
        // the subject's consent is on.
        List<PermissionDto> matrix = new ArrayList<>();
        for (UserAccount viewer : people) {
            for (UserAccount subject : people) {
                if (viewer.getId().equals(subject.getId())) continue;
                for (SharingType type : SharingType.values()) {
                    boolean allowed = stored.getOrDefault(
                            viewer.getId() + ":" + subject.getId() + ":" + type, false);
                    matrix.add(new PermissionDto(viewer.getId(), subject.getId(), type.name(), allowed));
                }
            }
        }
        List<UserDto> userDtos = people.stream()
                .map(user -> new UserDto(user.getId(), user.getDisplayName(), isAdmin(user)))
                .toList();
        return new PermissionsDto(userDtos, matrix);
    }

    @PutMapping("/permissions")
    PermissionDto updatePermission(@RequestBody PermissionRequest body, HttpServletRequest request) {
        UserAccount admin = requireAdmin(request);
        if (body == null || body.viewerId() == null || body.subjectId() == null || body.allowed() == null) {
            throw ApiException.badRequest("Send viewerId, subjectId, type and allowed.");
        }
        if (body.viewerId().equals(body.subjectId())) {
            throw ApiException.badRequest("A user always sees their own data; no self grant is needed.");
        }
        SharingType type = parseEnum(SharingType.class, body.type(), null, "sharing type");
        if (type == null) {
            throw ApiException.badRequest("Send a sharing type such as LOCATION or SCREEN_TIME.");
        }
        UserAccount viewer = users.findById(body.viewerId())
                .orElseThrow(() -> ApiException.notFound("That viewer account could not be found."));
        UserAccount subject = users.findById(body.subjectId())
                .orElseThrow(() -> ApiException.notFound("That subject account could not be found."));
        SharingPermission saved = sharing.setPermission(admin, viewer, subject, type, body.allowed());
        return new PermissionDto(saved.getViewerId(), saved.getSubjectId(), saved.getType().name(),
                saved.isAllowed());
    }

    // ---- location ---------------------------------------------------------------------

    @PostMapping("/location")
    AcceptedDto uploadLocation(@RequestBody LocationUploadRequest body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (!sharing.consentOf(actor.getId()).locationEnabled()) {
            throw ApiException.forbidden(
                    "Location sharing is off for your account. Turn it on before uploading.");
        }
        if (body == null || body.points() == null) {
            throw ApiException.badRequest("Send a points array.");
        }
        if (body.points().size() > SharingService.MAX_LOCATION_BATCH) {
            throw ApiException.badRequest(
                    "Send at most " + SharingService.MAX_LOCATION_BATCH + " points at a time.");
        }
        Instant now = Instant.now();
        // De-duplicate exact repeats inside one batch (client retries).
        Map<String, SharingService.LocationInput> unique = new LinkedHashMap<>();
        for (PointRequest point : body.points()) {
            SharingService.LocationInput input = validatePoint(point, now);
            unique.put(input.recordedAt() + ":" + input.latitude() + ":" + input.longitude(), input);
        }
        int accepted = sharing.saveLocationPoints(actor.getId(), List.copyOf(unique.values()));
        return new AcceptedDto(accepted);
    }

    @GetMapping("/location/live")
    List<LocationDto> live(HttpServletRequest request) {
        UserAccount actor = actor(request);
        List<UserAccount> people = peopleIncluding(actor);
        Map<Long, SharingService.ConsentView> consents = sharing.consentMap(
                people.stream().map(UserAccount::getId).toList());
        Set<Long> grantedSubjects = sharing.allowedSubjectIds(actor.getId(), SharingType.LOCATION);

        List<LocationDto> result = new ArrayList<>();
        for (UserAccount subject : people) {
            boolean sameUser = subject.getId().equals(actor.getId());
            boolean visible = SharingService.canView(sameUser, isAdmin(actor), SharingType.LOCATION,
                    consents.getOrDefault(subject.getId(), SharingService.ConsentView.OFF),
                    grantedSubjects.contains(subject.getId()));
            if (!visible) continue;
            sharing.latestPoint(subject.getId())
                    .ifPresent(point -> result.add(locationDto(subject, point)));
        }
        return result;
    }

    @GetMapping("/location/history")
    List<LocationDto> history(@RequestParam(required = false) Long subjectId,
                              @RequestParam(required = false) Integer hours,
                              HttpServletRequest request) {
        UserAccount actor = actor(request);
        UserAccount subject = resolveSubject(actor, subjectId);
        requireCanView(actor, subject, SharingType.LOCATION);
        int windowHours = hours == null ? 24
                : Math.max(1, Math.min(hours, SharingService.MAX_HISTORY_HOURS));
        Instant since = Instant.now().minus(windowHours, ChronoUnit.HOURS);
        return sharing.history(subject.getId(), since).stream()
                .map(point -> locationDto(subject, point))
                .toList();
    }

    // ---- screen time --------------------------------------------------------------------

    @PostMapping("/screen-time")
    ScreenTimeDayDto uploadScreenTime(@RequestBody ScreenTimeRequest body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (!sharing.consentOf(actor.getId()).screenTimeEnabled()) {
            throw ApiException.forbidden(
                    "Screen-time sharing is off for your account. Turn it on before uploading.");
        }
        SharingService.ScreenTimeInput input = validateScreenTime(body, actor);
        return screenTimeDto(sharing.saveScreenTime(actor.getId(), input));
    }

    @GetMapping("/screen-time")
    List<ScreenTimeDayDto> screenTime(@RequestParam(required = false) Long subjectId,
                                      @RequestParam(required = false) Integer days,
                                      HttpServletRequest request) {
        UserAccount actor = actor(request);
        UserAccount subject = resolveSubject(actor, subjectId);
        requireCanView(actor, subject, SharingType.SCREEN_TIME);
        int windowDays = days == null ? 7
                : Math.max(1, Math.min(days, SharingService.MAX_SCREEN_TIME_DAYS));
        LocalDate from = LocalDate.now(zone(actor)).minusDays(windowDays - 1L);
        return sharing.screenTime(subject.getId(), from).stream()
                .map(SharingApiController::screenTimeDto)
                .toList();
    }

    // ---- helpers --------------------------------------------------------------------------

    /** Active accounts, always including the actor so self rows never vanish. */
    private List<UserAccount> peopleIncluding(UserAccount actor) {
        List<UserAccount> people = new ArrayList<>(activeUsers());
        if (people.stream().noneMatch(user -> user.getId().equals(actor.getId()))) {
            people.add(actor);
        }
        return people;
    }

    private List<UserAccount> activeUsers() {
        return users.findAll().stream()
                .filter(UserAccount::isActive)
                .sorted(Comparator.comparing(UserAccount::getDisplayName,
                                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(UserAccount::getId))
                .toList();
    }

    private static boolean isAdmin(UserAccount user) {
        return user.getRole() == UserAccount.Role.MASTER_ADMIN;
    }

    private static List<String> viewableTypes(UserAccount viewer,
                                              SharingService.ConsentView subjectConsent,
                                              Set<SharingType> grantedTypes) {
        List<String> types = new ArrayList<>();
        for (SharingType type : SharingType.values()) {
            if (SharingService.canView(false, isAdmin(viewer), type, subjectConsent,
                    grantedTypes.contains(type))) {
                types.add(type.name());
            }
        }
        return types;
    }

    private UserAccount resolveSubject(UserAccount actor, Long subjectId) {
        if (subjectId == null || subjectId.equals(actor.getId())) return actor;
        return users.findById(subjectId)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> ApiException.notFound("That account could not be found."));
    }

    private void requireCanView(UserAccount actor, UserAccount subject, SharingType type) {
        if (!sharing.canView(actor, subject, type)) {
            throw ApiException.forbidden("You do not have permission to view that member's "
                    + (type == SharingType.LOCATION ? "location." : "screen time."));
        }
    }

    private static LocationDto locationDto(UserAccount subject, LocationPoint point) {
        return new LocationDto(subject.getId(), subject.getDisplayName(), point.getLatitude(),
                point.getLongitude(), point.getAccuracyMeters(), point.getBatteryPercent(),
                iso(point.getRecordedAt()), true);
    }

    private static ScreenTimeDayDto screenTimeDto(SharingService.ScreenTimeDayView day) {
        List<AppDto> apps = day.apps().stream()
                .sorted(Comparator.comparingInt(SharingService.ScreenTimeAppInput::minutes).reversed()
                        .thenComparing(SharingService.ScreenTimeAppInput::packageName))
                .map(app -> new AppDto(app.packageName(), app.appName(), app.minutes()))
                .toList();
        return new ScreenTimeDayDto(isoDate(day.date()), day.totalMinutes(), day.unlocks(), apps);
    }

    private static SharingService.LocationInput validatePoint(PointRequest point, Instant now) {
        if (point == null || point.latitude() == null || point.longitude() == null) {
            throw ApiException.badRequest("Each point needs latitude and longitude.");
        }
        double latitude = point.latitude();
        double longitude = point.longitude();
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw ApiException.badRequest("Latitude must be -90..90 and longitude -180..180.");
        }
        Double accuracy = point.accuracyMeters();
        if (accuracy != null && (!Double.isFinite(accuracy) || accuracy < 0 || accuracy > 100_000)) {
            throw ApiException.badRequest("accuracyMeters must be between 0 and 100000.");
        }
        Integer battery = point.batteryPercent();
        if (battery != null && (battery < 0 || battery > 100)) {
            throw ApiException.badRequest("batteryPercent must be between 0 and 100.");
        }
        Instant recordedAt = parseRecordedAt(point.recordedAt());
        if (recordedAt.isAfter(now.plus(1, ChronoUnit.DAYS))) {
            throw ApiException.badRequest("recordedAt is too far in the future.");
        }
        if (recordedAt.isBefore(Instant.parse("2000-01-01T00:00:00Z"))) {
            throw ApiException.badRequest("recordedAt is too far in the past.");
        }
        return new SharingService.LocationInput(latitude, longitude, accuracy, battery, recordedAt);
    }

    /** Accepts an ISO instant/offset date-time, or epoch seconds/millis as digits. */
    private static Instant parseRecordedAt(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("Each point needs recordedAt.");
        }
        String trimmed = value.trim();
        try {
            return Instant.parse(trimmed);
        } catch (RuntimeException ignored) {
            // fall through to the other accepted shapes
        }
        try {
            return OffsetDateTime.parse(trimmed).toInstant();
        } catch (RuntimeException ignored) {
            // fall through to epoch digits
        }
        try {
            long epoch = Long.parseLong(trimmed);
            return trimmed.length() >= 12 ? Instant.ofEpochMilli(epoch) : Instant.ofEpochSecond(epoch);
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("recordedAt must be an ISO instant such as 2026-12-29T06:00:00Z.");
        }
    }

    private SharingService.ScreenTimeInput validateScreenTime(ScreenTimeRequest body, UserAccount actor) {
        if (body == null || body.date() == null || body.date().isBlank()) {
            throw ApiException.badRequest("Send the date the screen time belongs to.");
        }
        LocalDate date = parseDate(body.date(), actor);
        if (date.isAfter(LocalDate.now(zone(actor)).plusDays(2))) {
            throw ApiException.badRequest("Screen-time date is too far in the future.");
        }
        int totalMinutes = body.totalMinutes() == null ? 0 : body.totalMinutes();
        int unlocks = body.unlocks() == null ? 0 : body.unlocks();
        if (totalMinutes < 0 || totalMinutes > 1440) {
            throw ApiException.badRequest("totalMinutes must be between 0 and 1440.");
        }
        if (unlocks < 0 || unlocks > 10_000) {
            throw ApiException.badRequest("unlocks must be between 0 and 10000.");
        }
        List<AppRequest> apps = body.apps() == null ? List.of() : body.apps();
        if (apps.size() > SharingService.MAX_SCREEN_TIME_APPS) {
            throw ApiException.badRequest(
                    "Send at most " + SharingService.MAX_SCREEN_TIME_APPS + " apps at a time.");
        }
        List<SharingService.ScreenTimeAppInput> validated = new ArrayList<>(apps.size());
        for (AppRequest app : apps) {
            if (app == null || app.packageName() == null || app.packageName().isBlank()) {
                throw ApiException.badRequest("Each app needs a packageName.");
            }
            String packageName = app.packageName().trim();
            if (packageName.length() > 255) {
                throw ApiException.badRequest("packageName is too long.");
            }
            String appName = app.appName() == null || app.appName().isBlank()
                    ? packageName : app.appName().trim();
            if (appName.length() > 255) appName = appName.substring(0, 255);
            int minutes = app.minutes() == null ? 0 : app.minutes();
            if (minutes < 0 || minutes > 1440) {
                throw ApiException.badRequest("App minutes must be between 0 and 1440.");
            }
            validated.add(new SharingService.ScreenTimeAppInput(packageName, appName, minutes));
        }
        return new SharingService.ScreenTimeInput(date, totalMinutes, unlocks, validated);
    }
}
