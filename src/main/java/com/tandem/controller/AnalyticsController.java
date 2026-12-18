package com.tandem.controller;

import com.tandem.model.*;import com.tandem.repository.*;import com.tandem.service.*;import org.springframework.format.annotation.DateTimeFormat;import org.springframework.security.core.Authentication;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.web.bind.annotation.*;import java.time.*;import java.util.*;

@Controller public class AnalyticsController {
    private final TaskRepository tasks;private final GoalRepository goals;private final UserAccountRepository users;private final FocusSessionRepository focus;private final DistractionEntryRepository distractions;private final HabitService habits;private final LearningPathService learning;
    public AnalyticsController(TaskRepository tasks,GoalRepository goals,UserAccountRepository users,FocusSessionRepository focus,DistractionEntryRepository distractions,HabitService habits,LearningPathService learning){this.tasks=tasks;this.goals=goals;this.users=users;this.focus=focus;this.distractions=distractions;this.habits=habits;this.learning=learning;}
    public record BucketMetric(LocalDate start,LocalDate end,int completed,int created){}
    @GetMapping("/analytics")
    String analyticsRequest(Authentication authentication, @RequestParam(defaultValue="last7") String range,
            @RequestParam(required=false) String from, @RequestParam(required=false) String to, Model model) {
        LocalDate parsedFrom = null;
        LocalDate parsedTo = null;
        boolean malformed = false;
        if ("custom".equals(range)) {
            try {
                if (from != null && !from.isBlank()) parsedFrom = LocalDate.parse(from);
            } catch (java.time.format.DateTimeParseException invalid) {
                malformed = true;
            }
            try {
                if (to != null && !to.isBlank()) parsedTo = LocalDate.parse(to);
            } catch (java.time.format.DateTimeParseException invalid) {
                malformed = true;
            }
        }
        String view = analytics(authentication, range, parsedFrom, parsedTo, model);
        if (malformed) {
            model.addAttribute("rangeError", "Enter valid dates for the custom range. Showing the last 7 days.");
            model.addAttribute("inputFrom", parsedFrom == null ? "" : parsedFrom);
            model.addAttribute("inputTo", parsedTo == null ? "" : parsedTo);
        }
        return view;
    }

    String analytics(Authentication authentication,@RequestParam(defaultValue="last7") String range,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,Model model){
        UserAccount viewer=users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();boolean admin=viewer.getRole()==UserAccount.Role.MASTER_ADMIN;ZoneId zone=ZoneId.of(viewer.getTimezone());LocalDate today=LocalDate.now(zone);LocalDate start,end;String rangeError=null;
        switch(range){case "today"->{start=today;end=today;}case "yesterday"->{start=today.minusDays(1);end=start;}case "last30"->{start=today.minusDays(29);end=today;}case "month"->{start=today.withDayOfMonth(1);end=today;}case "year"->{start=today.withDayOfYear(1);end=today;}case "custom"->{if(from==null||to==null||to.isBefore(from)||to.isAfter(today)||from.isBefore(to.minusDays(365))){rangeError="Choose a valid custom range of up to 366 days through today. Showing the last 7 days.";start=today.minusDays(6);end=today;}else{start=from;end=to;}}default->{range="last7";start=today.minusDays(6);end=today;}}
        List<BucketMetric> trend=new ArrayList<>();int bucketDays=end.toEpochDay()-start.toEpochDay()>30?7:1;for(LocalDate day=start;!day.isAfter(end);day=day.plusDays(bucketDays)){LocalDate bucketEnd=day.plusDays(bucketDays-1);if(bucketEnd.isAfter(end))bucketEnd=end;Instant bucketStartTime=day.atStartOfDay(zone).toInstant(),bucketEndTime=bucketEnd.plusDays(1).atStartOfDay(zone).toInstant();trend.add(new BucketMetric(day,bucketEnd,Math.toIntExact(tasks.countVisibleCompletedBetween(viewer.getId(),admin,bucketStartTime,bucketEndTime)),Math.toIntExact(tasks.countVisibleCreatedBetween(viewer.getId(),admin,bucketStartTime,bucketEndTime))));}
        long pending=tasks.countVisibleByStatus(viewer.getId(),admin,TaskRecord.Status.PENDING),inProgress=tasks.countVisibleByStatus(viewer.getId(),admin,TaskRecord.Status.IN_PROGRESS),completed=tasks.countVisibleByStatus(viewer.getId(),admin,TaskRecord.Status.COMPLETED),total=pending+inProgress+completed;
        List<TaskRecord> visible=tasks.findVisibleTo(viewer.getId(),admin);int estimated=visible.stream().mapToInt(t->t.getEstimatedMinutes()==null?0:t.getEstimatedMinutes()).sum(),actual=visible.stream().mapToInt(TaskRecord::getActualMinutes).sum();Instant timeStart=start.atStartOfDay(zone).toInstant(),timeEnd=end.plusDays(1).atStartOfDay(zone).toInstant();long focusMinutes=focus.findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(viewer.getId(),timeStart,timeEnd,FocusSession.Type.FOCUS).stream().mapToLong(FocusSession::getElapsedSeconds).sum()/60;List<DistractionEntry> interruptions=distractions.findAllByOwnerIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(viewer.getId(),timeStart,timeEnd);Map<String,Long> distractionTypes=new TreeMap<>();interruptions.forEach(d->distractionTypes.merge(d.getCategory(),1L,Long::sum));
        List<HabitService.HabitView> habitViews=habits.list(viewer);long activeGoals=goals.countVisibleByStatus(viewer.getId(),admin,Goal.Status.ACTIVE);List<Goal> visibleGoals=goals.findVisibleTo(viewer.getId(),admin);int goalProgress=visibleGoals.isEmpty()?0:(int)Math.round(visibleGoals.stream().mapToInt(Goal::getProgress).average().orElse(0));List<LearningPathService.PathView> paths=learning.list(viewer);int learningProgress=paths.isEmpty()?0:(int)Math.round(paths.stream().mapToInt(LearningPathService.PathView::progress).average().orElse(0));long overdue=visible.stream().filter(t->t.isOverdue(zone)).count();
        model.addAttribute("rangeError",rangeError);model.addAttribute("inputFrom",from==null?start:from);model.addAttribute("inputTo",to==null?end:to);model.addAttribute("bucketDays",bucketDays);model.addAttribute("trend",trend);model.addAttribute("range",range);model.addAttribute("from",start);model.addAttribute("to",end);model.addAttribute("pending",pending);model.addAttribute("inProgress",inProgress);model.addAttribute("completed",completed);model.addAttribute("total",total);model.addAttribute("completionRate",total==0?0:Math.round(100.0*completed/total));model.addAttribute("activeGoals",activeGoals);model.addAttribute("goalProgress",goalProgress);model.addAttribute("focusMinutes",focusMinutes);model.addAttribute("estimatedMinutes",estimated);model.addAttribute("actualMinutes",actual);model.addAttribute("timeDelta",actual-estimated);model.addAttribute("habitCount",habitViews.size());model.addAttribute("habitCompletions",habitViews.stream().mapToInt(HabitService.HabitView::weekCount).sum());model.addAttribute("learningProgress",learningProgress);model.addAttribute("overdue",overdue);model.addAttribute("interruptions",interruptions.size());model.addAttribute("distractionTypes",distractionTypes);model.addAttribute("windowDays",end.toEpochDay()-start.toEpochDay()+1);return "analytics";
    }
}
