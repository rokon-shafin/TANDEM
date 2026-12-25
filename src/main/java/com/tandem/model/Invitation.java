package com.tandem.model;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="invitations")
public class Invitation {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(nullable=false,unique=true,length=80) private String code;
 @ManyToOne(optional=false) @JoinColumn(name="created_by",nullable=false) private UserAccount createdBy;
 @Column(name="expires_at") private Instant expiresAt; // null = never expires; admin revokes to kill it
 @Column(name="usage_limit",nullable=false) private int usageLimit;
 @Column(name="used_count",nullable=false) private int usedCount=0;
 @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 @Column(name="allowed_features",nullable=false,columnDefinition="TEXT") private String allowedFeatures="ALL";
 public Long getId(){return id;} public String getCode(){return code;} public void setCode(String v){code=v;}
 public UserAccount getCreatedBy(){return createdBy;} public void setCreatedBy(UserAccount v){createdBy=v;}
 public Instant getExpiresAt(){return expiresAt;} public void setExpiresAt(Instant v){expiresAt=v;}
 public int getUsageLimit(){return usageLimit;} public void setUsageLimit(int v){usageLimit=v;}
 public int getUsedCount(){return usedCount;} public void setUsedCount(int v){usedCount=v;}
 public String getAllowedFeatures(){return allowedFeatures;} public void setAllowedFeatures(String v){allowedFeatures=v==null?"":v;}
 public boolean isUsable(){return usedCount<usageLimit && (expiresAt==null || expiresAt.isAfter(Instant.now()));}
}
