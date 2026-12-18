package com.tandem.api;

import com.tandem.model.DistractionEntry;
import com.tandem.model.FocusSession;
import com.tandem.model.Goal;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.DistractionEntryRepository;
import com.tandem.repository.FocusSessionRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.HabitService;
import com.tandem.service.LearningPathService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Insights (analytics) endpoint for the Android client. */
@RestController
@RequestMapping("/api/v1/insights")
public class InsightApiController extends ApiController {
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final FocusSessionRepository focus;
    private final DistractionEntryRepository distractions;
    private final HabitService habits;
    private final LearningPathService learning;

    public InsightApiController(UserAccountRepository users, TaskRepository tasks, GoalRepository goals,
                                FocusSessionRepository focus, DistractionEntryRepository distractions,
                                HabitService habits, LearningPathService learning) {
        super(users);
        this.tasks = tasks;
        this.goals = goals;
        this.focus = focus;
        this.distractions = distractions;
        this.habits = habits;
        this.learning = learning;
    }

    @GetMapping
    ApiDtos.InsightDto insights(@RequestParam(defaultValue = "last7") String range,
                                @RequestParam(required = false) String from,
                                @RequestParam(required = false) String to,
                                HttpServletRequest request) {
        UserAccount viewer = actor(request);
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        ZoneId zone = zone(viewer);
        LocalDate today = LocalDate.now(zone);

        LocalDate start;
        LocalDate end;
        switch (range == null ? "last7" : range) {
            case "today" -> { start = today; end = today; }
            case "yesterday" -> { start = today.minusDays(1); end = start; }
            case "last30" -> { start = today.minusDays(29); end = today; }
            case "month" -> { start = today.withDayOfMonth(1); end = today; }
            case "year" -> { start = today.withDayOfYear(1); end = today; }
            case "custom" -> {
                LocalDate customStart = parseDate(from, viewer);
                LocalDate customEnd = parseDate(to, viewer);
                if (customEnd.isBefore(customStart) || customEnd.isAfter(today)
                        || customStart.isBefore(customEnd.minusDays(365))) {
                    throw ApiException.badRequest("Choose a custom range of up to 366 days through today.");
                }
                start = customStart;
                end = customEnd;
            }
            default -> { start = today.minusDays(6); end = today; }
        }

        int bucketDays = end.toEpochDay() - start.toEpochDay() > 30 ? 7 : 1;
        List<ApiDtos.InsightTaskBucketDto> taskTrend = new ArrayList<>();
        List<ApiDtos.InsightFocusBucketDto> focusTrend = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(bucketDays)) {
            LocalDate bucketEnd = day.plusDays(bucketDays - 1);
            if (bucketEnd.isAfter(end)) bucketEnd = end;
            Instant bucketStart = day.atStartOfDay(zone).toInstant();
            Instant bucketEndInstant = bucketEnd.plusDays(1).atStartOfDay(zone).toInstant();
            long created = tasks.countVisibleCreatedBetween(viewer.getId(), admin, bucketStart, bucketEndInstant);
            long completed = tasks.countVisibleCompletedBetween(viewer.getId(), admin, bucketStart, bucketEndInstant);
            taskTrend.add(new ApiDtos.InsightTaskBucketDto(day.toString(), bucketEnd.toString(), created, completed));

            long bucketFocusSeconds = focus.findAllByOwnerIdAndCompletedAtIsNotNull(viewer.getId()).stream()
                    .filter(session -> session.getType() == FocusSession.Type.FOCUS)
                    .filter(session -> !session.getStartedAt().isBefore(bucketStart)
                            && session.getStartedAt().isBefore(bucketEndInstant))
                    .mapToLong(FocusSession::getElapsedSeconds).sum();
            long bucketFocusSessions = focus.findAllByOwnerIdAndCompletedAtIsNotNull(viewer.getId()).stream()
                    .filter(session -> session.getType() == FocusSession.Type.FOCUS)
                    .filter(session -> !session.getStartedAt().isBefore(bucketStart)
                            && session.getStartedAt().isBefore(bucketEndInstant))
                    .count();
            focusTrend.add(new ApiDtos.InsightFocusBucketDto(day.toString(), bucketEnd.toString(),
                    bucketFocusSeconds / 60, bucketFocusSessions));
        }

