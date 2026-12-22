package com.tandem.model;

import jakarta.persistence.*;
import java.time.*;

@Entity @org.hibernate.annotations.DynamicUpdate @Table(name="tasks")
public class TaskRecord {
    public enum Status { PENDING, IN_PROGRESS, COMPLETED, CANCELLED }
    public enum Priority { LOW, MEDIUM, HIGH, CRITICAL }
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();

    @Column(nullable=false, length=160) private String title;
    @Column(length=2000) private String description;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="owner_id",nullable=false) private UserAccount owner;
    @Column(nullable=false,length=60) private String category="Other";
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private Priority priority=Priority.MEDIUM;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Status status=Status.PENDING;
    @Column(name="deadline") private LocalDate deadline;
    @Column(name="deadline_time") private LocalTime deadlineTime;
    @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
    @Column(name="updated_at",nullable=false) private Instant updatedAt=Instant.now();
    @Column(name="completed_at") private Instant completedAt;
    @Column(name="deleted_at") private Instant deletedAt;
    @Column(name="hidden_from_members",nullable=false) private boolean hiddenFromMembers=false;
    @Column(name="estimated_minutes") private Integer estimatedMinutes;
    @Column(name="actual_minutes",nullable=false) private int actualMinutes=0;
    @Column(name="actual_seconds_remainder",nullable=false) private int actualSecondsRemainder=0;
    @PreUpdate void touch(){updatedAt=Instant.now();}
    public boolean isOverdue(ZoneId zone){return deadline!=null && deadline.isBefore(LocalDate.now(zone)) && status!=Status.COMPLETED && status!=Status.CANCELLED;}
    public Long getId(){return id;} public String getTitle(){return title;} public void setTitle(String v){title=v;}
    public String getDescription(){return description;} public void setDescription(String v){description=v;}
    public UserAccount getOwner(){return owner;} public void setOwner(UserAccount v){owner=v;}
    public String getCategory(){return category;} public void setCategory(String v){category=v;}
    public Priority getPriority(){return priority;} public void setPriority(Priority v){priority=v;}
    public Status getStatus(){return status;} public void setStatus(Status v){status=v; if(v==Status.COMPLETED)completedAt=Instant.now(); else completedAt=null;}
    public LocalDate getDeadline(){return deadline;} public void setDeadline(LocalDate v){deadline=v; if(v==null)deadlineTime=null;}
    public LocalTime getDeadlineTime(){return deadlineTime;} public void setDeadlineTime(LocalTime v){deadlineTime=deadline==null?null:v;}
    public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
    public Instant getCompletedAt(){return completedAt;}
    public Integer getEstimatedMinutes(){return estimatedMinutes;}public void setEstimatedMinutes(Integer value){if(value!=null&&(value<1||value>14400))throw new IllegalArgumentException("Estimated minutes must be from 1 to 14,400.");estimatedMinutes=value;}
    public int getActualMinutes(){return actualMinutes;}public int getActualSecondsRemainder(){return actualSecondsRemainder;}
    public Instant getDeletedAt(){return deletedAt;} public void softDelete(){deletedAt=Instant.now();} public void restore(){deletedAt=null;}
    public boolean isHiddenFromMembers(){return hiddenFromMembers;} public void setHiddenFromMembers(boolean value){hiddenFromMembers=value;}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
