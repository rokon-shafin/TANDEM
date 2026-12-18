package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="focus_sessions") public class FocusSession{
 public enum Type{FOCUS,SHORT_BREAK,LONG_BREAK,STOPWATCH}
 public static final int MAX_STOPWATCH_SECONDS=12*60*60;
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Embedded private AuditAttribution auditAttribution = new AuditAttribution();

 @ManyToOne(optional=false) @JoinColumn(name="owner_id",nullable=false) private UserAccount owner;
 @Enumerated(EnumType.STRING) @Column(name="session_type",nullable=false,length=20) private Type type;
 @Column(name="planned_seconds",nullable=false) private int plannedSeconds;
 @Column(name="elapsed_seconds",nullable=false) private int elapsedSeconds=0;
 @Column(name="started_at",nullable=false) private Instant startedAt=Instant.now();
 @Column(name="completed_at") private Instant completedAt;@Column(name="paused_at") private Instant pausedAt;@Column(name="paused_seconds",nullable=false) private int pausedSeconds=0;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="task_id") private TaskRecord task;@Column(name="session_notes",length=500) private String notes;@Column(name="interruption_count",nullable=false) private int interruptionCount=0;
 protected FocusSession(){}public FocusSession(UserAccount owner,Type type,int plannedSeconds){this(owner,type,plannedSeconds,null,null);}public FocusSession(UserAccount owner,Type type,int plannedSeconds,TaskRecord task,String notes){this.owner=owner;this.type=type;this.plannedSeconds=plannedSeconds;this.startedAt=Instant.now();this.task=task;this.notes=notes;}
 public Long getId(){return id;}public UserAccount getOwner(){return owner;}public Type getType(){return type;}public int getPlannedSeconds(){return plannedSeconds;}public int getElapsedSeconds(){return elapsedSeconds;}public Instant getStartedAt(){return startedAt;}public Instant getCompletedAt(){return completedAt;}public Instant getPausedAt(){return pausedAt;}public int getPausedSeconds(){return pausedSeconds;}public boolean isPaused(){return pausedAt!=null&&completedAt==null;}public boolean isRunning(){return completedAt==null;}public TaskRecord getTask(){return task;}public String getNotes(){return notes;}public int getInterruptionCount(){return interruptionCount;}public void recordInterruption(){if(completedAt!=null)throw new IllegalStateException("This focus session has ended.");interruptionCount++;}
 public long elapsedAt(Instant now){Instant stop=pausedAt!=null?pausedAt:now;long elapsed=Math.max(0,java.time.Duration.between(startedAt,stop).getSeconds()-pausedSeconds);int cap=type==Type.STOPWATCH?MAX_STOPWATCH_SECONDS:Math.max(0,plannedSeconds);return Math.min(elapsed,cap);}
 public void pause(Instant now){if(completedAt!=null)throw new IllegalStateException("This session has ended.");if(pausedAt!=null)throw new IllegalStateException("This session is already paused.");if(now.isBefore(startedAt))throw new IllegalArgumentException("Pause time cannot precede the session.");pausedAt=now;}
 public void resume(Instant now){if(completedAt!=null)throw new IllegalStateException("This session has ended.");if(pausedAt==null)throw new IllegalStateException("This session is not paused.");if(now.isBefore(pausedAt))throw new IllegalArgumentException("Resume time cannot precede the pause.");long total=(long)pausedSeconds+java.time.Duration.between(pausedAt,now).getSeconds();pausedSeconds=(int)Math.min(Integer.MAX_VALUE,total);pausedAt=null;}
 public void reset(Instant now){if(completedAt!=null)throw new IllegalStateException("This session has ended.");if(now.isBefore(startedAt))throw new IllegalArgumentException("Reset time cannot precede the session.");startedAt=now;pausedAt=null;pausedSeconds=0;elapsedSeconds=0;}
 public void finish(Instant now){if(completedAt!=null)return;if(now.isBefore(startedAt))throw new IllegalArgumentException("Finish time cannot precede the session.");elapsedSeconds=(int)Math.min(Integer.MAX_VALUE,elapsedAt(now));completedAt=now;}
 public UserAccount getCreatedBy(){return auditAttribution.getCreatedBy();} public UserAccount getUpdatedBy(){return auditAttribution.getUpdatedBy();} public void setCreatedBy(UserAccount actor){auditAttribution.setCreatedBy(actor);} public void setUpdatedBy(UserAccount actor){auditAttribution.setUpdatedBy(actor);}
}