        long pending = tasks.countVisibleByStatus(viewer.getId(), admin, TaskRecord.Status.PENDING);
        long inProgress = tasks.countVisibleByStatus(viewer.getId(), admin, TaskRecord.Status.IN_PROGRESS);
        long completed = tasks.countVisibleByStatus(viewer.getId(), admin, TaskRecord.Status.COMPLETED);
        long total = pending + inProgress + completed;

        List<TaskRecord> visible = tasks.findVisibleTo(viewer.getId(), admin);
        int estimated = visible.stream().mapToInt(t -> t.getEstimatedMinutes() == null ? 0 : t.getEstimatedMinutes()).sum();
        int actual = visible.stream().mapToInt(TaskRecord::getActualMinutes).sum();
        long overdue = visible.stream().filter(t -> t.isOverdue(zone)).count();

        Instant timeStart = start.atStartOfDay(zone).toInstant();
        Instant timeEnd = end.plusDays(1).atStartOfDay(zone).toInstant();
        List<FocusSession> completedFocus = focus.findAllByOwnerIdAndCompletedAtIsNotNull(viewer.getId()).stream()
                .filter(session -> session.getType() == FocusSession.Type.FOCUS)
                .filter(session -> !session.getStartedAt().isBefore(timeStart) && session.getStartedAt().isBefore(timeEnd))
                .toList();
        long focusMinutes = completedFocus.stream().mapToLong(FocusSession::getElapsedSeconds).sum() / 60;
        long focusSessions = completedFocus.size();

        List<DistractionEntry> interruptions = distractions
                .findAllByOwnerIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(viewer.getId(), timeStart, timeEnd);
        Map<String, Long> distractionTypes = new TreeMap<>();
        interruptions.forEach(entry -> distractionTypes.merge(entry.getCategory(), 1L, Long::sum));

        List<HabitService.HabitView> habitViews = habits.list(viewer);
        long activeGoals = goals.countVisibleByStatus(viewer.getId(), admin, Goal.Status.ACTIVE);
        List<Goal> visibleGoals = goals.findVisibleTo(viewer.getId(), admin);
        int goalProgress = visibleGoals.isEmpty() ? 0
                : (int) Math.round(visibleGoals.stream().mapToInt(Goal::getProgress).average().orElse(0));

        List<ApiDtos.InsightHabitPointDto> habitTrend = habitViews.stream()
                .map(view -> new ApiDtos.InsightHabitPointDto(
                        LocalDate.now(zone).toString(), (long) view.weekCount()))
                .toList();

        List<LearningPathService.PathView> paths = learning.list(viewer);
        int learningProgress = paths.isEmpty() ? 0
                : (int) Math.round(paths.stream().mapToInt(LearningPathService.PathView::progress).average().orElse(0));

        long createdTasks = taskTrend.stream().mapToLong(ApiDtos.InsightTaskBucketDto::created).sum();
        int habitCompletions = habitViews.stream().mapToInt(HabitService.HabitView::weekCount).sum();
        int habitTarget = habitViews.stream().mapToInt(view -> view.habit().getWeeklyTarget()).sum();
        Integer habitConsistency = habitTarget == 0 ? 0
                : (int) Math.min(100, Math.round(100.0 * habitCompletions / habitTarget));

        return new ApiDtos.InsightDto(start.toString(), end.toString(), viewer.getTimezone(),
                total, pending, inProgress, completed,
                total == 0 ? 0 : (int) Math.round(100.0 * completed / total),
                createdTasks, completed, overdue, estimated, actual, activeGoals, goalProgress,
                focusMinutes, focusSessions, taskTrend, focusTrend,
                (long) habitViews.size(),
                (long) habitCompletions,
                habitConsistency,
                habitTrend, learningProgress, (long) interruptions.size(), distractionTypes);
    }
}
