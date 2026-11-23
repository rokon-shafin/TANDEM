package com.tandem.repository;
import com.tandem.model.WeeklyPlanTask;import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.EntityGraph;import java.util.List;import java.util.Optional;
public interface WeeklyPlanTaskRepository extends JpaRepository<WeeklyPlanTask,Long>{@EntityGraph(attributePaths={"task","task.owner"}) List<WeeklyPlanTask> findAllByWeeklyPlanIdOrderByPlannedDay(Long planId);Optional<WeeklyPlanTask> findByWeeklyPlanIdAndTaskId(Long planId,Long taskId);}
