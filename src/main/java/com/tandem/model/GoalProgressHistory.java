package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="goal_progress_history") public class GoalProgressHistory{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) @JoinColumn(name="goal_id",nullable=false) private Goal goal;
 @ManyToOne(optional=false) @JoinColumn(name="actor_id",nullable=false) private UserAccount actor;
 @Column(name="previous_progress",nullable=false) private int previousProgress;
 @Column(name="new_progress",nullable=false) private int newProgress;
 @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 protected GoalProgressHistory(){}public GoalProgressHistory(Goal goal,UserAccount actor,int before,int after){this.goal=goal;this.actor=actor;this.previousProgress=before;this.newProgress=after;}
 public Long getId(){return id;}public Goal getGoal(){return goal;}public UserAccount getActor(){return actor;}public int getPreviousProgress(){return previousProgress;}public int getNewProgress(){return newProgress;}public Instant getCreatedAt(){return createdAt;}
}
