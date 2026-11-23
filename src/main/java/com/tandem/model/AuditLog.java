package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="audit_logs") public class AuditLog{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) @JoinColumn(name="administrator_id",nullable=false) private UserAccount administrator;
 @ManyToOne @JoinColumn(name="affected_user_id") private UserAccount affectedUser;
 @Column(name="record_type",nullable=false,length=40) private String recordType;
 @Column(name="record_id",nullable=false) private Long recordId;
 @Column(nullable=false,length=80) private String action;
 @Column(name="previous_values",columnDefinition="text") private String previousValues;
 @Column(name="new_values",columnDefinition="text") private String newValues;
 @Column(length=500) private String reason;
 @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 protected AuditLog(){} public AuditLog(UserAccount admin,UserAccount affected,String type,Long id,String action,String before,String after,String reason){this.administrator=admin;this.affectedUser=affected;this.recordType=type;this.recordId=id;this.action=action;this.previousValues=before;this.newValues=after;this.reason=reason;}
 public Long getId(){return id;} public UserAccount getAdministrator(){return administrator;} public UserAccount getAffectedUser(){return affectedUser;} public String getRecordType(){return recordType;} public Long getRecordId(){return recordId;} public String getAction(){return action;} public String getPreviousValues(){return previousValues;} public String getNewValues(){return newValues;} public String getReason(){return reason;} public Instant getCreatedAt(){return createdAt;}
}
