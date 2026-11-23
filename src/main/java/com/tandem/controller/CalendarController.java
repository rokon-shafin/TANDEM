package com.tandem.controller;
import com.tandem.model.*;import com.tandem.repository.*;import org.springframework.security.core.Authentication;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.web.bind.annotation.*;import java.time.*;import java.util.*;
@Controller public class CalendarController{
 private final TaskRepository tasks;private final GoalRepository goals;private final UserAccountRepository users;
 public CalendarController(TaskRepository tasks,GoalRepository goals,UserAccountRepository users){this.tasks=tasks;this.goals=goals;this.users=users;}
 public record DayCell(LocalDate date,List<TaskRecord> tasks,List<Goal> goals){}
 @GetMapping("/calendar") String calendar(@RequestParam(required=false) String month,@RequestParam(required=false) String date,@RequestParam(defaultValue="month") String view,@RequestParam(defaultValue="all") String filter,Authentication auth,Model model){
  UserAccount current=users.findByEmailIgnoreCase(auth.getName()).orElseThrow();LocalDate selected=date==null?null:LocalDate.parse(date);YearMonth ym=month==null?YearMonth.from(selected==null?LocalDate.now(ZoneId.of(current.getTimezone())):selected):YearMonth.parse(month);
  LocalDate first=ym.atDay(1),last=ym.atEndOfMonth();LocalDate start=first,end=last;
  if("week".equals(view)){LocalDate anchor=selected==null?first:selected;start=anchor.with(DayOfWeek.MONDAY);end=start.plusDays(6);}else if("day".equals(view)){start=selected==null?LocalDate.now(ZoneId.of(current.getTimezone())):selected;end=start;}else if("agenda".equals(view)){start=first;end=last;}else{start=first.with(DayOfWeek.MONDAY);end=last.with(DayOfWeek.SUNDAY);}
  List<TaskRecord> taskRows=tasks.findCalendarVisibleTo(start,end,current.getId(),current.getRole()==UserAccount.Role.MASTER_ADMIN);List<Goal> goalRows=goals.findCalendarVisibleTo(start,end,current.getId(),current.getRole()==UserAccount.Role.MASTER_ADMIN);
  if("mine".equals(filter)){taskRows=taskRows.stream().filter(t->t.getOwner().getId().equals(current.getId())).toList();goalRows=goalRows.stream().filter(g->g.getOwner().getId().equals(current.getId())).toList();}
  List<DayCell> days=new ArrayList<>();for(LocalDate d=start;!d.isAfter(end);d=d.plusDays(1)){LocalDate day=d;days.add(new DayCell(day,taskRows.stream().filter(t->day.equals(t.getDeadline())).toList(),goalRows.stream().filter(g->day.equals(g.getTargetDate())).toList()));}
  model.addAttribute("days",days);model.addAttribute("weekdays",List.of("Mon","Tue","Wed","Thu","Fri","Sat","Sun"));model.addAttribute("view",view);model.addAttribute("filter",filter);model.addAttribute("month",ym);model.addAttribute("previousMonth",ym.minusMonths(1));model.addAttribute("nextMonth",ym.plusMonths(1));model.addAttribute("previousDate",start.minusDays("day".equals(view)?1:7));model.addAttribute("nextDate",start.plusDays("day".equals(view)?1:7));model.addAttribute("selected",selected==null?first:selected);return "calendar";
 }
}
