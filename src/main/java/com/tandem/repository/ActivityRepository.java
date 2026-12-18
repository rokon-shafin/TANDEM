package com.tandem.repository;

import com.tandem.model.Activity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ActivityRepository extends JpaRepository<Activity, Long> {
    @EntityGraph(attributePaths = "actor")
    List<Activity> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = "actor")
    List<Activity> findAllByOrderByCreatedAtDescIdAsc(Pageable pageable);

    @EntityGraph(attributePaths = "actor")
    @Query("""
            select a from Activity a
            where :admin = true
               or a.actor.id = :viewerId
               or (a.recordType = 'TASK' and exists (
                    select t.id from TaskRecord t where t.id = a.recordId and t.deletedAt is null
                    and (t.owner.id = :viewerId or t.hiddenFromMembers = false)))
               or (a.recordType = 'GOAL' and exists (
                    select g.id from Goal g where g.id = a.recordId
                    and (g.owner.id = :viewerId or (g.shared = true and g.hiddenFromMembers = false))))
               or (a.recordType = 'CHALLENGE' and exists (
                    select c.id from Challenge c where c.id = a.recordId and c.deletedAt is null
                    and (c.creator.id = :viewerId or c.hiddenFromMembers = false)))
            order by a.createdAt desc
            """)
    List<Activity> findVisibleForDashboard(@Param("viewerId") Long viewerId,
                                           @Param("admin") boolean admin,
                                           Pageable pageable);
}
