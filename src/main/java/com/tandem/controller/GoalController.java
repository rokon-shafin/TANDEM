package com.tandem.controller;
import com.tandem.model.*;import com.tandem.repository.*;import com.tandem.service.GoalService;import jakarta.validation.Valid;import jakarta.validation.constraints.*;import org.springframework.security.core.Authentication;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.validation.BindingResult;import org.springframework.web.servlet.mvc.support.RedirectAttributes;import org.springframework.web.bind.annotation.*;import org.springframework.validation.annotation.Validated;import java.time.LocalDate;import java.util.*;
@Controller @Validated @RequestMapping("/goals") public class GoalController{
 private final GoalRepository goals;private final UserAccountRepository users;private final GoalService service;private final GoalMilestoneRepository milestones;private final GoalProgressHistoryRepository history;
 GoalController(GoalRepository goals,UserAccountRepository users,GoalService service,GoalMilestoneRepository milestones,GoalProgressHistoryRepository history){this.goals=goals;this.users=users;this.service=service;this.milestones=milestones;this.history=history;}
 record GoalForm(@NotBlank @Size(max=160) String title,@Size(max=2000) String description,Goal.GoalType goalType,LocalDate targetDate,@NotBlank @Size(max=60) String category,boolean shared,boolean hiddenFromMembers,Goal.ProgressMode progressMode){
  GoalForm(String title,String description,Goal.GoalType goalType,LocalDate targetDate,String category,boolean shared,boolean hiddenFromMembers){
   this(title,description,goalType,targetDate,category,shared,hiddenFromMembers,Goal.ProgressMode.MANUAL);
  }
 }
 @GetMapping String list(Model m,Authentication auth){UserAccount viewer=actor(auth);populate(m,viewer);m.addAttribute("currentUser",viewer);if(!m.containsAttribute("form"))m.addAttribute("form",new GoalForm("","",Goal.GoalType.CUSTOM,null,"Personal",false,false));return "goals";}
 private void populate(Model m, UserAccount viewer) {
  List<Goal> all = goals.findVisibleTo(viewer.getId(), viewer.getRole() == UserAccount.Role.MASTER_ADMIN);
  Map<Long, List<GoalMilestone>> milestoneMap = new HashMap<>();
  Map<Long, List<GoalProgressHistory>> historyMap = new HashMap<>();
  List<Long> ids = all.stream().map(Goal::getId).toList();
  for (Long id : ids) {
   milestoneMap.put(id, new ArrayList<>());
   historyMap.put(id, new ArrayList<>());
  }
  if (!ids.isEmpty()) {
   for (GoalMilestone milestone : milestones.findAllByGoalIdInOrderByTargetDateAscIdAsc(ids)) {
    milestoneMap.get(milestone.getGoal().getId()).add(milestone);
   }
   List<Long> historyIds = history.latestIdsByGoal(ids);
   if (!historyIds.isEmpty()) {
    history.findAllByIdIn(historyIds).stream()
      .sorted(Comparator.comparing(GoalProgressHistory::getCreatedAt).reversed()
        .thenComparing(GoalProgressHistory::getId, Comparator.reverseOrder()))
      .forEach(entry -> historyMap.get(entry.getGoal().getId()).add(entry));
   }
  }
  m.addAttribute("goals", all);
  m.addAttribute("goalTypes", Goal.GoalType.values());
  m.addAttribute("progressModes", Goal.ProgressMode.values());
  m.addAttribute("milestonesByGoal", milestoneMap);
  m.addAttribute("historyByGoal", historyMap);
 }
 @PostMapping String create(@Valid @ModelAttribute("form") GoalForm f,BindingResult errors,Authentication auth,RedirectAttributes redirect){if(errors.hasErrors()){redirect.addFlashAttribute("form",f);redirect.addFlashAttribute(BindingResult.MODEL_KEY_PREFIX+"form",errors);return "redirect:/goals#new-goal";}service.create(f.title(),f.description(),f.goalType(),f.targetDate(),f.category(),f.shared(),actor(auth),f.hiddenFromMembers(),f.progressMode());return "redirect:/goals";}
 @PostMapping("/{id}/visibility") String visibility(@PathVariable Long id,@RequestParam boolean hidden,Authentication auth){service.setHidden(id,hidden,actor(auth));return "redirect:/goals";}
 @PostMapping("/{id}/delete") String delete(@PathVariable Long id,@RequestParam(defaultValue="Admin cleanup") String reason,Authentication auth){service.softDelete(id,reason,actor(auth));return "redirect:/goals";}
 @PostMapping("/{id}/progress") String progress(@PathVariable Long id,@RequestParam @Min(0) @Max(100) int value,Authentication auth){service.updateProgress(id,value,actor(auth));return "redirect:/goals";}
 @PostMapping("/{id}/milestones") String milestone(@PathVariable Long id,@RequestParam @NotBlank @Size(max=160) String title,@RequestParam(required=false) @Size(max=1000) String description,@RequestParam(required=false) LocalDate targetDate,Authentication auth){service.addMilestone(id,title,description,targetDate,actor(auth));return "redirect:/goals";}
 @PostMapping("/milestones/{id}/complete") String completeMilestone(@PathVariable Long id,Authentication auth){service.completeMilestone(id,actor(auth));return "redirect:/goals";}
 private UserAccount actor(Authentication auth){return users.findByEmailIgnoreCase(auth.getName()).orElseThrow();}
}
