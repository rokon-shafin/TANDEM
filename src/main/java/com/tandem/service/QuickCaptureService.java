package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.QuickCaptureRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service public class QuickCaptureService {
    private final QuickCaptureRepository items;private final TaskService tasks;private final GoalService goals;private final JournalService journal;private final LearningPathService learning;private final KnowledgeService knowledge;
    public QuickCaptureService(QuickCaptureRepository items,TaskService tasks,GoalService goals,JournalService journal,LearningPathService learning,KnowledgeService knowledge){this.items=items;this.tasks=tasks;this.goals=goals;this.journal=journal;this.learning=learning;this.knowledge=knowledge;}
    @Transactional(readOnly=true) public List<QuickCaptureItem> list(UserAccount owner){return items.findAllByOwnerIdOrderByCreatedAtDesc(owner.getId());}
    @Transactional public void capture(UserAccount owner,QuickCaptureItem.Type type,String title,String details){if(type==null||title==null||title.isBlank()||title.length()>200)throw new IllegalArgumentException("Enter a short title for the item.");items.save(new QuickCaptureItem(owner,type,title.trim(),details));}
    @Transactional public Long convert(Long id,String target,UserAccount actor){QuickCaptureItem item=items.findById(id).orElseThrow();if(!item.getOwner().getId().equals(actor.getId()))throw new AccessDeniedException("This capture belongs to another member.");if(item.isConverted())throw new IllegalStateException("This item has already been organized.");Long result;String kind;switch(target){case "TASK"->{var created=tasks.create(item.getTitle(),item.getDetails(),"Personal",TaskRecord.Priority.MEDIUM,null,actor,false);result=created.getId();kind="TASK";}case "GOAL"->{var created=goals.create(item.getTitle(),item.getDetails(),Goal.GoalType.CUSTOM,null,"Personal",false,actor,false);result=created.getId();kind="GOAL";}case "JOURNAL"->{var created=journal.create(actor,LocalDate.now(ZoneId.of(actor.getTimezone())),item.getTitle(),item.getDetails()==null?item.getTitle():item.getDetails(),null,true);result=created.getId();kind="JOURNAL";}case "LEARNING"->{var created=learning.create(actor,item.getTitle(),item.getDetails(),"Learning",LocalDate.now(ZoneId.of(actor.getTimezone())),null,null);result=created.getId();kind="LEARNING";}case "KNOWLEDGE"->{result=knowledge.create(actor,item.getTitle(),item.getDetails(),KnowledgeItem.Type.NOTE,"General",null,null,null,null,null);kind="KNOWLEDGE";}default->throw new IllegalArgumentException("Choose a task, goal, journal, learning path, or knowledge note.");}item.markConverted(kind,result);return result;}
}
