package com.tandem.service;

import com.tandem.model.AuditLog;
import com.tandem.model.LocationPoint;
import com.tandem.model.MemberDataVisibility;
import com.tandem.model.ScreenTimeApp;
import com.tandem.model.ScreenTimeDay;
import com.tandem.model.SharingConsent;
import com.tandem.model.SharingPermission;
import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.LocationPointRepository;
import com.tandem.repository.MemberDataVisibilityRepository;
import com.tandem.repository.ScreenTimeAppRepository;
import com.tandem.repository.ScreenTimeDayRepository;
import com.tandem.repository.SharingConsentRepository;
import com.tandem.repository.SharingPermissionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Consent + permission rules for live location and screen-time sharing, plus
 * the storage behind them.
 *
 * <p>The rule, in one place ({@link #canView(boolean, boolean, boolean,
 * SharingType, ConsentView, boolean)}): a user always sees their own data.
 * Anyone else — including the Master Admin — sees a subject's LOCATION only
 * while the subject's location consent is on, and SCREEN_TIME only while
 * that consent is on; turning either off blocks reads and uploads at once,
 * admin included (no silent or irrevocable tracking). With the relevant
 * consent on, the Master Admin may view a member, and a member may view
 * only with an explicit admin grant (viewer -&gt; subject, per type). That
 * grant is also how the admin shares the admin's own data: a member sees
 * the admin only where the admin granted that member that type (plus the
 * admin's own consent switch for LOCATION / SCREEN_TIME).
 *
 * <p>For the remaining types (TASKS, PLANNER, CALENDAR, FOCUS, HABITS) the
 * subject must have completed sharing onboarding — a stored consent row,
 * created by the first {@code PUT /sharing/me/consent}, even with both
 * sensitive switches off — before anyone else may view: the Master Admin
 * then sees every category, a member only the categories the admin granted
 * them. The admin as subject needs no onboarding row, because the grant
 * itself is the admin choosing to share. Grants for these types are mirrored
 * into the older member-data-visibility table (and vice versa) so the
 * legacy module endpoints and this matrix can no longer disagree.
 */
@Service
public class SharingService {
    public static final int MAX_LOCATION_BATCH = 500;
    public static final int MAX_HISTORY_POINTS = 2000;
    public static final int MAX_HISTORY_HOURS = 24 * 30;
    public static final int MAX_SCREEN_TIME_APPS = 200;
    public static final int MAX_SCREEN_TIME_DAYS = 90;
    public static final int LOCATION_RETENTION_DAYS = 30;

    /**
     * A subject's sharing switches. {@code onboardingCompleted} means a
     * consent row exists: the member finished sharing setup (the sensitive
     * switches may still both be off). No row means not onboarded and both
     * switches off.
     */
    public record ConsentView(boolean locationEnabled, boolean screenTimeEnabled,
                              boolean onboardingCompleted) {
        public static final ConsentView OFF = new ConsentView(false, false, false);

        public ConsentView(boolean locationEnabled, boolean screenTimeEnabled) {
            this(locationEnabled, screenTimeEnabled, true);
        }
    }

    public record LocationInput(double latitude, double longitude, Double accuracyMeters,
                                Integer batteryPercent, Instant recordedAt) {
    }

    public record ScreenTimeAppInput(String packageName, String appName, int minutes) {
    }

    public record ScreenTimeInput(LocalDate date, int totalMinutes, int unlocks,
                                  List<ScreenTimeAppInput> apps) {
    }

    public record ScreenTimeDayView(LocalDate date, int totalMinutes, int unlocks,
                                    List<ScreenTimeAppInput> apps) {
    }

    private final SharingConsentRepository consents;
    private final SharingPermissionRepository permissions;
    private final MemberDataVisibilityRepository visibility;
    private final LocationPointRepository locations;
    private final ScreenTimeDayRepository screenTimeDays;
    private final ScreenTimeAppRepository screenTimeApps;
    private final AuditLogRepository audit;

    public SharingService(SharingConsentRepository consents, SharingPermissionRepository permissions,
                          LocationPointRepository locations, ScreenTimeDayRepository screenTimeDays,
                          ScreenTimeAppRepository screenTimeApps, AuditLogRepository audit,
                          MemberDataVisibilityRepository visibility) {
        this.consents = consents;
        this.permissions = permissions;
        this.visibility = visibility;
        this.locations = locations;
        this.screenTimeDays = screenTimeDays;
        this.screenTimeApps = screenTimeApps;
        this.audit = audit;
    }

    // ---- the permission + consent rule ---------------------------------------

    /** Types whose data endpoints also consult the legacy visibility table. */
    public static boolean isModuleType(SharingType type) {
        return type != SharingType.LOCATION && type != SharingType.SCREEN_TIME;
    }

    /** Pure decision, kept static so the matrix is unit-testable without a database. */
    public static boolean canView(boolean sameUser, boolean viewerMasterAdmin, boolean subjectMasterAdmin,
                                  SharingType type, ConsentView subjectConsent,
                                  boolean permissionAllowed) {
        if (sameUser) return true;
        ConsentView consent = subjectConsent == null ? ConsentView.OFF : subjectConsent;
        if (type == SharingType.LOCATION) {
            return consent.locationEnabled()
                    && (permissionAllowed || (viewerMasterAdmin && !subjectMasterAdmin));
        }
        if (type == SharingType.SCREEN_TIME) {
            return consent.screenTimeEnabled()
                    && (permissionAllowed || (viewerMasterAdmin && !subjectMasterAdmin));
        }
        // Module types: the admin sees a member who completed onboarding;
        // a member needs an explicit grant, and a member subject must have
        // onboarded. The admin as subject is shared by grant alone.
        if (viewerMasterAdmin && !subjectMasterAdmin) {
            return consent.onboardingCompleted();
        }
        return permissionAllowed && (subjectMasterAdmin || consent.onboardingCompleted());
    }

    /** Every type {@code viewer} may currently see of {@code subject}. */
    public static List<SharingType> viewableTypes(boolean sameUser, boolean viewerMasterAdmin,
                                                  boolean subjectMasterAdmin, ConsentView subjectConsent,
                                                  Set<SharingType> grantedTypes) {
        List<SharingType> result = new ArrayList<>();
        for (SharingType type : SharingType.values()) {
            if (canView(sameUser, viewerMasterAdmin, subjectMasterAdmin, type, subjectConsent,
                    grantedTypes != null && grantedTypes.contains(type))) {
                result.add(type);
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public boolean canView(UserAccount viewer, UserAccount subject, SharingType type) {
        boolean sameUser = viewer.getId() != null && viewer.getId().equals(subject.getId());
        if (sameUser) return true;
        boolean masterAdmin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        boolean subjectAdmin = subject.getRole() == UserAccount.Role.MASTER_ADMIN;
        ConsentView consent = consentOf(subject.getId());
        boolean granted = permissions.findById(new SharingPermission.Id(viewer.getId(), subject.getId(), type))
                .map(SharingPermission::isAllowed)
                .orElse(false);
        return canView(false, masterAdmin, subjectAdmin, type, consent, granted);
    }

    // ---- consent --------------------------------------------------------------

    @Transactional(readOnly = true)
    public ConsentView consentOf(Long userId) {
        if (userId == null) return ConsentView.OFF;
        return consents.findById(userId)
                .map(row -> new ConsentView(row.isLocationEnabled(), row.isScreenTimeEnabled(), true))
                .orElse(ConsentView.OFF);
    }

    @Transactional(readOnly = true)
    public Map<Long, ConsentView> consentMap(Collection<Long> userIds) {
        Map<Long, ConsentView> result = new HashMap<>();
        for (SharingConsent row : consents.findAllById(userIds)) {
            result.put(row.getUserId(),
                    new ConsentView(row.isLocationEnabled(), row.isScreenTimeEnabled(), true));
        }
        return result;
    }

    @Transactional
    public ConsentView updateConsent(UserAccount actor, boolean locationEnabled, boolean screenTimeEnabled) {
        ConsentView before = consentOf(actor.getId());
        SharingConsent row = consents.findById(actor.getId())
                .orElseGet(() -> new SharingConsent(actor.getId(), locationEnabled, screenTimeEnabled));
        row.update(locationEnabled, screenTimeEnabled);
        consents.save(row);
        ConsentView after = new ConsentView(locationEnabled, screenTimeEnabled, true);
        if (!before.equals(after)) {
            // AuditLog.administrator_id is the acting account; for a consent
            // change that is the subject themselves, not necessarily an admin.
            audit.save(new AuditLog(actor, actor, "SHARING_CONSENT", actor.getId(), "UPDATE",
                    describe(before), describe(after), "User changed their own sharing consent"));
        }
        return after;
    }

    private static String describe(ConsentView consent) {
        return "location=" + consent.locationEnabled() + ", screenTime=" + consent.screenTimeEnabled();
    }

    // ---- permissions ------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<SharingPermission> allPermissions() {
        return permissions.findAll();
    }

    @Transactional(readOnly = true)
    public List<SharingPermission> permissionsInvolving(Long userId) {
        return permissions.findInvolving(userId);
    }

    @Transactional(readOnly = true)
    public Set<Long> allowedSubjectIds(Long viewerId, SharingType type) {
        return new HashSet<>(permissions.findAllowedSubjectIds(viewerId, type));
    }

    /**
     * Stores one admin grant/revoke. The admin may be the subject; a member
     * viewer is the normal case. Granting the admin as viewer is stored but
     * has no effect, because the admin already may view (consent permitting).
     */
    @Transactional
    public SharingPermission setPermission(UserAccount admin, UserAccount viewer, UserAccount subject,
                                           SharingType type, boolean allowed) {
        SharingPermission.Id id = new SharingPermission.Id(viewer.getId(), subject.getId(), type);
        Optional<SharingPermission> existing = permissions.findById(id);
        boolean before = existing.map(SharingPermission::isAllowed).orElse(false);
        SharingPermission row = existing.orElseGet(
                () -> new SharingPermission(viewer.getId(), subject.getId(), type, allowed, admin.getId()));
        row.update(allowed, admin.getId());
        permissions.save(row);
        mirrorToVisibility(viewer, subject, type, allowed);
        if (before != allowed) {
            audit.save(new AuditLog(admin, subject, "SHARING_PERMISSION", subject.getId(),
                    allowed ? "GRANT" : "REVOKE",
                    "viewer=" + viewer.getId() + ", type=" + type + ", allowed=" + before,
                    "viewer=" + viewer.getId() + ", type=" + type + ", allowed=" + allowed,
                    allowed ? "Master Admin granted sharing visibility"
                            : "Master Admin revoked sharing visibility"));
        }
        return row;
    }

    /**
     * Keeps the older member-data-visibility rules (which the tasks /
     * planner / calendar / focus / habits queries consult) in step with a
     * sharing grant, so granting TASKS here really makes the subject's tasks
     * visible and revoking really hides them. Pairs involving the Master
     * Admin have no legacy row: the admin's own data is shared through this
     * matrix and the unified member-data API only.
     */
    private void mirrorToVisibility(UserAccount viewer, UserAccount subject,
                                    SharingType type, boolean allowed) {
        if (!isModuleType(type)
                || viewer.getRole() == UserAccount.Role.MASTER_ADMIN
                || subject.getRole() == UserAccount.Role.MASTER_ADMIN) {
            return;
        }
        MemberDataVisibility entry = visibility
                .findByOwnerIdAndViewerIdAndModule(subject.getId(), viewer.getId(), type.name())
                .orElseGet(() -> new MemberDataVisibility(subject, viewer, type.name(), allowed));
        entry.setCanView(allowed);
        visibility.save(entry);
    }

    /** Stored grants for one viewer -&gt; subject pair, allowed types only. */
    @Transactional(readOnly = true)
    public Set<SharingType> grantedTypes(Long viewerId, Long subjectId) {
        Set<SharingType> result = new HashSet<>();
        for (SharingPermission permission : permissions.findByViewerIdAndSubjectId(viewerId, subjectId)) {
            if (permission.isAllowed()) result.add(permission.getType());
        }
        return result;
    }

    // ---- location ---------------------------------------------------------------

    /**
     * Stores an already-validated batch, then prunes the uploader's points
     * older than {@link #LOCATION_RETENTION_DAYS} days. Retention is
     * opportunistic: a user who stops uploading keeps their last points until
     * their next upload, but those points are invisible while consent is off.
     */
    @Transactional
    public int saveLocationPoints(Long userId, List<LocationInput> inputs) {
        List<LocationPoint> points = new ArrayList<>(inputs.size());
        for (LocationInput input : inputs) {
            points.add(new LocationPoint(userId, input.latitude(), input.longitude(),
                    input.accuracyMeters(), input.batteryPercent(), input.recordedAt()));
        }
        locations.saveAll(points);
        locations.deleteByUserIdAndRecordedAtBefore(
                userId, Instant.now().minus(LOCATION_RETENTION_DAYS, ChronoUnit.DAYS));
        return points.size();
    }

    @Transactional(readOnly = true)
    public Optional<LocationPoint> latestPoint(Long userId) {
        List<LocationPoint> newest = locations.findByUserIdOrderByRecordedAtDescIdDesc(
                userId, PageRequest.of(0, 1));
        return newest.isEmpty() ? Optional.empty() : Optional.of(newest.get(0));
    }

    /** Most recent points inside the window, capped, returned oldest first. */
    @Transactional(readOnly = true)
    public List<LocationPoint> history(Long userId, Instant since) {
        List<LocationPoint> newestFirst = locations
                .findByUserIdAndRecordedAtGreaterThanEqualOrderByRecordedAtDescIdDesc(
                        userId, since, PageRequest.of(0, MAX_HISTORY_POINTS));
        List<LocationPoint> ascending = new ArrayList<>(newestFirst);
        Collections.reverse(ascending);
        return ascending;
    }

    // ---- screen time --------------------------------------------------------------

    /** Upserts the day row and each app row; apps absent from the upload are kept. */
    @Transactional
    public ScreenTimeDayView saveScreenTime(Long userId, ScreenTimeInput input) {
        ScreenTimeDay day = screenTimeDays.findById(new ScreenTimeDay.Id(userId, input.date()))
                .orElseGet(() -> new ScreenTimeDay(userId, input.date(), input.totalMinutes(), input.unlocks()));
        day.update(input.totalMinutes(), input.unlocks());
        screenTimeDays.save(day);

        // Last entry wins if a package appears twice in one upload.
        Map<String, ScreenTimeAppInput> byPackage = new LinkedHashMap<>();
        for (ScreenTimeAppInput app : input.apps()) {
            byPackage.put(app.packageName(), app);
        }
        for (ScreenTimeAppInput app : byPackage.values()) {
            ScreenTimeApp row = screenTimeApps
                    .findById(new ScreenTimeApp.Id(userId, input.date(), app.packageName()))
                    .orElseGet(() -> new ScreenTimeApp(userId, input.date(), app.packageName(),
                            app.appName(), app.minutes()));
            row.update(app.appName(), app.minutes());
            screenTimeApps.save(row);
        }
        return new ScreenTimeDayView(input.date(), input.totalMinutes(), input.unlocks(),
                List.copyOf(byPackage.values()));
    }

    /** Days with data on/after {@code from}, oldest first, apps by minutes descending. */
    @Transactional(readOnly = true)
    public List<ScreenTimeDayView> screenTime(Long userId, LocalDate from) {
        Map<LocalDate, List<ScreenTimeAppInput>> appsByDate = new LinkedHashMap<>();
        for (ScreenTimeApp app : screenTimeApps.findByUserIdAndDateFrom(userId, from)) {
            appsByDate.computeIfAbsent(app.getDate(), date -> new ArrayList<>())
                    .add(new ScreenTimeAppInput(app.getPackageName(), app.getAppName(), app.getMinutes()));
        }
        List<ScreenTimeDayView> result = new ArrayList<>();
        for (ScreenTimeDay day : screenTimeDays.findByUserIdAndDateFrom(userId, from)) {
            result.add(new ScreenTimeDayView(day.getDate(), day.getTotalMinutes(), day.getUnlocks(),
                    appsByDate.getOrDefault(day.getDate(), List.of())));
        }
        return result;
    }
}
