package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="attachments") public class Attachment{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();
@ManyToOne @JoinColumn(name="task_id") private TaskRecord task;@ManyToOne @JoinColumn(name="goal_id") private Goal goal;@ManyToOne(optional=false) @JoinColumn(name="owner_id",nullable=false) private UserAccount owner;
 @Column(name="original_name",nullable=false,length=255) private String originalName;@Column(name="stored_name",nullable=false,unique=true,length=80) private String storedName;@Column(name="media_type",nullable=false,length=120) private String mediaType;@Column(name="size_bytes",nullable=false) private long sizeBytes;@Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();@Column(name="deleted_at") private Instant deletedAt;
 protected Attachment(){}public Attachment(TaskRecord task,UserAccount owner,String originalName,String storedName,String mediaType,long sizeBytes){this.task=task;this.owner=owner;this.originalName=originalName;this.storedName=storedName;this.mediaType=mediaType;this.sizeBytes=sizeBytes;}
 public Long getId(){return id;}public TaskRecord getTask(){return task;}public Goal getGoal(){return goal;}public UserAccount getOwner(){return owner;}public String getOriginalName(){return originalName;}public String getStoredName(){return storedName;}public String getMediaType(){return mediaType;}public long getSizeBytes(){return sizeBytes;}public Instant getCreatedAt(){return createdAt;}public Instant getDeletedAt(){return deletedAt;}public void softDelete(){deletedAt=Instant.now();}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
