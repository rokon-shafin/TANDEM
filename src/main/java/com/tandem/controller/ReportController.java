package com.tandem.controller;

import com.tandem.model.*;
import com.tandem.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Controller
public class ReportController {
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final ActivityRepository activities;
    private final ChallengeRepository challenges;
    private final UserAccountRepository users;

    public ReportController(TaskRepository tasks, GoalRepository goals, ActivityRepository activities,
            ChallengeRepository challenges, UserAccountRepository users) {
        this.tasks = tasks; this.goals = goals; this.activities = activities;
        this.challenges = challenges; this.users = users;
    }

    @GetMapping("/reports")
    String page(Model model, Authentication auth) {
        UserAccount viewer = actor(auth);
        boolean admin = isAdmin(viewer);
        long activeAndCompleted = tasks.countVisibleByStatus(viewer.getId(), admin, TaskRecord.Status.PENDING)
                + tasks.countVisibleByStatus(viewer.getId(), admin, TaskRecord.Status.IN_PROGRESS)
                + tasks.countVisibleByStatus(viewer.getId(), admin, TaskRecord.Status.COMPLETED);
        long cancelled = tasks.countVisibleByStatus(viewer.getId(), admin, TaskRecord.Status.CANCELLED);
        model.addAttribute("tasks", activeAndCompleted);
        model.addAttribute("cancelledTasks", cancelled);
        model.addAttribute("exportedTasks", activeAndCompleted + cancelled);
        model.addAttribute("reportTimezone", viewer.getTimezone());
        model.addAttribute("goals", goals.findVisibleTo(viewer.getId(), admin).size());
        return "reports";
    }

    @GetMapping("/reports/tasks.csv") @ResponseBody
    ResponseEntity<byte[]> tasksCsv(@RequestParam(required=false) LocalDate start,
            @RequestParam(required=false) LocalDate end, Authentication auth) {
        validateRange(start, end);
        UserAccount viewer = actor(auth);
        StringBuilder csv = new StringBuilder("id,title,description,owner,category,priority,status,deadline,hidden_from_members,created_at,completed_at\r\n");
        ZoneId zone = ZoneId.of(viewer.getTimezone());
        for (TaskRecord task : tasks.findVisibleTo(viewer.getId(), isAdmin(viewer))) {
            if (!inside(task.getCreatedAt().atZone(zone).toLocalDate(), start, end)) continue;
            row(csv, task.getId(), task.getTitle(), task.getDescription(), task.getOwner().getDisplayName(),
                    task.getCategory(), task.getPriority(), task.getStatus(), task.getDeadline(),
                    task.isHiddenFromMembers(), task.getCreatedAt(), task.getCompletedAt());
        }
        return csv("tandem-tasks.csv", csv);
    }

    @GetMapping("/reports/goals.csv") @ResponseBody
    ResponseEntity<byte[]> goalsCsv(@RequestParam(required=false) LocalDate start,
            @RequestParam(required=false) LocalDate end, Authentication auth) {
        validateRange(start, end);
        UserAccount viewer = actor(auth);
        StringBuilder csv = new StringBuilder("id,title,description,owner,scope,type,target_date,category,progress,status,hidden_from_members,created_at\r\n");
        ZoneId zone = ZoneId.of(viewer.getTimezone());
        for (Goal goal : goals.findVisibleTo(viewer.getId(), isAdmin(viewer))) {
            if (!inside(goal.getCreatedAt().atZone(zone).toLocalDate(), start, end)) continue;
            row(csv, goal.getId(), goal.getTitle(), goal.getDescription(), goal.getOwner().getDisplayName(),
                    goal.isShared() ? "Shared" : "Personal", goal.getGoalType(), goal.getTargetDate(),
                    goal.getCategory(), goal.getProgress(), goal.getStatus(), goal.isHiddenFromMembers(), goal.getCreatedAt());
        }
        return csv("tandem-goals.csv", csv);
    }

    @GetMapping("/reports/activity.csv") @ResponseBody
    ResponseEntity<byte[]> activityCsv(@RequestParam(required=false) LocalDate start,
            @RequestParam(required=false) LocalDate end, Authentication auth) {
        validateRange(start, end);
        UserAccount viewer = actor(auth);
        boolean admin = isAdmin(viewer);
        Set<Long> visibleTasks = tasks.findVisibleTo(viewer.getId(), admin).stream().map(TaskRecord::getId).collect(Collectors.toSet());
        Set<Long> visibleGoals = goals.findVisibleTo(viewer.getId(), admin).stream().map(Goal::getId).collect(Collectors.toSet());
        Set<Long> visibleChallenges = challenges.findVisibleTo(viewer.getId(), admin).stream().map(Challenge::getId).collect(Collectors.toSet());
        StringBuilder csv = new StringBuilder("id,actor,action,record_type,record_id,created_at\r\n");
        ZoneId zone = ZoneId.of(viewer.getTimezone());
        int page = 0;
        List<Activity> batch;
        do {
            batch = activities.findAllByOrderByCreatedAtDescIdAsc(PageRequest.of(page++, 500));
            for (Activity activity : batch) {
                if (!admin && !activityVisible(activity, visibleTasks, visibleGoals, visibleChallenges)) continue;
                if (!inside(activity.getCreatedAt().atZone(zone).toLocalDate(), start, end)) continue;
                row(csv, activity.getId(), activity.getActor().getDisplayName(), activity.getAction(),
                        activity.getRecordType(), activity.getRecordId(), activity.getCreatedAt());
            }
        } while (batch.size() == 500);
        return csv("tandem-activity.csv", csv);
    }

    boolean activityVisible(Activity event, Set<Long> taskIds, Set<Long> goalIds, Set<Long> challengeIds) {
        if (event.getRecordId() == null || event.getRecordType() == null) return false;
        return switch (event.getRecordType()) {
            case "TASK" -> taskIds.contains(event.getRecordId());
            case "GOAL" -> goalIds.contains(event.getRecordId());
            case "CHALLENGE" -> challengeIds.contains(event.getRecordId());
            default -> false;
        };
    }
    private UserAccount actor(Authentication auth) { return users.findByEmailIgnoreCase(auth.getName()).orElseThrow(); }
    private boolean isAdmin(UserAccount user) { return user.getRole() == UserAccount.Role.MASTER_ADMIN; }
    private boolean inside(LocalDate day, LocalDate start, LocalDate end) { return (start == null || !day.isBefore(start)) && (end == null || !day.isAfter(end)); }
    private void validateRange(LocalDate start, LocalDate end) { if (start != null && end != null && end.isBefore(start)) throw new IllegalArgumentException("End date must not be before start date."); }
    private void row(StringBuilder csv, Object... values) { for (int i=0;i<values.length;i++) { if(i>0)csv.append(','); csv.append(csvCell(values[i])); } csv.append("\r\n"); }
    private String csvCell(Object value) { if(value==null)return ""; String text=String.valueOf(value); if(!text.isEmpty()&&"=+-@\t\r".indexOf(text.charAt(0))>=0)text="'"+text; return "\""+text.replace("\"","\"\"")+"\""; }
    private ResponseEntity<byte[]> csv(String filename,StringBuilder data) { HttpHeaders headers=new HttpHeaders(); headers.setContentType(MediaType.parseMediaType("text/csv; charset=UTF-8")); headers.setContentDisposition(ContentDisposition.attachment().filename(filename,StandardCharsets.UTF_8).build()); headers.set("X-Content-Type-Options","nosniff"); return new ResponseEntity<>(data.toString().getBytes(StandardCharsets.UTF_8),headers,HttpStatus.OK); }
}
