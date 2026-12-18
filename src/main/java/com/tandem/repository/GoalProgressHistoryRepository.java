package com.tandem.repository;

import com.tandem.model.GoalProgressHistory;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GoalProgressHistoryRepository extends JpaRepository<GoalProgressHistory, Long> {
    @Query(value = """
        select ranked.id from (
            select id, row_number() over (
                partition by goal_id order by created_at desc, id desc
            ) as position
            from goal_progress_history where goal_id in (:goalIds)
        ) ranked where ranked.position <= 50
        """, nativeQuery = true)
    List<Long> latestIdsByGoal(@Param("goalIds") List<Long> goalIds);

    @EntityGraph(attributePaths = {"goal", "actor"})
    List<GoalProgressHistory> findAllByIdIn(List<Long> ids);
}
