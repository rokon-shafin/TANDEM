package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;

@Service
public class ClassRoutineService {
    private final ClassRoutineRepository routines;
    private final AuditLogRepository audit;
    private final MemberDataVisibilityService visibility;
    @org.springframework.beans.factory.annotation.Autowired
    public ClassRoutineService(ClassRoutineRepository routines,AuditLogRepository audit,MemberDataVisibilityService visibility){this.routines=routines;this.audit=audit;this.visibility=visibility;}
    public ClassRoutineService(ClassRoutineRepository routines,AuditLogRepository audit){this.routines=routines;this.audit=audit;this.visibility=null;}
    @Transactional(readOnly=true) public List<ClassRoutine> list(UserAccount viewer){return routines.findVisibleToWorkspace().stream().filter(r->visibility==null||visibility.mayView(r.getOwner(),viewer,"ROUTINE",true)).sorted(java.util.Comparator.comparing(ClassRoutine::getWeekday).thenComparing(ClassRoutine::getStartTime)).toList();}
    @Transactional public ClassRoutine create(UserAccount owner,DayOfWeek day,LocalTime start,LocalTime end,String subject,String room,String instructor,ClassRoutine.Color color){require(owner,owner,MemberDataVisibilityService.Operation.CREATE);validate(day,start,end,subject);checkConflicts(owner.getId(),day,start,end,null);return routines.saveAndFlush(new ClassRoutine(owner,day,start,end,subject.trim(),clean(room),clean(instructor),color));}
    @Transactional public void update(Long id,UserAccount actor,DayOfWeek day,LocalTime start,LocalTime end,String subject,String room,String instructor,ClassRoutine.Color color){ClassRoutine r=routines.findById(id).orElseThrow();require(r.getOwner(),actor,MemberDataVisibilityService.Operation.EDIT);validate(day,start,end,subject);checkConflicts(r.getOwner().getId(),day,start,end,id);r.update(day,start,end,subject.trim(),clean(room),clean(instructor),color);routines.saveAndFlush(r);}
    @Transactional public void delete(Long id,UserAccount actor,String reason){ClassRoutine r=routines.findById(id).orElseThrow();requireDelete(r.getOwner(),actor,"ROUTINE");audit.save(new AuditLog(actor,r.getOwner(),"CLASS_ROUTINE",id,"DELETE",r.getSubject(),"removed",reason));routines.delete(r);}
    private void checkConflicts(Long ownerId,DayOfWeek day,LocalTime start,LocalTime end,Long excludeId){for(ClassRoutine existing:routines.findAllByOwnerIdAndWeekday(ownerId,day)){if(java.util.Objects.equals(existing.getId(),excludeId))continue;if(start.isBefore(existing.getEndTime())&&existing.getStartTime().isBefore(end))throw new IllegalArgumentException("This overlaps “"+existing.getSubject()+"” on "+day+" from "+existing.getStartTime()+" to "+existing.getEndTime()+". That saved class is blocking this time.");}}
    private void require(UserAccount owner,UserAccount actor,MemberDataVisibilityService.Operation operation){boolean allowed=visibility==null?(actor.getRole()==UserAccount.Role.MASTER_ADMIN||owner.getId().equals(actor.getId())):visibility.allows(owner,actor,"ROUTINE",operation);if(!allowed)throw new AccessDeniedException("This class-routine operation is not allowed for your account.");}
    private void validate(DayOfWeek day,LocalTime start,LocalTime end,String subject){if(day==null||start==null||end==null||!end.isAfter(start)||subject==null||subject.isBlank()||subject.length()>120)throw new IllegalArgumentException("Enter a subject, weekday, and a valid start and end time.");}
    private String clean(String value){return value==null||value.isBlank()?null:value.trim();}
 private void requireDelete(UserAccount owner,UserAccount actor,String module){if(visibility==null?actor.getRole()!=UserAccount.Role.MASTER_ADMIN:!visibility.allowsDeleteWhenExplicitlyGranted(owner,actor,module))throw new org.springframework.security.access.AccessDeniedException("Delete access must be granted by an administrator.");}
}
