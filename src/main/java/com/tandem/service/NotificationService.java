package com.tandem.service;
import com.tandem.model.*;import com.tandem.repository.*;import org.springframework.data.domain.Page;import org.springframework.data.domain.PageRequest;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import java.time.*;import java.util.List;
@Service public class NotificationService{
 private final NotificationRepository notifications;private final UserAccountRepository users;private final TaskRepository tasks;private final GoalRepository goals;private final ScheduledActivityRepository scheduled;private final ScheduledActivityOccurrenceRepository occurrences;private final HabitRepository habits;private final HabitEntryRepository habitEntries;private final MemberDataVisibilityService visibility;private final Clock clock;private final org.springframework.context.ApplicationEventPublisher events;
 public NotificationService(NotificationRepository n,UserAccountRepository u,TaskRepository t,GoalRepository g,ScheduledActivityRepository scheduled,ScheduledActivityOccurrenceRepository occurrences,HabitRepository habits,HabitEntryRepository habitEntries,MemberDataVisibilityService visibility,Clock clock){this(n,u,t,g,scheduled,occurrences,habits,habitEntries,visibility,clock,null);}
 @org.springframework.beans.factory.annotation.Autowired public NotificationService(NotificationRepository n,UserAccountRepository u,TaskRepository t,GoalRepository g,ScheduledActivityRepository scheduled,ScheduledActivityOccurrenceRepository occurrences,HabitRepository habits,HabitEntryRepository habitEntries,MemberDataVisibilityService visibility,Clock clock,org.springframework.context.ApplicationEventPublisher events){notifications=n;users=u;tasks=t;goals=g;this.scheduled=scheduled;this.occurrences=occurrences;this.habits=habits;this.habitEntries=habitEntries;this.visibility=visibility;this.clock=clock;this.events=events;}
 @Transactional public void workspaceEvent(UserAccount actor,UserAccount owner,String module,boolean legacyVisible,String title,String body,String link,String type){for(UserAccount user:users.findAll())if(user.isActive()&&!user.getId().equals(actor.getId())&&visibility.mayView(owner,user,module,legacyVisible))publish(notifications.save(new Notification(user,title,body,link,type,null)));}
 @Transactional public void personal(UserAccount user,String title,String body,String link,String type){publish(notifications.save(new Notification(user,title,body,link,type,null)));}
 private void publish(Notification notification){if(events!=null&&notification.getId()!=null)events.publishEvent(new NotificationCreatedEvent(notification.getUser().getId(),notification.getId()));}
 @Transactional(readOnly=true) public List<Notification> list(Long userId){return notifications.findAllByUserIdOrderByCreatedAtDesc(userId,PageRequest.of(0,100));}
 @Transactional(readOnly=true) public Page<Notification> page(Long userId,int requestedPage){return notifications.findAllByUserIdOrderByCreatedAtDescIdDesc(userId,PageRequest.of(Math.max(0,requestedPage),50));}
 @Transactional(readOnly=true) public List<Notification> pollAfterId(Long userId,long afterId){return notifications.findTop100ByUserIdAndIdGreaterThanOrderByIdAsc(userId,afterId);}
 @Transactional(readOnly=true) public long notificationHighWaterMark(Long userId){return notifications.findFirstByUserIdOrderByIdDesc(userId).map(Notification::getId).orElse(0L);}
 @Transactional(readOnly=true) public long unread(Long userId){return notifications.countByUserIdAndReadAtIsNull(userId);}
 @Transactional public void markRead(Long id,UserAccount actor){Notification n=notifications.findByIdAndUserId(id,actor.getId()).orElseThrow();n.markRead();}
 @Transactional public int markAllRead(UserAccount actor){return notifications.markAllUnreadAsRead(actor.getId(),Instant.now(clock));}

