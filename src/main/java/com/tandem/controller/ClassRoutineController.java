package com.tandem.controller;

import com.tandem.model.*;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.ClassRoutineService;
import jakarta.validation.constraints.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.time.*;

@Controller
@RequestMapping("/routine")
public class ClassRoutineController {
    private static final Logger log=LoggerFactory.getLogger(ClassRoutineController.class);
    private final ClassRoutineService service; private final UserAccountRepository users;
    public ClassRoutineController(ClassRoutineService service,UserAccountRepository users){this.service=service;this.users=users;}
    @GetMapping String page(Authentication auth,Model model){UserAccount user=actor(auth);populate(model,user);model.addAttribute("form",new RoutineForm());return "routine";}
    @PostMapping String create(@ModelAttribute("form") @jakarta.validation.Valid RoutineForm form,org.springframework.validation.BindingResult errors,Authentication auth,Model model){UserAccount user=actor(auth);validateTimes(form,errors);if(errors.hasErrors()){populate(model,user);return "routine";}try{service.create(user,form.getWeekday(),form.getStartTime(),form.getEndTime(),form.getSubject(),form.getRoom(),form.getInstructor(),form.getColor());}catch(IllegalArgumentException ex){errors.reject("routine.invalid",ex.getMessage());populate(model,user);return "routine";}catch(DataAccessException ex){log.error("Database could not save class routine for account {} on {}",user.getId(),form.getWeekday(),ex);errors.reject("routine.persistence","TANDEM could not save this class to the database. Check the times and try again. If it keeps failing, check the application log.");populate(model,user);return "routine";}return "redirect:/routine?saved";}
    @PostMapping("/{id}/edit") String edit(@PathVariable Long id,@ModelAttribute("form") @jakarta.validation.Valid RoutineForm form,org.springframework.validation.BindingResult errors,Authentication auth,Model model){UserAccount user=actor(auth);validateTimes(form,errors);if(errors.hasErrors()){populate(model,user);return "routine";}try{service.update(id,user,form.getWeekday(),form.getStartTime(),form.getEndTime(),form.getSubject(),form.getRoom(),form.getInstructor(),form.getColor());}catch(IllegalArgumentException ex){errors.reject("routine.invalid",ex.getMessage());populate(model,user);return "routine";}return "redirect:/routine?saved";}
    @PostMapping("/{id}/delete") String delete(@PathVariable Long id,@RequestParam(defaultValue="Admin cleanup") String reason,Authentication auth){service.delete(id,actor(auth),reason);return "redirect:/routine";}
    private UserAccount actor(Authentication auth){return users.findByEmailIgnoreCase(auth.getName()).orElseThrow();}
    private void populate(Model model,UserAccount user){java.util.List<ClassRoutine> all;try{all=service.list(user);}catch(DataAccessException ex){log.error("Database could not load class routines for account {}",user.getId(),ex);all=java.util.List.of();model.addAttribute("routineLoadError","The weekly schedule could not be loaded from the database. Your form is still available; check the application log for the database error.");}java.util.List<ClassRoutine> mine=all.stream().filter(r->r.getOwner().getId().equals(user.getId())).toList();java.util.List<ClassRoutine> partner=all.stream().filter(r->!r.getOwner().getId().equals(user.getId())).toList();model.addAttribute("routine",all);model.addAttribute("myRoutineDays",weekChart(mine));model.addAttribute("partnerRoutineDays",weekChart(partner));model.addAttribute("myWeeklyMinutes",totalMinutes(mine));model.addAttribute("partnerWeeklyMinutes",totalMinutes(partner));model.addAttribute("myActiveDays",mine.stream().map(ClassRoutine::getWeekday).distinct().count());model.addAttribute("partnerActiveDays",partner.stream().map(ClassRoutine::getWeekday).distinct().count());model.addAttribute("partnerName",partnerName(user,partner));model.addAttribute("currentUser",user);model.addAttribute("days",DayOfWeek.values());model.addAttribute("colors",ClassRoutine.Color.values());}
    private String partnerName(UserAccount user,java.util.List<ClassRoutine> partnerRoutines){return partnerRoutines.stream().map(routine->routine.getOwner().getDisplayName()).filter(name->name!=null&&!name.isBlank()).findFirst().orElseGet(()->users.findAll().stream().filter(other->other.isActive()&&!java.util.Objects.equals(other.getId(),user.getId())).sorted(java.util.Comparator.comparing(other->other.getRole()==user.getRole()?1:0)).map(UserAccount::getDisplayName).filter(name->name!=null&&!name.isBlank()).findFirst().orElse("Partner"));}
    private java.util.List<RoutineDay> weekChart(java.util.List<ClassRoutine> routines){java.util.List<java.util.List<ClassRoutine>> byDay=java.util.Arrays.stream(DayOfWeek.values()).map(day->routines.stream().filter(item->item.getWeekday()==day).toList()).toList();long maximum=byDay.stream().mapToLong(this::totalMinutes).max().orElse(0);return java.util.stream.IntStream.range(0,DayOfWeek.values().length).mapToObj(index->{java.util.List<ClassRoutine> classes=byDay.get(index);long minutes=totalMinutes(classes);int percent=maximum==0?0:(int)Math.round(minutes*100.0/maximum);return new RoutineDay(DayOfWeek.values()[index],classes,minutes,percent);}).toList();}
    private long totalMinutes(java.util.List<ClassRoutine> routines){return routines.stream().mapToLong(item->java.time.Duration.between(item.getStartTime(),item.getEndTime()).toMinutes()).sum();}
    public record RoutineDay(DayOfWeek day,java.util.List<ClassRoutine> classes,long totalMinutes,int barPercent){}
    private void validateTimes(RoutineForm form,org.springframework.validation.BindingResult errors){if(form.getStartTime()!=null&&form.getEndTime()!=null&&!form.getEndTime().isAfter(form.getStartTime()))errors.rejectValue("endTime","routine.endTime.order","End time must be later than start time.");}
    public static class RoutineForm {
        @NotNull private DayOfWeek weekday; @NotNull @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.TIME) private LocalTime startTime; @NotNull @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.TIME) private LocalTime endTime;
        @NotBlank @Size(max=120) private String subject; @Size(max=80) private String room; @Size(max=120) private String instructor; private ClassRoutine.Color color=ClassRoutine.Color.BLUE;
        public DayOfWeek getWeekday(){return weekday;} public void setWeekday(DayOfWeek v){weekday=v;} public LocalTime getStartTime(){return startTime;} public void setStartTime(LocalTime v){startTime=v;} public LocalTime getEndTime(){return endTime;} public void setEndTime(LocalTime v){endTime=v;} public String getSubject(){return subject;} public void setSubject(String v){subject=v;} public String getRoom(){return room;} public void setRoom(String v){room=v;} public String getInstructor(){return instructor;} public void setInstructor(String v){instructor=v;} public ClassRoutine.Color getColor(){return color;} public void setColor(ClassRoutine.Color v){color=v;}
    }
}
