package com.tandem.model;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="habit_entries",uniqueConstraints=@UniqueConstraint(columnNames={"habit_id","entry_date"})) public class HabitEntry{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;@ManyToOne(optional=false) @JoinColumn(name="habit_id",nullable=false) private Habit habit;@Column(name="entry_date",nullable=false) private LocalDate entryDate;@Column(name="completed_at",nullable=false) private Instant completedAt=Instant.now();@Column(nullable=false) private boolean completed=true;@Column(length=500) private String note;
 protected HabitEntry(){}public HabitEntry(Habit habit,LocalDate date,String note){this.habit=habit;entryDate=date;this.note=note;}public Habit getHabit(){return habit;}public LocalDate getEntryDate(){return entryDate;}public Instant getCompletedAt(){return completedAt;}public boolean isCompleted(){return completed;}public String getNote(){return note;}public void toggle(){completed=!completed;if(completed)completedAt=Instant.now();}
}
