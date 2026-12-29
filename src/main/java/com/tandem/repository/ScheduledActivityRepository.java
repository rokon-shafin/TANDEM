package com.tandem.repository;

import com.tandem.model.ScheduledActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ScheduledActivityRepository extends JpaRepository<ScheduledActivity, Long> {
    @Query("""
            select distinct a from ScheduledActivity a
            join fetch a.owner left join fetch a.task left join fetch a.goal
            where (:admin = true or a.owner.id = :viewer or exists (select p.id from MemberDataVisibility p where p.owner.id=a.owner.id and p.viewer.id=:viewer and p.module='PLANNER' and p.canView=true))
              and ((a.recurrence = :none and a.activityDate between :start and :end)
                or (a.recurrence <> :none and a.activityDate <= :end
                    and (a.recurrenceUntil is null or a.recurrenceUntil >= :start)))
            """)
    List<ScheduledActivity> findPotentialOccurrencesBetween(@Param("viewer") Long viewer,
                                                             @Param("admin") boolean admin,
                                                             @Param("start") LocalDate start,
                                                             @Param("end") LocalDate end,
                                                             @Param("none") ScheduledActivity.Recurrence none);

    @Query("""
            select distinct a from ScheduledActivity a
            join fetch a.owner left join fetch a.task left join fetch a.goal
            where (:admin = true or a.owner.id = :viewer or exists (select p.id from MemberDataVisibility p where p.owner.id=a.owner.id and p.viewer.id=:viewer and p.module='PLANNER' and p.canView=true))
              and (a.activityDate = :day or (a.recurrence <> :none and a.activityDate < :day
                  and (a.recurrenceUntil is null or a.recurrenceUntil >= :day)))
            """)
    List<ScheduledActivity> findPotentialOccurrences(@Param("viewer") Long viewer,
                                                       @Param("admin") boolean admin,
                                                       @Param("day") LocalDate day,
                                                       @Param("none") ScheduledActivity.Recurrence none);

    @Query("select a from ScheduledActivity a join fetch a.owner where a.recurrence <> :none")
    List<ScheduledActivity> findRecurring(@Param("none") ScheduledActivity.Recurrence none);

    @Query("select distinct a from ScheduledActivity a join fetch a.owner left join fetch a.task left join fetch a.goal where a.owner.id = :owner")
    List<ScheduledActivity> findAllForOwner(@Param("owner") Long owner);
}
