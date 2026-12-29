package com.tandem.service;

import com.tandem.model.AuditLog;
import com.tandem.model.LocationPoint;
import com.tandem.model.ScreenTimeApp;
import com.tandem.model.ScreenTimeDay;
import com.tandem.model.SharingConsent;
import com.tandem.model.SharingPermission;
import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.LocationPointRepository;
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
 * <p>The rule, in one place ({@link #canView(boolean, boolean, SharingType,
 * ConsentView, boolean)}): a user always sees their own data; anyone else —
 * including the Master Admin — sees a subject's LOCATION only while the
 * subject's location consent is on, and SCREEN_TIME only while that consent
 * is on. With consent on, the Master Admin may view, and a member may view
 * only with an explicit admin grant. That grant is also how the admin shares
 * the admin's own data: the admin is a subject like anyone else, so a member
 * sees the admin only with consent on <em>and</em> a grant. The remaining
 * types have no consent switch; they are admin-or-grant matrix entries.
 */
@Service
public class SharingService {
    public static final int MAX_LOCATION_BATCH = 500;
    public static final int MAX_HISTORY_POINTS = 2000;
    public static final int MAX_HISTORY_HOURS = 24 * 30;
    public static final int MAX_SCREEN_TIME_APPS = 200;
    public static final int MAX_SCREEN_TIME_DAYS = 90;
    public static final int LOCATION_RETENTION_DAYS = 30;

    public record ConsentView(boolean locationEnabled, boolean screenTimeEnabled) {
        public static final ConsentView OFF = new ConsentView(false, false);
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
    private final LocationPointRepository locations;
    private final ScreenTimeDayRepository screenTimeDays;
    private final ScreenTimeAppRepository screenTimeApps;
    private final AuditLogRepository audit;

    public SharingService(SharingConsentRepository consents, SharingPermissionRepository permissions,
                          LocationPointRepository locations, ScreenTimeDayRepository screenTimeDays,
                          ScreenTimeAppRepository screenTimeApps, AuditLogRepository audit) {
        this.consents = consents;
        this.permissions = permissions;
        this.locations = locations;
        this.screenTimeDays = screenTimeDays;
        this.screenTimeApps = screenTimeApps;
        this.audit = audit;
    }

    // ---- the permission + consent rule ---------------------------------------

    /** Pure decision, kept static so the matrix is unit-testable without a database. */
    public static boolean canView(boolean sameUser, boolean viewerMasterAdmin, SharingType type,
                                  ConsentView subjectConsent, boolean permissionAllowed) {
        if (sameUser) return true;
        if (type == SharingType.LOCATION && (subjectConsent == null || !subjectConsent.locationEnabled())) {
            return false;
        }
        if (type == SharingType.SCREEN_TIME && (subjectConsent == null || !subjectConsent.screenTimeEnabled())) {
            return false;
        }
        return viewerMasterAdmin || permissionAllowed;
    }

    @Transactional(readOnly = true)
    public boolean canView(UserAccount viewer, UserAccount subject, SharingType type) {
        boolean sameUser = viewer.getId() != null && viewer.getId().equals(subject.getId());
        if (sameUser) return true;
        boolean masterAdmin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        ConsentView consent = consentOf(subject.getId());
        boolean granted = false;
        if (!masterAdmin) {
            granted = permissions.findById(new SharingPermission.Id(viewer.getId(), subject.getId(), type))
                    .map(SharingPermission::isAllowed)
                    .orElse(false);
        }
        return canView(false, masterAdmin, type, consent, granted);
    }

    // ---- consent --------------------------------------------------------------

    @Transactional(readOnly = true)
    public ConsentView consentOf(Long userId) {
        if (userId == null) return ConsentView.OFF;
        return consents.findById(userId)
                .map(row -> new ConsentView(row.isLocationEnabled(), row.isScreenTimeEnabled()))
                .orElse(ConsentView.OFF);
    }

    @Transactional(readOnly = true)
    public Map<Long, ConsentView> consentMap(Collection<Long> userIds) {
        Map<Long, ConsentView> result = new HashMap<>();
        for (SharingConsent row : consents.findAllById(userIds)) {
            result.put(row.getUserId(), new ConsentView(row.isLocationEnabled(), row.isScreenTimeEnabled()));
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
        ConsentView after = new ConsentView(locationEnabled, screenTimeEnabled);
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
