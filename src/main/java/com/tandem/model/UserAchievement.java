package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="user_achievements",uniqueConstraints=@UniqueConstraint(columnNames={"user_id","achievement_id"})) public class UserAchievement{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;@ManyToOne(optional=false) @JoinColumn(name="user_id",nullable=false) private UserAccount user;@ManyToOne(optional=false) @JoinColumn(name="achievement_id",nullable=false) private Achievement achievement;@Column(name="earned_at",nullable=false) private Instant earnedAt=Instant.now();
 protected UserAchievement(){}public UserAchievement(UserAccount user,Achievement achievement){this.user=user;this.achievement=achievement;}public Long getId(){return id;}public UserAccount getUser(){return user;}public Achievement getAchievement(){return achievement;}public Instant getEarnedAt(){return earnedAt;}
}
