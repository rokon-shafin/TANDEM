package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="challenge_participants",uniqueConstraints=@UniqueConstraint(columnNames={"challenge_id","user_id"})) public class ChallengeParticipant{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) @JoinColumn(name="challenge_id",nullable=false) private Challenge challenge;
 @ManyToOne(optional=false) @JoinColumn(name="user_id",nullable=false) private UserAccount user;
 @Column(nullable=false) private int progress=0;@Column(name="joined_at",nullable=false) private Instant joinedAt=Instant.now();@Column(name="updated_at",nullable=false) private Instant updatedAt=Instant.now();
 protected ChallengeParticipant(){}public ChallengeParticipant(Challenge challenge,UserAccount user){this.challenge=challenge;this.user=user;}
 public Long getId(){return id;}public Challenge getChallenge(){return challenge;}public UserAccount getUser(){return user;}public int getProgress(){return progress;}public Instant getJoinedAt(){return joinedAt;}public void setProgress(int v){progress=v;updatedAt=Instant.now();}
}
