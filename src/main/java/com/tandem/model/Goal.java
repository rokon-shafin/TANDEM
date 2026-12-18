package com.tandem.model;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="goals") public class Goal{
 public enum ProgressMode{MANUAL,MILESTONES} public enum GoalType{DAILY,WEEKLY,MONTHLY,QUARTERLY,YEARLY,LONG_TERM,CUSTOM} public enum Status{ACTIVE,COMPLETED,PAUSED}
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();

 @Column(nullable=false,length=160) String title;
 @Column(length=2000) String description;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="owner_id",nullable=false) UserAccount owner;
 @Column(nullable=false) boolean shared=false;
 @Enumerated(EnumType.STRING) @Column(name="goal_type",nullable=false,length=20) GoalType goalType=GoalType.CUSTOM;
 @Column(name="start_date",nullable=false) LocalDate startDate=LocalDate.now();
 @Column(name="target_date") LocalDate targetDate;
 @Column(nullable=false,length=60) String category="Personal";
 @Column(nullable=false) int progress=0;
 @Enumerated(EnumType.STRING) @Column(name="progress_mode",nullable=false,length=16) ProgressMode progressMode=ProgressMode.MANUAL;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) Status status=Status.ACTIVE;
 @Column(name="created_at",nullable=false) Instant createdAt=Instant.now();
 @Column(name="hidden_from_members",nullable=false) boolean hiddenFromMembers=false;
 @Column(name="deleted_at") Instant deletedAt;
 public Long getId(){return id;} public String getTitle(){return title;} public void setTitle(String v){title=v;} public String getDescription(){return description;} public void setDescription(String v){description=v;} public UserAccount getOwner(){return owner;} public void setOwner(UserAccount v){owner=v;} public boolean isShared(){return shared;} public void setShared(boolean v){shared=v;} public GoalType getGoalType(){return goalType;} public void setGoalType(GoalType v){goalType=v;} public LocalDate getTargetDate(){return targetDate;} public void setTargetDate(LocalDate v){targetDate=v;} public String getCategory(){return category;} public void setCategory(String v){category=v;} public ProgressMode getProgressMode(){return progressMode;} public void setProgressMode(ProgressMode mode){progressMode=java.util.Objects.requireNonNull(mode);} public int getProgress(){return progress;} public void setProgress(int v){progress=v;} public Status getStatus(){return status;} public void setStatus(Status v){status=v;} public Instant getCreatedAt(){return createdAt;} public LocalDate getStartDate(){return startDate;} public boolean isHiddenFromMembers(){return hiddenFromMembers;} public void setHiddenFromMembers(boolean v){hiddenFromMembers=v;} public Instant getDeletedAt(){return deletedAt;} public void softDelete(){deletedAt=Instant.now();} public void restore(){deletedAt=null;}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
