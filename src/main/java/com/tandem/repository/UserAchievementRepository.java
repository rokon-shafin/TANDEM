package com.tandem.repository;

import com.tandem.model.UserAchievement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface UserAchievementRepository extends JpaRepository<UserAchievement,Long> {
    @EntityGraph(attributePaths="achievement") List<UserAchievement> findAllByUserIdOrderByEarnedAtDesc(Long userId);
    long countByUserId(Long userId);
    @Modifying @Query("delete from UserAchievement a where a.user.id=:userId") int deleteHistoryByUserId(@Param("userId") Long userId);
    boolean existsByUserIdAndAchievementCode(Long userId,String code);
}
