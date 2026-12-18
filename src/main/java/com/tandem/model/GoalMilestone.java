package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;import java.time.LocalDate;
@Entity @Table(name="goal_milestones") public class GoalMilestone{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) @JoinColumn(name="goal_id",nullable=false) private Goal goal;
 @Column(nullable=false,length=160) private String title;
 @Column(length=1000) private String description;
 @Column(name="target_date") private LocalDate targetDate;
 @Column(nullable=false) private boolean completed=false;
 @ManyToOne @JoinColumn(name="completed_by") private UserAccount completedBy;
 @Column(name="completed_at") private Instant completedAt;
 @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 protected GoalMilestone(){} public GoalMilestone(Goal goal,String title,String description,LocalDate targetDate){this.goal=goal;this.title=title;this.description=description;this.targetDate=targetDate;}
 public Long getId(){return id;}public Goal getGoal(){return goal;}public String getTitle(){return title;}public String getDescription(){return description;}public LocalDate getTargetDate(){return targetDate;}public boolean isCompleted(){return completed;}public UserAccount getCompletedBy(){return completedBy;}public Instant getCompletedAt(){return completedAt;}public void complete(UserAccount user){completed=true;completedBy=user;completedAt=Instant.now();}
 public void replaceDetails(String title,String description,LocalDate targetDate){this.title=title.trim();this.description=description;this.targetDate=targetDate;}
}
