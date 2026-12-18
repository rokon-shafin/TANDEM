package com.tandem.model;

import jakarta.persistence.*;
import java.time.*;

@Entity
@Table(name="class_routines")
public class ClassRoutine {
    public enum Color { BLUE, MINT, VIOLET, CORAL, AMBER }
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();

    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="owner_id",nullable=false) private UserAccount owner;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=12) private DayOfWeek weekday;
    @Column(name="start_time",nullable=false) private LocalTime startTime;
    @Column(name="end_time",nullable=false) private LocalTime endTime;
    @Column(nullable=false,length=120) private String subject;
    @Column(length=80) private String room;
    @Column(length=120) private String instructor;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Color color=Color.BLUE;
    @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
    @Column(name="updated_at",nullable=false) private Instant updatedAt=Instant.now();
    protected ClassRoutine(){}
    public ClassRoutine(UserAccount owner,DayOfWeek weekday,LocalTime startTime,LocalTime endTime,String subject,String room,String instructor,Color color){this.owner=owner;this.weekday=weekday;this.startTime=startTime;this.endTime=endTime;this.subject=subject;this.room=room;this.instructor=instructor;this.color=color==null?Color.BLUE:color;}
    @PreUpdate void touch(){updatedAt=Instant.now();}
    public Long getId(){return id;} public UserAccount getOwner(){return owner;} public DayOfWeek getWeekday(){return weekday;} public LocalTime getStartTime(){return startTime;} public LocalTime getEndTime(){return endTime;} public String getSubject(){return subject;} public String getRoom(){return room;} public String getInstructor(){return instructor;} public Color getColor(){return color;}
    public void update(DayOfWeek weekday,LocalTime startTime,LocalTime endTime,String subject,String room,String instructor,Color color){this.weekday=weekday;this.startTime=startTime;this.endTime=endTime;this.subject=subject;this.room=room;this.instructor=instructor;this.color=color==null?Color.BLUE:color;}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
