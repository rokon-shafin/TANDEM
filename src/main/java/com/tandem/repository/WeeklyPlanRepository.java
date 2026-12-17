package com.tandem.repository;
import com.tandem.model.WeeklyPlan;import org.springframework.data.jpa.repository.JpaRepository;import java.time.LocalDate;import java.util.Optional;
public interface WeeklyPlanRepository extends JpaRepository<WeeklyPlan,Long>{Optional<WeeklyPlan> findByOwnerIdAndWeekStart(Long ownerId,LocalDate weekStart);}
