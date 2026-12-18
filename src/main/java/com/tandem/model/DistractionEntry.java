package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="distraction_entries") public class DistractionEntry{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();
@ManyToOne(optional=false) @JoinColumn(name="owner_id",nullable=false) private UserAccount owner;@ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="focus_session_id") private FocusSession focusSession;@Column(nullable=false,length=60) private String category;@Column(name="duration_minutes",nullable=false) private int durationMinutes;@Column(length=500) private String notes;@Column(name="occurred_at",nullable=false) private Instant occurredAt=Instant.now();
 protected DistractionEntry(){}public DistractionEntry(UserAccount owner,FocusSession session,String category,int minutes,String notes){this.owner=owner;focusSession=session;this.category=category;durationMinutes=minutes;this.notes=notes;}public Long getId(){return id;}public UserAccount getOwner(){return owner;}public FocusSession getFocusSession(){return focusSession;}public String getCategory(){return category;}public int getDurationMinutes(){return durationMinutes;}public String getNotes(){return notes;}public Instant getOccurredAt(){return occurredAt;}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
