package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="notifications") public class Notification{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) @JoinColumn(name="user_id",nullable=false) private UserAccount user;
 @Column(nullable=false,length=160) private String title;@Column(nullable=false,length=1000) private String body;@Column(length=500) private String link;
 @Column(name="notification_type",nullable=false,length=40) private String type;@Column(name="dedupe_key",length=200) private String dedupeKey;
 @Column(name="read_at") private Instant readAt;@Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();@Column(name="snoozed_until") private Instant snoozedUntil;
 protected Notification(){}public Notification(UserAccount user,String title,String body,String link,String type,String dedupeKey){this.user=user;this.title=title;this.body=body;this.link=link;this.type=type;this.dedupeKey=dedupeKey;}
 public Long getId(){return id;}public UserAccount getUser(){return user;}public String getTitle(){return title;}public String getBody(){return body;}public String getLink(){return link;}public String getType(){return type;}public Instant getReadAt(){return readAt;}public Instant getCreatedAt(){return createdAt;}public boolean isRead(){return readAt!=null;}public void markRead(){if(readAt==null)readAt=Instant.now();}
 public Instant getSnoozedUntil(){return snoozedUntil;}public boolean isSnoozed(){return snoozedUntil!=null&&snoozedUntil.isAfter(Instant.now());}public void snoozeUntil(Instant until){this.snoozedUntil=until;}
}
