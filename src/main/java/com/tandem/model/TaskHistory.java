package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="task_history") public class TaskHistory{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) @JoinColumn(name="task_id",nullable=false) private TaskRecord task;
 @ManyToOne(optional=false) @JoinColumn(name="actor_id",nullable=false) private UserAccount actor;
 @Column(nullable=false,length=40) private String action;
 @Column(name="old_value",length=200) private String oldValue;
 @Column(name="new_value",length=200) private String newValue;
 @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 protected TaskHistory(){} public TaskHistory(TaskRecord task,UserAccount actor,String action,String oldValue,String newValue){this.task=task;this.actor=actor;this.action=action;this.oldValue=oldValue;this.newValue=newValue;}
 public Long getId(){return id;}public UserAccount getActor(){return actor;}public String getAction(){return action;}public String getOldValue(){return oldValue;}public String getNewValue(){return newValue;}public Instant getCreatedAt(){return createdAt;}
}
