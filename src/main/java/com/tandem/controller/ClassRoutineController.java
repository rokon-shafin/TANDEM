package com.tandem.controller;

import com.tandem.model.*;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.ClassRoutineService;
import jakarta.validation.constraints.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.time.*;

@Controller
@RequestMapping("/routine")
public class ClassRoutineController {
    private final ClassRoutineService service; private final UserAccountRepository users;
    public ClassRoutineController(ClassRoutineService service,UserAccountRepository users){this.service=service;this.users=users;}
    @GetMapping String page(Authentication auth,Model model){UserAccount user=actor(auth);populate(model,user);model.addAttribute("form",new RoutineForm());return "routine";}
    @PostMapping String create(@ModelAttribute("form") @jakarta.validation.Valid RoutineForm form,org.springframework.validation.BindingResult errors,Authentication auth,Model model){UserAccount user=actor(auth);validateTimes(form,errors);if(errors.hasErrors()){populate(model,user);return "routine";}try{service.create(user,form.getWeekday(),form.getStartTime(),form.getEndTime(),form.getSubject(),form.getRoom(),form.getInstructor(),form.getColor());}catch(IllegalArgumentException ex){errors.reject("routine.invalid",ex.getMessage());populate(model,user);return "routine";}return "redirect:/routine?saved";}
    @PostMapping("/{id}/edit") String edit(@PathVariable Long id,@ModelAttribute("form") @jakarta.validation.Valid RoutineForm form,org.springframework.validation.BindingResult errors,Authentication auth,Model model){UserAccount user=actor(auth);validateTimes(form,errors);if(errors.hasErrors()){populate(model,user);return "routine";}try{service.update(id,user,form.getWeekday(),form.getStartTime(),form.getEndTime(),form.getSubject(),form.getRoom(),form.getInstructor(),form.getColor());}catch(IllegalArgumentException ex){errors.reject("routine.invalid",ex.getMessage());populate(model,user);return "routine";}return "redirect:/routine?saved";}
    @PostMapping("/{id}/delete") String delete(@PathVariable Long id,@RequestParam(defaultValue="Admin cleanup") String reason,Authentication auth){service.delete(id,actor(auth),reason);return "redirect:/routine";}
    private UserAccount actor(Authentication auth){return users.findByEmailIgnoreCase(auth.getName()).orElseThrow();}
    private void populate(Model model,UserAccount user){var all=service.list(user);model.addAttribute("routine",all);model.addAttribute("myRoutine",all.stream().filter(r->r.getOwner().getId().equals(user.getId())).toList());model.addAttribute("partnerRoutine",all.stream().filter(r->!r.getOwner().getId().equals(user.getId())).toList());model.addAttribute("currentUser",user);model.addAttribute("days",DayOfWeek.values());model.addAttribute("colors",ClassRoutine.Color.values());}
    private void validateTimes(RoutineForm form,org.springframework.validation.BindingResult errors){if(form.getStartTime()!=null&&form.getEndTime()!=null&&!form.getEndTime().isAfter(form.getStartTime()))errors.rejectValue("endTime","routine.endTime.order","End time must be later than start time.");}
    public static class RoutineForm {
        @NotNull private DayOfWeek weekday; @NotNull @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.TIME) private LocalTime startTime; @NotNull @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.TIME) private LocalTime endTime;
        @NotBlank @Size(max=120) private String subject; @Size(max=80) private String room; @Size(max=120) private String instructor; private ClassRoutine.Color color=ClassRoutine.Color.BLUE;
        public DayOfWeek getWeekday(){return weekday;} public void setWeekday(DayOfWeek v){weekday=v;} public LocalTime getStartTime(){return startTime;} public void setStartTime(LocalTime v){startTime=v;} public LocalTime getEndTime(){return endTime;} public void setEndTime(LocalTime v){endTime=v;} public String getSubject(){return subject;} public void setSubject(String v){subject=v;} public String getRoom(){return room;} public void setRoom(String v){room=v;} public String getInstructor(){return instructor;} public void setInstructor(String v){instructor=v;} public ClassRoutine.Color getColor(){return color;} public void setColor(ClassRoutine.Color v){color=v;}
    }
}
