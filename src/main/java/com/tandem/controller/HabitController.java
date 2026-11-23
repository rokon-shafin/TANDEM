package com.tandem.controller;

import com.tandem.model.Habit;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.HabitService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.List;

@Controller @Validated @RequestMapping("/habits")
public class HabitController {
    private final HabitService service;
    private final UserAccountRepository users;

    public HabitController(HabitService service, UserAccountRepository users) { this.service = service; this.users = users; }

    public record HabitForm(@NotBlank @Size(max=120) String name, @Size(max=1000) String description,
                            @NotBlank @Size(max=60) String category, @NotNull Habit.Frequency frequency,
                            List<String> days, @Min(1) @Max(7) int weeklyTarget,
                            @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate startDate,
                            @DateTimeFormat(iso=DateTimeFormat.ISO.TIME) LocalTime reminderTime) { }

    @GetMapping String page(Authentication auth, Model model) {
        UserAccount user = actor(auth);
        populate(model, user);
        model.addAttribute("habitForm", new HabitForm("", "", "Personal", Habit.Frequency.DAILY, List.of(), 7,
                LocalDate.now(ZoneId.of(user.getTimezone())), null));
        return "habits";
    }

    @PostMapping String create(Authentication auth, @Valid @ModelAttribute("habitForm") HabitForm form,
                               BindingResult errors, Model model) {
        UserAccount user = actor(auth);
        if (errors.hasErrors()) { populate(model, user); return "habits"; }
        service.create(user, form.name(), form.description(), form.category(), form.frequency(), form.days(),
                form.weeklyTarget(), form.startDate(), form.reminderTime());
        return "redirect:/habits?created";
    }

    @PostMapping("/{id}/edit") String edit(@PathVariable Long id, Authentication auth,
            @RequestParam String name, @RequestParam(required=false) String description, @RequestParam String category,
            @RequestParam Habit.Frequency frequency, @RequestParam(required=false) List<String> days,
            @RequestParam int weeklyTarget, @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.TIME) LocalTime reminderTime) {
        service.edit(id, actor(auth), name, description, category, frequency, days, weeklyTarget, startDate, reminderTime);
        return "redirect:/habits?saved";
    }
    @PostMapping("/{id}/complete") String complete(@PathVariable Long id,Authentication auth,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,@RequestParam(required=false) String note){service.toggle(id,actor(auth),date,note);return "redirect:/habits";}
    @PostMapping("/{id}/pause") String pause(@PathVariable Long id,Authentication auth,@RequestParam boolean paused){service.pause(id,actor(auth),paused);return "redirect:/habits";}
    @PostMapping("/{id}/archive") String archive(@PathVariable Long id,Authentication auth,@RequestParam boolean archived){service.archive(id,actor(auth),archived);return "redirect:/habits";}
    @PostMapping("/{id}/delete") String delete(@PathVariable Long id,Authentication auth,@RequestParam(defaultValue="Admin cleanup") String reason){service.delete(id,actor(auth),reason);return "redirect:/habits";}

    private void populate(Model model, UserAccount user) {
        model.addAttribute("habits", service.list(user)); model.addAttribute("currentUser", user);
        model.addAttribute("frequencies", Habit.Frequency.values()); model.addAttribute("days", DayOfWeek.values());
        model.addAttribute("today", LocalDate.now(ZoneId.of(user.getTimezone())));
    }
    private UserAccount actor(Authentication auth) { return users.findByEmailIgnoreCase(auth.getName()).orElseThrow(); }
}
