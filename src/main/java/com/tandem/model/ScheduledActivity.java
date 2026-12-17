package com.tandem.model;

import jakarta.persistence.*;
import java.time.*;

@Entity @Table(name="scheduled_activities")
public class ScheduledActivity {
    public enum Recurrence { NONE, DAILY, WEEKDAYS, WEEKENDS, WEEKLY, CUSTOM }
    public enum Status { PENDING, IN_PROGRESS, COMPLETED, SKIPPED }
    public static final int NO_REMINDER=-1;
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();

    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="owner_id",nullable=false) private UserAccount owner;
    @Column(nullable=false,length=160) private String title;
    @Column(length=2000) private String description;
    @Column(name="activity_date",nullable=false) private LocalDate activityDate;
    @Column(name="start_time") private LocalTime startTime;
    @Column(name="end_time") private LocalTime endTime;
    @Column(name="all_day",nullable=false) private boolean allDay;
    @Column(nullable=false,length=60) private String category="Personal";
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private TaskRecord.Priority priority=TaskRecord.Priority.MEDIUM;
    @Column(columnDefinition="text") private String notes;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="task_id") private TaskRecord task;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="goal_id") private Goal goal;
    @Enumerated(EnumType.STRING) @Column(name="recurrence_type",nullable=false,length=20) private Recurrence recurrence=Recurrence.NONE;
    @Column(name="recurrence_days",length=32) private String recurrenceDays;
    @Column(name="recurrence_until") private LocalDate recurrenceUntil;
    @Column(name="reminder_minutes",nullable=false) private int reminderMinutes=NO_REMINDER;
    @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
    @Column(name="updated_at",nullable=false) private Instant updatedAt=Instant.now();
    protected ScheduledActivity(){}
    public ScheduledActivity(UserAccount owner,String title,String description,LocalDate activityDate,LocalTime startTime,LocalTime endTime,boolean allDay,String category,TaskRecord.Priority priority,String notes,TaskRecord task,Goal goal,Recurrence recurrence,String recurrenceDays,LocalDate recurrenceUntil,int reminderMinutes){this.owner=owner;update(title,description,activityDate,startTime,endTime,allDay,category,priority,notes,task,goal,recurrence,recurrenceDays,recurrenceUntil,reminderMinutes);}
    @PreUpdate void touch(){updatedAt=Instant.now();}
    public void update(String title,String description,LocalDate activityDate,LocalTime startTime,LocalTime endTime,boolean allDay,String category,TaskRecord.Priority priority,String notes,TaskRecord task,Goal goal,Recurrence recurrence,String recurrenceDays,LocalDate recurrenceUntil,int reminderMinutes){this.title=title;this.description=description;this.activityDate=activityDate;this.startTime=allDay?null:startTime;this.endTime=allDay?null:endTime;this.allDay=allDay;this.category=category;this.priority=priority==null?TaskRecord.Priority.MEDIUM:priority;this.notes=notes;this.task=task;this.goal=goal;this.recurrence=recurrence==null?Recurrence.NONE:recurrence;this.recurrenceDays=recurrenceDays;this.recurrenceUntil=recurrenceUntil;this.reminderMinutes=reminderMinutes;}
    public boolean occursOn(LocalDate date){if(date.isBefore(activityDate)||(recurrenceUntil!=null&&date.isAfter(recurrenceUntil)))return false;if(date.equals(activityDate)||recurrence==Recurrence.NONE)return date.equals(activityDate);return switch(recurrence){case DAILY->true;case WEEKDAYS->date.getDayOfWeek().getValue()<=5;case WEEKENDS->date.getDayOfWeek().getValue()>=6;case WEEKLY->date.getDayOfWeek()==activityDate.getDayOfWeek();case CUSTOM->recurrenceDays!=null&&java.util.Arrays.stream(recurrenceDays.split(",")).anyMatch(d->d.equals(date.getDayOfWeek().name()));case NONE->false;};}
    public int getDurationMinutes(){return allDay||startTime==null||endTime==null?0:(int)Duration.between(startTime,endTime).toMinutes();}
    public Long getId(){return id;}public UserAccount getOwner(){return owner;}public String getTitle(){return title;}public String getDescription(){return description;}public LocalDate getActivityDate(){return activityDate;}public LocalTime getStartTime(){return startTime;}public LocalTime getEndTime(){return endTime;}public boolean isAllDay(){return allDay;}public String getCategory(){return category;}public TaskRecord.Priority getPriority(){return priority;}public String getNotes(){return notes;}public TaskRecord getTask(){return task;}public Goal getGoal(){return goal;}public Recurrence getRecurrence(){return recurrence;}public String getRecurrenceDays(){return recurrenceDays;}public LocalDate getRecurrenceUntil(){return recurrenceUntil;}public int getReminderMinutes(){return reminderMinutes;}public Instant getCreatedAt(){return createdAt;}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
