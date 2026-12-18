package com.tandem.service;
import com.tandem.model.*;import com.tandem.repository.*;import org.springframework.data.domain.Page;import org.springframework.data.domain.PageRequest;import org.springframework.scheduling.annotation.Scheduled;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import java.time.*;import java.util.List;
@Service public class NotificationService{
 private final NotificationRepository notifications;private final UserAccountRepository users;private final TaskRepository tasks;private final GoalRepository goals;private final ScheduledActivityRepository scheduled;private final ScheduledActivityOccurrenceRepository occurrences;private final HabitRepository habits;private final HabitEntryRepository habitEntries;private final MemberDataVisibilityService visibility;private final Clock clock;
 public NotificationService(NotificationRepository n,UserAccountRepository u,TaskRepository t,GoalRepository g,ScheduledActivityRepository scheduled,ScheduledActivityOccurrenceRepository occurrences,HabitRepository habits,HabitEntryRepository habitEntries,MemberDataVisibilityService visibility,Clock clock){notifications=n;users=u;tasks=t;goals=g;this.scheduled=scheduled;this.occurrences=occurrences;this.habits=habits;this.habitEntries=habitEntries;this.visibility=visibility;this.clock=clock;}
 @Transactional public void workspaceEvent(UserAccount actor,UserAccount owner,String module,boolean legacyVisible,String title,String body,String link,String type){for(UserAccount user:users.findAll())if(user.isActive()&&!user.getId().equals(actor.getId())&&visibility.mayView(owner,user,module,legacyVisible))notifications.save(new Notification(user,title,body,link,type,null));}
 @Transactional public void personal(UserAccount user,String title,String body,String link,String type){notifications.save(new Notification(user,title,body,link,type,null));}
 @Transactional(readOnly=true) public List<Notification> list(Long userId){return notifications.findAllByUserIdOrderByCreatedAtDesc(userId,PageRequest.of(0,100));}
 @Transactional(readOnly=true) public Page<Notification> page(Long userId,int requestedPage){return notifications.findAllByUserIdOrderByCreatedAtDescIdDesc(userId,PageRequest.of(Math.max(0,requestedPage),50));}
 @Transactional(readOnly=true) public List<Notification> pollAfterId(Long userId,long afterId){return notifications.findTop100ByUserIdAndIdGreaterThanOrderByIdAsc(userId,afterId);}
 @Transactional(readOnly=true) public long notificationHighWaterMark(Long userId){return notifications.findFirstByUserIdOrderByIdDesc(userId).map(Notification::getId).orElse(0L);}
 @Transactional(readOnly=true) public long unread(Long userId){return notifications.countByUserIdAndReadAtIsNull(userId);}
 @Transactional public void markRead(Long id,UserAccount actor){Notification n=notifications.findByIdAndUserId(id,actor.getId()).orElseThrow();n.markRead();}
 @Transactional public int markAllRead(UserAccount actor){return notifications.markAllUnreadAsRead(actor.getId(),Instant.now(clock));}
 @Scheduled(cron="0 * * * * *") @Transactional public void remindForTomorrow(){for(UserAccount user:users.findAll()){if(!user.isActive())continue;ZoneId zone=ZoneId.of(user.getTimezone());ZonedDateTime now=ZonedDateTime.now(clock.withZone(zone));if(!ReminderWindow.due(now.toLocalDate().atTime(8,0).atZone(zone).toInstant(),now.toInstant()))continue;LocalDate tomorrow=now.toLocalDate().plusDays(1);for(TaskRecord task:tasks.findAllByOwnerIdAndDeletedAtIsNullAndDeadline(user.getId(),tomorrow)){if(task.getStatus()==TaskRecord.Status.COMPLETED||task.getStatus()==TaskRecord.Status.CANCELLED)continue;String key="task-deadline:"+task.getId()+":"+tomorrow;if(!notifications.existsByUserIdAndDedupeKey(user.getId(),key))notifications.save(new Notification(user,"Task deadline tomorrow",task.getTitle()+" is due tomorrow.","/tasks/"+task.getId(),"TASK_DEADLINE",key));}for(Goal goal:goals.findAllByOwnerIdAndTargetDate(user.getId(),tomorrow)){if(goal.getStatus()==Goal.Status.COMPLETED)continue;String key="goal-deadline:"+goal.getId()+":"+tomorrow;if(!notifications.existsByUserIdAndDedupeKey(user.getId(),key))notifications.save(new Notification(user,"Goal target tomorrow",goal.getTitle()+" reaches its target tomorrow.","/goals","GOAL_DEADLINE",key));}}}
 @Scheduled(fixedRate=60000) @Transactional public void remindAboutIncompleteTasks(){long minute=Instant.now(clock).getEpochSecond()/60;for(UserAccount user:users.findAll()){if(!user.isActive())continue;ZoneId zone=ZoneId.of(user.getTimezone());LocalTime now=LocalTime.now(clock.withZone(zone));if(now.isBefore(LocalTime.of(8,0))||now.isAfter(LocalTime.of(22,0)))continue;int interval=user.getTaskReminderMinutes();if(interval==0||minute%interval>ReminderWindow.GRACE.toMinutes())continue;List<TaskRecord> pending=tasks.findAllByOwnerIdAndDeletedAtIsNullAndStatusInOrderByDeadlineAsc(user.getId(),List.of(TaskRecord.Status.PENDING,TaskRecord.Status.IN_PROGRESS));if(pending.isEmpty())continue;long bucket=minute/interval;String key="incomplete-reminder:"+interval+":"+bucket;if(notifications.existsByUserIdAndDedupeKey(user.getId(),key))continue;String first=pending.getFirst().getTitle();String body=pending.size()==1?"Still incomplete: “"+first+"”.":"You have "+pending.size()+" incomplete tasks. Next up: “"+first+"”.";notifications.save(new Notification(user,"A gentle task reminder",body,"/tasks","TASK_REMINDER",key));}}
 @Scheduled(fixedRate=60000) @Transactional
 public void remindForScheduledActivities() {
  Instant now = Instant.now(clock);
  Instant minute = now.truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
  for (UserAccount user : users.findAll()) {
   if (!user.isActive()) continue;
   ZoneId zone = ZoneId.of(user.getTimezone());
   LocalDate today = minute.atZone(zone).toLocalDate();
   // A reminder for tomorrow's first activity can fall before midnight today.
   List<LocalDate> days = minute.isBefore(today.atStartOfDay(zone).toInstant().plus(ReminderWindow.GRACE))
     ? List.of(today.minusDays(1), today, today.plusDays(1)) : List.of(today, today.plusDays(1));
   for (LocalDate day : days) {
    for (ScheduledActivity activity : scheduled.findPotentialOccurrences(user.getId(), false, day, ScheduledActivity.Recurrence.NONE)) {
     if (!activity.occursOn(day) || activity.isAllDay() || activity.getReminderMinutes() < 0) continue;
     var state = occurrences.findByActivityIdAndOccurrenceDate(activity.getId(), day);
     if (state.map(ScheduledActivityOccurrence::getStatus).orElse(ScheduledActivity.Status.PENDING) != ScheduledActivity.Status.PENDING) continue;
     Instant reminder = day.atTime(activity.getStartTime()).atZone(zone).minusMinutes(activity.getReminderMinutes()).toInstant().truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
     if (!ReminderWindow.due(reminder, now)) continue;
     if (activity.getEndTime() != null && !day.atTime(activity.getEndTime()).atZone(zone).toInstant().isAfter(now)) continue;
     String key = "schedule-reminder:" + activity.getId() + ":" + day + ":" + activity.getReminderMinutes();
     if (notifications.existsByUserIdAndDedupeKey(user.getId(), key)) continue;
     Instant start = day.atTime(activity.getStartTime()).atZone(zone).toInstant().truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
     long until = java.time.Duration.between(minute, start).toMinutes();
     String when = until > 0 ? "starts in " + until + (until == 1 ? " minute" : " minutes")
       : until == 0 ? "starts now" : "started recently";
     notifications.save(new Notification(user, "Upcoming: " + activity.getTitle(), activity.getTitle() + " " + when + ".", "/planner?date=" + day, "SCHEDULE_REMINDER", key));
    }
   }
  }
 }
 @Scheduled(fixedRate=60000) @Transactional
 public void remindForHabits() {
  for (UserAccount user : users.findAll()) {
   if (!user.isActive()) continue;
   ZoneId zone = ZoneId.of(user.getTimezone());
   ZonedDateTime now = ZonedDateTime.now(clock.withZone(zone)).withSecond(0).withNano(0);
   LocalDate today = now.toLocalDate();
   List<LocalDate> days = now.toInstant().isBefore(today.atStartOfDay(zone).toInstant().plus(ReminderWindow.GRACE))
     ? List.of(today.minusDays(1), today) : List.of(today);
   for (Habit habit : habits.findAllByOwnerIdAndPausedFalseAndArchivedFalse(user.getId())) {
    if (habit.getReminderTime() == null) continue;
    for (LocalDate day : days) {
     if (!habit.scheduledOn(day) || !ReminderWindow.due(day.atTime(habit.getReminderTime()).atZone(zone).toInstant(), now.toInstant())) continue;
     if (habit.getFrequency() == Habit.Frequency.WEEKLY) {
      LocalDate monday = day.with(java.time.DayOfWeek.MONDAY);
      long completed = habitEntries.findAllByHabitIdAndEntryDateBetweenAndCompletedTrueOrderByEntryDate(habit.getId(), monday, day).size();
      if (completed >= habit.getWeeklyTarget()) continue;
     } else if (habitEntries.findByHabitIdAndEntryDate(habit.getId(), day).map(HabitEntry::isCompleted).orElse(false)) continue;
     String key = "habit-reminder:" + habit.getId() + ":" + day;
     if (!notifications.existsByUserIdAndDedupeKey(user.getId(), key)) notifications.save(new Notification(user, "Habit check-in", "A gentle reminder for “" + habit.getName() + "”.", "/habits", "HABIT_REMINDER", key));
    }
   }
  }
 }
}
