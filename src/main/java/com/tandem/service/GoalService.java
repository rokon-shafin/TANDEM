package com.tandem.service;
import com.tandem.model.*;import com.tandem.repository.*;import org.springframework.security.access.AccessDeniedException;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import java.time.LocalDate;
@Service public class GoalService{
 private final GoalRepository goals;private final ActivityRepository activities;private final GoalProgressHistoryRepository history;private final GoalMilestoneRepository milestones;private final NotificationService notifications;private final AchievementService achievements;private final AuditLogRepository audit;private final MemberDataVisibilityService visibility;
 public GoalService(GoalRepository goals,ActivityRepository activities,GoalProgressHistoryRepository history,GoalMilestoneRepository milestones,NotificationService notifications,AchievementService achievements,AuditLogRepository audit){this(goals,activities,history,milestones,notifications,achievements,audit,null);}
 @org.springframework.beans.factory.annotation.Autowired public GoalService(GoalRepository goals,ActivityRepository activities,GoalProgressHistoryRepository history,GoalMilestoneRepository milestones,NotificationService notifications,AchievementService achievements,AuditLogRepository audit,MemberDataVisibilityService visibility){this.goals=goals;this.activities=activities;this.history=history;this.milestones=milestones;this.notifications=notifications;this.achievements=achievements;this.audit=audit;this.visibility=visibility;}
 @Transactional public Goal create(String title,String description,Goal.GoalType type,LocalDate targetDate,String category,boolean shared,UserAccount owner,boolean hidden) {
  return create(title,description,type,targetDate,category,shared,owner,hidden,Goal.ProgressMode.MANUAL);
 }
 @Transactional public Goal create(String title,String description,Goal.GoalType type,LocalDate targetDate,String category,boolean shared,UserAccount owner,boolean hidden,Goal.ProgressMode mode) {
  require(owner,owner,MemberDataVisibilityService.Operation.CREATE);
  Goal g=new Goal();g.setTitle(title.trim());g.setDescription(description);g.setOwner(owner);
  g.setGoalType(type==null?Goal.GoalType.CUSTOM:type);g.setTargetDate(targetDate);g.setCategory(category.trim());
  g.setProgressMode(mode==null?Goal.ProgressMode.MANUAL:mode);
  g.setShared(shared);g.setHiddenFromMembers(hidden);goals.save(g);
  if(shared&&!hidden){activities.save(new Activity(owner,"created a goal","GOAL",g.getId()));notifications.workspaceEvent(owner,owner,"GOALS",shared&&!hidden,"New shared goal",owner.getDisplayName()+" created “"+g.getTitle()+"”.","/goals","GOAL_CREATED");}
  return g;
 }
 @Transactional public void updateProgress(Long id,int value,UserAccount actor) {
  Goal g=goals.findWithOwnerById(id).orElseThrow();authorize(g,actor);
  if(g.getProgressMode()==Goal.ProgressMode.MILESTONES)throw new IllegalArgumentException("Progress is calculated from milestones.");
  if(value<0||value>100)throw new IllegalArgumentException("Progress must be between 0 and 100.");
  applyProgress(g,value,actor);
 }
 private void applyProgress(Goal g,int value,UserAccount actor) {
  int before=g.getProgress();if(before==value)return;
  g.setProgress(value);
  boolean completed=g.getStatus()!=Goal.Status.PAUSED&&value==100;
  if(g.getStatus()!=Goal.Status.PAUSED)g.setStatus(completed?Goal.Status.COMPLETED:Goal.Status.ACTIVE);
  history.save(new GoalProgressHistory(g,actor,before,value));
  activities.save(new Activity(actor,"updated goal progress","GOAL",g.getId()));
  if(completed)achievements.evaluate(g.getOwner());
 }
 private void recalculateMilestones(Goal g,UserAccount actor) {
  if(g.getProgressMode()!=Goal.ProgressMode.MILESTONES)return;
  long total=milestones.countByGoalId(g.getId());
  long completed=milestones.countByGoalIdAndCompletedTrue(g.getId());
  int value=total==0?0:(int)(completed*100/total);
  applyProgress(g,value,actor);
 }
 @Transactional public GoalMilestone addMilestone(Long goalId,String title,String description,LocalDate targetDate,UserAccount actor) {
  Goal g=goals.lockForProgress(goalId).orElseThrow();if(g.getDeletedAt()!=null)throw new java.util.NoSuchElementException("Goal not found.");require(g.getOwner(),actor,MemberDataVisibilityService.Operation.CREATE);
  if(title==null||title.isBlank()||title.length()>160||description!=null&&description.length()>1000)throw new IllegalArgumentException("Enter a valid milestone title and description.");
  GoalMilestone m=new GoalMilestone(g,title.trim(),description,targetDate);milestones.save(m);
  recalculateMilestones(g,actor);
  activities.save(new Activity(actor,"added a goal milestone","GOAL",g.getId()));return m;
 }
 @Transactional public void completeMilestone(Long milestoneId,UserAccount actor) {
  Long goalId=milestones.findGoalId(milestoneId).orElseThrow();
  Goal g=goals.lockForProgress(goalId).orElseThrow();authorize(g,actor);
  GoalMilestone m=milestones.findById(milestoneId).orElseThrow();
  if(m.isCompleted())return;
  m.complete(actor);
  recalculateMilestones(g,actor);
  activities.save(new Activity(actor,"completed a goal milestone","GOAL",g.getId()));
 }
 @Transactional public void setHidden(Long id,boolean hidden,UserAccount actor){Goal g=goals.findWithOwnerById(id).filter(x->x.getDeletedAt()==null).orElseThrow();requireOwnerOrAdmin(g,actor);boolean before=g.isHiddenFromMembers();g.setHiddenFromMembers(hidden);if(before!=hidden)audit.save(new AuditLog(actor,g.getOwner(),"GOAL",id,hidden?"HIDE":"SHOW",String.valueOf(before),String.valueOf(hidden),"Owner changed member visibility"));}
 @Transactional public void softDelete(Long id,String reason,UserAccount actor){Goal g=goals.findWithOwnerById(id).orElseThrow();requireDelete(g.getOwner(),actor,"GOALS");if(g.getDeletedAt()!=null)return;g.softDelete();audit.save(new AuditLog(actor,g.getOwner(),"GOAL",id,"SOFT_DELETE",g.getTitle(),"removed",reason));}
 @Transactional public void restore(Long id,UserAccount actor){requireAdmin(actor);Goal g=goals.findWithOwnerById(id).orElseThrow();if(g.getDeletedAt()==null)return;g.restore();audit.save(new AuditLog(actor,g.getOwner(),"GOAL",id,"RESTORE","deleted","active","Admin restored goal"));}
 private void authorize(Goal g,UserAccount actor){if(g.getDeletedAt()!=null)throw new java.util.NoSuchElementException("Goal not found.");require(g.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);}
 private void requireOwnerOrAdmin(Goal g,UserAccount actor){require(g.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);}
 private void requireAdmin(UserAccount actor){if(actor.getRole()!=UserAccount.Role.MASTER_ADMIN)throw new AccessDeniedException("Only the Master Admin may restore a deleted goal.");}
 private void require(UserAccount owner,UserAccount actor,MemberDataVisibilityService.Operation operation){boolean allowed=visibility==null?(actor.getRole()==UserAccount.Role.MASTER_ADMIN||owner.getId().equals(actor.getId())):visibility.allows(owner,actor,"GOALS",operation);if(!allowed)throw new AccessDeniedException("This goal operation is not allowed for your account.");}
 private void requireDelete(UserAccount owner,UserAccount actor,String module){if(visibility==null?actor.getRole()!=UserAccount.Role.MASTER_ADMIN:!visibility.allowsDeleteWhenExplicitlyGranted(owner,actor,module))throw new AccessDeniedException("Delete access must be granted by an administrator.");}
}
