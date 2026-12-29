package com.tandem.api;

import com.tandem.model.FocusSession;
import com.tandem.model.Habit;
import com.tandem.model.LocationPoint;
import com.tandem.model.ScheduledActivity;
import com.tandem.model.SharingPermission;
import com.tandem.model.SharingType;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.ScheduledActivityRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.FocusSessionService;
import com.tandem.service.HabitService;
import com.tandem.service.ScheduleService;
import com.tandem.service.SharingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PathVariable;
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
import java.util.stream.Collectors;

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
 * LOCATION / SCREEN_TIME module grant (ApiFeatureAccessFilter) — new
 * members always start with those modules, so this only bites after the
 * admin explicitly revokes one — but /sharing/me, the consent switch, the
 * admin permission matrix, the member picker and the unified member-data
 * reads stay reachable for every signed-in account so sharing can always
 * be paused or stopped and a granted category is never hidden behind a
 * second switch. Sharing is opt-in only: consent defaults off, a member
 * who has not completed sharing onboarding is not visible to anyone else,
 * and turning a sensitive switch off blocks reads and uploads at once.
 *
 * <p>Unified member data: {@code GET /sharing/members} lists who the
 * signed-in account may pick and exactly which categories are viewable
 * (with the reason when none are), and
 * {@code GET /sharing/members/{subjectId}/data} returns read-only data for
 * the permitted categories only — a category the viewer may not see is
 * {@code null} and listed in {@code deniedTypes}, never silently empty.
 */
@RestController
@RequestMapping("/api/v1/sharing")
public class SharingApiController extends ApiController {
    private final SharingService sharing;
    private final TaskRepository tasks;
    private final ScheduledActivityRepository activities;
    private final ScheduleService schedule;
    private final HabitService habits;
    private final FocusSessionService focus;

    public SharingApiController(UserAccountRepository users, SharingService sharing,
                                TaskRepository tasks, ScheduledActivityRepository activities,
                                ScheduleService schedule, HabitService habits,
                                FocusSessionService focus) {
        super(users);
        this.sharing = sharing;
        this.tasks = tasks;
        this.activities = activities;
        this.schedule = schedule;
        this.habits = habits;
        this.focus = focus;
    }

    // ---- wire shapes ------------------------------------------------------------

    public record ConsentDto(boolean locationEnabled, boolean screenTimeEnabled,
                             boolean onboardingCompleted) {
    }

    public record PersonTypesDto(Long userId, String displayName, List<String> types) {
    }

    public record MeDto(Long userId, String displayName, boolean masterAdmin, ConsentDto consent,
                        boolean onboardingCompleted,
                        List<PersonTypesDto> viewers, List<PersonTypesDto> canView) {
    }

    public record ConsentRequest(Boolean locationEnabled, Boolean screenTimeEnabled) {
    }

    public record UserDto(Long id, String displayName, boolean masterAdmin,
                          boolean onboardingCompleted, boolean locationEnabled,
                          boolean screenTimeEnabled) {
    }

    public record PermissionDto(Long viewerId, Long subjectId, String type, boolean allowed,
                                boolean effectiveAllowed) {
    }

    /** One pickable member and what the signed-in account may see of them. */
    public record MemberDto(Long userId, String displayName, boolean masterAdmin, boolean self,
                            boolean onboardingCompleted, List<String> viewableTypes,
                            List<String> grantedTypes, String blockedReason) {
    }

    public record CalendarEntryDto(String type, Long id, String title, String date,
                                   String start, String end, boolean allDay, String status) {
    }

    public record FocusDataDto(ApiDtos.FocusDto current, List<ApiDtos.FocusDto> recent,
                               long totalFocusedSeconds, long todayFocusedSeconds) {
    }

    /**
     * Read-only data for one selected member. A category field is null
     * when the viewer may not see it (see {@code deniedTypes}); an empty
     * list means permitted but no data yet.
     */
    public record MemberDataDto(MemberDto subject, List<String> viewableTypes,
                                List<String> deniedTypes, String blockedReason,
                                LocationDto location, boolean hasLocationData,
                                List<ScreenTimeDayDto> screenTime,
                                List<ApiDtos.TaskDto> tasks,
                                List<ApiDtos.PlannerDto> planner,
                                List<CalendarEntryDto> calendar,
                                FocusDataDto focus,
                                List<ApiDtos.HabitDto> habits) {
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
            List<String> theySeeOfMine = viewableTypeNames(person, actor,
                    consents.getOrDefault(actor.getId(), SharingService.ConsentView.OFF),
                    grants.getOrDefault(person.getId() + ":" + actor.getId(), Set.of()));
            if (!theySeeOfMine.isEmpty()) {
                viewers.add(new PersonTypesDto(person.getId(), person.getDisplayName(), theySeeOfMine));
            }
            List<String> iSeeOfTheirs = viewableTypeNames(actor, person,
                    consents.getOrDefault(person.getId(), SharingService.ConsentView.OFF),
                    grants.getOrDefault(actor.getId() + ":" + person.getId(), Set.of()));
            if (!iSeeOfTheirs.isEmpty()) {
                canView.add(new PersonTypesDto(person.getId(), person.getDisplayName(), iSeeOfTheirs));
            }
        }

