package com.tandem.model;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="challenges") public class Challenge{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) @JoinColumn(name="created_by",nullable=false) private UserAccount creator;
 @Column(nullable=false,length=160) private String title;@Column(length=2000) private String description;
 @Column(name="target_value",nullable=false) private int targetValue;@Column(nullable=false,length=40) private String unit;
 @Column(name="start_date",nullable=false) private LocalDate startDate;@Column(name="end_date",nullable=false) private LocalDate endDate;
 @Column(nullable=false) private boolean active=true;@Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 @Column(name="hidden_from_members",nullable=false) private boolean hiddenFromMembers=false;@Column(name="deleted_at") private Instant deletedAt;
 protected Challenge(){}public Challenge(UserAccount creator,String title,String description,int target,String unit,LocalDate start,LocalDate end){this.creator=creator;this.title=title;this.description=description;this.targetValue=target;this.unit=unit;this.startDate=start;this.endDate=end;}
 public Long getId(){return id;}public UserAccount getCreator(){return creator;}public String getTitle(){return title;}public String getDescription(){return description;}public int getTargetValue(){return targetValue;}public String getUnit(){return unit;}public LocalDate getStartDate(){return startDate;}public LocalDate getEndDate(){return endDate;}public boolean isActive(){return active;}public void setActive(boolean v){active=v;}public boolean isHiddenFromMembers(){return hiddenFromMembers;}public void setHiddenFromMembers(boolean v){hiddenFromMembers=v;}public Instant getDeletedAt(){return deletedAt;}public void softDelete(){deletedAt=Instant.now();}public void restore(){deletedAt=null;}
}
