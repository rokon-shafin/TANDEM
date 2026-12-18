package com.tandem.api;

import com.tandem.model.ClassRoutine;
import com.tandem.model.FocusSession;
import com.tandem.model.Goal;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.ClassRoutineRepository;
import com.tandem.repository.FocusSessionRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.FocusSessionService;
import com.tandem.service.MemberDataVisibilityService;
import com.tandem.service.NotificationService;
import com.tandem.service.ScheduleService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Overview (dashboard) endpoint for the Android client. */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardApiController extends ApiController {
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final ScheduleService schedule;
    private final FocusSessionRepository focus;
    private final ClassRoutineRepository classRoutines;
    private final FocusSessionService focusService;
    private final NotificationService notifications;
    private final MemberDataVisibilityService visibility;
    private final TaskApiController taskController;

    public DashboardApiController(UserAccountRepository users, TaskRepository tasks, GoalRepository goals,
                                  ScheduleService schedule, FocusSessionRepository focus,
                                  ClassRoutineRepository classRoutines, FocusSessionService focusService,
                                  NotificationService notifications, MemberDataVisibilityService visibility,
                                  TaskApiController taskController) {
        super(users);
        this.tasks = tasks;
        this.goals = goals;
        this.schedule = schedule;
        this.focus = focus;
        this.classRoutines = classRoutines;
        this.focusService = focusService;
        this.notifications = notifications;
        this.visibility = visibility;
        this.taskController = taskController;
    }

    @GetMapping
    ApiDtos.OverviewDto overview(@RequestParam(required = false) String date, HttpServletRequest request) {
        UserAccount me = actor(request);
        boolean admin = me.getRole() == UserAccount.Role.MASTER_ADMIN;
        ZoneId zone = zone(me);
        LocalDate today = parseDate(date, me);
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant nextDayStart = today.plusDays(1).atStartOfDay(zone).toInstant();

        List<TaskRecord> allTasks = tasks.findVisibleTo(me.getId(), admin);
        List<ScheduleService.DayItem> daySchedule = schedule.day(me, today);
        List<FocusSession> recentFocus = focus
                .findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(
                        me.getId(), dayStart, nextDayStart, FocusSession.Type.FOCUS);
        long focusMinutes = recentFocus.stream().mapToLong(FocusSession::getElapsedSeconds).sum() / 60;

        long completed = allTasks.stream().filter(t -> t.getStatus() == TaskRecord.Status.COMPLETED).count();
        long pending = allTasks.stream().filter(t -> t.getStatus() == TaskRecord.Status.PENDING).count();
        long inProgress = allTasks.stream().filter(t -> t.getStatus() == TaskRecord.Status.IN_PROGRESS).count();
        long overdue = allTasks.stream().filter(t -> t.isOverdue(zone)).count();

        List<TaskRecord> dueToday = allTasks.stream()
                .filter(t -> t.getDeadline() != null && t.getDeadline().equals(today)
                        && t.getStatus() != TaskRecord.Status.CANCELLED)
                .toList();
        long completedDueToday = dueToday.stream().filter(t -> t.getStatus() == TaskRecord.Status.COMPLETED).count();

        List<TaskRecord> todayDeadlines = allTasks.stream()
                .filter(t -> t.getDeadline() != null && t.getDeadline().equals(today)
                        && t.getStatus() != TaskRecord.Status.CANCELLED)
                .sorted(Comparator.comparingInt((TaskRecord t) -> t.getPriority().ordinal()).reversed()
                        .thenComparing(TaskRecord::getDeadline, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(10)
                .toList();
        List<TaskRecord> upcoming = allTasks.stream()
                .filter(t -> t.getDeadline() != null && !t.getDeadline().isBefore(today)
                        && !t.getDeadline().isAfter(today.plusDays(7))
                        && t.getStatus() != TaskRecord.Status.COMPLETED && t.getStatus() != TaskRecord.Status.CANCELLED)
                .limit(10)
                .toList();

        List<TaskRecord> priorities = allTasks.stream()
                .filter(t -> t.getStatus() != TaskRecord.Status.COMPLETED && t.getStatus() != TaskRecord.Status.CANCELLED)
                .sorted(Comparator.comparingInt((TaskRecord t) -> t.getPriority().ordinal()).reversed()
                        .thenComparing(TaskRecord::getDeadline, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(TaskRecord::getCreatedAt))
                .limit(5)
                .toList();

        List<Goal> activeGoals = goals.findVisibleTo(me.getId(), admin).stream()
                .filter(g -> g.getStatus() == Goal.Status.ACTIVE)
                .limit(4)
                .toList();

        List<ClassRoutine> todayClasses = classRoutines.findVisibleToWorkspace().stream()
                .filter(c -> visibility.mayView(c.getOwner(), me, "ROUTINE", true))
                .filter(c -> c.getWeekday() == today.getDayOfWeek())
                .sorted(Comparator.comparing(ClassRoutine::getStartTime))
                .toList();

        Instant weekStart = today.with(DayOfWeek.MONDAY).atStartOfDay(zone).toInstant();
        Instant nextWeekStart = today.with(DayOfWeek.MONDAY).plusWeeks(1).atStartOfDay(zone).toInstant();
        List<FocusSession> weekFocus = focus
                .findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(
                        me.getId(), weekStart, nextWeekStart, FocusSession.Type.FOCUS);
        List<ApiDtos.DashboardDayDto> weekMetrics = new ArrayList<>();
        for (int offset = 0; offset < 7; offset++) {
            LocalDate day = today.with(DayOfWeek.MONDAY).plusDays(offset);
            Instant start = day.atStartOfDay(zone).toInstant();
            Instant end = day.plusDays(1).atStartOfDay(zone).toInstant();
            long taskCount = allTasks.stream().filter(t -> t.getCompletedAt() != null
                    && !t.getCompletedAt().isBefore(start) && t.getCompletedAt().isBefore(end)).count();
            long dayFocusMinutes = weekFocus.stream()
                    .filter(session -> !session.getStartedAt().isBefore(start) && session.getStartedAt().isBefore(end))
                    .mapToLong(FocusSession::getElapsedSeconds).sum() / 60;
            weekMetrics.add(new ApiDtos.DashboardDayDto(day.toString(),
                    day.getDayOfWeek().name().substring(0, 3), taskCount, dayFocusMinutes));
        }

        FocusSession currentFocus = focusService.current(me.getId()).orElse(null);
        ApiDtos.FocusDto currentFocusDto = currentFocus == null ? null : new ApiDtos.FocusDto(
                currentFocus.getId(), currentFocus.getOwner() == null ? null : currentFocus.getOwner().getId(),
                currentFocus.getOwner() == null ? "" : currentFocus.getOwner().getDisplayName(),
                currentFocus.getType().name(), currentFocus.getPlannedSeconds(), currentFocus.getElapsedSeconds(),
                iso(currentFocus.getStartedAt()), iso(currentFocus.getCompletedAt()), iso(currentFocus.getPausedAt()),
                currentFocus.getPausedSeconds(),
                currentFocus.getTask() == null ? null : currentFocus.getTask().getId(),
                currentFocus.getTask() == null ? null : currentFocus.getTask().getTitle(),
                currentFocus.getNotes(), currentFocus.getInterruptionCount());

        ApiDtos.DashboardTaskSummary taskSummary = new ApiDtos.DashboardTaskSummary(
                allTasks.size(), completed, pending, inProgress, overdue, dueToday.size(), completedDueToday,
                dueToday.isEmpty() ? 0 : (int) (completedDueToday * 100 / dueToday.size()),
                todayDeadlines.stream().map(t -> taskController.dto(t, me)).toList(),
                upcoming.stream().map(t -> taskController.dto(t, me)).toList());

        List<ApiDtos.DashboardGoalDto> goalDtos = activeGoals.stream()
                .map(goal -> new ApiDtos.DashboardGoalDto(goal.getId(),
                        goal.getOwner() == null ? null : goal.getOwner().getId(),
                        goal.getOwner() == null ? "" : goal.getOwner().getDisplayName(),
                        goal.getTitle(), goal.getProgress(), isoDate(goal.getTargetDate()), goal.getStatus().name()))
                .toList();

        List<ApiDtos.RoutineDto> classDtos = todayClasses.stream()
                .map(routine -> new ApiDtos.RoutineDto(routine.getId(),
                        routine.getOwner() == null ? null : routine.getOwner().getId(),
                        routine.getOwner() == null ? "" : routine.getOwner().getDisplayName(),
                        routine.getWeekday().name(), isoTime(routine.getStartTime()), isoTime(routine.getEndTime()),
                        routine.getSubject(), routine.getRoom(), routine.getInstructor(), routine.getColor().name(),
                        false, false))
                .toList();

        return new ApiDtos.OverviewDto(today.toString(), me.getTimezone(),
                priorities.stream().map(t -> taskController.dto(t, me)).toList(),
                daySchedule.stream().map(item -> new ApiDtos.PlannerDto(
                        item.activity().getId(),
                        item.activity().getOwner() == null ? null : item.activity().getOwner().getId(),
                        item.activity().getOwner() == null ? "" : item.activity().getOwner().getDisplayName(),
                        item.activity().getTitle(), item.activity().getDescription(),
                        isoDate(item.occurrenceDate()), isoTime(item.activity().getStartTime()),
                        isoTime(item.activity().getEndTime()), item.activity().isAllDay(),
                        item.activity().getCategory(), item.activity().getPriority().name(),
                        item.status().name(), item.conflict(), item.overdue(),
                        item.activity().getTask() == null ? null : item.activity().getTask().getId(),
                        item.activity().getGoal() == null ? null : item.activity().getGoal().getId(),
                        item.activity().getRecurrence().name(), false, false, item.activity().getNotes(),
                        item.activity().getRecurrenceDays(), isoDate(item.activity().getRecurrenceUntil()),
                        item.activity().getReminderMinutes())).toList(),
                List.of(), currentFocusDto, focusMinutes, notifications.unread(me.getId()),
                taskSummary, goalDtos, classDtos, weekMetrics);
    }
}
