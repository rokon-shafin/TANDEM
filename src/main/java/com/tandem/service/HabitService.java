package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;

@Service public class HabitService {
    public record HabitView(Habit habit,Set<LocalDate> completedDays,int currentStreak,int longestStreak,int weekCount,int completionPercent){}
    private final HabitRepository habits;private final HabitEntryRepository entries;private final AuditLogRepository audit;private final MemberDataVisibilityService visibility;
    public HabitService(HabitRepository habits,HabitEntryRepository entries,AuditLogRepository audit){this(habits,entries,audit,null);}
    @org.springframework.beans.factory.annotation.Autowired public HabitService(HabitRepository habits,HabitEntryRepository entries,AuditLogRepository audit,MemberDataVisibilityService visibility){this.habits=habits;this.entries=entries;this.audit=audit;this.visibility=visibility;}
    @Transactional(readOnly=true) public List<HabitView> list(UserAccount viewer){
        LocalDate today=LocalDate.now(ZoneId.of(viewer.getTimezone())),week=today.with(DayOfWeek.MONDAY);List<HabitView> result=new ArrayList<>();
        List<Habit> recordsToShow=habits.findVisibleTo(viewer.getId(),viewer.getRole()==UserAccount.Role.MASTER_ADMIN);
        for(Habit habit:recordsToShow){
            List<HabitEntry> records=entries.findAllByHabitIdAndEntryDateBetweenOrderByEntryDate(habit.getId(),habit.getStartDate(),today);
            Set<LocalDate> completed=new HashSet<>();records.stream().filter(HabitEntry::isCompleted).forEach(e->completed.add(e.getEntryDate()));
            int current=habit.getFrequency()==Habit.Frequency.WEEKLY?weeklyStreak(habit,completed,week):dayStreak(habit,completed,today);
            int longest=habit.getFrequency()==Habit.Frequency.WEEKLY?longestWeekly(habit,completed,week):longestDaily(habit,completed,today);
            int weekCount=(int)records.stream().filter(HabitEntry::isCompleted).filter(e->!e.getEntryDate().isBefore(week)).count();
            int percent=Math.min(100,weekCount*100/habit.getWeeklyTarget());
            result.add(new HabitView(habit,Set.copyOf(completed),current,longest,weekCount,percent));
        }
        return result;
    }
    private int dayStreak(Habit habit,Set<LocalDate> completed,LocalDate today){int streak=0;LocalDate cursor=completed.contains(today)?today:today.minusDays(1);while(!cursor.isBefore(habit.getStartDate())){if(!habit.scheduledOn(cursor)){cursor=cursor.minusDays(1);continue;}if(!completed.contains(cursor))break;streak++;cursor=cursor.minusDays(1);}return streak;}
    private int longestDaily(Habit habit,Set<LocalDate> completed,LocalDate today){int current=0,longest=0;for(LocalDate date=habit.getStartDate();!date.isAfter(today);date=date.plusDays(1)){if(!habit.scheduledOn(date))continue;if(completed.contains(date)){current++;longest=Math.max(longest,current);}else current=0;}return longest;}
    private int weeklyStreak(Habit habit,Set<LocalDate> completed,LocalDate currentWeek){LocalDate week=currentWeek;if(countWeek(completed,week)<habit.getWeeklyTarget())week=week.minusWeeks(1);int streak=0;while(!week.isBefore(habit.getStartDate().with(DayOfWeek.MONDAY))&&countWeek(completed,week)>=habit.getWeeklyTarget()){streak++;week=week.minusWeeks(1);}return streak;}
    private int longestWeekly(Habit habit,Set<LocalDate> completed,LocalDate through){int current=0,longest=0;for(LocalDate week=habit.getStartDate().with(DayOfWeek.MONDAY);!week.isAfter(through);week=week.plusWeeks(1)){if(countWeek(completed,week)>=habit.getWeeklyTarget()){current++;longest=Math.max(longest,current);}else current=0;}return longest;}
    private int countWeek(Set<LocalDate> dates,LocalDate monday){int count=0;LocalDate end=monday.plusDays(6);for(LocalDate date:dates)if(!date.isBefore(monday)&&!date.isAfter(end))count++;return count;}
    @Transactional public Habit create(UserAccount owner,String name,String description,String category,Habit.Frequency frequency,List<String> days,int target,LocalDate start,LocalTime reminder){require(owner,owner,MemberDataVisibilityService.Operation.CREATE);validate(name,category,frequency,days,target);return habits.save(new Habit(owner,name.trim(),description,category.trim(),frequency,normalizeDays(days),target,start==null?LocalDate.now(ZoneId.of(owner.getTimezone())):start,reminder));}
    @Transactional public void edit(Long id,UserAccount actor,String name,String description,String category,Habit.Frequency frequency,List<String> days,int target,LocalDate start,LocalTime reminder){Habit h=habits.findById(id).orElseThrow();require(h.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);validate(name,category,frequency,days,target);h.update(name.trim(),description,category.trim(),frequency,normalizeDays(days),target,start,reminder);}
    @Transactional public void toggle(Long id,UserAccount actor,LocalDate date,String note){Habit h=habits.findById(id).orElseThrow();require(h.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);if(!h.scheduledOn(date)||date.isAfter(LocalDate.now(ZoneId.of(actor.getTimezone()))))throw new IllegalArgumentException("This habit cannot be checked on that date.");HabitEntry entry=entries.findByHabitIdAndEntryDate(id,date).orElse(null);if(entry==null)entries.save(new HabitEntry(h,date,note));else entry.toggle();}
    @Transactional public void pause(Long id,UserAccount actor,boolean paused){Habit h=habits.findById(id).orElseThrow();require(h.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);h.setPaused(paused);}
    @Transactional public void archive(Long id,UserAccount actor,boolean archived){Habit h=habits.findById(id).orElseThrow();require(h.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);h.setArchived(archived);}
    @Transactional public void delete(Long id,UserAccount actor,String reason){Habit h=habits.findById(id).orElseThrow();requireDelete(h.getOwner(),actor,"HABITS");audit.save(new AuditLog(actor,h.getOwner(),"HABIT",id,"DELETE",h.getName(),"removed",reason));habits.delete(h);}
    private void require(UserAccount owner,UserAccount actor,MemberDataVisibilityService.Operation operation){boolean allowed=visibility==null?(actor.getRole()==UserAccount.Role.MASTER_ADMIN||owner.getId().equals(actor.getId())):visibility.allows(owner,actor,"HABITS",operation);if(!allowed)throw new AccessDeniedException("This habit operation is not allowed for your account.");}
    private void validate(String name,String category,Habit.Frequency frequency,List<String> days,int target){if(name==null||name.isBlank()||name.length()>120||category==null||category.isBlank()||category.length()>60||frequency==null||target<1||target>7)throw new IllegalArgumentException("Enter a habit name and a weekly target from 1 to 7.");if(frequency==Habit.Frequency.SELECTED_DAYS&&normalizeDays(days)==null)throw new IllegalArgumentException("Select at least one weekday.");}
    private String normalizeDays(List<String> values){if(values==null||values.isEmpty())return null;TreeSet<String> days=new TreeSet<>();for(String d:values)try{days.add(DayOfWeek.valueOf(d).name());}catch(Exception e){throw new IllegalArgumentException("Choose valid weekdays.");}return String.join(",",days);}
 private void requireDelete(UserAccount owner,UserAccount actor,String module){if(visibility==null?actor.getRole()!=UserAccount.Role.MASTER_ADMIN:!visibility.allowsDeleteWhenExplicitlyGranted(owner,actor,module))throw new org.springframework.security.access.AccessDeniedException("Delete access must be granted by an administrator.");}
}
