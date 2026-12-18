package com.tandem.model;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="scheduled_activity_occurrences",uniqueConstraints=@UniqueConstraint(columnNames={"scheduled_activity_id","occurrence_date"}))
public class ScheduledActivityOccurrence{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;@ManyToOne(optional=false) @JoinColumn(name="scheduled_activity_id",nullable=false) private ScheduledActivity activity;@Column(name="occurrence_date",nullable=false) private LocalDate occurrenceDate;@Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private ScheduledActivity.Status status;@Column(name="completed_at") private Instant completedAt;
 protected ScheduledActivityOccurrence(){}public ScheduledActivityOccurrence(ScheduledActivity a,LocalDate date,ScheduledActivity.Status status){activity=a;occurrenceDate=date;this.status=status;if(status==ScheduledActivity.Status.COMPLETED)completedAt=Instant.now();}
 public Long getId(){return id;}public ScheduledActivity getActivity(){return activity;}public LocalDate getOccurrenceDate(){return occurrenceDate;}public ScheduledActivity.Status getStatus(){return status;}public Instant getCompletedAt(){return completedAt;}public void setStatus(ScheduledActivity.Status value){status=value;completedAt=value==ScheduledActivity.Status.COMPLETED?Instant.now():null;}
}
