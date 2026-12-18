package com.tandem.repository;

import com.tandem.model.ClassRoutine;
import org.springframework.data.jpa.repository.*;
import java.util.List;

public interface ClassRoutineRepository extends JpaRepository<ClassRoutine,Long> {
    List<ClassRoutine> findAllByOwnerIdAndWeekday(Long ownerId,java.time.DayOfWeek weekday);
    // All signed-in users belong to this shared TANDEM workspace. Keep each row's
    // owner attached so the UI can distinguish the two schedules; writes remain
    // owner-authorized in ClassRoutineService.
    @Query("select r from ClassRoutine r join fetch r.owner order by r.weekday,r.startTime")
    List<ClassRoutine> findVisibleToWorkspace();
}
