package com.tandem.repository;

import com.tandem.model.GoalMilestone;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GoalMilestoneRepository extends JpaRepository<GoalMilestone, Long> {
    long countByGoalId(Long goalId);
    long countByGoalIdAndCompletedTrue(Long goalId);

    List<GoalMilestone> findAllByGoalIdOrderByTargetDateAsc(Long goalId);

    @org.springframework.data.jpa.repository.Query("select m.goal.id from GoalMilestone m where m.id = :id")
    java.util.Optional<Long> findGoalId(@org.springframework.data.repository.query.Param("id") Long id);

    @EntityGraph(attributePaths = "goal")
    List<GoalMilestone> findAllByGoalIdInOrderByTargetDateAscIdAsc(List<Long> goalIds);
}
