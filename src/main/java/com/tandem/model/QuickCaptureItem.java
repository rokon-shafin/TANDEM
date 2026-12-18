package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="quick_capture_items") public class QuickCaptureItem{
 public enum Type{TASK,IDEA,REMINDER,NOTE,LEARNING,PROJECT}
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();
@ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="owner_id",nullable=false) private UserAccount owner;@Enumerated(EnumType.STRING) @Column(name="item_type",nullable=false,length=20) private Type type;@Column(nullable=false,length=200) private String title;@Column(columnDefinition="text") private String details;@Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();@Column(name="converted_type",length=30) private String convertedType;@Column(name="converted_id") private Long convertedId;@Column(name="converted_at") private Instant convertedAt;
 protected QuickCaptureItem(){}public QuickCaptureItem(UserAccount owner,Type type,String title,String details){this.owner=owner;this.type=type;this.title=title;this.details=details;}public Long getId(){return id;}public UserAccount getOwner(){return owner;}public Type getType(){return type;}public String getTitle(){return title;}public String getDetails(){return details;}public Instant getCreatedAt(){return createdAt;}public String getConvertedType(){return convertedType;}public Long getConvertedId(){return convertedId;}public boolean isConverted(){return convertedAt!=null;}public void markConverted(String type,Long id){convertedType=type;convertedId=id;convertedAt=Instant.now();}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