        SharingService.ConsentView mine = consents.getOrDefault(actor.getId(), SharingService.ConsentView.OFF);
        return new MeDto(actor.getId(), actor.getDisplayName(), isAdmin(actor),
                consentDto(mine), mine.onboardingCompleted(), viewers, canView);
    }

    /**
     * Saves the signed-in account's own switches. Either field may be
     * omitted to keep its current value; the first save completes sharing
     * onboarding (even with both switches off), which is what makes the
     * member's module data visible to the Master Admin and to members the
     * admin grants. Turning a switch off blocks that type immediately.
     */
    @PutMapping("/me/consent")
    ConsentDto updateConsent(@RequestBody ConsentRequest body, HttpServletRequest request) {
        UserAccount actor = actor(request);
        if (body == null || (body.locationEnabled() == null && body.screenTimeEnabled() == null)) {
            throw ApiException.badRequest("Send locationEnabled and/or screenTimeEnabled.");
        }
        SharingService.ConsentView current = sharing.consentOf(actor.getId());
        SharingService.ConsentView saved = sharing.updateConsent(actor,
                body.locationEnabled() == null ? current.locationEnabled() : body.locationEnabled(),
                body.screenTimeEnabled() == null ? current.screenTimeEnabled() : body.screenTimeEnabled());
        return consentDto(saved);
    }

    private static ConsentDto consentDto(SharingService.ConsentView consent) {
        return new ConsentDto(consent.locationEnabled(), consent.screenTimeEnabled(),
                consent.onboardingCompleted());
    }

    // ---- admin permission matrix ----------------------------------------------------

    @GetMapping("/permissions")
    PermissionsDto permissions(HttpServletRequest request) {
        requireAdmin(request);
        List<UserAccount> people = activeUsers();
        Map<Long, SharingService.ConsentView> consents = sharing.consentMap(
                people.stream().map(UserAccount::getId).toList());
        Map<String, Boolean> stored = new HashMap<>();
        for (SharingPermission permission : sharing.allPermissions()) {
            stored.put(permission.getViewerId() + ":" + permission.getSubjectId() + ":" + permission.getType(),
                    permission.isAllowed());
        }
        // Full viewer x subject x type matrix (self pairs excluded, they are
        // implicit), defaulting to not allowed. The admin appears as a subject
        // so the admin's own data can be granted to members. `allowed` is the
        // stored grant; `effectiveAllowed` is what the viewer can actually
        // see right now after consent/onboarding — admin-as-viewer rows need
        // no grant for an onboarded member, and no grant overrides a
        // subject's sensitive consent being off. Each user's consent state
        // rides along so the admin screen can say why someone is invisible
        // instead of showing a silently empty matrix.
        List<PermissionDto> matrix = new ArrayList<>();
        for (UserAccount viewer : people) {
            for (UserAccount subject : people) {
                if (viewer.getId().equals(subject.getId())) continue;
                SharingService.ConsentView consent = consents.getOrDefault(
                        subject.getId(), SharingService.ConsentView.OFF);
                for (SharingType type : SharingType.values()) {
                    boolean allowed = stored.getOrDefault(
                            viewer.getId() + ":" + subject.getId() + ":" + type, false);
                    boolean effective = SharingService.canView(false, isAdmin(viewer),
                            isAdmin(subject), type, consent, allowed);
                    matrix.add(new PermissionDto(viewer.getId(), subject.getId(), type.name(),
                            allowed, effective));
                }
            }
        }
        List<UserDto> userDtos = people.stream()
                .map(user -> {
                    SharingService.ConsentView consent = consents.getOrDefault(
                            user.getId(), SharingService.ConsentView.OFF);
                    return new UserDto(user.getId(), user.getDisplayName(), isAdmin(user),
                            consent.onboardingCompleted(), consent.locationEnabled(),
                            consent.screenTimeEnabled());
                })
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
        boolean effective = SharingService.canView(false, isAdmin(viewer), isAdmin(subject), type,
                sharing.consentOf(subject.getId()), saved.isAllowed());
        return new PermissionDto(saved.getViewerId(), saved.getSubjectId(), saved.getType().name(),
                saved.isAllowed(), effective);
    }

    // ---- member picker + unified member data -------------------------------------------

    /**
     * Everyone the signed-in account may pick from, with the categories
     * they can actually view of each person right now. The Master Admin
     * sees every category of a member who completed onboarding (sensitive
     * types only while that consent is on); a member sees only categories
     * the admin granted them, including categories of the admin's own data
     * the admin chose to share. {@code blockedReason} explains an empty
     * {@code viewableTypes}: NOT_ONBOARDED or NO_GRANT.
     */
    @GetMapping("/members")
    List<MemberDto> members(HttpServletRequest request) {
        UserAccount actor = actor(request);
        List<UserAccount> people = peopleIncluding(actor);
        Map<Long, SharingService.ConsentView> consents = sharing.consentMap(
                people.stream().map(UserAccount::getId).toList());
        Map<Long, Set<SharingType>> grantsBySubject = new HashMap<>();
        for (SharingPermission permission : sharing.permissionsInvolving(actor.getId())) {
            if (permission.isAllowed() && permission.getViewerId().equals(actor.getId())) {
                grantsBySubject.computeIfAbsent(permission.getSubjectId(), key -> new HashSet<>())
                        .add(permission.getType());
            }
        }
        List<MemberDto> result = new ArrayList<>();
        for (UserAccount subject : people) {
            result.add(memberDto(actor, subject,
                    consents.getOrDefault(subject.getId(), SharingService.ConsentView.OFF),
                    grantsBySubject.getOrDefault(subject.getId(), Set.of())));
        }
        return result;
    }

    /**
     * Read-only data for one selected member, permitted categories only.
     * {@code types} optionally limits the payload (comma-separated sharing
     * types); {@code date} selects the planner day (default today in the
     * subject's timezone) and the calendar window start; {@code days}
     * bounds the screen-time and calendar windows (default 7). A category
     * the viewer may not see is null and listed in {@code deniedTypes};
     * when nothing is viewable the response still succeeds with
     * {@code blockedReason} set, so the client can explain instead of
     * showing an empty screen.
     */
    @GetMapping("/members/{subjectId}/data")
    MemberDataDto memberData(@PathVariable Long subjectId,
                             @RequestParam(required = false) String types,
                             @RequestParam(required = false) String date,
                             @RequestParam(required = false) Integer days,
                             HttpServletRequest request) {
        UserAccount actor = actor(request);
        UserAccount subject = resolveSubject(actor, subjectId);
        boolean self = subject.getId().equals(actor.getId());
        SharingService.ConsentView consent = sharing.consentOf(subject.getId());
        Set<SharingType> granted = self ? Set.of() : sharing.grantedTypes(actor.getId(), subject.getId());
        List<SharingType> viewable = SharingService.viewableTypes(
                self, isAdmin(actor), isAdmin(subject), consent, granted);
        Set<SharingType> requested = parseTypes(types);
        Set<SharingType> include = viewable.stream()
                .filter(requested::contains).collect(Collectors.toSet());
        List<String> viewableNames = viewable.stream().map(SharingType::name).toList();
        List<String> deniedNames = requested.stream()
                .filter(type -> !viewable.contains(type)).map(SharingType::name).sorted().toList();
        int windowDays = days == null ? 7 : Math.max(1, Math.min(days, 31));
        LocalDate targetDate = parseDate(date, subject);

        LocationDto location = null;
        boolean hasLocationData = false;
        if (include.contains(SharingType.LOCATION)) {
            var latest = sharing.latestPoint(subject.getId());
            hasLocationData = latest.isPresent();
            location = latest.map(point -> locationDto(subject, point)).orElse(null);
        }
        List<ScreenTimeDayDto> screenTime = null;
        if (include.contains(SharingType.SCREEN_TIME)) {
            LocalDate from = LocalDate.now(zone(subject)).minusDays(windowDays - 1L);
            screenTime = sharing.screenTime(subject.getId(), from).stream()
                    .map(SharingApiController::screenTimeDto).toList();
        }
        List<ApiDtos.TaskDto> taskDtos = null;
        if (include.contains(SharingType.TASKS)) {
            taskDtos = subjectTasks(subject).stream().map(task -> taskDto(task, subject)).toList();
        }
        List<ApiDtos.PlannerDto> plannerDtos = null;
        if (include.contains(SharingType.PLANNER)) {
            plannerDtos = schedule.dayForOwner(subject, targetDate).stream()
                    .map(item -> plannerDto(item, subject)).toList();
        }
        List<CalendarEntryDto> calendar = null;
        if (include.contains(SharingType.CALENDAR)) {
            calendar = calendarEntries(subject, targetDate, windowDays);
        }
        FocusDataDto focusData = null;
        if (include.contains(SharingType.FOCUS)) {
            focusData = focusData(subject);
        }
        List<ApiDtos.HabitDto> habitDtos = null;
        if (include.contains(SharingType.HABITS)) {
            LocalDate today = LocalDate.now(zone(subject));
            habitDtos = habits.list(subject).stream()
                    .filter(view -> view.habit().getOwner() != null
                            && view.habit().getOwner().getId().equals(subject.getId()))
                    .map(view -> habitDto(view, subject, today)).toList();
        }
        return new MemberDataDto(
                memberDto(actor, subject, consent, granted),
                viewableNames, deniedNames,
                blockedReason(actor, subject, consent, viewableNames),
                location, hasLocationData, screenTime, taskDtos, plannerDtos,
                calendar, focusData, habitDtos);
    }

    private MemberDto memberDto(UserAccount viewer, UserAccount subject,
                                SharingService.ConsentView consent, Set<SharingType> granted) {
        boolean self = viewer.getId().equals(subject.getId());
        List<String> viewable = self
                ? java.util.Arrays.stream(SharingType.values()).map(SharingType::name).toList()
                : viewableTypeNames(viewer, subject, consent, granted);
        return new MemberDto(subject.getId(), subject.getDisplayName(), isAdmin(subject), self,
                consent.onboardingCompleted(), viewable,
                granted.stream().map(SharingType::name).sorted().toList(),
                blockedReason(viewer, subject, consent, viewable));
    }

    private static Set<SharingType> parseTypes(String types) {
        if (types == null || types.isBlank()) {
            return java.util.EnumSet.allOf(SharingType.class);
        }
        Set<SharingType> result = java.util.EnumSet.noneOf(SharingType.class);
        for (String value : types.split(",")) {
            SharingType type = parseEnum(SharingType.class, value, null, "sharing type");
            if (type == null) throw ApiException.badRequest("Send sharing types such as TASKS,PLANNER.");
            result.add(type);
        }
        return result;
    }

    private List<TaskRecord> subjectTasks(UserAccount subject) {
        return tasks.findAllByOwnerIdAndDeletedAtIsNullOrderByDeadlineAsc(subject.getId()).stream()
                .filter(task -> task.getStatus() != TaskRecord.Status.CANCELLED)
                .limit(100)
                .toList();
    }

    private List<CalendarEntryDto> calendarEntries(UserAccount subject, LocalDate from, int windowDays) {
        LocalDate to = from.plusDays(windowDays - 1L);
        List<CalendarEntryDto> entries = new ArrayList<>();
        for (TaskRecord task : subjectTasks(subject)) {
            if (task.getDeadline() != null
                    && !task.getDeadline().isBefore(from) && !task.getDeadline().isAfter(to)) {
                entries.add(new CalendarEntryDto("TASK", task.getId(), task.getTitle(),
                        isoDate(task.getDeadline()),
                        task.getDeadlineTime() == null ? null : isoTime(task.getDeadlineTime()),
                        null, task.getDeadlineTime() == null, task.getStatus().name()));
            }
        }
        List<ScheduledActivity> owned = activities.findAllForOwner(subject.getId());
        for (LocalDate cursor = from; !cursor.isAfter(to); cursor = cursor.plusDays(1)) {
            for (ScheduledActivity activity : owned) {
                if (activity.occursOn(cursor)) {
                    entries.add(new CalendarEntryDto("PLANNER", activity.getId(), activity.getTitle(),
                            isoDate(cursor), isoTime(activity.getStartTime()),
                            isoTime(activity.getEndTime()), activity.isAllDay(), null));
                }
            }
        }
        entries.sort(Comparator.comparing(CalendarEntryDto::date)
                .thenComparing(CalendarEntryDto::start,
                        Comparator.nullsFirst(Comparator.naturalOrder())));
        return entries.size() > 500 ? entries.subList(0, 500) : entries;
    }

    private FocusDataDto focusData(UserAccount subject) {
        java.time.ZoneId zone = zone(subject);
        LocalDate today = LocalDate.now(zone);
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant();
        List<FocusSession> recent = focus.recent(subject.getId());
        long todaySeconds = recent.stream()
                .filter(session -> session.getCompletedAt() != null
                        && !session.getCompletedAt().isBefore(dayStart)
                        && session.getCompletedAt().isBefore(dayEnd))
                .mapToLong(FocusSession::getElapsedSeconds).sum();
        return new FocusDataDto(
                focus.current(subject.getId()).map(session -> focusDto(session, subject)).orElse(null),
                recent.stream().map(session -> focusDto(session, subject)).toList(),
                focus.totalFocusedSeconds(subject.getId()), todaySeconds);
    }

    private static ApiDtos.TaskDto taskDto(TaskRecord task, UserAccount subject) {
        return new ApiDtos.TaskDto(task.getId(), subject.getId(), subject.getDisplayName(),
                task.getTitle(), task.getDescription(), task.getCategory(),
                task.getPriority().name(), task.getStatus().name(),
                TaskApiController.deadlineText(task),
                task.getEstimatedMinutes(), task.getActualMinutes(),
                iso(task.getCreatedAt()), iso(task.getUpdatedAt()), false, false);
    }

    private static ApiDtos.PlannerDto plannerDto(ScheduleService.DayItem item, UserAccount subject) {
        ScheduledActivity activity = item.activity();
        return new ApiDtos.PlannerDto(activity.getId(), subject.getId(), subject.getDisplayName(),
                activity.getTitle(), activity.getDescription(), isoDate(item.occurrenceDate()),
                isoTime(activity.getStartTime()), isoTime(activity.getEndTime()), activity.isAllDay(),
                activity.getCategory(), activity.getPriority().name(), item.status().name(),
                item.conflict(), item.overdue(),
                activity.getTask() == null ? null : activity.getTask().getId(),
                activity.getGoal() == null ? null : activity.getGoal().getId(),
                activity.getRecurrence().name(), false, false, activity.getNotes(),
                activity.getRecurrenceDays(), isoDate(activity.getRecurrenceUntil()),
                activity.getReminderMinutes());
    }

    private static ApiDtos.HabitDto habitDto(HabitService.HabitView view, UserAccount subject,
                                             LocalDate today) {
        Habit habit = view.habit();
        Set<String> completedDays = new java.util.LinkedHashSet<>();
        for (LocalDate day : view.completedDays()) completedDays.add(day.toString());
        List<String> selectedDays = new ArrayList<>();
        if (habit.getSelectedDays() != null) {
            for (String day : habit.getSelectedDays().split(",")) {
                if (!day.isBlank()) selectedDays.add(day.trim());
            }
        }
        return new ApiDtos.HabitDto(habit.getId(), subject.getId(), subject.getDisplayName(),
                habit.getName(), habit.getDescription(), habit.getCategory(),
                habit.getFrequency().name(), habit.getWeeklyTarget(), isoDate(habit.getStartDate()),
                isoTime(habit.getReminderTime()), selectedDays, today.toString(),
                habit.isPaused(), habit.isArchived(), completedDays,
                view.currentStreak(), view.longestStreak(), view.weekCount(),
                view.completionPercent(), false, false);
    }

    private static ApiDtos.FocusDto focusDto(FocusSession session, UserAccount subject) {
        return new ApiDtos.FocusDto(session.getId(), subject.getId(), subject.getDisplayName(),
                session.getType().name(), session.getPlannedSeconds(), session.getElapsedSeconds(),
                iso(session.getStartedAt()), iso(session.getCompletedAt()), iso(session.getPausedAt()),
                session.getPausedSeconds(),
                session.getTask() == null ? null : session.getTask().getId(),
                session.getTask() == null ? null : session.getTask().getTitle(),
                session.getNotes(), session.getInterruptionCount());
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
            boolean visible = SharingService.canView(sameUser, isAdmin(actor), isAdmin(subject),
                    SharingType.LOCATION,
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
        LocalDate from = LocalDate.now(zone(subject)).minusDays(windowDays - 1L);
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

    private static List<String> viewableTypeNames(UserAccount viewer, UserAccount subject,
                                                  SharingService.ConsentView subjectConsent,
                                                  Set<SharingType> grantedTypes) {
        return SharingService.viewableTypes(false, isAdmin(viewer), isAdmin(subject),
                        subjectConsent, grantedTypes)
                .stream().map(SharingType::name).toList();
    }

    /**
     * Why a viewer can see nothing of a subject, or null when they can see
     * at least one category (or it is themselves). Lets the client explain
     * invisibility instead of rendering an empty screen.
     */
    private static String blockedReason(UserAccount viewer, UserAccount subject,
                                        SharingService.ConsentView subjectConsent,
                                        List<String> viewableTypes) {
        if (viewer.getId().equals(subject.getId()) || !viewableTypes.isEmpty()) return null;
        if (!isAdmin(subject) && !subjectConsent.onboardingCompleted()) {
            return "NOT_ONBOARDED";
        }
        return "NO_GRANT";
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
                    + type.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ') + ".");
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
