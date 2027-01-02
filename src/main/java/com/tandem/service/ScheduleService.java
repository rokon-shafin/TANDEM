package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;

@Service
public class ScheduleService {
    public record DayItem(ScheduledActivity activity,LocalDate occurrenceDate,ScheduledActivity.Status status,boolean conflict,boolean overdue){}
    public record Suggestion(TaskRecord task,LocalDate date,LocalTime start,LocalTime end,String reason){}
    private final ScheduledActivityRepository activities; private final ScheduledActivityOccurrenceRepository occurrences; private final TaskRepository tasks; private final GoalRepository goals;
    private final MemberDataVisibilityService visibility;
    private final AccountabilityService accountability;
    public ScheduleService(ScheduledActivityRepository activities,ScheduledActivityOccurrenceRepository occurrences,TaskRepository tasks,GoalRepository goals,MemberDataVisibilityService visibility,AccountabilityService accountability){this.activities=activities;this.occurrences=occurrences;this.tasks=tasks;this.goals=goals;this.visibility=visibility;this.accountability=accountability;}
    @Transactional(readOnly = true)
    public List<DayItem> day(UserAccount viewer, LocalDate date) {
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        List<ScheduledActivity> items = activities.findPotentialOccurrences(viewer.getId(), admin, date,
                ScheduledActivity.Recurrence.NONE).stream().filter(a -> a.occursOn(date))
                .sorted(Comparator.comparing(ScheduledActivity::isAllDay).reversed()
                    .thenComparing(ScheduledActivity::getStartTime, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
        return dayItems(items, viewer, date);
    }

    /**
     * One owner's planner day only, for a permitted viewer selecting that
     * member. Unlike {@link #day} this never mixes in other owners' items
     * the owner happens to be able to see.
     */
    @Transactional(readOnly = true)
    public List<DayItem> dayForOwner(UserAccount owner, LocalDate date) {
        List<ScheduledActivity> items = activities.findAllForOwner(owner.getId()).stream()
                .filter(a -> a.occursOn(date))
                .sorted(Comparator.comparing(ScheduledActivity::isAllDay).reversed()
                    .thenComparing(ScheduledActivity::getStartTime, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
        return dayItems(items, owner, date);
    }

    private List<DayItem> dayItems(List<ScheduledActivity> items, UserAccount zoneOwner, LocalDate date) {
        Map<Long, ScheduledActivityOccurrence> saved = new HashMap<>();
        if (!items.isEmpty()) {
            occurrences.findAllByActivityIdInAndOccurrenceDate(items.stream().map(ScheduledActivity::getId).toList(), date)
                    .forEach(o -> saved.put(o.getActivity().getId(), o));
        }
        Set<Long> conflicts = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            for (int j = i + 1; j < items.size(); j++) {
                if (items.get(i).getOwner().getId().equals(items.get(j).getOwner().getId())
                        && overlaps(items.get(i), items.get(j))) {
                    conflicts.add(items.get(i).getId());
                    conflicts.add(items.get(j).getId());
                }
            }
        }
        Instant now = Instant.now();
        ZoneId zone = ZoneId.of(zoneOwner.getTimezone());
        return items.stream().map(activity -> {
            var occurrence = saved.get(activity.getId());
            var status = occurrence == null ? ScheduledActivity.Status.PENDING : occurrence.getStatus();
            var timing = ScheduleTiming.at(activity, date, status, now, zone);
            return new DayItem(activity, date, timing.status(), conflicts.contains(activity.getId()), timing.overdue());
        }).toList();
    }

    @Transactional public ScheduledActivity create(UserAccount owner,String title,String description,LocalDate date,LocalTime start,LocalTime end,boolean allDay,String category,TaskRecord.Priority priority,String notes,Long taskId,Long goalId,ScheduledActivity.Recurrence recurrence,String dayNames,LocalDate until,int reminder){return create(owner,owner,title,description,date,start,end,allDay,category,priority,notes,taskId,goalId,recurrence,dayNames,until,reminder);}
    @Transactional public ScheduledActivity create(UserAccount owner,UserAccount actor,String title,String description,LocalDate date,LocalTime start,LocalTime end,boolean allDay,String category,TaskRecord.Priority priority,String notes,Long taskId,Long goalId,ScheduledActivity.Recurrence recurrence,String dayNames,LocalDate until,int reminder){require(owner,actor,MemberDataVisibilityService.Operation.CREATE);validate(title,date,start,end,allDay,category,recurrence,dayNames,until,reminder);TaskRecord task=taskId==null?null:accessibleTask(taskId,actor);Goal goal=goalId==null?null:accessibleGoal(goalId,actor);ScheduledActivity activity=new ScheduledActivity(owner,title.trim(),description,date,start,end,allDay,category.trim(),priority,notes,task,goal,recurrence,normalizeDays(dayNames),until,reminder);checkConflicts(activity,owner,null);ScheduledActivity saved=activities.save(activity);accountability.scheduleForActivity(saved,date);return saved;}
    @Transactional public void update(Long id,UserAccount actor,String title,String description,LocalDate date,LocalTime start,LocalTime end,boolean allDay,String category,TaskRecord.Priority priority,String notes,Long taskId,Long goalId,ScheduledActivity.Recurrence recurrence,String dayNames,LocalDate until,int reminder){ScheduledActivity a=activities.findById(id).orElseThrow();require(a.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);validate(title,date,start,end,allDay,category,recurrence,dayNames,until,reminder);TaskRecord task=taskId==null?null:accessibleTask(taskId,actor);Goal goal=goalId==null?null:accessibleGoal(goalId,actor);ScheduledActivity candidate=new ScheduledActivity(a.getOwner(),title.trim(),description,date,start,end,allDay,category.trim(),priority,notes,task,goal,recurrence,normalizeDays(dayNames),until,reminder);checkConflicts(candidate,a.getOwner(),id);a.update(title.trim(),description,date,start,end,allDay,category.trim(),priority,notes,task,goal,recurrence,normalizeDays(dayNames),until,reminder);accountability.syncActivity(a);}
    @Transactional public ScheduledActivity duplicate(Long id,UserAccount actor,LocalDate date){ScheduledActivity source=activities.findById(id).orElseThrow();require(source.getOwner(),actor,MemberDataVisibilityService.Operation.CREATE);ScheduledActivity copy=new ScheduledActivity(source.getOwner(),source.getTitle(),source.getDescription(),date,source.getStartTime(),source.getEndTime(),source.isAllDay(),source.getCategory(),source.getPriority(),source.getNotes(),source.getTask(),source.getGoal(),ScheduledActivity.Recurrence.NONE,null,null,source.getReminderMinutes());checkConflicts(copy,source.getOwner(),null);ScheduledActivity saved=activities.save(copy);accountability.scheduleForActivity(saved,date);return saved;}
    @Transactional public void status(Long id,UserAccount actor,LocalDate date,ScheduledActivity.Status status){ScheduledActivity a=activities.findById(id).orElseThrow();require(a.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);if(!a.occursOn(date))throw new IllegalArgumentException("This activity does not occur on that date.");ScheduledActivityOccurrence saved=occurrences.findByActivityIdAndOccurrenceDate(id,date).orElseGet(()->new ScheduledActivityOccurrence(a,date,status));var previous=saved.getStatus();saved.setStatus(status);occurrences.save(saved);if(status==ScheduledActivity.Status.PENDING && (previous==ScheduledActivity.Status.COMPLETED || previous==ScheduledActivity.Status.SKIPPED)) accountability.activityReopened(a,date,previous);else accountability.activityStatus(a,date,status);}
    @Transactional(readOnly = true)
    public List<Suggestion> suggestions(UserAccount user, LocalDate date) {
        List<ScheduledActivity> scheduled = activities.findPotentialOccurrences(user.getId(), false, date,
                ScheduledActivity.Recurrence.NONE).stream().filter(a -> a.occursOn(date)).toList();
        Set<Long> alreadyScheduled = new HashSet<>();
        scheduled.stream().filter(a -> a.getTask() != null).forEach(a -> alreadyScheduled.add(a.getTask().getId()));
        List<ScheduleSlots.Busy> busy = new ArrayList<>();
        scheduled.forEach(a -> busy.add(new ScheduleSlots.Busy(a.getStartTime(), a.getEndTime(), a.isAllDay())));
        List<TaskRecord> open = tasks.findVisibleTo(user.getId(), false).stream()
                .filter(t -> t.getOwner().getId().equals(user.getId()))
                .filter(t -> t.getStatus() == TaskRecord.Status.PENDING || t.getStatus() == TaskRecord.Status.IN_PROGRESS)
                .filter(t -> !alreadyScheduled.contains(t.getId()))
                .sorted(Comparator.comparingInt((TaskRecord t) -> t.getPriority().ordinal()).reversed()
                        .thenComparing(TaskRecord::getDeadline, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(TaskRecord::getCreatedAt)).toList();
        List<Suggestion> result = new ArrayList<>();
        LocalDate today = LocalDate.now(ZoneId.of(user.getTimezone()));
        for (TaskRecord task : open) {
            if (result.size() >= 8) break;
            int minutes = Math.min(task.getEstimatedMinutes() == null ? 30 : task.getEstimatedMinutes(), 240);
            var available = ScheduleSlots.firstAvailable(busy, minutes);
            if (available.isEmpty()) continue;
            var slot = available.get();
            String reason = task.getPriority().name() + " priority"
                    + (task.getDeadline() == null ? "" : task.getDeadline().isBefore(today)
                        ? " · overdue" : " · due " + task.getDeadline()) + " · " + minutes + " min";
            result.add(new Suggestion(task, date, slot.start(), slot.end(), reason));
            busy.add(new ScheduleSlots.Busy(slot.start(), slot.end(), false));
        }
        return result;
    }

    /** Materialize upcoming recurring commitments even when the planner is not opened. */
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 3_600_000)
    @Transactional
    public void materializeRecurringAccountability() {
        for (ScheduledActivity activity : activities.findRecurring(ScheduledActivity.Recurrence.NONE)) {
            LocalDate today = LocalDate.now(ZoneId.of(activity.getOwner().getTimezone()));
            for (int offset = 0; offset < 8; offset++) {
                LocalDate date = today.plusDays(offset);
                if (activity.occursOn(date)) accountability.scheduleForActivity(activity, date);
            }
        }
    }

    @Transactional public ScheduledActivity approveSuggestion(UserAccount user,Long taskId,LocalDate date,LocalTime start,LocalTime end){TaskRecord task=accessibleTask(taskId,user);return create(user,task.getTitle(),task.getDescription(),date,start,end,false,task.getCategory(),task.getPriority(),"Suggested based on priority, deadline, and available time.",taskId,null,ScheduledActivity.Recurrence.NONE,null,null,ScheduledActivity.NO_REMINDER);}
    @Transactional public void delete(Long id,UserAccount actor){ScheduledActivity a=activities.findById(id).orElseThrow();requireDelete(a.getOwner(),actor,"PLANNER");accountability.cancelActivity(id);activities.delete(a);}
    @Transactional public List<ScheduledActivity> todayFor(UserAccount owner,LocalDate day){return activities.findPotentialOccurrences(owner.getId(),false,day,ScheduledActivity.Recurrence.NONE).stream().filter(a->a.occursOn(day)).toList();}
    private TaskRecord accessibleTask(Long id,UserAccount actor){TaskRecord t=tasks.findWithOwnerById(id).filter(x->x.getDeletedAt()==null).orElseThrow();if(!visibility.mayView(t.getOwner(),actor,"TASKS",!t.isHiddenFromMembers()))throw new AccessDeniedException("That task is hidden.");return t;}
    private Goal accessibleGoal(Long id,UserAccount actor){Goal g=goals.findWithOwnerById(id).filter(x->x.getDeletedAt()==null).orElseThrow();if(!visibility.mayView(g.getOwner(),actor,"GOALS",g.isShared()&&!g.isHiddenFromMembers()))throw new AccessDeniedException("That goal is private.");return g;}
    private void require(UserAccount owner,UserAccount actor,MemberDataVisibilityService.Operation operation){if(!visibility.allows(owner,actor,"PLANNER",operation))throw new AccessDeniedException("This planner operation is not allowed for your account.");}
    private void checkConflicts(ScheduledActivity candidate,UserAccount owner,Long exclude){List<ScheduledActivity> existing=activities.findAllForOwner(owner.getId());for(ScheduledActivity other:existing){if(exclude!=null && Objects.equals(other.getId(),exclude))continue;LocalDate from=candidate.getActivityDate().isAfter(other.getActivityDate())?candidate.getActivityDate():other.getActivityDate();LocalDate candidateEnd=repeatEnd(candidate),otherEnd=repeatEnd(other);LocalDate until=candidateEnd.isBefore(otherEnd)?candidateEnd:otherEnd;if(from.isAfter(until))continue;LocalDate probeEnd=until.isAfter(from.plusDays(13))?from.plusDays(13):until;for(LocalDate day=from;!day.isAfter(probeEnd);day=day.plusDays(1))if(candidate.occursOn(day)&&other.occursOn(day)&&overlaps(candidate,other))throw new IllegalArgumentException("Schedule conflict on "+day+" with “"+other.getTitle()+"”. Choose another time before saving.");}}
    private LocalDate repeatEnd(ScheduledActivity activity){if(activity.getRecurrence()==ScheduledActivity.Recurrence.NONE)return activity.getActivityDate();return activity.getRecurrenceUntil()==null?LocalDate.MAX:activity.getRecurrenceUntil();}
    private boolean overlaps(ScheduledActivity a,ScheduledActivity b){if(a.isAllDay()||b.isAllDay())return false;return a.getStartTime().isBefore(b.getEndTime())&&b.getStartTime().isBefore(a.getEndTime());}
    private boolean overlapsAt(ScheduledActivity activity,LocalTime start,LocalTime end){return activity.isAllDay()||start.isBefore(activity.getEndTime())&&activity.getStartTime().isBefore(end);}
    private void validate(String title,LocalDate date,LocalTime start,LocalTime end,boolean allDay,String category,ScheduledActivity.Recurrence recurrence,String days,LocalDate until,int reminder){if(title==null||title.isBlank()||title.length()>160||category==null||category.isBlank()||category.length()>60||date==null||!allDay&&(start==null||end==null||!end.isAfter(start)))throw new IllegalArgumentException("Add a title, category, date, and valid start and end times.");if(recurrence==ScheduledActivity.Recurrence.CUSTOM&&normalizeDays(days)==null)throw new IllegalArgumentException("Select at least one weekday for custom recurrence.");if(until!=null&&(until.isBefore(date)||until.isAfter(date.plusYears(5))))throw new IllegalArgumentException("Choose a recurrence end date within five years.");if(reminder<-1||reminder>24*60)throw new IllegalArgumentException("Choose a reminder between 0 and 1440 minutes before.");}
    private String normalizeDays(String days){if(days==null||days.isBlank())return null;Set<String> result=new TreeSet<>();for(String d:days.split(",")){try{result.add(DayOfWeek.valueOf(d.trim()).name());}catch(IllegalArgumentException ex){throw new IllegalArgumentException("Choose valid weekdays.");}}return String.join(",",result);}
 private void requireDelete(UserAccount owner,UserAccount actor,String module){if(visibility==null?actor.getRole()!=UserAccount.Role.MASTER_ADMIN:!visibility.allowsDeleteWhenExplicitlyGranted(owner,actor,module))throw new org.springframework.security.access.AccessDeniedException("Delete access must be granted by an administrator.");}
}
