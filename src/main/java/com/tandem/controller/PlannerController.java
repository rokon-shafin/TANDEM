package com.tandem.controller;

import com.tandem.model.*;
import com.tandem.repository.*;
import com.tandem.service.ScheduleService;
import com.tandem.study.persistence.StudyNotebookService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;

@Controller @RequestMapping("/planner")
public class PlannerController {
    private final ScheduleService service;private final UserAccountRepository users;private final TaskRepository tasks;private final GoalRepository goals;
    private final StudyNotebookService study;
    private final ClassRoutineRepository classRoutines; private final com.tandem.service.MemberDataVisibilityService visibility;
    public PlannerController(ScheduleService service,UserAccountRepository users,TaskRepository tasks,GoalRepository goals,ClassRoutineRepository classRoutines,com.tandem.service.MemberDataVisibilityService visibility,StudyNotebookService study){this.study=study;this.service=service;this.users=users;this.tasks=tasks;this.goals=goals;this.classRoutines=classRoutines;this.visibility=visibility;}
    @GetMapping String page(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,@RequestParam(defaultValue="timeline") String view,Authentication auth,Model model){UserAccount user=actor(auth);ZoneId zone=ZoneId.of(user.getTimezone());LocalDate selected=date==null?LocalDate.now(zone):date;populate(model,user,selected,new ActivityForm(selected),view);return "planner";}
    @PostMapping
    String create(@Valid @ModelAttribute("form") ActivityForm form, BindingResult errors, Authentication auth, Model model) {
        UserAccount user = actor(auth);
        if (!errors.hasErrors()) {
            try {
                service.create(user, form.getTitle(), form.getDescription(), form.getActivityDate(),
                        form.getStartTime(), form.getEndTime(), form.isAllDay(), form.getCategory(), form.getPriority(),
                        form.getNotes(), form.getTaskId(), form.getGoalId(), form.getRecurrence(),
                        form.dayNames(), form.getRecurrenceUntil(), form.getReminderMinutes());
                return "redirect:/planner?date=" + form.getActivityDate() + "&created";
            } catch (IllegalArgumentException invalid) {
                errors.reject("planner.invalid", invalid.getMessage());
            }
        }
        LocalDate selected = form.getActivityDate() == null
                ? LocalDate.now(ZoneId.of(user.getTimezone())) : form.getActivityDate();
        populate(model, user, selected, form, "timeline");
        return "planner";
    }

    @PostMapping("/{id}/edit")
    String edit(@PathVariable Long id, @Valid @ModelAttribute ActivityForm form, BindingResult errors,
                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate returnDate,
                Authentication auth, RedirectAttributes redirect) {
        UserAccount user = actor(auth);
        if (!errors.hasErrors()) {
            try {
                service.update(id, user, form.getTitle(), form.getDescription(), form.getActivityDate(),
                        form.getStartTime(), form.getEndTime(), form.isAllDay(), form.getCategory(),
                        form.getPriority(), form.getNotes(), form.getTaskId(), form.getGoalId(),
                        form.getRecurrence(), form.dayNames(), form.getRecurrenceUntil(), form.getReminderMinutes());
                return "redirect:/planner?date=" + form.getActivityDate() + "&saved";
            } catch (IllegalArgumentException invalid) {
                errors.reject("planner.invalid", invalid.getMessage());
            }
        }
        LocalDate selected = returnDate != null ? returnDate : LocalDate.now(ZoneId.of(user.getTimezone()));
        redirect.addFlashAttribute("plannerEditId", id);
        redirect.addFlashAttribute("plannerEditForm", form);
        redirect.addFlashAttribute("plannerEditError", errors.getAllErrors().stream()
                .map(error -> error.getDefaultMessage() == null ? "Check the activity details." : error.getDefaultMessage())
                .toList());
        return "redirect:/planner?date=" + selected;
    }

