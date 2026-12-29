package com.tandem.api;

import com.tandem.model.ClassRoutine;
import com.tandem.model.Goal;
import com.tandem.model.ScheduledActivity;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.ClassRoutineRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.ScheduledActivityRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.MemberDataVisibilityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Calendar endpoints for the Android client.
 *
 * <p>Each day is split into the signed-in member's own items and the workspace items shared with
 * them, which is how the web calendar distinguishes "mine" from "partner" columns.
 */
@RestController
@RequestMapping("/api/v1/calendar")
public class CalendarApiController extends ApiController {
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final ScheduledActivityRepository activities;
    private final ClassRoutineRepository routines;
    private final MemberDataVisibilityService visibility;

    public CalendarApiController(UserAccountRepository users, TaskRepository tasks, GoalRepository goals,
                                 ScheduledActivityRepository activities, ClassRoutineRepository routines,
                                 MemberDataVisibilityService visibility) {
        super(users);
        this.tasks = tasks;
        this.goals = goals;
        this.activities = activities;
        this.routines = routines;
        this.visibility = visibility;
    }

    @GetMapping
    ApiDtos.CalendarMonthDto month(HttpServletRequest request,
                                   @RequestParam(name = "month", required = false) String month,
                                   @RequestParam(name = "view", defaultValue = "month") String view) {
        UserAccount viewer = actor(request);
        java.time.ZoneId zone = zone(viewer);
        LocalDate today = LocalDate.now(zone);
        YearMonth yearMonth = month == null || month.isBlank()
                ? YearMonth.from(today)
                : YearMonth.parse(month.trim());
        LocalDate anchor = today;
        LocalDate start;
        LocalDate end;
        if ("week".equals(view)) {
            start = anchor.with(DayOfWeek.MONDAY);
            end = start.plusDays(6);
        } else if ("day".equals(view)) {
            start = anchor;
            end = anchor;
        } else if ("agenda".equals(view)) {
            start = yearMonth.atDay(1);
            end = yearMonth.atEndOfMonth();
        } else {
            start = yearMonth.atDay(1).with(DayOfWeek.MONDAY);
            end = yearMonth.atEndOfMonth().with(DayOfWeek.SUNDAY);
        }

        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        List<TaskRecord> taskRows = tasks.findCalendarVisibleTo(start, end, viewer.getId(), admin);
        List<Goal> goalRows = goals.findCalendarVisibleTo(start, end, viewer.getId(), admin);
        List<ScheduledActivity> activityRows = activities.findPotentialOccurrencesBetween(
                viewer.getId(), admin, start, end, ScheduledActivity.Recurrence.NONE);
        List<ClassRoutine> classRows = routines.findVisibleToWorkspace().stream()
                .filter(routine -> visibility.mayView(routine.getOwner(), viewer, "ROUTINE", true))
                .toList();

        List<ApiDtos.CalendarDayDto> days = new java.util.ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            LocalDate current = day;
            List<TaskRecord> dayTasks = taskRows.stream()
                    .filter(task -> current.equals(task.getDeadline())).toList();
            List<Goal> dayGoals = goalRows.stream()
                    .filter(goal -> current.equals(goal.getTargetDate())).toList();
            List<ScheduledActivity> dayActivities = activityRows.stream()
                    .filter(activity -> activity.occursOn(current))
                    .sorted(java.util.Comparator.comparing(ScheduledActivity::isAllDay).reversed()
                            .thenComparing(ScheduledActivity::getStartTime,
                                    java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())))
                    .toList();
            List<ClassRoutine> dayClasses = classRows.stream()
                    .filter(routine -> routine.getWeekday() == current.getDayOfWeek())
                    .sorted(java.util.Comparator.comparing(ClassRoutine::getStartTime))
                    .toList();

            days.add(new ApiDtos.CalendarDayDto(
                    isoDate(day),
                    day.equals(today),
                    summarise(dayTasks, dayGoals, dayActivities, dayClasses, viewer.getId(), true),
                    summarise(dayTasks, dayGoals, dayActivities, dayClasses, viewer.getId(), false)));
        }

        return new ApiDtos.CalendarMonthDto(
                yearMonth.toString(),
                isoDate(start),
                isoDate(end),
                isoDate(today),
                yearMonth.minusMonths(1).toString(),
                yearMonth.plusMonths(1).toString(),
                days);
    }

    /**
     * Builds one side of a day cell: the viewer's own entries when {@code mine} is true, or the
     * entries shared by other members when it is false. The two sides partition the day, so an
     * entry appears on exactly one side. (Previously the shared side passed a null owner id and
     * the filter {@code mine == owner.equals(null)} was true for every entry, duplicating the
     * viewer's own items across both sides.)
     */
    static ApiDtos.CalendarDaySummary summarise(List<TaskRecord> tasks, List<Goal> goals,
                                                         List<ScheduledActivity> activities,
                                                         List<ClassRoutine> routines, Long viewerId,
                                                         boolean mine) {
        return new ApiDtos.CalendarDaySummary(
                tasks.stream()
                        .filter(task -> mine == task.getOwner().getId().equals(viewerId))
                        .map(task -> new ApiDtos.CalendarEntryDto(
                                "TASK", task.getId(), task.getTitle(),
                                task.getOwner().getId(), task.getOwner().getDisplayName(),
                                isoTime(task.getDeadlineTime()), null, null))
                        .toList(),
                goals.stream()
                        .filter(goal -> mine == goal.getOwner().getId().equals(viewerId))
                        .map(goal -> new ApiDtos.CalendarEntryDto(
                                "GOAL", goal.getId(), goal.getTitle(),
                                goal.getOwner().getId(), goal.getOwner().getDisplayName(), null, null, goal.getProgress()))
                        .toList(),
                activities.stream()
                        .filter(activity -> mine == activity.getOwner().getId().equals(viewerId))
                        .map(activity -> new ApiDtos.CalendarEntryDto(
                                "ACTIVITY", activity.getId(), activity.getTitle(),
                                activity.getOwner().getId(), activity.getOwner().getDisplayName(),
                                activity.isAllDay() ? null : isoTime(activity.getStartTime()),
                                activity.isAllDay() ? null : isoTime(activity.getEndTime()), null))
                        .toList(),
                routines.stream()
                        .filter(routine -> mine == routine.getOwner().getId().equals(viewerId))
                        .map(routine -> new ApiDtos.CalendarEntryDto(
                                "CLASS", routine.getId(), routine.getSubject(),
                                routine.getOwner().getId(), routine.getOwner().getDisplayName(),
                                isoTime(routine.getStartTime()), isoTime(routine.getEndTime()), null))
                        .toList());
    }
}
