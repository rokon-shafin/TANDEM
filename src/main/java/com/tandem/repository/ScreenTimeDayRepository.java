package com.tandem.repository;

import com.tandem.model.ScreenTimeDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ScreenTimeDayRepository extends JpaRepository<ScreenTimeDay, ScreenTimeDay.Id> {

    @Query("select d from ScreenTimeDay d where d.id.userId = :userId and d.id.date >= :from "
            + "order by d.id.date asc")
    List<ScreenTimeDay> findByUserIdAndDateFrom(@Param("userId") Long userId, @Param("from") LocalDate from);
}
