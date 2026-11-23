package com.tandem.model;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="activities")
public class Activity {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) @JoinColumn(name="actor_id",nullable=false) private UserAccount actor;
 @Column(nullable=false,length=120) private String action;
 @Column(name="record_type",length=40) private String recordType;
 @Column(name="record_id") private Long recordId;
 @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 protected Activity(){} public Activity(UserAccount actor,String action,String type,Long id){this.actor=actor;this.action=action;this.recordType=type;this.recordId=id;}
 public Long getId(){return id;} public UserAccount getActor(){return actor;} public String getAction(){return action;} public String getRecordType(){return recordType;} public Long getRecordId(){return recordId;} public Instant getCreatedAt(){return createdAt;}
}
