package com.tandem.controller;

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
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Controller
public class CalendarController {
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final UserAccountRepository users;
    private final ScheduledActivityRepository scheduledActivities;
    private final ClassRoutineRepository classRoutines;
    private final com.tandem.service.MemberDataVisibilityService visibility;

    public CalendarController(TaskRepository tasks, GoalRepository goals, UserAccountRepository users,
                              ScheduledActivityRepository scheduledActivities, ClassRoutineRepository classRoutines,
                              com.tandem.service.MemberDataVisibilityService visibility) {
        this.tasks = tasks;
        this.goals = goals;
        this.users = users;
        this.scheduledActivities = scheduledActivities;
        this.classRoutines = classRoutines;
        this.visibility = visibility;
    }

    public record PersonSchedule(List<TaskRecord> tasks, List<Goal> goals,
                                 List<ScheduledActivity> activities, List<ClassRoutine> classes) {}
    public record DayCell(LocalDate date, PersonSchedule mine, PersonSchedule partner) {}

    @GetMapping("/calendar")
    String calendar(@RequestParam(required = false) String month,
                    @RequestParam(required = false) String date,
                    @RequestParam(defaultValue = "month") String view,
                    @RequestParam(defaultValue = "all") String filter,
                    Authentication auth, Model model) {
        UserAccount current = users.findByEmailIgnoreCase(auth.getName()).orElseThrow();
        ZoneId zone = ZoneId.of(current.getTimezone());
        CalendarSelection selection = CalendarSelection.resolve(month, date, view, filter, LocalDate.now(zone));
        LocalDate anchor = selection.anchor();
        YearMonth ym = selection.month();
        view = selection.view();
        filter = selection.filter();
        LocalDate first = ym.atDay(1), last = ym.atEndOfMonth();
        LocalDate start, end;
        if ("week".equals(view)) {
            start = anchor.with(DayOfWeek.MONDAY);
            end = start.plusDays(6);
        } else if ("day".equals(view)) {
            start = anchor;
            end = anchor;
        } else if ("agenda".equals(view)) {
            start = first;
            end = last;
        } else {
            start = first.with(DayOfWeek.MONDAY);
            end = last.with(DayOfWeek.SUNDAY);
        }

        boolean admin = current.getRole() == UserAccount.Role.MASTER_ADMIN;
        List<TaskRecord> taskRows = tasks.findCalendarVisibleTo(start, end, current.getId(), admin);
        List<Goal> goalRows = goals.findCalendarVisibleTo(start, end, current.getId(), admin);
        List<ScheduledActivity> activityRows = scheduledActivities.findPotentialOccurrencesBetween(
                current.getId(), admin, start, end, ScheduledActivity.Recurrence.NONE);
        List<ClassRoutine> classRows = classRoutines.findVisibleToWorkspace().stream()
                .filter(c -> visibility.mayView(c.getOwner(), current, "ROUTINE", true)).toList();
        if ("mine".equals(filter)) {
            taskRows = taskRows.stream().filter(t -> t.getOwner().getId().equals(current.getId())).toList();
            goalRows = goalRows.stream().filter(g -> g.getOwner().getId().equals(current.getId())).toList();
            activityRows = activityRows.stream().filter(a -> a.getOwner().getId().equals(current.getId())).toList();
            classRows = classRows.stream().filter(c -> c.getOwner().getId().equals(current.getId())).toList();
        }

        List<DayCell> days = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            LocalDate currentDay = day;
            List<TaskRecord> dayTasks=taskRows.stream().filter(t -> currentDay.equals(t.getDeadline())).toList();
            List<Goal> dayGoals=goalRows.stream().filter(g -> currentDay.equals(g.getTargetDate())).toList();
            List<ScheduledActivity> dayActivities=activityRows.stream().filter(a -> a.occursOn(currentDay))
                            .sorted(java.util.Comparator.comparing(ScheduledActivity::isAllDay).reversed()
                                    .thenComparing(ScheduledActivity::getStartTime,
                                            java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))).toList();
            List<ClassRoutine> dayClasses=classRows.stream().filter(c -> c.getWeekday() == currentDay.getDayOfWeek())
                            .sorted(java.util.Comparator.comparing(ClassRoutine::getStartTime)).toList();
            days.add(new DayCell(day,
                    new PersonSchedule(dayTasks.stream().filter(t->t.getOwner().getId().equals(current.getId())).toList(),
                            dayGoals.stream().filter(g->g.getOwner().getId().equals(current.getId())).toList(),
                            dayActivities.stream().filter(a->a.getOwner().getId().equals(current.getId())).toList(),
                            dayClasses.stream().filter(c->c.getOwner().getId().equals(current.getId())).toList()),
                    new PersonSchedule(dayTasks.stream().filter(t->!t.getOwner().getId().equals(current.getId())).toList(),
                            dayGoals.stream().filter(g->!g.getOwner().getId().equals(current.getId())).toList(),
                            dayActivities.stream().filter(a->!a.getOwner().getId().equals(current.getId())).toList(),
                            dayClasses.stream().filter(c->!c.getOwner().getId().equals(current.getId())).toList())));
        }

        model.addAttribute("selectionNotice", selection.notice());
        model.addAttribute("days", days);
        model.addAttribute("currentUser", current);
        model.addAttribute("weekdays", List.of("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"));
        model.addAttribute("view", view);
        model.addAttribute("filter", filter);
        model.addAttribute("month", ym);
        model.addAttribute("previousMonth", ym.minusMonths(1));
        model.addAttribute("nextMonth", ym.plusMonths(1));
        model.addAttribute("previousDate", anchor.minusDays("day".equals(view) ? 1 : 7));
        model.addAttribute("nextDate", anchor.plusDays("day".equals(view) ? 1 : 7));
        model.addAttribute("selected", anchor);
        model.addAttribute("today", LocalDate.now(zone));
        return "calendar";
    }
}
