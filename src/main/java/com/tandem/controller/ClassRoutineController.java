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
    @GetMapping String page(Authentication auth,Model model){UserAccount user=actor(auth);model.addAttribute("routine",service.list(user));model.addAttribute("currentUser",user);model.addAttribute("days",DayOfWeek.values());model.addAttribute("colors",ClassRoutine.Color.values());model.addAttribute("form",new RoutineForm());return "routine";}
    @PostMapping String create(@ModelAttribute("form") @jakarta.validation.Valid RoutineForm form,org.springframework.validation.BindingResult errors,Authentication auth,Model model){if(errors.hasErrors()){populate(model,actor(auth));return "routine";}service.create(actor(auth),form.getWeekday(),form.getStartTime(),form.getEndTime(),form.getSubject(),form.getRoom(),form.getInstructor(),form.getColor());return "redirect:/routine?saved";}
    @PostMapping("/{id}/edit") String edit(@PathVariable Long id,@ModelAttribute("form") @jakarta.validation.Valid RoutineForm form,org.springframework.validation.BindingResult errors,Authentication auth,Model model){if(errors.hasErrors()){populate(model,actor(auth));return "routine";}service.update(id,actor(auth),form.getWeekday(),form.getStartTime(),form.getEndTime(),form.getSubject(),form.getRoom(),form.getInstructor(),form.getColor());return "redirect:/routine?saved";}
    @PostMapping("/{id}/delete") String delete(@PathVariable Long id,@RequestParam(defaultValue="Admin cleanup") String reason,Authentication auth){service.delete(id,actor(auth),reason);return "redirect:/routine";}
    private UserAccount actor(Authentication auth){return users.findByEmailIgnoreCase(auth.getName()).orElseThrow();}
    private void populate(Model model,UserAccount user){model.addAttribute("routine",service.list(user));model.addAttribute("currentUser",user);model.addAttribute("days",DayOfWeek.values());model.addAttribute("colors",ClassRoutine.Color.values());}
    public static class RoutineForm {
        @NotNull private DayOfWeek weekday; @NotNull private LocalTime startTime; @NotNull private LocalTime endTime;
        @NotBlank @Size(max=120) private String subject; @Size(max=80) private String room; @Size(max=120) private String instructor; private ClassRoutine.Color color=ClassRoutine.Color.BLUE;
        public DayOfWeek getWeekday(){return weekday;} public void setWeekday(DayOfWeek v){weekday=v;} public LocalTime getStartTime(){return startTime;} public void setStartTime(LocalTime v){startTime=v;} public LocalTime getEndTime(){return endTime;} public void setEndTime(LocalTime v){endTime=v;} public String getSubject(){return subject;} public void setSubject(String v){subject=v;} public String getRoom(){return room;} public void setRoom(String v){room=v;} public String getInstructor(){return instructor;} public void setInstructor(String v){instructor=v;} public ClassRoutine.Color getColor(){return color;} public void setColor(ClassRoutine.Color v){color=v;}
    }
}
