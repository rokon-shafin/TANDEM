package com.tandem.repository;
import com.tandem.model.ScheduledActivity;import org.springframework.data.jpa.repository.*;import org.springframework.data.repository.query.Param;import java.time.LocalDate;import java.util.List;
public interface ScheduledActivityRepository extends JpaRepository<ScheduledActivity,Long>{
 @Query("select distinct a from ScheduledActivity a join fetch a.owner left join fetch a.task left join fetch a.goal where (:admin=true or a.owner.id=:viewer) and (a.activityDate=:day or (a.recurrence<>:none and a.activityDate<:day and (a.recurrenceUntil is null or a.recurrenceUntil>=:day)))")
 List<ScheduledActivity> findPotentialOccurrences(@Param("viewer")Long viewer,@Param("admin")boolean admin,@Param("day")LocalDate day,@Param("none")ScheduledActivity.Recurrence none);
 @Query("select distinct a from ScheduledActivity a join fetch a.owner left join fetch a.task left join fetch a.goal where a.owner.id=:owner") List<ScheduledActivity> findAllForOwner(@Param("owner")Long owner);
}
