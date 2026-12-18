package com.tandem.repository;

import com.tandem.model.GoalMilestone;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GoalMilestoneRepository extends JpaRepository<GoalMilestone, Long> {
    @EntityGraph(attributePaths = "goal")
    List<GoalMilestone> findAllByGoalIdInOrderByTargetDateAscIdAsc(List<Long> goalIds);
}
