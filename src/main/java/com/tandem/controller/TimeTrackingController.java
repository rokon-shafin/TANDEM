package com.tandem.controller;
import com.tandem.service.ScheduleService;
import com.tandem.model.*;import com.tandem.repository.*;import com.tandem.service.TimeTrackingService;import org.springframework.security.core.Authentication;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.web.bind.annotation.*;
@Controller @RequestMapping("/time") public class TimeTrackingController{
 private final TimeTrackingService service;private final UserAccountRepository users;private final TaskRepository tasks;private final ScheduleService schedule;
 public TimeTrackingController(TimeTrackingService service,UserAccountRepository users,TaskRepository tasks,ScheduleService schedule){this.service=service;this.users=users;this.tasks=tasks;this.schedule=schedule;}
 @GetMapping String page(@RequestParam(required=false) Long taskId,Authentication auth,Model model){UserAccount user=actor(auth);model.addAttribute("currentUser",user);model.addAttribute("active",service.active(user));model.addAttribute("entries",service.recent(user));model.addAttribute("tasks",tasks.findVisibleTo(user.getId(),user.getRole()==UserAccount.Role.MASTER_ADMIN));model.addAttribute("todaySchedule",schedule.day(user,java.time.LocalDate.now(java.time.ZoneId.of(user.getTimezone()))));model.addAttribute("selectedTask",taskId);return "time-tracking";}
 @PostMapping("/start") String start(Authentication auth,@RequestParam(required=false) Long taskId,@RequestParam(required=false) Long activityId,@RequestParam(required=false) String notes){service.start(actor(auth),taskId,activityId,notes);return "redirect:/time?started";}
 @PostMapping("/stop") String stop(Authentication auth){service.stop(actor(auth));return "redirect:/time?stopped";}
 private UserAccount actor(Authentication auth){return users.findByEmailIgnoreCase(auth.getName()).orElseThrow();}
}
