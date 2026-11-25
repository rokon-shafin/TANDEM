package com.tandem.controller;

import com.tandem.model.FocusSession;
import com.tandem.model.Goal;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.ActivityRepository;
import com.tandem.repository.FocusSessionRepository;
import com.tandem.repository.ClassRoutineRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.NotificationService;
import com.tandem.service.ScheduleService;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;

@Controller
public class DashboardController {
    public record DayMetric(LocalDate date, String label, long completedTasks, long focusMinutes) {}
    private final TaskRepository tasks;
    private final ActivityRepository activities;
    private final UserAccountRepository users;
    private final GoalRepository goals;
    private final ScheduleService schedule;
    private final FocusSessionRepository focus;
    private final ClassRoutineRepository classRoutines;
    private final com.tandem.service.MemberDataVisibilityService dataVisibility;
    private final NotificationService notifications;

    public DashboardController(TaskRepository tasks, ActivityRepository activities, UserAccountRepository users,
                               GoalRepository goals, ScheduleService schedule,
                               FocusSessionRepository focus, NotificationService notifications, ClassRoutineRepository classRoutines,
                               com.tandem.service.MemberDataVisibilityService dataVisibility) {
        this.tasks = tasks;
        this.activities = activities;
        this.users = users;
        this.goals = goals;
        this.schedule = schedule;
        this.focus = focus;
        this.classRoutines = classRoutines;
        this.dataVisibility = dataVisibility;
        this.notifications = notifications;
    }

    @GetMapping
    String home(Authentication auth, Model model) {
        UserAccount me = users.findByEmailIgnoreCase(auth.getName()).orElseThrow();
        boolean admin = me.getRole() == UserAccount.Role.MASTER_ADMIN;
        ZoneId zone = ZoneId.of(me.getTimezone());
        LocalDate today = LocalDate.now(zone);
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant nextDayStart = today.plusDays(1).atStartOfDay(zone).toInstant();
        var allTasks = tasks.findVisibleTo(me.getId(), admin);
        var daySchedule = schedule.day(me, today);
        var recentFocus = focus.findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(
                me.getId(), dayStart, nextDayStart, FocusSession.Type.FOCUS);
        long focusMinutes = recentFocus.stream().mapToLong(FocusSession::getElapsedSeconds).sum() / 60;
        long completed = allTasks.stream().filter(t -> t.getStatus() == TaskRecord.Status.COMPLETED).count();
        long todayCompleted = allTasks.stream().filter(t -> t.getCompletedAt() != null
                && !t.getCompletedAt().isBefore(dayStart) && t.getCompletedAt().isBefore(nextDayStart)).count();
        var dueToday = allTasks.stream().filter(t -> t.getDeadline() != null && t.getDeadline().equals(today)
                && t.getStatus() != TaskRecord.Status.CANCELLED).toList();
        long completedDueToday = dueToday.stream().filter(t -> t.getStatus() == TaskRecord.Status.COMPLETED).count();
        Instant weekStart = today.with(DayOfWeek.MONDAY).atStartOfDay(zone).toInstant();
        Instant nextWeekStart = today.with(DayOfWeek.MONDAY).plusWeeks(1).atStartOfDay(zone).toInstant();
        var weekFocus = focus.findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(
                me.getId(), weekStart, nextWeekStart, FocusSession.Type.FOCUS);
        List<DayMetric> weekMetrics = new ArrayList<>();
        for (int offset = 0; offset < 7; offset++) {
            LocalDate day = today.with(DayOfWeek.MONDAY).plusDays(offset);
            Instant start = day.atStartOfDay(zone).toInstant();
            Instant end = day.plusDays(1).atStartOfDay(zone).toInstant();
            long taskCount = allTasks.stream().filter(t -> t.getCompletedAt() != null
                    && !t.getCompletedAt().isBefore(start) && t.getCompletedAt().isBefore(end)).count();
            long dayFocusMinutes = weekFocus.stream().filter(session -> !session.getStartedAt().isBefore(start)
                    && session.getStartedAt().isBefore(end)).mapToLong(FocusSession::getElapsedSeconds).sum() / 60;
            weekMetrics.add(new DayMetric(day, day.getDayOfWeek().name().substring(0, 3), taskCount, dayFocusMinutes));
        }
        long thisWeek = weekMetrics.stream().mapToLong(DayMetric::completedTasks).sum();
        long maxDailyTasks = Math.max(1, weekMetrics.stream().mapToLong(DayMetric::completedTasks).max().orElse(0));
        long maxDailyFocus = Math.max(1, weekMetrics.stream().mapToLong(DayMetric::focusMinutes).max().orElse(0));
        var activeGoals = goals.findVisibleTo(me.getId(), admin).stream()
                .filter(g -> g.getStatus() == Goal.Status.ACTIVE).limit(4).toList();

        model.addAttribute("me", me);
        model.addAttribute("currentUser", me);
        model.addAttribute("today", today);
        model.addAttribute("tasks", allTasks);
        model.addAttribute("todaySchedule", daySchedule);
        model.addAttribute("todayClasses", classRoutines.findVisibleToWorkspace().stream().filter(c -> dataVisibility.mayView(c.getOwner(), me, "ROUTINE", true))
                .filter(c -> c.getWeekday() == today.getDayOfWeek())
                .sorted(Comparator.comparing(com.tandem.model.ClassRoutine::getStartTime)).toList());
        model.addAttribute("todayPriorities", allTasks.stream()
                .filter(t -> t.getStatus() != TaskRecord.Status.COMPLETED && t.getStatus() != TaskRecord.Status.CANCELLED)
                .sorted(Comparator.comparingInt((TaskRecord t) -> t.getPriority().ordinal()).reversed()
                        .thenComparing(TaskRecord::getDeadline, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(TaskRecord::getCreatedAt)).limit(5).toList());
        model.addAttribute("activeGoals", activeGoals);
        model.addAttribute("focusMinutes", focusMinutes);
        model.addAttribute("unread", notifications.unread(me.getId()));
        model.addAttribute("todayCompletion", dueToday.isEmpty() ? 0 : completedDueToday * 100 / dueToday.size());
        model.addAttribute("todayTaskCount", dueToday.size());
        model.addAttribute("todayCompletedCount", todayCompleted);
        model.addAttribute("weeklyCompleted", thisWeek);
        model.addAttribute("weekMetrics", weekMetrics);
        model.addAttribute("maxDailyTasks", maxDailyTasks);
        model.addAttribute("maxDailyFocus", maxDailyFocus);
        model.addAttribute("upcoming", allTasks.stream().filter(t -> t.getDeadline() != null
                && !t.getDeadline().isBefore(today) && !t.getDeadline().isAfter(today.plusDays(7))
                && t.getStatus() != TaskRecord.Status.COMPLETED && t.getStatus() != TaskRecord.Status.CANCELLED).limit(5).toList());
        model.addAttribute("overdue", allTasks.stream().filter(t -> t.isOverdue(zone)).count());
        model.addAttribute("total", allTasks.size());
        model.addAttribute("activities", activities.findVisibleForDashboard(me.getId(), admin, PageRequest.of(0, 8)));
        model.addAttribute("pending", allTasks.stream().filter(t -> t.getStatus() == TaskRecord.Status.PENDING).count());
        model.addAttribute("progress", allTasks.stream().filter(t -> t.getStatus() == TaskRecord.Status.IN_PROGRESS).count());
        model.addAttribute("completed", completed);
        model.addAttribute("goalCount", goals.countVisibleByStatus(me.getId(), admin, Goal.Status.ACTIVE));
        return "dashboard";
    }
}
