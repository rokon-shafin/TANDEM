package com.tandem.repository;
import com.tandem.model.TimeEntry;import org.springframework.data.domain.Pageable;import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.EntityGraph;import org.springframework.data.jpa.repository.Query;import org.springframework.data.repository.query.Param;import java.util.*;
public interface TimeEntryRepository extends JpaRepository<TimeEntry,Long>{
@Query(value="select id from users where id=:id for update",nativeQuery=true)
Optional<Long> lockTimerOwner(@Param("id") Long id);
@org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
Optional<TimeEntry> findFirstByOwnerIdAndStoppedAtIsNullOrderByStartedAtDesc(Long owner);
@EntityGraph(attributePaths={"owner","task","activity"}) Optional<TimeEntry> findFirstByOwnerIdAndStoppedAtIsNull(Long owner);@EntityGraph(attributePaths={"owner","task","activity"}) List<TimeEntry> findTop50ByOwnerIdOrderByStartedAtDesc(Long owner);@EntityGraph(attributePaths={"owner","task","activity"}) List<TimeEntry> findTop500ByOrderByStartedAtDesc();
@EntityGraph(attributePaths={"owner","task","activity"}) @Query("select e from TimeEntry e join fetch e.owner where (:admin = true or e.owner.id = :viewer or exists (select p.id from MemberDataVisibility p where p.owner.id=e.owner.id and p.viewer.id=:viewer and p.module='TIME_TRACKING' and p.canView=true)) order by e.startedAt desc, e.id asc") List<TimeEntry> findVisibleTo(@Param("viewer") Long viewer,@Param("admin") boolean admin,Pageable pageable);}
