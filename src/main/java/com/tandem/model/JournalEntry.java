package com.tandem.model;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="journal_entries") public class JournalEntry{
 public enum Mood{GREAT,GOOD,OKAY,LOW,STRESSED}
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();

 @ManyToOne(optional=false) @JoinColumn(name="owner_id",nullable=false) private UserAccount owner;
 @Column(name="entry_date",nullable=false) private LocalDate entryDate;
 @Column(nullable=false,length=160) private String title;
 @Column(nullable=false,columnDefinition="text") private String content;
 @Enumerated(EnumType.STRING) @Column(length=20) private Mood mood;
 @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 @Column(name="updated_at",nullable=false) private Instant updatedAt=Instant.now();
 @Column(name="deleted_at") private Instant deletedAt;
 @Column(name="hidden_from_members",nullable=false) private boolean hiddenFromMembers=true;
 @PreUpdate void touch(){updatedAt=Instant.now();}
 protected JournalEntry(){}public JournalEntry(UserAccount owner,LocalDate day,String title,String content,Mood mood){this.owner=owner;this.entryDate=day;this.title=title;this.content=content;this.mood=mood;}
 public Long getId(){return id;}public UserAccount getOwner(){return owner;}public LocalDate getEntryDate(){return entryDate;}public String getTitle(){return title;}public String getContent(){return content;}public Mood getMood(){return mood;}public Instant getCreatedAt(){return createdAt;}public Instant getUpdatedAt(){return updatedAt;}public Instant getDeletedAt(){return deletedAt;}public boolean isHiddenFromMembers(){return hiddenFromMembers;}public void setHiddenFromMembers(boolean v){hiddenFromMembers=v;}public void edit(LocalDate day,String title,String content,Mood mood){entryDate=day;this.title=title;this.content=content;this.mood=mood;}public void softDelete(){deletedAt=Instant.now();}public void restore(){deletedAt=null;}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
