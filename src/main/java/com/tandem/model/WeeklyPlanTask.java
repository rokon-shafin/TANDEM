package com.tandem.model;
import jakarta.persistence.*;import java.time.LocalDate;
@Entity @Table(name="weekly_plan_tasks",uniqueConstraints=@UniqueConstraint(columnNames={"weekly_plan_id","task_id"})) public class WeeklyPlanTask{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;@ManyToOne(optional=false) @JoinColumn(name="weekly_plan_id",nullable=false) private WeeklyPlan weeklyPlan;@ManyToOne(optional=false) @JoinColumn(name="task_id",nullable=false) private TaskRecord task;@Column(name="planned_day",nullable=false) private LocalDate plannedDay;
 protected WeeklyPlanTask(){}public WeeklyPlanTask(WeeklyPlan plan,TaskRecord task,LocalDate day){weeklyPlan=plan;this.task=task;plannedDay=day;}public Long getId(){return id;}public WeeklyPlan getWeeklyPlan(){return weeklyPlan;}public TaskRecord getTask(){return task;}public LocalDate getPlannedDay(){return plannedDay;}public void reschedule(LocalDate day){plannedDay=day;}
}
