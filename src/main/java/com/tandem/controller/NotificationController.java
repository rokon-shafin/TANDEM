package com.tandem.controller;
import com.tandem.model.Notification;import com.tandem.model.UserAccount;import com.tandem.repository.UserAccountRepository;import com.tandem.service.NotificationService;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.security.core.Authentication;import org.springframework.web.bind.annotation.*;import java.time.Instant;import java.util.List;
@Controller public class NotificationController{
 private final NotificationService service;private final UserAccountRepository users;public NotificationController(NotificationService s,UserAccountRepository u){service=s;users=u;}
 @GetMapping("/notifications") String list(Authentication a,Model m){UserAccount u=actor(a);m.addAttribute("notifications",service.list(u.getId()));m.addAttribute("unread",service.unread(u.getId()));return "notifications";}
 @PostMapping("/notifications/{id}/read") String read(@PathVariable Long id,Authentication a){service.markRead(id,actor(a));return "redirect:/notifications";}
 @PostMapping("/notifications/read-all") String readAll(Authentication a){UserAccount u=actor(a);for(var n:service.list(u.getId()))if(!n.isRead())service.markRead(n.getId(),u);return "redirect:/notifications";}
 @GetMapping("/notifications/poll") @ResponseBody PollResponse poll(Authentication auth,@RequestParam(required=false) Long afterId){
  Long userId=actor(auth).getId();
  if(afterId==null)return new PollResponse(List.of(),service.notificationHighWaterMark(userId));
  long cursor=Math.max(0,afterId);
  List<Notification> rows=service.pollAfterId(userId,cursor);
  long next=rows.isEmpty()?cursor:rows.getLast().getId();
  List<BrowserNotice> notices=rows.stream().filter(n->List.of("TASK_REMINDER","TASK_DEADLINE","GOAL_DEADLINE","SCHEDULE_REMINDER","HABIT_REMINDER").contains(n.getType())).map(n->new BrowserNotice(n.getId(),n.getTitle(),n.getBody(),n.getLink(),n.getCreatedAt())).toList();
  return new PollResponse(notices,next);
 }
 public record PollResponse(List<BrowserNotice> notifications,long nextAfterId){}
 public record BrowserNotice(Long id,String title,String body,String link,Instant createdAt){}
 private UserAccount actor(Authentication a){return users.findByEmailIgnoreCase(a.getName()).orElseThrow();}
}