 // Direct entry points retain the short-window behavior for callers outside the recovery scheduler.
 private Instant shortStart() {
  return clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).minus(ReminderWindow.GRACE).minusSeconds(60);
 }
 @Transactional public void remindForTomorrow() { recover(ReminderKind.DEADLINES, shortStart(), clock.instant()); }
 @Transactional public void remindAboutIncompleteTasks() { recover(ReminderKind.INCOMPLETE_TASKS, shortStart(), clock.instant()); }
 @Transactional public void remindForScheduledActivities() { recover(ReminderKind.SCHEDULED_ACTIVITIES, shortStart(), clock.instant()); }
 @Transactional public void remindForHabits() { recover(ReminderKind.HABITS, shortStart(), clock.instant()); }

 @Transactional public void recover(ReminderKind kind, Instant from, Instant through) {
  if (through.isBefore(from)) throw new IllegalArgumentException("Invalid reminder interval.");
  for (UserAccount user : users.findAll()) {
   if (!user.isActive()) continue;
   ZoneId zone = ZoneId.of(user.getTimezone());
   switch (kind) {
    case DEADLINES -> recoverDeadlines(user, zone, from, through);
    case INCOMPLETE_TASKS -> recoverIncompleteTasks(user, zone, from, through);
    case SCHEDULED_ACTIVITIES -> recoverScheduled(user, zone, from, through);
    case HABITS -> recoverHabits(user, zone, from, through);
   }
  }
 }

 private void deliverReminder(UserAccount user,String title,String body,String link,String type,String key) {
  int length = title.codePointCount(0, title.length());
  String boundedTitle = length <= 160 ? title : title.substring(0, title.offsetByCodePoints(0, 160));
  if(notifications.insertReminderIfAbsent(user.getId(),boundedTitle,body,link,type,key,clock.instant())>0)
   notifications.findByUserIdAndDedupeKey(user.getId(),key).ifPresent(this::publish);
 }

 private boolean existedAt(Instant created, Instant due) {
  return created == null || !created.truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
    .isAfter(due.truncatedTo(java.time.temporal.ChronoUnit.MINUTES));
 }

 private void recoverDeadlines(UserAccount user, ZoneId zone, Instant from, Instant through) {
  ReminderIntervals.dates(from, through, zone, 0).forEach(day -> {
   if (!ReminderIntervals.contains(from, through, day.atTime(8, 0).atZone(zone).toInstant())) return;
   Instant due = day.atTime(8, 0).atZone(zone).toInstant();
   LocalDate deadline = day.plusDays(1);
   for (TaskRecord task : tasks.findAllByOwnerIdAndDeletedAtIsNullAndDeadline(user.getId(), deadline)) {
    if (!existedAt(task.getCreatedAt(), due) || task.getStatus() == TaskRecord.Status.COMPLETED || task.getStatus() == TaskRecord.Status.CANCELLED) continue;
    boolean tomorrow = deadline.equals(LocalDate.now(clock.withZone(zone)).plusDays(1));
    deliverReminder(user, tomorrow ? "Task deadline tomorrow" : "Task deadline",
      task.getTitle() + " is due " + (tomorrow ? "tomorrow" : "on " + deadline) + ".",
      "/tasks/" + task.getId(), "TASK_DEADLINE", "task-deadline:" + task.getId() + ":" + deadline);
   }
   for (Goal goal : goals.findAllByOwnerIdAndTargetDate(user.getId(), deadline)) {
    if (!existedAt(goal.getCreatedAt(), due) || goal.getStatus() == Goal.Status.COMPLETED) continue;
    boolean tomorrow = deadline.equals(LocalDate.now(clock.withZone(zone)).plusDays(1));
    deliverReminder(user, tomorrow ? "Goal target tomorrow" : "Goal target",
      goal.getTitle() + " reaches its target " + (tomorrow ? "tomorrow" : "on " + deadline) + ".",
      "/goals", "GOAL_DEADLINE", "goal-deadline:" + goal.getId() + ":" + deadline);
   }
  });
 }

 private void recoverScheduled(UserAccount user, ZoneId zone, Instant from, Instant through) {
  ReminderIntervals.dates(from, through, zone, 1).forEach(day -> {
   for (ScheduledActivity activity : scheduled.findPotentialOccurrences(user.getId(), false, day, ScheduledActivity.Recurrence.NONE)) {
    if (!activity.occursOn(day) || activity.isAllDay() || activity.getReminderMinutes() < 0 || activity.getStartTime() == null) continue;
    Instant start = day.atTime(activity.getStartTime()).atZone(zone).toInstant();
    Instant due = start.minusSeconds(60L * activity.getReminderMinutes());
    if (!existedAt(activity.getCreatedAt(), due) || !ReminderIntervals.contains(from, through, due)) continue;
    var state = occurrences.findByActivityIdAndOccurrenceDate(activity.getId(), day);
    if (state.map(ScheduledActivityOccurrence::getStatus).orElse(ScheduledActivity.Status.PENDING) != ScheduledActivity.Status.PENDING) continue;
    String key = "schedule-reminder:" + activity.getId() + ":" + day + ":" + activity.getReminderMinutes();
    Instant now = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
    long until = Duration.between(now, start.truncatedTo(java.time.temporal.ChronoUnit.MINUTES)).toMinutes();
    String body = until > 0 ? activity.getTitle() + " starts in " + until + (until == 1 ? " minute." : " minutes.")
      : until == 0 ? activity.getTitle() + " starts now."
      : activity.getTitle() + " was scheduled for " + day + " at " + activity.getStartTime() + ".";
    deliverReminder(user, (until < 0 ? "Scheduled earlier: " : "Upcoming: ") + activity.getTitle(), body,
      "/planner?date=" + day, "SCHEDULE_REMINDER", key);
   }
  });
 }

 private void recoverHabits(UserAccount user, ZoneId zone, Instant from, Instant through) {
  List<Habit> active = habits.findAllByOwnerIdAndPausedFalseAndArchivedFalse(user.getId());
  ReminderIntervals.dates(from, through, zone, 0).forEach(day -> {
   for (Habit habit : active) {
    if (habit.getReminderTime() == null || !existedAt(habit.getCreatedAt(), day.atTime(habit.getReminderTime()).atZone(zone).toInstant()) || !habit.scheduledOn(day)
      || !ReminderIntervals.contains(from, through, day.atTime(habit.getReminderTime()).atZone(zone).toInstant())) continue;
    if (habit.getFrequency() == Habit.Frequency.WEEKLY) {
     LocalDate monday = day.with(java.time.DayOfWeek.MONDAY);
     long completed = habitEntries.findAllByHabitIdAndEntryDateBetweenAndCompletedTrueOrderByEntryDate(habit.getId(), monday, day).size();
     if (completed >= habit.getWeeklyTarget()) continue;
    } else if (habitEntries.findByHabitIdAndEntryDate(habit.getId(), day).map(HabitEntry::isCompleted).orElse(false)) continue;
    String label = day.equals(LocalDate.now(clock.withZone(zone))) ? "Habit check-in" : "Habit check-in for " + day;
    deliverReminder(user, label, "A gentle reminder for “" + habit.getName() + "”.", "/habits",
      "HABIT_REMINDER", "habit-reminder:" + habit.getId() + ":" + day);
   }
  });
 }

 private void recoverIncompleteTasks(UserAccount user, ZoneId zone, Instant from, Instant through) {
  int interval = user.getTaskReminderMinutes();
  if (interval <= 0) return;
  Instant now = clock.instant();
  // Recurring task state has no historical snapshot. Coalesce to the latest current bucket.
  if (through.isBefore(now.minusSeconds(60L * interval))) return;
  LocalTime localNow = now.atZone(zone).toLocalTime();
  if (localNow.isBefore(LocalTime.of(8, 0)) || localNow.isAfter(LocalTime.of(22, 0))) return;
  long bucket = through.getEpochSecond() / 60 / interval;
  Instant due = Instant.ofEpochSecond(bucket * interval * 60);
  if (!ReminderIntervals.contains(from, through, due)) return;
  LocalTime dueTime = due.atZone(zone).toLocalTime();
  if (dueTime.isBefore(LocalTime.of(8, 0)) || dueTime.isAfter(LocalTime.of(22, 0))) return;
  List<TaskRecord> pending = tasks.findAllByOwnerIdAndDeletedAtIsNullAndStatusInOrderByDeadlineAsc(user.getId(),
    List.of(TaskRecord.Status.PENDING, TaskRecord.Status.IN_PROGRESS));
  if (pending.isEmpty()) return;
  String first = pending.getFirst().getTitle();
  String body = pending.size() == 1 ? "Still incomplete: “" + first + "”."
    : "You have " + pending.size() + " incomplete tasks. Next up: “" + first + "”.";
  deliverReminder(user, "A gentle task reminder", body, "/tasks", "TASK_REMINDER",
    "incomplete-reminder:" + interval + ":" + bucket);
 }
}