    @PostMapping("/{id}/duplicate") String duplicate(@PathVariable Long id,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,Authentication auth){service.duplicate(id,actor(auth),date);return "redirect:/planner?date="+date+"&duplicated";}
    @PostMapping("/{id}/status") String status(@PathVariable Long id,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,@RequestParam ScheduledActivity.Status status,Authentication auth){service.status(id,actor(auth),date,status);return "redirect:/planner?date="+date;}
    @PostMapping("/suggestions/approve") String approveSuggestion(Authentication auth,@RequestParam Long taskId,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.TIME) LocalTime start,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.TIME) LocalTime end){service.approveSuggestion(actor(auth),taskId,date,start,end);return "redirect:/planner?date="+date+"&suggested";}
    @PostMapping("/{id}/delete") String delete(@PathVariable Long id,Authentication auth){service.delete(id,actor(auth));return "redirect:/planner";}
    private void populate(Model model,UserAccount user,LocalDate date,ActivityForm form,String requestedView){model.addAttribute("studySummaries",study.plannerCards(user.getId(),date));List<ScheduleService.DayItem> dayItems=service.day(user,date);List<ClassRoutine> routineBlocks=classRoutines.findVisibleToWorkspace().stream().filter(c->c.getWeekday()==date.getDayOfWeek()&&visibility.mayView(c.getOwner(),user,"ROUTINE",true)).toList();String partnerName=dayItems.stream().map(i->i.activity().getOwner()).filter(owner->!owner.getId().equals(user.getId())).map(UserAccount::getDisplayName).findFirst().orElseGet(()->routineBlocks.stream().map(ClassRoutine::getOwner).filter(owner->!owner.getId().equals(user.getId())).map(UserAccount::getDisplayName).findFirst().orElseGet(()->users.findAll().stream().filter(other->other.isActive()&&!other.getId().equals(user.getId())&&other.getRole()!=UserAccount.Role.MASTER_ADMIN).map(UserAccount::getDisplayName).findFirst().orElse("Partner")));String view="overview".equalsIgnoreCase(requestedView)?"overview":"timeline";int scheduledMinutes=dayItems.stream().filter(i->!i.activity().isAllDay()).mapToInt(i->(int)java.time.Duration.between(i.activity().getStartTime(),i.activity().getEndTime()).toMinutes()).sum();model.addAttribute("partnerName",partnerName);model.addAttribute("view",view);model.addAttribute("scheduledCount",dayItems.size()+routineBlocks.size());model.addAttribute("completedCount",dayItems.stream().filter(i->i.status()==ScheduledActivity.Status.COMPLETED).count());model.addAttribute("conflictCount",dayItems.stream().filter(ScheduleService.DayItem::conflict).count());model.addAttribute("plannedMinutes",scheduledMinutes+routineBlocks.stream().mapToInt(c->(int)java.time.Duration.between(c.getStartTime(),c.getEndTime()).toMinutes()).sum());model.addAttribute("currentUser",user);model.addAttribute("date",date);model.addAttribute("previous",date.minusDays(1));model.addAttribute("next",date.plusDays(1));model.addAttribute("today",LocalDate.now(ZoneId.of(user.getTimezone())));model.addAttribute("items",dayItems);model.addAttribute("routineBlocks",routineBlocks);model.addAttribute("myItems",dayItems.stream().filter(i->i.activity().getOwner().getId().equals(user.getId())).toList());model.addAttribute("partnerItems",dayItems.stream().filter(i->!i.activity().getOwner().getId().equals(user.getId())).toList());model.addAttribute("myRoutineBlocks",routineBlocks.stream().filter(c->c.getOwner().getId().equals(user.getId())).toList());model.addAttribute("partnerRoutineBlocks",routineBlocks.stream().filter(c->!c.getOwner().getId().equals(user.getId())).toList());model.addAttribute("suggestions",service.suggestions(user,date));model.addAttribute("hours",java.util.stream.IntStream.range(0,24).boxed().toList());model.addAttribute("form",form);model.addAttribute("priorities",TaskRecord.Priority.values());model.addAttribute("recurrences",ScheduledActivity.Recurrence.values());model.addAttribute("tasks",tasks.findVisibleTo(user.getId(),user.getRole()==UserAccount.Role.MASTER_ADMIN));model.addAttribute("goals",goals.findVisibleTo(user.getId(),user.getRole()==UserAccount.Role.MASTER_ADMIN));}
    private UserAccount actor(Authentication auth){return users.findByEmailIgnoreCase(auth.getName()).orElseThrow();}
    public static class ActivityForm {
        @NotBlank @Size(max=160) private String title;@Size(max=2000) private String description;@NotNull private LocalDate activityDate;private LocalTime startTime;private LocalTime endTime;private boolean allDay;@NotBlank @Size(max=60) private String category="Personal";private TaskRecord.Priority priority=TaskRecord.Priority.MEDIUM;private String notes;private Long taskId;private Long goalId;private ScheduledActivity.Recurrence recurrence=ScheduledActivity.Recurrence.NONE;private List<String> recurrenceDays=new ArrayList<>();private LocalDate recurrenceUntil;private int reminderMinutes=-1;
        public ActivityForm(){} public ActivityForm(LocalDate date){activityDate=date;}
        public String getTitle(){return title;}public void setTitle(String x){title=x;}public String getDescription(){return description;}public void setDescription(String x){description=x;}public LocalDate getActivityDate(){return activityDate;}public void setActivityDate(LocalDate x){activityDate=x;}public LocalTime getStartTime(){return startTime;}public void setStartTime(LocalTime x){startTime=x;}public LocalTime getEndTime(){return endTime;}public void setEndTime(LocalTime x){endTime=x;}public boolean isAllDay(){return allDay;}public void setAllDay(boolean x){allDay=x;}public String getCategory(){return category;}public void setCategory(String x){category=x;}public TaskRecord.Priority getPriority(){return priority;}public void setPriority(TaskRecord.Priority x){priority=x;}public String getNotes(){return notes;}public void setNotes(String x){notes=x;}public Long getTaskId(){return taskId;}public void setTaskId(Long x){taskId=x;}public Long getGoalId(){return goalId;}public void setGoalId(Long x){goalId=x;}public ScheduledActivity.Recurrence getRecurrence(){return recurrence;}public void setRecurrence(ScheduledActivity.Recurrence x){recurrence=x;}public List<String> getRecurrenceDays(){return recurrenceDays;}public void setRecurrenceDays(List<String> x){recurrenceDays=x;}public LocalDate getRecurrenceUntil(){return recurrenceUntil;}public void setRecurrenceUntil(LocalDate x){recurrenceUntil=x;}public int getReminderMinutes(){return reminderMinutes;}public void setReminderMinutes(int x){reminderMinutes=x;}public String dayNames(){return recurrenceDays==null?null:String.join(",",recurrenceDays);}
    }
}
