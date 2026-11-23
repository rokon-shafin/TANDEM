package com.tandem.repository;

import com.tandem.model.ClassRoutine;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface ClassRoutineRepository extends JpaRepository<ClassRoutine,Long> {
    List<ClassRoutine> findAllByOwnerIdAndWeekday(Long ownerId,java.time.DayOfWeek weekday);
    @Query("select r from ClassRoutine r join fetch r.owner where (:admin=true or r.owner.id=:viewer) order by r.weekday,r.startTime")
    List<ClassRoutine> findVisibleTo(@Param("viewer") Long viewer,@Param("admin") boolean admin);
}
